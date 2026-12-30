package com.akrishna87.mail

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.text.HtmlCompat
import com.sun.mail.iap.Argument
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import com.sun.mail.imap.protocol.BODY
import com.sun.mail.imap.protocol.FetchResponse
import com.sun.mail.imap.protocol.IMAPResponse
import com.sun.mail.imap.protocol.UID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.io.PrintStream
import java.io.Serializable
import java.util.Date
import java.util.Properties
import java.util.Timer
import kotlin.concurrent.timerTask
import javax.activation.DataHandler
import javax.mail.Address
import javax.mail.AuthenticationFailedException
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import javax.mail.search.MessageIDTerm
import javax.mail.util.ByteArrayDataSource

data class MailFolder(val fullName: String, val name: String, val role: String?, val unread: Int)

data class MessageSummary(
    val uid: Long,
    val from: String,
    val subject: String,
    val date: Date?,
    val seen: Boolean,
    val flagged: Boolean = false,
    val size: Int = 0,
    val preview: String? = null,
)

data class MessageDetail(
    val uid: Long,
    val from: String,
    val fromAddress: String,
    val to: List<String>,
    val cc: List<String>,
    val subject: String,
    val date: Date?,
    val html: String?,
    val text: String,
    val messageId: String?,
    val references: String?,
    val attachments: List<ReceivedAttachment> = emptyList(),
    /** Where the sender wants replies (Reply-To), when that isn't [fromAddress]. */
    val replyTo: String = "",
) {
    /** One-line preview for the message list. */
    val preview: String get() = cleanPreview(text)
}

/** An attachment on a received message; [index] is its position among the message's attachments. */
data class ReceivedAttachment(val index: Int, val name: String, val size: Int, val mimeType: String)

data class Draft(
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,
    val attachments: List<Attachment> = emptyList(),
)

/** A file picked on the phone; [uri] is a content:// URI string. */
data class Attachment(val uri: String, val name: String, val size: Long, val mimeType: String) : Serializable

data class Page(val messages: List<MessageSummary>, val hasMore: Boolean)

/**
 * Talks to Gmail's IMAP and SMTP servers directly from the phone.
 *
 * Mobile round trips are slow, so it keeps one connection and the current folder open,
 * and fetches each message body with a single command.
 */
class MailService(private val context: Context) {

    private fun session(account: Account): Session {
        val p = Properties()
        p["mail.imaps.connectiontimeout"] = "15000"
        p["mail.imaps.timeout"] = "20000"
        p["mail.imaps.ssl.checkserveridentity"] = "true"
        // Fetch a body in one response instead of 16 KB pieces.
        p["mail.imaps.partialfetch"] = "false"
        p["mail.smtp.connectiontimeout"] = "15000"
        p["mail.smtp.timeout"] = "30000"
        p["mail.smtp.auth"] = "true"
        p["mail.smtp.ssl.checkserveridentity"] = "true"
        p["mail.smtp.ssl.enable"] = "true"
        // Show emails with a malformed From or To instead of failing to open them.
        p["mail.mime.address.strict"] = "false"
        return Session.getInstance(p).apply {
            debugOut = PrintStream(trace, true)
            debug = true
        }
    }

    private val trace = CommandTrace()

    /**
     * For a server "BAD" reply (e.g. "D4 BAD Could not parse command"), the message plus the
     * command it refused, so the problem can be fixed from a screenshot. Null for other errors.
     */
    fun describeRejection(e: Throwable): String? {
        val message = e.message ?: return null
        val tag = BAD_REPLY.find(message)?.groupValues?.get(1) ?: return null
        val command = trace.command(tag) ?: return null
        return "$message. Rejected command: ${command.removePrefix("$tag ").take(160)}"
    }

