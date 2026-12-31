package com.akrishna87.mail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.speech.RecognizerIntent
import android.text.TextUtils
import android.text.format.DateUtils
import android.text.format.Formatter
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun MailApp(vm: MailViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            snackbar.showSnackbar(it)
            vm.notice = null
        }
    }
    // Archive and delete wait for the Undo snackbar before they reach the server, like Gmail.
    LaunchedEffect(vm.undoOffer) {
        val offer = vm.undoOffer ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(offer.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (vm.undoOffer == offer) {
            if (result == SnackbarResult.ActionPerformed) vm.undoPendingChange() else vm.commitPendingChange()
        }
    }
    val context = LocalContext.current
    LaunchedEffect(vm.openFile) {
        vm.openFile?.let { file ->
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(file.uri, file.mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                vm.notice = "No app on this phone can open this file"
            }
            vm.openFile = null
        }
    }
    BackHandler(enabled = vm.canGoBack) { vm.back() }

    when (val s = vm.screen) {
        Screen.Setup -> SetupScreen(vm, snackbar)
        Screen.Mailbox -> MailboxScreen(vm, snackbar)
        is Screen.Reader -> ReaderScreen(vm, s.uid, snackbar)
        is Screen.Compose -> ComposeScreen(vm, s.draft, snackbar)
        Screen.Settings -> SettingsScreen(vm)
        Screen.Search -> SearchScreen(vm, snackbar)
    }
}

// --- Setup & sign in ----------------------------------------------------------------------------

/** Sign-in: Gmail with an app password. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(vm: MailViewModel, snackbar: SnackbarHostState) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Not rememberSaveable: that would hand the password to Android unencrypted when the app is in the background.
    var password by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current

    Scaffold(
        topBar = { TopAppBar(title = { Text("Sign in to Gmail") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                email, { email = it },
                label = { Text("Gmail address") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                password, { password = it },
                label = { Text("App password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Gmail needs an app password, not your normal password. It needs 2-Step Verification " +
                    "turned on. The page below opens in your browser: sign in, enter a name such as " +
                    "Mailroom, tap Create, and copy the 16-letter password here.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { uri.openUri("https://myaccount.google.com/apppasswords") }) {
                Text("Open app password page")
            }
            Button(
                onClick = { vm.signInWithPassword(name, email, password) },
                enabled = email.isNotBlank() && password.isNotBlank() && !vm.loading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Sign in") }
        }
    }
}

// --- Mailbox ------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailboxScreen(vm: MailViewModel, snackbar: SnackbarHostState) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showAccount by remember { mutableStateOf(false) }
    val current = vm.folders.firstOrNull { it.fullName == vm.folder }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            FolderDrawer(
                vm,
                onSelect = { f ->
                    scope.launch { drawer.close() }
                    vm.selectFolder(f.fullName, cat = null)
                },
                onCategory = { cat ->
                    scope.launch { drawer.close() }
                    vm.selectCategory(cat)
                },
                onSettings = {
                    scope.launch { drawer.close() }
                    vm.openSettings()
                },
            )
        },
    ) {
        Scaffold(
            topBar = {
                if (vm.selection.isNotEmpty()) {
                    SelectionBar(vm)
                } else {
                    Column {
                        MailboxHeader(
                            title = vm.category?.let { categoryLabel(it) } ?: current?.let { folderLabel(it) } ?: "Inbox",
                            vm = vm,
                            onMenu = { scope.launch { drawer.open() } },
                            onAccount = { showAccount = true },
                        )
                        CategoryChips(vm, onJumpToUnread = {
                            vm.jumpToFirstUnread { i -> scope.launch { listState.animateScrollToItem(i) } }
                        })
                    }
                }
            },
            bottomBar = { if (vm.selection.isEmpty()) BottomBar(vm) },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { pad ->
            PullToRefreshBox(
                isRefreshing = vm.refreshing,
                onRefresh = { vm.refresh(quiet = false) },
                modifier = Modifier.padding(pad).fillMaxSize(),
            ) {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(vm.messages, key = { it.uid }) { m ->
                        SwipeableRow(vm, m)
                        RowDivider()
                    }
                    if (vm.hasMore) {
                        item {
                            TextButton(onClick = vm::loadMore, modifier = Modifier.fillMaxWidth()) {
                                Text("Load older messages")
                            }
                        }
                    }
                    if (vm.messages.isEmpty() && !vm.loading) {
                        item {
                            Text(
                                (if (vm.unreadOnly) "No unread emails in " else "Nothing in ") +
                                    (vm.category?.let { categoryLabel(it) } ?: current?.let { folderLabel(it) } ?: "this folder"),
                                Modifier.fillMaxWidth().padding(48.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
                if (vm.loading && !vm.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }

    if (showAccount) AccountDialog(vm, onDismiss = { showAccount = false })
}

/** Design C header: the folder or tab name in the theme's gradient, the menu, and the account avatar. */
@Composable
private fun MailboxHeader(title: String, vm: MailViewModel, onMenu: () -> Unit, onAccount: () -> Unit) {
    Row(
        Modifier.statusBarsPadding().fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, contentDescription = "Folders") }
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium.copy(
                brush = Brush.linearGradient(LocalAccent.current.map { if (isDark()) it.lighten() else it }),
                fontWeight = FontWeight.ExtraBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.clip(CircleShape).clickable(onClick = onAccount)) {
            Avatar(vm.account?.name?.ifBlank { null } ?: vm.account?.email.orEmpty(), size = 36.dp)
        }
    }
}

