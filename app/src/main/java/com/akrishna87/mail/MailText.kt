package com.akrishna87.mail

import java.io.UnsupportedEncodingException
import javax.mail.Part
import javax.mail.internet.AddressException
import javax.mail.internet.InternetAddress

/** The addresses typed in To, Cc or Bcc, separated by commas or semicolons. */
fun parseAddresses(value: String): Array<InternetAddress> {
    val parsed = InternetAddress.parse(value.replace(';', ','), false)
    // parse() keeps names as typed; setting them again encodes Tamil and other non-English names for the header.
    parsed.forEach { a -> a.personal?.let { a.setPersonal(it, "UTF-8") } }
    return parsed
}

/** Whether [value] ("Name <address>" or a bare address) is exactly [address]. */
fun isAddress(value: String, address: String): Boolean = try {
    InternetAddress.parse(value, false).any { it.address.equals(address, ignoreCase = true) }
} catch (e: AddressException) {
    false
}

/** Line breaks removed: in a header they would start a new header (a received subject can hide some). */
fun singleLine(text: String): String = text.replace(Regex("[\\r\\n]+"), " ")

/** The text of a message part; read as UTF-8 when it names a character set this phone doesn't know. */
fun textOf(part: Part): String = try {
    part.content as? String
} catch (e: UnsupportedEncodingException) {
    null
} ?: part.inputStream.bufferedReader().use { it.readText() }