    /**
     * Keeps the last IMAP commands sent (not replies or message contents) from the session's debug
     * output. Sign-in commands are not traced by JavaMail ("trace suppressed").
     */
    private class CommandTrace : OutputStream() {
        private val line = StringBuilder()
        private val recent = ArrayDeque<String>()

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        @Synchronized
        override fun write(b: ByteArray, off: Int, len: Int) {
            for (i in off until off + len) {
                val c = (b[i].toInt() and 0xff).toChar()
                if (c == '\n') endLine() else if (line.length < MAX_LINE) line.append(c)
            }
        }

        private fun endLine() {
            val text = line.toString().trimEnd('\r')
            line.setLength(0)
            if (SENT_COMMAND.matches(text)) {
                recent.addLast(text)
                if (recent.size > MAX_LINES) recent.removeFirst()
            }
        }

        @Synchronized
        fun command(tag: String): String? = recent.lastOrNull { it.startsWith("$tag ") }

        private companion object {
            const val MAX_LINE = 300
            const val MAX_LINES = 40
            val SENT_COMMAND = Regex("""^[A-Z]+\d+ (?!(OK|NO|BAD) ).*""")
        }
    }

    // --- Connection ---------------------------------------------------------------------------

    private val lock = Mutex()
    private var connection: IMAPStore? = null
    private var connectionSession: Session? = null
    private var connectedAccount: Account? = null
    private var openFolder: IMAPFolder? = null
    private var lastUsed = 0L
    private var roles: Map<String, String> = emptyMap() // role -> folder full name

    /** Runs [block] on a background thread with the open IMAP connection, one operation at a time. */
    private suspend fun <T> imap(account: Account, timing: LoadTiming? = null, block: (IMAPStore) -> T): T {
        val queued = System.currentTimeMillis()
        return lock.withLock {
            timing?.waitMs = System.currentTimeMillis() - queued
            withContext(Dispatchers.IO) {
                val reused = connection != null && connectedAccount == account
                try {
                    block(timed(timing) { connected(account) })
                } catch (e: MessagingException) {
                    if (!reused || e is AuthenticationFailedException) throw e
                    // The kept-open connection dropped (phone slept, network changed): reconnect once.
                    discard()
                    block(timed(timing) { connected(account) })
                } finally {
                    lastUsed = System.currentTimeMillis()
                }
            }
        }
    }

    /** Runs [connect], adding its duration to [timing]'s connect time. */
    private suspend fun timed(timing: LoadTiming?, connect: suspend () -> IMAPStore): IMAPStore {
        val start = System.currentTimeMillis()
        return connect().also { timing?.let { it.connectMs += System.currentTimeMillis() - start } }
    }

    private suspend fun connected(account: Account): IMAPStore {
        val current = connection
        if (current != null && connectedAccount == account) {
            val idle = System.currentTimeMillis() - lastUsed
            // Recently used: trust it (a failure retries). A while idle: check it. Long idle: it's
            // probably silently dead, and probing a dead connection hangs until the timeout.
            if (idle < TRUST_MS) return current
            if (idle < MAX_IDLE_MS && current.isConnected) return current
        }
        discard()
        val session = session(account)
        val imapStore = session.getStore("imaps") as IMAPStore
        imapStore.connect(Gmail.IMAP_HOST, 993, account.email, account.password)
        connection = imapStore
        connectionSession = session
        connectedAccount = account
        return imapStore
    }

    /** Forgets the kept-open connection and logs it out in the background without waiting. */
    private fun discard() {
        connection?.let { old -> Thread { runCatching { old.close() } }.start() }
        connection = null
        openFolder = null
        connectedAccount = null
    }

    /** Closes the kept-open connection. Blocks, so call it off the main thread. */
    fun close() {
        runCatching { connection?.close() }
        connection = null
        openFolder = null
        connectedAccount = null
    }

    /** Returns [name] opened read-write, reusing it when it is already the open folder. */
    private fun selected(s: IMAPStore, name: String): IMAPFolder {
        openFolder?.let { if (it.fullName == name && it.isOpen) return it }
        openFolder?.let { old -> runCatching { if (old.isOpen) old.close(false) } }
        val f = s.getFolder(name) as IMAPFolder
        f.open(Folder.READ_WRITE)
        openFolder = f
        return f
    }