/**
 * Gmail's inbox tabs as chips; the chosen one is filled with the theme gradient. Tapping the chosen
 * chip again jumps to its first unread email, which may be far down the list.
 */
@Composable
private fun CategoryChips(vm: MailViewModel, onJumpToUnread: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val on = vm.unreadOnly
        Text(
            if (on) "\u2713 Unread" else "Unread",
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { vm.toggleUnreadOnly() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MailService.GMAIL_CATEGORIES.forEach { cat ->
            val chosen = vm.folder == "INBOX" && vm.category == cat && vm.searchQuery == null
            val unread = vm.categoryUnread[cat] ?: 0
            Text(
                if (unread > 0) "${categoryLabel(cat)} \u00B7 $unread" else categoryLabel(cat),
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (chosen) Brush.linearGradient(accent) else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                    .clickable { if (chosen) onJumpToUnread() else vm.selectCategory(cat) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (chosen) Color.White else categoryColor(cat)?.let { if (isDark()) it.lighten() else it }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Design C's floating bar: Mail, Starred, Compose (raised, in the middle), Search, Settings. */
@Composable
private fun BottomBar(vm: MailViewModel) {
    val accent = LocalAccent.current
    val onStarred = vm.folders.firstOrNull { it.fullName == vm.folder }?.role == "starred"
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(16.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarItem(painterResource(R.drawable.ic_mark_unread), "Mail", selected = !onStarred, onClick = vm::openMailHome)
            BarItem(rememberVectorPainter(Icons.Default.Star), "Starred", selected = onStarred, onClick = vm::openStarred)
            Spacer(Modifier.weight(1f))
            BarItem(rememberVectorPainter(Icons.Default.Search), "Search", selected = false, onClick = vm::openSearch)
            BarItem(rememberVectorPainter(Icons.Default.Settings), "Settings", selected = false, onClick = vm::openSettings)
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-20).dp)
                .size(58.dp)
                .shadow(12.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(accent))
                .clickable { vm.compose() },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Edit, contentDescription = "Compose", tint = Color.White) }
    }
}

@Composable
private fun RowScope.BarItem(icon: Painter, label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** A lighter version of a colour, for gradient text and labels on dark backgrounds. */
private fun Color.lighten(amount: Float = 0.35f): Color = lerp(this, Color.White, amount)

/** Actions for the selected messages, shown in place of the search bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectionBar(vm: MailViewModel) {
    val chosen = vm.messages.filter { it.uid in vm.selection }
    val anyUnread = chosen.any { !it.seen }
    val allStarred = chosen.isNotEmpty() && chosen.all { it.flagged }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<MessageDialog?>(null) }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = vm::clearSelection) { Icon(Icons.Default.Close, contentDescription = "Cancel selection") }
        },
        title = { Text(vm.selection.size.toString()) },
        actions = {
            if (vm.canArchive) {
                IconButton(onClick = vm::archiveSelected) {
                    Icon(painterResource(R.drawable.ic_archive), contentDescription = "Archive")
                }
            }
            IconButton(onClick = vm::deleteSelected) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
            IconButton(onClick = { vm.markSelectedRead(anyUnread) }) {
                if (anyUnread) {
                    Icon(painterResource(R.drawable.ic_drafts), contentDescription = "Mark read")
                } else {
                    Icon(painterResource(R.drawable.ic_mark_unread), contentDescription = "Mark unread")
                }
            }
            IconButton(onClick = { dialog = MessageDialog.Snooze }) {
                Icon(painterResource(R.drawable.ic_snooze), contentDescription = "Snooze")
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (vm.selection.size < vm.messages.size) {
                        DropdownMenuItem(text = { Text("Select all") }, onClick = { menu = false; vm.selectAll() })
                    }
                    DropdownMenuItem(
                        text = { Text(if (allStarred) "Remove star" else "Star") },
                        onClick = { menu = false; vm.starSelected(!allStarred) },
                    )
                    DropdownMenuItem(text = { Text("Move to") }, onClick = { menu = false; dialog = MessageDialog.MoveTo })
                    DropdownMenuItem(text = { Text("Label as") }, onClick = { menu = false; dialog = MessageDialog.LabelAs })
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
    MessageDialogs(
        vm,
        dialog,
        onDismiss = { dialog = null },
        onSnooze = vm::snoozeSelected,
        onMove = vm::moveSelected,
        onLabel = vm::labelSelected,
    )
}

/** The pickers behind Snooze, Move to and Label as. */
internal enum class MessageDialog { Snooze, MoveTo, LabelAs }

@Composable
private fun MessageDialogs(
    vm: MailViewModel,
    dialog: MessageDialog?,
    onDismiss: () -> Unit,
    onSnooze: (SnoozeTimes.Option) -> Unit,
    onMove: (MailFolder) -> Unit,
    onLabel: (MailFolder) -> Unit,
) {
    when (dialog) {
        MessageDialog.Snooze -> SnoozeDialog(onDismiss) { onDismiss(); onSnooze(it) }
        MessageDialog.MoveTo -> FolderPicker("Move to", vm.moveTargets, onDismiss) { onDismiss(); onMove(it) }
        MessageDialog.LabelAs -> FolderPicker("Label as", vm.labelTargets, onDismiss) { onDismiss(); onLabel(it) }
        null -> Unit
    }
}

@Composable
private fun SnoozeDialog(onDismiss: () -> Unit, onPick: (SnoozeTimes.Option) -> Unit) {
    val context = LocalContext.current
    val options = remember { SnoozeTimes.options() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Snooze until\u2026") },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(option) }.padding(vertical = 12.dp, horizontal = 8.dp),
                    ) {
                        Text(option.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            DateUtils.formatDateTime(
                                context, option.at,
                                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_TIME,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FolderPicker(title: String, choices: List<MailFolder>, onDismiss: () -> Unit, onPick: (MailFolder) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (choices.isEmpty()) {
                Text("No labels yet. Create labels in Gmail and they appear here.")
            } else {
                LazyColumn {
                    items(choices, key = { it.fullName }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(f) }.padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(folderIcon(f), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(16.dp))
                            Text(folderLabel(f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AccountDialog(vm: MailViewModel, onDismiss: () -> Unit) {
    var confirmSignOut by remember { mutableStateOf(false) }
    val status = remember { vm.newMailStatus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vm.account?.name?.ifBlank { null } ?: "Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(vm.account?.email.orEmpty())
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = { confirmSignOut = true }) { Text("Sign out") } },
    )
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("This removes the account and its saved mail from this phone. Emails still snoozed stay in \u201C${MailService.SNOOZED_FOLDER}\u201D in Gmail.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    onDismiss()
                    vm.signOut()
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FolderDrawer(
    vm: MailViewModel,
    onSelect: (MailFolder) -> Unit,
    onCategory: (String) -> Unit,
    onSettings: () -> Unit,
) {
    ModalDrawerSheet {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                "Mailroom",
                Modifier.padding(start = 28.dp, top = 24.dp, bottom = 16.dp),
                style = MaterialTheme.typography.headlineSmall.copy(
                    brush = Brush.linearGradient(LocalAccent.current.map { if (isDark()) it.lighten() else it }),
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            var labelsHeading = false
            vm.folders.forEach { f ->
                if (f.role == "inbox") {
                    // Gmail's inbox tabs take the place of a single Inbox, like in the Gmail app.
                    MailService.GMAIL_CATEGORIES.forEach { cat ->
                        val unread = vm.categoryUnread[cat] ?: 0
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    categoryIcon(cat),
                                    contentDescription = null,
                                    tint = categoryColor(cat) ?: MaterialTheme.colorScheme.primary,
                                )
                            },
                            label = { Text(categoryLabel(cat)) },
                            badge = { if (unread > 0) Text(if (cat == "primary") "$unread" else "$unread new") },
                            selected = vm.folder == "INBOX" && vm.category == cat && vm.searchQuery == null,
                            onClick = { onCategory(cat) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        )
                    }
                } else {
                    if (f.role == null && !labelsHeading) {
                        labelsHeading = true
                        Text(
                            "Labels",
                            Modifier.padding(start = 28.dp, top = 16.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    NavigationDrawerItem(
                        icon = { Icon(folderIcon(f), contentDescription = null) },
                        label = { Text(folderLabel(f)) },
                        badge = { if (f.unread > 0) Text(f.unread.toString()) },
                        selected = f.fullName == vm.folder && vm.category == null && vm.searchQuery == null,
                        onClick = { onSelect(f) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 28.dp))
            NavigationDrawerItem(
                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                label = { Text("Settings") },
                selected = false,
                onClick = onSettings,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun categoryIcon(cat: String): Painter = when (cat) {
    "promotions" -> painterResource(R.drawable.ic_promotions)
    "social" -> painterResource(R.drawable.ic_social)
    "updates" -> painterResource(R.drawable.ic_updates)
    "forums" -> painterResource(R.drawable.ic_forums)
    else -> painterResource(R.drawable.ic_inbox)
}

private fun categoryLabel(cat: String): String = cat.replaceFirstChar { it.uppercase() }

@Composable
private fun folderIcon(f: MailFolder): Painter = if (f.fullName == MailService.SNOOZED_FOLDER) {
    painterResource(R.drawable.ic_snooze)
} else when (f.role) {
    "inbox" -> painterResource(R.drawable.ic_inbox)
    "starred" -> painterResource(R.drawable.ic_star_border)
    "sent" -> rememberVectorPainter(Icons.AutoMirrored.Filled.Send)
    "drafts" -> painterResource(R.drawable.ic_drafts)
    "all" -> painterResource(R.drawable.ic_mark_unread)
    "archive" -> painterResource(R.drawable.ic_archive)
    "spam" -> painterResource(R.drawable.ic_report)
    "trash" -> rememberVectorPainter(Icons.Default.Delete)
    else -> painterResource(R.drawable.ic_label)
}

private fun folderLabel(f: MailFolder): String = if (f.fullName == MailService.SNOOZED_FOLDER) "Snoozed" else when (f.role) {
    "inbox" -> "Inbox"
    "sent" -> "Sent"
    "drafts" -> "Drafts"
    "trash" -> "Trash"
    "spam" -> "Spam"
    "archive" -> "Archive"
    "all" -> "All mail"
    "starred" -> "Starred"
    else -> f.name
}

/** Swipe either way to archive (in the inbox) or delete, with Undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeableRow(vm: MailViewModel, m: MessageSummary) {
    val archive = vm.canArchive
    val density = LocalDensity.current
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    // Not rememberSwipeToDismissBoxState: that keeps the swiped-away state, so Undo brought back a blank row.
    val state = remember {
        SwipeToDismissBoxState(
            SwipeToDismissBoxValue.Settled,
            density,
            confirmValueChange = { value ->
                // Ask canArchive at swipe time: this is kept from the first showing, when folders may
                // not be loaded yet, and swiping then deleted instead of archiving.
                when {
                    value == SwipeToDismissBoxValue.Settled -> false
                    else -> {
                        if (vm.canArchive) vm.archive(m.uid) else vm.delete(m.uid)
                        true
                    }
                }
            },
            positionalThreshold = threshold,
        )
    }
    val selecting = vm.selection.isNotEmpty()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !selecting,
        enableDismissFromEndToStart = !selecting,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(if (archive) Color(0xFF188038) else Color(0xFFD93025)).padding(horizontal = 24.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    if (archive) painterResource(R.drawable.ic_archive) else rememberVectorPainter(Icons.Default.Delete),
                    contentDescription = null,
                    tint = Color.White,
                )
            }
        },
    ) {
        MessageRow(
            m,
            selected = m.uid in vm.selection,
            onClick = { if (selecting) vm.toggleSelection(m.uid) else vm.open(m.uid) },
            onSelect = { vm.toggleSelection(m.uid) },
            onStar = { vm.toggleStar(m.uid) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(m: MessageSummary, selected: Boolean, onClick: () -> Unit, onSelect: () -> Unit, onStar: () -> Unit) {
    val context = LocalContext.current
    val unread = !m.seen
    val weight = if (unread) FontWeight.Bold else FontWeight.Normal
    val strong = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onSelect)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        // Like Gmail, the avatar turns into a check mark when selected, and tapping it selects.
        Box(Modifier.clip(CircleShape).clickable(onClick = onSelect)) {
            if (selected) {
                Box(
                    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary) }
            } else {
                Avatar(m.from)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (unread) {
                    Box(Modifier.padding(end = 6.dp).size(8.dp).clip(CircleShape).background(Brush.linearGradient(LocalAccent.current)))
                }
                Text(
                    m.from,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = weight,
                    color = if (unread) strong else soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    m.date?.let { shortDate(context, it.time) }.orEmpty(),
                    Modifier.padding(start = 8.dp, end = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = weight,
                    color = if (unread) strong else soft,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        m.subject,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = weight,
                        color = if (unread) strong else soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        cleanPreview(m.preview.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StarButton(m.flagged, onStar)
            }
        }
    }
}

/** A hairline between emails, starting after the avatar, as in Gmail. */
@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun StarButton(starred: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (starred) {
            Icon(Icons.Default.Star, contentDescription = "Starred", tint = Color(0xFFF4B400))
        } else {
            Icon(painterResource(R.drawable.ic_star_border), contentDescription = "Not starred", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// --- Search -------------------------------------------------------------------------------------

/**
 * Gmail-style search: recent searches and matching senders while typing, then results with
 * filter chips. On Gmail the text is searched exactly as Gmail would (from:, has:attachment, ...).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(vm: MailViewModel, snackbar: SnackbarHostState) {
    var text by rememberSaveable { mutableStateOf(vm.searchQuery.orEmpty()) }
    var typing by rememberSaveable { mutableStateOf(vm.searchQuery == null) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val submit = { query: String ->
        text = query
        typing = false
        focusManager.clearFocus()
        vm.search(query)
    }
    // Voice search: Android's speech recognizer (Google's on most phones) listens and returns the
    // words, which are searched right away, like the Gmail app's microphone.
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(submit)
    }
    val listen: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Search in mail")
        try {
            voice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            vm.notice = "Voice search needs the Google app or another speech service on this phone"
        }
    }
    LaunchedEffect(vm.searchQuery) { vm.searchQuery?.let { text = it } }
    LaunchedEffect(Unit) {
        // Wait a frame so the search box is laid out; focusing it before that throws.
        withFrameNanos { }
        if (typing) runCatching { focus.requestFocus() }
    }

    Scaffold(
        topBar = {
            if (vm.selection.isNotEmpty()) {
                SelectionBar(vm)
            } else {
                Row(
                    Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp).fillMaxWidth().height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackButton(vm::back)
                    BasicTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            typing = true
                        },
                        modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { if (it.isFocused) typing = true },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) submit(text) }),
                        decorationBox = { field ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (text.isEmpty()) {
                                    Text("Search in mail", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                field()
                            }
                        },
                    )
                    if (text.isNotEmpty()) {
                        IconButton(onClick = {
                            text = ""
                            typing = true
                            focus.requestFocus()
                        }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
                    } else {
                        IconButton(onClick = listen) {
                            Icon(painterResource(R.drawable.ic_mic), contentDescription = "Voice search")
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            HorizontalDivider()
            if (typing || vm.searchQuery == null) {
                SearchSuggestions(vm, text, onPick = submit)
            } else {
                SearchResults(vm)
            }
        }
    }
}

@Composable
private fun SearchSuggestions(vm: MailViewModel, text: String, onPick: (String) -> Unit) {
    val typed = text.trim()
    val recent = vm.recentSearches.filter { typed.isEmpty() || it.contains(typed, ignoreCase = true) }.take(8)
    val people = if (typed.length < 2) emptyList() else vm.knownSenders.filter { it.contains(typed, ignoreCase = true) }.take(5)
    LazyColumn(Modifier.fillMaxSize()) {
        if (typed.isEmpty() && recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Recent searches",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = vm::forgetRecentSearches) { Text("Clear") }
                }
            }
        }
        items(recent) { q ->
            SuggestionRow(painterResource(R.drawable.ic_history), q) { onPick(q) }
        }
        items(people) { name ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick("from:\"$name\"") }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(name, size = 32.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Mail from this sender", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (typed.isNotEmpty()) {
            item {
                SuggestionRow(rememberVectorPainter(Icons.Default.Search), "Search for \u201C$typed\u201D") { onPick(typed) }
            }
        }
        if (typed.isEmpty() && recent.isEmpty()) {
            item {
                Text(
                    "Search by words, or use Gmail searches like from:name, subject:word, has:attachment, " +
                        "is:unread or older_than:1y.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: Painter, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchResults(vm: MailViewModel) {
    val query = vm.searchQuery.orEmpty()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchQuery.FILTERS.forEach { (label, operator) ->
                FilterChip(
                    selected = SearchQuery.has(query, operator),
                    onClick = { vm.toggleSearchFilter(operator) },
                    label = { Text(label) },
                )
            }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize()) {
            items(vm.messages, key = { it.uid }) { m ->
                SwipeableRow(vm, m)
                RowDivider()
            }
            if (vm.hasMore) {
                item {
                    TextButton(onClick = vm::loadMore, modifier = Modifier.fillMaxWidth()) { Text("More results") }
                }
            }
            if (vm.messages.isEmpty() && !vm.loading) {
                item {
                    Text(
                        "No results for \u201C$query\u201D",
                        Modifier.fillMaxWidth().padding(48.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// --- Settings -----------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(vm: MailViewModel) {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var unrestricted by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    val askBattery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        unrestricted = power.isIgnoringBatteryOptimizations(context.packageName)
    }
    val status = remember(vm.syncMode) { vm.newMailStatus() }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }, navigationIcon = { BackButton(vm::back) }) },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            Text(
                "Theme",
                Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            ThemePicker(vm.appTheme, onPick = vm::changeTheme)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Check for new mail",
                Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            SyncMode.entries.forEach { mode ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = vm.syncMode == mode, onClick = { vm.changeSyncMode(mode) }, role = Role.RadioButton)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = vm.syncMode == mode, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        if (mode.detail.isNotEmpty()) Text(mode.detail, style = MaterialTheme.typography.bodySmall, color = soft)
                    }
                }
            }
            Text(status, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = soft)
            OpenLogSection(vm)

            if (vm.syncMode != SyncMode.MANUAL && !unrestricted) {
                HorizontalDivider()
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Battery", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Android may delay or stop background checks to save battery. For reliable new mail, " +
                            "let Mailroom run in the background.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = {
                        askBattery.launch(
                            Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(Uri.parse("package:${context.packageName}")),
                        )
                    }) { Text("Allow background use") }
                }
            }
            Text(
                "Mailroom ${BuildConfig.VERSION_NAME}",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = soft,
            )
            if (vm.syncMode == SyncMode.PUSH) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Android shows a \u201CWaiting for new mail\u201D notification while push is on. " +
                            "You can hide it: push keeps working.",
                        style = MaterialTheme.typography.bodySmall,
                        color = soft,
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, PushService.CHANNEL_ID),
                        )
                    }) { Text("Hide this notification") }
                }
            }
        }
    }
}

/** How long recently opened emails took, and for downloaded ones which step took the time. */
@Composable
private fun OpenLogSection(vm: MailViewModel) {
    val context = LocalContext.current
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Recent opens",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (vm.openLog.isNotEmpty()) TextButton(onClick = vm::clearOpenLog) { Text("Clear") }
    }
    if (vm.openLog.isEmpty()) {
        Text(
            "Open a few emails, and how long each took shows here.",
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = soft,
        )
    }
    vm.openLog.forEach { r ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(r.headline(), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${shortDate(context, r.at)} \u00B7 ${r.subject}",
                style = MaterialTheme.typography.bodySmall,
                color = soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            r.breakdown()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = soft) }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** Round colour swatches, one per theme, with a check on the chosen one. */
@Composable
private fun ThemePicker(current: AppTheme, onPick: (AppTheme) -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppTheme.entries.filter { it.available }.forEach { theme ->
            val swatch: Brush = when {
                theme == AppTheme.NIGHT -> Brush.linearGradient(accentGradient(theme)!!)
                theme.hue != null -> SolidColor(hsl(theme.hue, 0.62f, 0.45f))
                theme == AppTheme.WALLPAPER && Build.VERSION.SDK_INT >= 31 -> SolidColor(dynamicLightColorScheme(context).primary)
                else -> SolidColor(Color(0xFF0B57D0))
            }
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPick(theme) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (theme == AppTheme.CLASSIC) 6.dp else 0.dp,
                            color = Color.White,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (theme == current) Icon(Icons.Default.Check, contentDescription = "Chosen", tint = Color.White)
                }
                Spacer(Modifier.height(4.dp))
                Text(theme.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// --- Reader -------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderScreen(vm: MailViewModel, uid: Long, snackbar: SnackbarHostState) {
    var scrolled by remember(uid) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<MessageDialog?>(null) }
    val m = vm.message
    MessageDialogs(
        vm,
        dialog,
        onDismiss = { dialog = null },
        onSnooze = { vm.snooze(uid, it) },
        onMove = { vm.moveTo(uid, it) },
        onLabel = { vm.labelAs(uid, it) },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { BackButton(vm::back) },
                actions = {
                    if (vm.canArchive) {
                        IconButton(onClick = { vm.archive(uid) }) {
                            Icon(painterResource(R.drawable.ic_archive), contentDescription = "Archive")
                        }
                    }
                    IconButton(onClick = { vm.delete(uid) }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                    IconButton(onClick = { vm.markUnread(uid) }) {
                        Icon(painterResource(R.drawable.ic_mark_unread), contentDescription = "Mark unread")
                    }
                    IconButton(onClick = { dialog = MessageDialog.Snooze }) {
                        Icon(painterResource(R.drawable.ic_snooze), contentDescription = "Snooze")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Move to") }, onClick = { menu = false; dialog = MessageDialog.MoveTo })
                            DropdownMenuItem(text = { Text("Label as") }, onClick = { menu = false; dialog = MessageDialog.LabelAs })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (m != null) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PillButton(R.drawable.ic_reply, "Reply", Modifier.weight(1f)) { vm.reply(m, all = false) }
                    PillButton(R.drawable.ic_reply_all, "Reply all", Modifier.weight(1.2f)) { vm.reply(m, all = true) }
                    PillButton(R.drawable.ic_forward, "Forward", Modifier.weight(1.1f)) { vm.forward(m) }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (m == null) {
                // Show what the list already knows straight away; the body follows.
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                vm.opening?.let { row ->
                    Text(
                        row.subject,
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(row.from)
                        Spacer(Modifier.width(12.dp))
                        Text(row.from, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                return@Column
            }
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 6.dp)) {
                    Text(
                        m.subject,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = if (scrolled) 1 else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    vm.folders.firstOrNull { it.fullName == vm.activeFolder }?.let { FolderTag(folderLabel(it)) }
                }
                StarButton(vm.isStarred(uid)) { vm.toggleStar(uid) }
            }
            // The sender details fold away while reading, leaving more room for the message.
            AnimatedVisibility(visible = !scrolled) {
                SenderHeader(
                    m,
                    me = vm.account?.email.orEmpty(),
                    onReply = { vm.reply(m, all = false) },
                    onAttachment = { vm.openAttachment(m, it) },
                )
            }
            var showImages by remember(uid) { mutableStateOf(false) }
            val imagesHidden = remember(m) { hasRemoteImages(m.html.orEmpty()) } && !showImages
            if (imagesHidden) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Images are hidden so the sender can't see you opened this",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showImages = true; scrolled = false }) { Text("Show images") }
                }
            }
            key(uid, showImages) { EmailBody(m, showImages, onScrolled = { scrolled = it }) }
        }
    }
}

@Composable
private fun FolderTag(label: String) {
    Text(
        label,
        Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PillButton(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }
}

@Composable
private fun SenderHeader(
    m: MessageDetail,
    me: String,
    onReply: () -> Unit,
    onAttachment: (ReceivedAttachment) -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember(m.uid) { mutableStateOf(false) }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val recipients = (m.to + m.cc).joinToString(", ") {
        if (isAddress(it, me)) "me" else displayName(it)
    }
    Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(displayName(m.from))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayName(m.from),
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    m.date?.let {
                        Text("  " + shortDate(context, it.time), style = MaterialTheme.typography.labelMedium, color = soft)
                    }
                }
                Row(
                    Modifier.clip(RoundedCornerShape(4.dp)).clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "to $recipients",
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall,
                        color = soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Hide details" else "Show details",
                        tint = soft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onReply) { Icon(painterResource(R.drawable.ic_reply), contentDescription = "Reply") }
        }
        if (expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DetailLine("From", m.from)
                DetailLine("To", m.to.joinToString(", "))
                if (m.cc.isNotEmpty()) DetailLine("Cc", m.cc.joinToString(", "))
                m.date?.let {
                    DetailLine(
                        "Date",
                        DateUtils.formatDateTime(context, it.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR),
                    )
                }
            }
        }
        if (m.attachments.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                m.attachments.forEach { a ->
                    AssistChip(
                        onClick = { onAttachment(a) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_attach), contentDescription = null, Modifier.size(18.dp)) },
                        label = {
                            Text(
                                "${a.name} · ${Formatter.formatShortFileSize(context, a.size.toLong())}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row {
        Text(label, Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

/** Shows the message with JavaScript off; links open in the phone's browser. */
@Composable
private fun EmailBody(m: MessageDetail, showImages: Boolean, onScrolled: (Boolean) -> Unit) {
    val dark = isSystemInDarkTheme()
    // Matches the page background in emailDocument, so there is no flash while it loads.
    val background = if (m.html == null && dark) Color(0xFF1B1B1F) else Color.White
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(background.toArgb())
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = !showImages // Embedded images still show: they need no network.
                // Phone-width layout; wider emails are zoomed out to fit, like Gmail. This needs the
                // viewport meta in emailDocument to leave out initial-scale, which would pin the zoom at 100%.
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                setOnScrollChangeListener { _, _, y, _, _ -> onScrolled(y > 0) }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        // Only a tap opens a link: an email could otherwise redirect to a web page by itself.
                        if (request.hasGesture()) {
                            val link = Intent(Intent.ACTION_VIEW, request.url).addCategory(Intent.CATEGORY_BROWSABLE)
                            runCatching { context.startActivity(link) }
                        }
                        return true
                    }
                }
                loadDataWithBaseURL(null, emailDocument(m, dark), "text/html", "utf-8", null)
            }
        },
    )
}

/**
 * Wraps the message in a page sized for the phone. The table/div rules narrow fixed-width emails
 * (often 600-700px) to the screen so text stays readable; zooming out is only the fallback.
 */
private fun emailDocument(m: MessageDetail, dark: Boolean): String {
    val content = m.html ?: m.text.takeIf(::looksLikeHtml) ?: plainTextToHtml(m.text)
    val colors = if (m.html == null && dark) {
        "body{background:#1b1b1f;color:#e4e2e6} a{color:#a8c7fa}"
    } else {
        "body{background:#ffffff;color:#1f1f1f} a{color:#0b57d0}"
    }
    return """<!DOCTYPE html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="script-src 'none'; object-src 'none'; frame-src 'none'; form-action 'none'">
<meta name="viewport" content="width=device-width">
<style>
body{margin:0;padding:12px 16px 24px;font-family:Roboto,sans-serif;font-size:15px;line-height:1.5;overflow-wrap:break-word}
$colors
img{max-width:100%;height:auto !important}
.plain{white-space:pre-wrap}
table,tbody,tr,td,th,div,p,img,center,section{max-width:100% !important}
table{width:auto !important;height:auto !important}
td,th{min-width:0 !important;height:auto !important}
</style></head><body>$content</body></html>"""
}

// Ends before punctuation, so "(see https://example.com)." links to the right page.
private val urlPattern = Regex("""https?://[^\s<>"]*[^\s<>"'.,;:!?)\]]""")

internal fun plainTextToHtml(text: String): String {
    val html = StringBuilder()
    var done = 0
    // Find links before escaping: afterwards "<https://example.com>" would link to "https://example.com>".
    for (link in urlPattern.findAll(text)) {
        val url = TextUtils.htmlEncode(link.value)
        html.append(TextUtils.htmlEncode(text.substring(done, link.range.first))).append("""<a href="$url">$url</a>""")
        done = link.range.last + 1
    }
    html.append(TextUtils.htmlEncode(text.substring(done)))
    return """<div class="plain">$html</div>"""
}

/** A gradient circle with the sender's first letter. */
@Composable
private fun Avatar(name: String, size: Dp = 40.dp) {
    val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '?'
    val colors = AVATAR_GRADIENTS[(name.lowercase().hashCode() and Int.MAX_VALUE) % AVATAR_GRADIENTS.size]
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter.toString(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

private val AVATAR_GRADIENTS = listOf(
    listOf(Color(0xFF7C3AED), Color(0xFFC026D3)),
    listOf(Color(0xFFF97316), Color(0xFFEF4444)),
    listOf(Color(0xFF10B981), Color(0xFF0EA5E9)),
    listOf(Color(0xFFF59E0B), Color(0xFFEA580C)),
    listOf(Color(0xFF2563EB), Color(0xFF0891B2)),
    listOf(Color(0xFFDB2777), Color(0xFF9333EA)),
    listOf(Color(0xFF0D9488), Color(0xFF16A34A)),
    listOf(Color(0xFF6366F1), Color(0xFF3B82F6)),
)

/** "Name <address>" -> "Name"; a bare address stays as is. */
private fun displayName(address: String): String =
    address.substringBefore(" <").trim().trim('"').ifEmpty { address }

/** Time for today, "Oct 26" for this year, otherwise the full date. */
private fun shortDate(context: Context, millis: Long): String = when {
    DateUtils.isToday(millis) -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME)
    Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR) ==
        Calendar.getInstance().get(Calendar.YEAR) ->
        DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
    else -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE)
}

// --- Compose ------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeScreen(vm: MailViewModel, draft: Draft, snackbar: SnackbarHostState) {
    var to by rememberSaveable(draft) { mutableStateOf(draft.to) }
    var cc by rememberSaveable(draft) { mutableStateOf(draft.cc) }
    var bcc by rememberSaveable(draft) { mutableStateOf(draft.bcc) }
    var subject by rememberSaveable(draft) { mutableStateOf(draft.subject) }
    var body by rememberSaveable(draft) { mutableStateOf(draft.body) }
    var showCc by rememberSaveable(draft) { mutableStateOf(draft.cc.isNotEmpty() || draft.bcc.isNotEmpty()) }
    var attachments by rememberSaveable(draft) { mutableStateOf(ArrayList(draft.attachments)) }
    val context = LocalContext.current
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        attachments = ArrayList(attachments + uris.map(vm::describeAttachment))
    }
    val send = { vm.send(draft.copy(to = to, cc = cc, bcc = bcc, subject = subject, body = body, attachments = attachments)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { BackButton(vm::back) },
                actions = {
                    IconButton(onClick = { pickFiles.launch("*/*") }) {
                        Icon(painterResource(R.drawable.ic_attach), contentDescription = "Attach file")
                    }
                    IconButton(onClick = send, enabled = !vm.loading) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).imePadding()) {
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            FieldRow("From") {
                Text(vm.account?.email.orEmpty(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
            }
            FieldRow("To") {
                PlainField(to, { to = it }, "", Modifier.weight(1f), KeyboardType.Email)
                IconButton(onClick = { showCc = !showCc }) {
                    Icon(
                        if (showCc) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showCc) "Hide Cc and Bcc" else "Add Cc and Bcc",
                    )
                }
            }
            if (showCc) {
                FieldRow("Cc") { PlainField(cc, { cc = it }, "", Modifier.weight(1f), KeyboardType.Email) }
                FieldRow("Bcc") { PlainField(bcc, { bcc = it }, "", Modifier.weight(1f), KeyboardType.Email) }
            }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                PlainField(subject, { subject = it }, "Subject", Modifier.fillMaxWidth())
            }
            HorizontalDivider()
            attachments.forEach { a ->
                Row(
                    Modifier
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp)
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_attach), contentDescription = null, Modifier.size(18.dp))
                    Text(
                        "  ${a.name} (${Formatter.formatShortFileSize(context, a.size)})",
                        Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { attachments = ArrayList(attachments - a) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove ${a.name}")
                    }
                }
            }
            Box(Modifier.padding(16.dp)) {
                PlainField(body, { body = it }, "Compose email", Modifier.fillMaxWidth(), singleLine = false, minLines = 12)
            }
        }
    }
}

/** A label on the left and the field on the right, with a divider below, like Gmail's compose. */
@Composable
private fun FieldRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(56.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
    HorizontalDivider()
}

/** A text field without a box around it. */
@Composable
private fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        decorationBox = { field ->
            Box {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                field()
            }
        },
    )
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
}
