package com.anubis.desktop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

private enum class ToolKind { FILES, DOWNLOADS, CLIPBOARD, SHORTCUTS, NOTIFICATIONS, SCREENSHOTS, AUTOMATION }
private data class WindowBounds(val x: Float, val y: Float, val width: Float, val height: Float)
private data class ToolWindow(
    val id: Int, val kind: ToolKind, val x: Float, val y: Float,
    val width: Float, val height: Float, val minimized: Boolean = false,
    val maximized: Boolean = false, val restore: WindowBounds? = null
)
private data class DocumentEntry(val id: String, val name: String, val mime: String, val size: Long, val modified: Long) {
    val directory: Boolean get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
}
private data class SavedShortcut(val uri: String, val name: String)
private data class InboxEntry(val title: String, val body: String, val source: String, val time: Long)

private const val WORKSPACE_PREFS = "anubis_workspace"
private const val KEY_FILES_TREE = "files_tree_uri"
private const val KEY_DOWNLOADS_TREE = "downloads_tree_uri"
private const val KEY_SCREENSHOTS_TREE = "screenshots_tree_uri"
private const val KEY_SHORTCUTS = "saved_shortcuts"
private const val KEY_NOTIFICATION_INBOX = "notification_inbox"

@Composable
internal fun ProductivityWorkspace(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(WORKSPACE_PREFS, Context.MODE_PRIVATE) }
    var windows by remember { mutableStateOf(listOf(ToolWindow(1, ToolKind.FILES, 24f, 92f, 430f, 510f))) }
    var nextId by remember { mutableIntStateOf(2) }
    var activeId by remember { mutableIntStateOf(1) }
    var clipboardText by remember { mutableStateOf("") }
    var filesTree by remember { mutableStateOf(prefs.getString(KEY_FILES_TREE, null)) }
    var downloadsTree by remember { mutableStateOf(prefs.getString(KEY_DOWNLOADS_TREE, null)) }
    var screenshotsTree by remember { mutableStateOf(prefs.getString(KEY_SCREENSHOTS_TREE, null)) }
    var shortcuts by remember { mutableStateOf(readShortcuts(prefs)) }
    var pendingTree by remember { mutableStateOf(ToolKind.FILES) }

    fun add(kind: ToolKind) {
        val id = nextId++
        val startX = (34f + (id % 4) * 24f).coerceAtMost(160f)
        val startY = (86f + (id % 4) * 22f).coerceAtMost(190f)
        windows = windows + ToolWindow(id, kind, startX, startY, 430f, 510f)
        activeId = id
    }
    fun saveTree(kind: ToolKind, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        when (kind) {
            ToolKind.FILES -> { filesTree = uri.toString(); prefs.edit().putString(KEY_FILES_TREE, uri.toString()).apply() }
            ToolKind.DOWNLOADS -> { downloadsTree = uri.toString(); prefs.edit().putString(KEY_DOWNLOADS_TREE, uri.toString()).apply() }
            ToolKind.SCREENSHOTS -> { screenshotsTree = uri.toString(); prefs.edit().putString(KEY_SCREENSHOTS_TREE, uri.toString()).apply() }
            else -> Unit
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) saveTree(pendingTree, uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = queryDisplayName(context, uri) ?: "Selected file"
            val next = (listOf(SavedShortcut(uri.toString(), name)) + shortcuts.filterNot { it.uri == uri.toString() }).take(30)
            shortcuts = next
            saveShortcuts(prefs, next)
            openDocument(context, uri)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0x99030A14)).onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
            when (event.key) {
                Key.W -> {
                    windows = windows.filterNot { it.id == activeId }
                    activeId = windows.lastOrNull { !it.minimized }?.id ?: -1
                    true
                }
                Key.M -> {
                    windows = windows.map { if (it.id == activeId) it.copy(minimized = true) else it }
                    activeId = windows.lastOrNull { !it.minimized }?.id ?: -1
                    true
                }
                else -> false
            }
        } else false
    }) {
        val screenWidth = maxWidth.value
        val screenHeight = maxHeight.value
        Column(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).fillMaxWidth(.98f)
            .clip(RoundedCornerShape(18.dp)).background(Color(0xF01A2B40))
            .border(1.dp, Color.White.copy(.16f), RoundedCornerShape(18.dp)).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ANUBIS WORKSPACE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("MULTITASKING  •  PRODUCTIVITY", color = Color(0xFFB7E7E0), fontSize = 9.sp)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Default.Close, "Close workspace", tint = Color.White, modifier = Modifier.clickable(onClick = onClose))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip("Files", Icons.Default.Folder) { add(ToolKind.FILES) }
                ToolChip("Downloads", Icons.Default.Download) { add(ToolKind.DOWNLOADS) }
                ToolChip("Clipboard", Icons.Default.ContentPaste) { add(ToolKind.CLIPBOARD) }
                ToolChip("Shortcuts", Icons.Default.Link) { add(ToolKind.SHORTCUTS) }
                ToolChip("Alerts", Icons.Default.Notifications) { add(ToolKind.NOTIFICATIONS) }
                ToolChip("Screenshots", Icons.Default.PhotoCamera) { add(ToolKind.SCREENSHOTS) }\n                ToolChip("Automation", Icons.Default.SmartToy) { add(ToolKind.AUTOMATION) }
            }
        }

        windows.filterNot { it.minimized }.sortedBy { if (it.id == activeId) 1 else 0 }.forEach { win ->
            FloatingToolWindow(
                win = win, active = win.id == activeId,
                onFocus = { activeId = win.id },
                onMove = { dx, dy ->
                    windows = windows.map { w ->
                        if (w.id == win.id) w.copy(
                            x = (w.x + dx).coerceIn(0f, (screenWidth - w.width.coerceAtMost(screenWidth - 16f)).coerceAtLeast(0f)),
                            y = (w.y + dy).coerceIn(64f, (screenHeight - 90f).coerceAtLeast(64f))
                        ) else w
                    }
                },
                onResize = { dx, dy ->
                    windows = windows.map { w ->
                        if (w.id == win.id && !w.maximized) w.copy(
                            width = (w.width + dx).coerceIn(280f, (screenWidth - w.x - 8f).coerceAtLeast(280f)),
                            height = (w.height + dy).coerceIn(240f, (screenHeight - w.y - 80f).coerceAtLeast(240f))
                        ) else w
                    }
                },
                onMinimize = { windows = windows.map { if (it.id == win.id) it.copy(minimized = true) else it } },
                onMaximize = {
                    windows = windows.map { w ->
                        if (w.id != win.id) w else if (w.maximized) {
                            val old = w.restore ?: WindowBounds(24f, 92f, 430f, 510f)
                            w.copy(x = old.x, y = old.y, width = old.width, height = old.height, maximized = false, restore = null)
                        } else {
                            w.copy(x = 8f, y = 68f, width = (screenWidth - 16f).coerceAtLeast(280f),
                                height = (screenHeight - 148f).coerceAtLeast(240f),
                                maximized = true, restore = WindowBounds(w.x, w.y, w.width, w.height))
                        }
                    }
                    activeId = win.id
                },
                onClose = { windows = windows.filterNot { it.id == win.id }; activeId = windows.lastOrNull()?.id ?: -1 },
                content = {
                    when (win.kind) {
                        ToolKind.FILES -> DocumentBrowser(
                            treeUri = filesTree, title = "File Manager",
                            onChooseFolder = { pendingTree = ToolKind.FILES; folderPicker.launch(filesTree?.let(Uri::parse)) },
                            onOpenFile = { filePicker.launch(arrayOf("*/*")) }
                        )
                        ToolKind.DOWNLOADS -> DocumentBrowser(
                            treeUri = downloadsTree, title = "Downloads",
                            onChooseFolder = { pendingTree = ToolKind.DOWNLOADS; folderPicker.launch(downloadsTree?.let(Uri::parse) ?: downloadsInitialUri()) },
                            onOpenFile = { filePicker.launch(arrayOf("*/*")) }
                        )
                        ToolKind.SCREENSHOTS -> DocumentBrowser(
                            treeUri = screenshotsTree, title = "Screenshots & Photos",
                            onChooseFolder = { pendingTree = ToolKind.SCREENSHOTS; folderPicker.launch(screenshotsTree?.let(Uri::parse) ?: screenshotsInitialUri()) },
                            onOpenFile = { filePicker.launch(arrayOf("image/*")) }
                        )
                        ToolKind.CLIPBOARD -> ClipboardTool(clipboardText, { clipboardText = it }, context)
                        ToolKind.SHORTCUTS -> ShortcutsTool(shortcuts,
                            onAdd = { filePicker.launch(arrayOf("*/*")) },
                            onOpen = { openDocument(context, Uri.parse(it)) },
                            onRemove = { uri -> shortcuts = shortcuts.filterNot { it.uri == uri }; saveShortcuts(prefs, shortcuts) })
                        ToolKind.NOTIFICATIONS -> NotificationInbox(context)\n                        ToolKind.AUTOMATION -> AutomationCenter(context)
                    }
                }
            )
        }

        if (windows.isNotEmpty()) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xE51A2B40))
                .border(1.dp, Color.White.copy(.15f), RoundedCornerShape(16.dp)).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                windows.forEach { w ->
                    Text(toolTitle(w.kind), color = if (w.id == activeId) Color(0xFFB7E7E0) else Color.White,
                        fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(RoundedCornerShape(9.dp))
                            .background(Color.White.copy(if (w.id == activeId) .14f else .05f))
                            .clickable {
                                windows = windows.map { if (it.id == w.id) it.copy(minimized = false) else it }
                                activeId = w.id
                            }.padding(horizontal = 9.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.ToolChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(.08f))
        .clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = Color(0xFFB7E7E0), modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(label, color = Color.White, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun FloatingToolWindow(
    win: ToolWindow, active: Boolean, onFocus: () -> Unit, onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit, onMinimize: () -> Unit, onMaximize: () -> Unit,
    onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = win.width.coerceAtMost((maxWidth.value - 16f).coerceAtLeast(260f))
        val height = win.height.coerceAtMost((maxHeight.value - 82f).coerceAtLeast(220f))
        Column(Modifier.offset {
            IntOffset(with(density) { win.x.dp.roundToPx() }, with(density) { win.y.dp.roundToPx() })
        }.width(width.dp).height(height.dp)
            .shadow(if (active) 24.dp else 12.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp)).background(Color(0xF01B2D43))
            .border(1.dp, Color.White.copy(if (active) .28f else .12f), RoundedCornerShape(18.dp))
            .clickable { onFocus() }) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF263D55)).pointerInput(win.id) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onMove(drag.x / density.density, drag.y / density.density)
                }
            }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(toolTitle(win.kind), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Minimize, "Minimize", tint = Color.White,
                    modifier = Modifier.size(19.dp).clickable(onClick = onMinimize))
                Spacer(Modifier.width(10.dp))
                Icon(if (win.maximized) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                    if (win.maximized) "Restore" else "Maximize", tint = Color.White,
                    modifier = Modifier.size(18.dp).clickable(onClick = onMaximize))
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(19.dp).clickable(onClick = onClose))
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(12.dp), content = content)
            Row(Modifier.fillMaxWidth().pointerInput(win.id, win.maximized) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onResize(drag.x / density.density, drag.y / density.density)
                }
            }.background(Color.White.copy(.05f)).padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.End) {
                Icon(Icons.Default.DragHandle, "Resize window", tint = Color.White.copy(.65f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DocumentBrowser(treeUri: String?, title: String, onChooseFolder: () -> Unit, onOpenFile: () -> Unit) {
    val context = LocalContext.current
    val uri = remember(treeUri) { treeUri?.let(Uri::parse) }
    val rootId = remember(uri) { uri?.let { runCatching { DocumentsContract.getTreeDocumentId(it) }.getOrNull() } }
    val stack = remember(treeUri) { mutableStateListOf<String>().apply { if (rootId != null) add(rootId) } }
    var entries by remember(treeUri) { mutableStateOf<List<DocumentEntry>>(emptyList()) }
    var loading by remember(treeUri) { mutableStateOf(false) }
    var error by remember(treeUri) { mutableStateOf<String?>(null) }
    var refreshToken by remember(treeUri) { mutableIntStateOf(0) }
    var dialogMode by remember { mutableStateOf<String?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<DocumentEntry?>(null) }
    val currentId = stack.lastOrNull()
    val scope = rememberCoroutineScope()

    LaunchedEffect(treeUri, currentId, refreshToken) {
        if (uri == null || currentId == null) entries = emptyList()
        else {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { queryChildren(context, uri, currentId) }
            entries = result.first
            error = result.second
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (stack.size > 1) SmallAction("Back", Icons.Default.ArrowBack) { stack.removeAt(stack.lastIndex) }
            SmallAction("Choose folder", Icons.Default.FolderOpen, onChooseFolder)
            SmallAction("Open file", Icons.Default.InsertDriveFile, onOpenFile)
            if (uri != null) SmallAction("New folder", Icons.Default.CreateNewFolder) {
                nameInput = ""
                dialogMode = "create"
            }
            SmallAction("Refresh", Icons.Default.Refresh) {
                if (uri != null && currentId != null) scope.launch {
                    loading = true
                    val result = withContext(Dispatchers.IO) { queryChildren(context, uri, currentId) }
                    entries = result.first
                    error = result.second
                    loading = false
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (uri == null) EmptyToolState(Icons.Default.FolderOpen, "Choose a folder to browse",
            "ANUBIS uses Android's secure folder picker. You decide which folder it can access.")
        else {
            Text(currentId?.substringAfterLast(':') ?: title, color = Color(0xFFB7E7E0),
                fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            when {
                loading -> Text("Loading files…", color = Color.White.copy(.65f), fontSize = 12.sp)
                error != null -> Text(error ?: "Unable to read this folder", color = Color(0xFFFFB4A9), fontSize = 11.sp)
                entries.isEmpty() -> Text("This folder is empty.", color = Color.White.copy(.6f), fontSize = 12.sp)
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(entries, key = { it.id }) { entry ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(.055f)).clickable {
                            val childUri = DocumentsContract.buildDocumentUriUsingTree(uri, entry.id)
                            if (entry.directory) stack.add(entry.id) else openDocument(context, childUri)
                        }.padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (entry.directory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                            null, tint = if (entry.directory) Color(0xFFFFD477) else Color(0xFFB7E7E0),
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!entry.directory) Text(formatFileMeta(entry), color = Color.White.copy(.48f), fontSize = 9.sp)
                        }
                        var menuExpanded by remember(entry.id) { mutableStateOf(false) }
                        Box {
                            Icon(Icons.Default.MoreVert, "File actions", tint = Color.White.copy(.65f),
                                modifier = Modifier.clickable { menuExpanded = true }.padding(3.dp).size(18.dp))
                            androidx.compose.material3.DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = {
                                        menuExpanded = false
                                        selectedEntry = entry
                                        nameInput = entry.name
                                        dialogMode = "rename"
                                    }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Delete") },
                                    onClick = {
                                        menuExpanded = false
                                        selectedEntry = entry
                                        dialogMode = "delete"
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Text(if (title.startsWith("Screenshots")) "Take a screenshot with the HONOR Power + Volume Down shortcut, then refresh this folder." else "Files are accessed only inside the folder you selected.",
                color = Color.White.copy(.42f), fontSize = 9.sp)
        }
        if (dialogMode != null) {
            val mode = dialogMode
            AlertDialog(
                onDismissRequest = { dialogMode = null },
                title = { Text(when (mode) { "create" -> "Create folder"; "rename" -> "Rename item"; else -> "Delete item?" }) },
                text = {
                    if (mode == "delete") Text("Delete " + (selectedEntry?.name ?: "this item") + "? This action cannot be undone.")
                    else androidx.compose.material3.OutlinedTextField(
                        value = nameInput, onValueChange = { nameInput = it },
                        singleLine = true, label = { Text("Name") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val parent = if (uri != null && currentId != null)
                            DocumentsContract.buildDocumentUriUsingTree(uri, currentId) else null
                        runCatching {
                            when (mode) {
                                "create" -> {
                                    require(nameInput.isNotBlank()) { "Enter a folder name." }
                                    DocumentsContract.createDocument(context.contentResolver, parent!!,
                                        DocumentsContract.Document.MIME_TYPE_DIR, nameInput.trim())
                                }
                                "rename" -> {
                                    require(nameInput.isNotBlank()) { "Enter a name." }
                                    val item = selectedEntry ?: return@runCatching
                                    DocumentsContract.renameDocument(context.contentResolver,
                                        DocumentsContract.buildDocumentUriUsingTree(uri!!, item.id), nameInput.trim())
                                }
                                "delete" -> {
                                    val item = selectedEntry ?: return@runCatching
                                    DocumentsContract.deleteDocument(context.contentResolver,
                                        DocumentsContract.buildDocumentUriUsingTree(uri!!, item.id))
                                }
                            }
                        }.onFailure { error = it.localizedMessage ?: "File operation failed." }
                        dialogMode = null
                        refreshToken++
                    }) { Text(if (mode == "delete") "Delete" else "Save") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = null }) { Text("Cancel") } }
            )
        }
    }
}

private fun queryChildren(context: Context, tree: Uri, parentId: String): Pair<List<DocumentEntry>, String?> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )
    return try {
        val result = mutableListOf<DocumentEntry>()
        context.contentResolver.query(childrenUri, projection, null, null,
            "${DocumentsContract.Document.COLUMN_MIME_TYPE} ASC, ${DocumentsContract.Document.COLUMN_DISPLAY_NAME} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val dateCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol) ?: continue
                result.add(DocumentEntry(
                    id, cursor.getString(nameCol) ?: "Unnamed",
                    cursor.getString(mimeCol) ?: "application/octet-stream",
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L,
                    if (dateCol >= 0 && !cursor.isNull(dateCol)) cursor.getLong(dateCol) else 0L
                ))
            }
        }
        Pair(result, null)
    } catch (e: Exception) {
        Pair(emptyList(), e.localizedMessage ?: "Android could not read this folder.")
    }
}

@Composable
private fun ClipboardTool(value: String, onValue: (String) -> Unit, context: Context) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("Read clipboard", Icons.Default.ContentPaste) {
                onValue(runCatching { manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty() }.getOrDefault(""))
            }
            SmallAction("Copy text", Icons.Default.ContentCopy) { manager.setPrimaryClip(ClipData.newPlainText("ANUBIS", value)) }
            SmallAction("Clear", Icons.Default.Delete) { onValue("") }
        }
        BasicTextField(value, onValue, modifier = Modifier.fillMaxWidth().weight(1f)
            .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.08f)).padding(12.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp))
        Text("Clipboard is read only when you tap Read clipboard. Text typed here is not saved.", color = Color.White.copy(.52f), fontSize = 9.sp)
    }
}