    /**
     * The messages for these UIDs. A NOOP first makes the server report mail that arrived since the
     * folder was opened: Gmail may hold that news back, and without it the newest UIDs map to no
     * message and were silently left out (seen on a phone: new promotions missing from the list).
     */
    private fun byUid(f: IMAPFolder, uids: List<Long>): Array<Message> {
        f.doCommand { it.noop(); null }
        return f.getMessagesByUID(uids.toLongArray()).filterNotNull().toTypedArray()
    }

    // --- Reading ------------------------------------------------------------------------------

    suspend fun verify(account: Account) = imap(account) { }

    /** Lists folders; only the inbox gets an unread count, because counting every folder is slow. */
    suspend fun folders(account: Account): List<MailFolder> = imap(account) { s ->
        val all = s.defaultFolder.list("*")
            .map { it as IMAPFolder }
            .filter { f ->
                (f.type and Folder.HOLDS_MESSAGES) != 0 &&
                    f.attributes.none { it.equals("\\Noselect", true) || it.equals("\\NonExistent", true) }
            }
        roles = all.mapNotNull { f -> role(f)?.let { it to f.fullName } }.toMap()
        val inboxUnread = runCatching { s.getFolder("INBOX").unreadMessageCount }.getOrDefault(0)
        all.map { f -> MailFolder(f.fullName, f.name, role(f), if (role(f) == "inbox") inboxUnread else 0) }
            .sortedWith(compareBy({ ROLE_ORDER.indexOf(it.role).let { i -> if (i < 0) ROLE_ORDER.size else i } }, { it.fullName.lowercase() }))
    }