@Composable
private fun ShortcutsTool(
    shortcuts: List<SavedShortcut>, onAdd: () -> Unit, onOpen: (String) -> Unit, onRemove: (String) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        SmallAction("Add file shortcut", Icons.Default.AddLink, onAdd)
        Spacer(Modifier.height(8.dp))
        if (shortcuts.isEmpty()) EmptyToolState(Icons.Default.Link, "No saved shortcuts",
            "Add a file to keep a shortcut to it on this device.")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(shortcuts, key = { it.uri }) { item ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(.06f)).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.InsertDriveFile, null, tint = Color(0xFFB7E7E0))
                    Spacer(Modifier.width(8.dp))
                    Text(item.name, color = Color.White, fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).clickable { onOpen(item.uri) })
                    Icon(Icons.Default.OpenInNew, "Open", tint = Color.White.copy(.7f),
                        modifier = Modifier.clickable { onOpen(item.uri) }.padding(5.dp).size(17.dp))
                    Icon(Icons.Default.Delete, "Remove", tint = Color.White.copy(.55f),
                        modifier = Modifier.clickable { onRemove(item.uri) }.padding(5.dp).size(17.dp))
                }
            }
        }
    }
}

@Composable
private fun NotificationInbox(context: Context) {
    val prefs = remember { context.getSharedPreferences(WORKSPACE_PREFS, Context.MODE_PRIVATE) }
    var notifications by remember { mutableStateOf(readInbox(prefs)) }
    var enabled by remember { mutableStateOf(isNotificationAccessEnabled(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            notifications = readInbox(prefs)
            enabled = isNotificationAccessEnabled(context)
            delay(1800)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SmallAction(if (enabled) "Access enabled" else "Grant access", Icons.Default.NotificationsActive) {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            SmallAction("Clear inbox", Icons.Default.DeleteSweep) {
                prefs.edit().remove(KEY_NOTIFICATION_INBOX).apply()
                notifications = emptyList()
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(if (enabled) "Recent device notifications" else
            "Notification access is off. Tap Grant access, then enable ANUBIS in Android settings.",
            color = Color.White.copy(.58f), fontSize = 10.sp)
        Spacer(Modifier.height(6.dp))
        if (notifications.isEmpty()) EmptyToolState(Icons.Default.NotificationsNone, "No notifications captured",
            "New notifications appear here after Android notification access is enabled.")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(notifications, key = { "${it.time}-${it.source}-${it.title}" }) { item ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(.06f)).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.source.substringAfterLast('.'), color = Color(0xFFB7E7E0),
                            fontSize = 9.sp, modifier = Modifier.weight(1f))
                        Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(item.time)),
                            color = Color.White.copy(.42f), fontSize = 9.sp)
                    }
                    Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    if (item.body.isNotBlank()) Text(item.body, color = Color.White.copy(.72f), fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyToolState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color(0xFFB7E7E0), modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(description, color = Color.White.copy(.55f), fontSize = 10.sp)
    }
}

@Composable
internal fun SmallAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.White.copy(.09f))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color(0xFFB7E7E0), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }
}

private fun toolTitle(kind: ToolKind) = when (kind) {
    ToolKind.FILES -> "File Manager"
    ToolKind.DOWNLOADS -> "Downloads"
    ToolKind.CLIPBOARD -> "Clipboard"
    ToolKind.SHORTCUTS -> "Shortcuts"
    ToolKind.NOTIFICATIONS -> "Notifications"
    ToolKind.SCREENSHOTS -> "Screenshots"\n    ToolKind.AUTOMATION -> "Automation"
}

private fun downloadsInitialUri(): Uri? = runCatching {
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
}.getOrNull()

private fun screenshotsInitialUri(): Uri? = runCatching {
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Pictures/Screenshots")
}.getOrNull()

private fun openDocument(context: Context, uri: Uri) {
    runCatching {
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull()

private fun formatFileMeta(entry: DocumentEntry): String {
    val size = if (entry.size > 0) {
        if (entry.size >= 1024 * 1024) String.format("%.1f MB", entry.size / (1024f * 1024f))
        else if (entry.size >= 1024) String.format("%.0f KB", entry.size / 1024f)
        else entry.size.toString() + " B"
    } else "File"
    return if (entry.modified > 0) size + "  •  " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(entry.modified)) else size
}

private fun readShortcuts(prefs: android.content.SharedPreferences): List<SavedShortcut> = runCatching {
    val json = JSONArray(prefs.getString(KEY_SHORTCUTS, "[]") ?: "[]")
    (0 until json.length()).mapNotNull { i ->
        val item = json.optJSONObject(i) ?: return@mapNotNull null
        SavedShortcut(item.optString("uri"), item.optString("name"))
    }.filter { it.uri.isNotBlank() }
}.getOrDefault(emptyList())

private fun saveShortcuts(prefs: android.content.SharedPreferences, shortcuts: List<SavedShortcut>) {
    val json = JSONArray()
    shortcuts.forEach { json.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
    prefs.edit().putString(KEY_SHORTCUTS, json.toString()).apply()
}

private fun isNotificationAccessEnabled(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        ?.split(":")?.any { it.contains(context.packageName) } == true

private fun readInbox(prefs: android.content.SharedPreferences): List<InboxEntry> = runCatching {
    val json = JSONArray(prefs.getString(KEY_NOTIFICATION_INBOX, "[]") ?: "[]")
    (0 until json.length()).mapNotNull { i ->
        val item = json.optJSONObject(i) ?: return@mapNotNull null
        InboxEntry(item.optString("title"), item.optString("body"), item.optString("source"), item.optLong("time"))
    }.sortedByDescending { it.time }
}.getOrDefault(emptyList())