    /**
     * The newest messages of a folder, or with [loaded] the ones just older than those. Counting back
     * from the end instead would skip emails once some of the loaded ones are archived or deleted.
     */
    suspend fun messages(account: Account, folderName: String, loaded: List<Long> = emptyList()): Page = imap(account) { s ->
        val wasOpen = openFolder?.let { it.fullName == folderName && it.isOpen } == true
        val f = selected(s, folderName)
        // A folder that stayed open learns about new mail on the next command.
        if (wasOpen && loaded.isEmpty()) f.doCommand { it.noop(); null }
        val oldest = if (loaded.isEmpty()) null else byUid(f, loaded).minOfOrNull { it.messageNumber }
        val end = oldest?.minus(1) ?: f.messageCount
        if (end < 1) return@imap Page(emptyList(), false)
        val start = maxOf(1, end - PAGE_SIZE + 1)
        val msgs = f.getMessages(start, end)
        val profile = FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(FetchProfile.Item.FLAGS)
            add(UIDFolder.FetchProfileItem.UID)
        }
        f.fetch(msgs, profile)
        Page(msgs.reversed().map { summarize(f, it) }, start > 1)
    }

    /**
     * Searches like Gmail. On Gmail the query goes to Google unchanged (X-GM-RAW), so every Gmail
     * operator works, and it covers All Mail ([folderName] if there is none).
     * Returns the folder searched and the matching UIDs, newest first.
     */
    suspend fun search(account: Account, folderName: String, query: String): Pair<String, List<Long>> = imap(account) { s ->
        val all = folderWithRole(s, "all")?.fullName ?: folderName
        all to gmailSearch(selected(s, all), query).sortedDescending()
    }

    /** UIDs in [folderName] matching a Gmail search (e.g. category:primary), newest first. */
    suspend fun gmailQueryUids(account: Account, folderName: String, query: String): List<Long> = imap(account) { s ->
        gmailSearch(selected(s, folderName), query).sortedDescending()
    }

    /**
     * UIDs to list for a folder, newest first: optionally only one Gmail inbox tab, and optionally
     * only unread emails.
     */
    suspend fun listUids(account: Account, folderName: String, category: String?, unreadOnly: Boolean): List<Long> =
        imap(account) { s ->
            val f = selected(s, folderName)
            val inTab = category?.let { gmailSearch(f, "in:inbox category:$it") }
            val unread = if (unreadOnly) uidSearch(f, "UID SEARCH UNSEEN", null).toSet() else null
            val uids = when {
                inTab != null && unread != null -> inTab.filter { it in unread }
                inTab != null -> inTab
                else -> unread.orEmpty().toList()
            }
            uids.sortedDescending()
        }

    /** Unread count of each Gmail inbox category (Primary, Promotions, ...). */
    suspend fun categoryUnread(account: Account): Map<String, Int> = imap(account) { s ->
        val f = selected(s, "INBOX")
        // Gmail's is:unread works on whole conversations, so it also counted read emails that share a
        // conversation with an unread one. Count unread *emails* instead, as the list shows them.
        val unseen = uidSearch(f, "UID SEARCH UNSEEN", null).toSet()
        GMAIL_CATEGORIES.associateWith { cat -> gmailSearch(f, "in:inbox category:$cat").count { it in unseen } }
    }

    /** List rows for [uids] in [folderName], newest first. */
    suspend fun summaries(account: Account, folderName: String, uids: List<Long>): List<MessageSummary> = imap(account) { s ->
        if (uids.isEmpty()) return@imap emptyList()
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        val profile = FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(FetchProfile.Item.FLAGS)
            add(UIDFolder.FetchProfileItem.UID)
        }
        f.fetch(msgs, profile)
        msgs.map { summarize(f, it) }.sortedByDescending { it.uid }
    }

    /** UID SEARCH X-GM-RAW "<query>": Gmail's own search syntax, run by Google. */
    private fun gmailSearch(f: IMAPFolder, query: String): List<Long> {
        // As JavaMail's own Gmail support does: CHARSET only when the text isn't plain ASCII.
        val ascii = query.all { it.code < 128 }
        val args = Argument().writeAtom("X-GM-RAW")
        if (ascii) args.writeString(query) else args.writeString(query, "UTF-8")
        return uidSearch(f, if (ascii) "UID SEARCH" else "UID SEARCH CHARSET UTF-8", args)
    }

    /** Runs a UID SEARCH command and returns the matching UIDs. */
    private fun uidSearch(f: IMAPFolder, command: String, args: Argument?): List<Long> {
        @Suppress("UNCHECKED_CAST")
        return f.doCommand { p ->
            val r = p.command(command, args)
            p.notifyResponseHandlers(r.copyOfRange(0, r.size - 1))
            p.handleResult(r.last())
            r.filterIsInstance<IMAPResponse>().filter { it.keyEquals("SEARCH") }.flatMap { resp ->
                generateSequence { resp.readLong().takeIf { it != -1L } }.toList()
            }
        } as List<Long>
    }

    /** Downloads one message without marking it read. */
    suspend fun message(account: Account, folderName: String, uid: Long, size: Int = 0, timing: LoadTiming? = null): MessageDetail =
        if (size > LARGE_MESSAGE) {
            largeMessage(account, folderName, uid, timing)
        } else {
            prefetch(account, folderName, listOf(uid), timing)[uid] ?: throw MessagingException("This message no longer exists")
        }

    /**
     * A big message (usually big attachments) part by part: the structure, then only the text and
     * small inline images. Attachments download when opened, instead of before the email shows.
     */
    private suspend fun largeMessage(account: Account, folderName: String, uid: Long, timing: LoadTiming?): MessageDetail =
        imap(account, timing) { s ->
            // Parts download while parsing, so all of it counts as downloading.
            val start = System.currentTimeMillis()
            val m = byUid(selected(s, folderName), listOf(uid)).firstOrNull() as? MimeMessage
                ?: throw MessagingException("This message no longer exists")
            parse(uid, m).also { timing?.downloadMs = System.currentTimeMillis() - start }
        }

    /** Downloads several messages in one request, without marking them read. */
    suspend fun prefetch(account: Account, folderName: String, uids: List<Long>, timing: LoadTiming? = null): Map<Long, MessageDetail> =
        imap(account, timing) { s ->
            val start = System.currentTimeMillis()
            val raw = fetchRaw(selected(s, folderName), uids)
            val downloaded = System.currentTimeMillis()
            timing?.downloadMs = downloaded - start
            val session = connectionSession!!
            raw.mapNotNull { (uid, bytes) ->
                try {
                    uid to parse(uid, MimeMessage(session, bytes.inputStream()))
                } catch (e: Exception) {
                    // One unreadable email must not stop the others from downloading.
                    if (uids.size == 1) throw e else null
                }
            }.toMap()
                .also { timing?.parseMs = System.currentTimeMillis() - downloaded }
        }

    /** Sets or clears an IMAP system flag, such as Seen (read) or Flagged (starred), with one command. */
    suspend fun setFlag(account: Account, folderName: String, uids: List<Long>, flag: String, on: Boolean) = imap(account) { s ->
        if (uids.isEmpty()) return@imap
        val f = selected(s, folderName)
        f.doCommand { p ->
            val r = p.command("UID STORE ${uids.joinToString(",")} ${if (on) "+" else "-"}FLAGS.SILENT ($flag)", null)
            p.notifyResponseHandlers(r.copyOfRange(0, r.size - 1))
            p.handleResult(r.last())
            null
        }
        Unit
    }

    /** Saves an attachment of a message into [dir] and returns the file. */
    suspend fun saveAttachment(account: Account, folderName: String, uid: Long, attachment: ReceivedAttachment, dir: File): File =
        imap(account) { s ->
            val bytes = fetchRaw(selected(s, folderName), listOf(uid))[uid]
                ?: throw MessagingException("This message no longer exists")
            val parts = attachmentParts(MimeMessage(connectionSession!!, bytes.inputStream()))
            // The name check covers emails saved by an older version, which listed fewer attachments.
            val named = parts.filterIndexed { i, p -> attachmentName(p, i) == attachment.name }
            val part = parts.getOrNull(attachment.index)?.takeIf { it in named } ?: named.firstOrNull()
                ?: throw MessagingException("Attachment not found")
            dir.mkdirs()
            // Android allows 255 bytes in a file name; keep the end, which has the extension.
            val name = attachment.name.replace(Regex("[/\\\\:*?\"<>|]"), "_").takeLast(80)
            File(dir, name).also { file -> part.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } } }
        }

    /** UID FETCH <uids> (BODY.PEEK[]) as one command; returns uid -> raw message bytes. */
    private fun fetchRaw(f: IMAPFolder, uids: List<Long>): Map<Long, ByteArray> {
        @Suppress("UNCHECKED_CAST")
        return f.doCommand { p ->
            val r = p.command("UID FETCH ${uids.joinToString(",")} (UID BODY.PEEK[])", null)
            p.notifyResponseHandlers(r.copyOfRange(0, r.size - 1))
            p.handleResult(r.last())
            r.filterIsInstance<FetchResponse>().mapNotNull { fr ->
                val uid = fr.getItem(UID::class.java)?.uid ?: return@mapNotNull null
                val body = fr.getItem(BODY::class.java) ?: return@mapNotNull null
                uid to body.byteArrayInputStream.readBytes()
            }.toMap()
        } as Map<Long, ByteArray>
    }

    // --- Writing ------------------------------------------------------------------------------

    suspend fun send(account: Account, draft: Draft) {
        withContext(Dispatchers.IO) {
            val session = session(account)
            val msg = MimeMessage(session)
            msg.setFrom(InternetAddress(account.email, account.name.ifBlank { null }, "UTF-8"))
            msg.setRecipients(Message.RecipientType.TO, parseAddresses(draft.to))
            if (draft.cc.isNotBlank()) msg.setRecipients(Message.RecipientType.CC, parseAddresses(draft.cc))
            if (draft.bcc.isNotBlank()) msg.setRecipients(Message.RecipientType.BCC, parseAddresses(draft.bcc))
            msg.setSubject(singleLine(draft.subject), "UTF-8")
            if (draft.attachments.isEmpty()) {
                msg.setText(draft.body, "UTF-8")
            } else {
                val parts = MimeMultipart()
                parts.addBodyPart(MimeBodyPart().apply { setText(draft.body, "UTF-8") })
                draft.attachments.forEach { parts.addBodyPart(attachmentPart(it)) }
                msg.setContent(parts)
            }
            msg.sentDate = Date()
            draft.inReplyTo?.let { msg.setHeader("In-Reply-To", it) }
            draft.references?.let { msg.setHeader("References", it) }
            msg.saveChanges()

            val transport = session.getTransport("smtp")
            transport.connect(Gmail.SMTP_HOST, Gmail.SMTP_PORT, account.email, account.password)
            try {
                transport.sendMessage(msg, msg.allRecipients)
            } finally {
                transport.close()
            }
        }
        // Gmail saves sent mail in Sent by itself.
    }

    /** Moves the messages to Trash, or deletes them permanently when already in Trash. */
    suspend fun delete(account: Account, folderName: String, uids: List<Long>) = imap(account) { s ->
        val trash = folderWithRole(s, "trash")
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        if (msgs.isEmpty()) return@imap
        if (trash != null && trash.fullName != f.fullName) {
            move(s, f, msgs, trash)
        } else {
            f.setFlags(msgs, Flags(Flags.Flag.DELETED), true)
            f.expunge(msgs) // Only these, not everything another app marked as deleted.
        }
    }

    /** Moves the message out of the inbox: to Archive, or for Gmail to All Mail (removing the Inbox label). */
    suspend fun archive(account: Account, folderName: String, uids: List<Long>) = imap(account) { s ->
        val target = folderWithRole(s, "archive") ?: folderWithRole(s, "all")
            ?: throw MessagingException("This account has no Archive folder")
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        if (msgs.isNotEmpty()) move(s, f, msgs, target)
    }

    /** Moves messages to another folder (for Gmail: replaces this label with that one). */
    suspend fun moveTo(account: Account, folderName: String, uids: List<Long>, target: String) = imap(account) { s ->
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        if (msgs.isNotEmpty()) move(s, f, msgs, s.getFolder(target))
    }

    /** Gmail: adds a label (copying to a label's folder adds that label and keeps the others). */
    suspend fun labelAs(account: Account, folderName: String, uids: List<Long>, label: String) = imap(account) { s ->
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        if (msgs.isNotEmpty()) f.copyMessages(msgs, s.getFolder(label))
    }

    /**
     * Moves messages into the Snoozed folder (created if needed) and returns uid -> Message-ID,
     * used to find them again when they are due. Messages without a Message-ID are left alone.
     */
    suspend fun snooze(account: Account, folderName: String, uids: List<Long>): Map<Long, String> = imap(account) { s ->
        val target = s.getFolder(SNOOZED_FOLDER) as IMAPFolder
        if (!target.exists()) target.create(Folder.HOLDS_MESSAGES)
        val f = selected(s, folderName)
        val msgs = byUid(f, uids)
        f.fetch(msgs, FetchProfile().apply { add("Message-ID") })
        val ids = msgs.mapNotNull { m -> m.getHeader("Message-ID")?.firstOrNull()?.let { f.getUID(m) to it } }.toMap()
        val movable = msgs.filter { f.getUID(it) in ids }.toTypedArray()
        if (movable.isNotEmpty()) move(s, f, movable, target)
        ids
    }

    /** Moves the messages with these Message-IDs from Snoozed back to the inbox, unread. */
    suspend fun unsnooze(account: Account, messageIds: List<String>) = imap(account) { s ->
        val snoozed = s.getFolder(SNOOZED_FOLDER) as IMAPFolder
        if (!snoozed.exists()) return@imap
        val f = selected(s, SNOOZED_FOLDER)
        val found = messageIds.flatMap { f.search(MessageIDTerm(it)).toList() }.distinct().toTypedArray()
        if (found.isEmpty()) return@imap
        f.setFlags(found, Flags(Flags.Flag.SEEN), false)
        move(s, f, found, s.getFolder("INBOX"))
    }

    private fun move(s: IMAPStore, from: IMAPFolder, msgs: Array<Message>, to: Folder) {
        if (s.hasCapability("MOVE")) {
            from.moveMessages(msgs, to)
        } else {
            from.copyMessages(msgs, to)
            from.setFlags(msgs, Flags(Flags.Flag.DELETED), true)
            from.expunge(msgs)
        }
    }

    /**
     * Waits (IMAP IDLE) until the inbox changes, e.g. new mail arrives, or until [maxMs] passes.
     * Blocks the connection meanwhile, so push uses its own [MailService].
     */
    suspend fun waitForInboxChange(account: Account, maxMs: Long) = imap(account) { s ->
        val f = selected(s, "INBOX")
        // Any other command on the folder ends the IDLE; a timer sends one after maxMs.
        val timer = Timer(true)
        timer.schedule(timerTask { runCatching { f.messageCount } }, maxMs)
        try {
            f.idle(true)
        } finally {
            timer.cancel()
        }
    }

    // --- Parsing ------------------------------------------------------------------------------

    private fun parse(uid: Long, m: MimeMessage): MessageDetail {
        val body = Body()
        extract(m, body)
        val from = m.from?.firstOrNull() as? InternetAddress
        // Some senders put HTML in the plain-text part; treat it as the HTML version.
        val plainIsHtml = body.text?.let(::looksLikeHtml) == true
        val html = (body.html ?: body.text?.takeIf { plainIsHtml })?.let { html ->
            // Show images embedded in the message (logos, signatures) by inlining them.
            body.inline.entries.fold(html) { acc, (cid, dataUri) -> acc.replace("cid:$cid", dataUri, ignoreCase = true) }
        }
        return MessageDetail(
            uid = uid,
            from = from?.toUnicodeString() ?: "(unknown)",
            fromAddress = from?.address.orEmpty(),
            to = addresses(m.getRecipients(Message.RecipientType.TO)),
            cc = addresses(m.getRecipients(Message.RecipientType.CC)),
            subject = m.subject ?: "(no subject)",
            date = m.sentDate,
            html = html,
            text = (if (plainIsHtml) null else body.text) ?: html?.let(::htmlToText) ?: "",
            messageId = m.getHeader("Message-ID")?.firstOrNull(),
            references = m.getHeader("References")?.firstOrNull(),
            attachments = attachmentParts(m).mapIndexed { i, p ->
                ReceivedAttachment(i, attachmentName(p, i), p.size, p.contentType.substringBefore(';').trim().lowercase())
            },
            replyTo = m.replyTo.orEmpty().filterIsInstance<InternetAddress>().mapNotNull { it.address }.joinToString(", "),
        )
    }

    private class Body(var html: String? = null, var text: String? = null) {
        val inline = mutableMapOf<String, String>() // Content-ID -> data: URI
    }

    private fun extract(part: Part, body: Body) {
        when {
            isAttachment(part) -> Unit
            part.isMimeType("text/html") -> if (body.html == null) body.html = textOf(part)
            part.isMimeType("text/plain") -> if (body.text == null) body.text = textOf(part)
            part.isMimeType("multipart/*") -> {
                val mp = part.content as Multipart
                for (i in 0 until mp.count) extract(mp.getBodyPart(i), body)
            }
            part.isMimeType("image/*") && part is MimeBodyPart && part.contentID != null && part.size < MAX_INLINE_IMAGE -> {
                val bytes = part.inputStream.use { it.readBytes() }
                val type = part.contentType.substringBefore(';').trim()
                body.inline[part.contentID.trim('<', '>')] =
                    "data:$type;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
    }

    /** Attachments in a stable order, so an index from [parse] finds the same part later. */
    private fun attachmentParts(part: Part): List<Part> = when {
        isAttachment(part) -> listOf(part)
        part.isMimeType("multipart/*") -> {
            val mp = part.content as Multipart
            (0 until mp.count).flatMap { attachmentParts(mp.getBodyPart(it)) }
        }
        else -> emptyList()
    }

    private fun isAttachment(part: Part): Boolean =
        Part.ATTACHMENT.equals(part.disposition, ignoreCase = true) ||
            (part.fileName != null && !part.isMimeType("text/*") && !isInlineImage(part))

    private fun isInlineImage(part: Part): Boolean =
        part.isMimeType("image/*") && part is MimeBodyPart && part.contentID != null

    private fun attachmentName(part: Part, index: Int): String = decodedFileName(part) ?: "attachment-${index + 1}"

    private fun decodedFileName(part: Part): String? =
        part.fileName?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }

    private fun htmlToText(html: String): String =
        HtmlCompat.fromHtml(
            html.replace(Regex("(?is)<(style|script|head)\\b.*?</\\1>"), ""),
            HtmlCompat.FROM_HTML_MODE_LEGACY,
        ).toString().replace("\uFFFC", "")

    private fun attachmentPart(a: Attachment): MimeBodyPart {
        val bytes = context.contentResolver.openInputStream(Uri.parse(a.uri))?.use { it.readBytes() }
            ?: throw MessagingException("Can't read ${a.name}")
        return MimeBodyPart().apply {
            dataHandler = DataHandler(ByteArrayDataSource(bytes, a.mimeType))
            fileName = MimeUtility.encodeText(a.name, "UTF-8", null)
            disposition = Part.ATTACHMENT
        }
    }

    private fun summarize(f: IMAPFolder, m: Message): MessageSummary {
        val from = m.from?.firstOrNull() as? InternetAddress
        return MessageSummary(
            uid = f.getUID(m),
            from = from?.personal ?: from?.address ?: "(unknown)",
            subject = m.subject ?: "(no subject)",
            date = m.sentDate ?: m.receivedDate,
            seen = m.isSet(Flags.Flag.SEEN),
            flagged = m.isSet(Flags.Flag.FLAGGED),
            size = m.size,
        )
    }

    private fun folderWithRole(s: IMAPStore, role: String): IMAPFolder? {
        roles[role]?.let { return s.getFolder(it) as IMAPFolder }
        return s.defaultFolder.list("*").map { it as IMAPFolder }.firstOrNull { role(it) == role }
    }

    private fun role(f: IMAPFolder): String? {
        if (f.fullName.equals("INBOX", ignoreCase = true)) return "inbox"
        val attrs = f.attributes.map { it.lowercase() }
        return SPECIAL_USE.entries.firstOrNull { it.key in attrs }?.value
    }

    private fun addresses(list: Array<Address>?): List<String> =
        list.orEmpty().map { (it as? InternetAddress)?.toUnicodeString() ?: it.toString() }

    companion object {
        const val PAGE_SIZE = 50
        private const val LARGE_MESSAGE = 1024 * 1024
        private val BAD_REPLY = Regex("""^([A-Z]+\d+) BAD""")

        /** Gmail inbox tabs, in Gmail's order. */
        val GMAIL_CATEGORIES = listOf("primary", "promotions", "social", "updates", "forums")

        /** Where snoozed mail waits (a label in Gmail); Gmail reserves the plain name "Snoozed". */
        const val SNOOZED_FOLDER = "Snoozed by Mailroom"
        private const val TRUST_MS = 60 * 1000L
        private const val MAX_IDLE_MS = 8 * 60 * 1000L
        private const val MAX_INLINE_IMAGE = 2 * 1024 * 1024

        val ROLE_ORDER = listOf("inbox", "starred", "drafts", "sent", "archive", "all", "spam", "trash")

        private val SPECIAL_USE = mapOf(
            "\\sent" to "sent",
            "\\drafts" to "drafts",
            "\\trash" to "trash",
            "\\junk" to "spam",
            "\\archive" to "archive",
            "\\all" to "all",
            "\\flagged" to "starred",
        )
    }
}
