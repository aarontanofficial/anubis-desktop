package com.anubis.desktop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ToolKind { FILES, DOWNLOADS, CLIPBOARD, SHORTCUTS, NOTIFICATIONS, SCREENSHOTS }
private data class ToolWindow(val id: Int, val kind: ToolKind, val x: Float, val y: Float, val width: Float, val height: Float, val minimized: Boolean = false)

@Composable
internal fun ProductivityWorkspace(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("anubis_workspace", Context.MODE_PRIVATE) }
    var windows by remember { mutableStateOf(listOf(
        ToolWindow(1, ToolKind.FILES, 26f, 34f, 340f, 410f)
    )) }
    var nextId by remember { mutableIntStateOf(2) }
    var activeId by remember { mutableIntStateOf(1) }
    var clipboardText by remember { mutableStateOf("") }
    var shortcutUri by remember { mutableStateOf(prefs.getString("last_shortcut_uri", null)) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            shortcutUri = uri.toString()
            prefs.edit().putString("last_shortcut_uri", uri.toString()).apply()
            openUri(context, uri)
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            openUri(context, uri)
        }
    }
    fun add(kind: ToolKind) {
        val id = nextId++
        windows = windows + ToolWindow(id, kind, 44f + (id % 4) * 22f, 46f + (id % 4) * 18f, 340f, 410f)
        activeId = id
    }
    Box(Modifier.fillMaxSize().background(Color(0x99030A14))) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).fillMaxWidth(.96f)
            .clip(RoundedCornerShape(18.dp)).background(Color(0xF01A2B40))
            .border(1.dp, Color.White.copy(.16f), RoundedCornerShape(18.dp)).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ANUBIS WORKSPACE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("MULTITASKING  •  TOOLS", color = Color(0xFFB7E7E0), fontSize = 9.sp)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Default.Close, "Close workspace", tint = Color.White, modifier = Modifier.clickable(onClick = onClose))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ToolChip("Files", Icons.Default.Folder) { add(ToolKind.FILES) }
                ToolChip("Downloads", Icons.Default.Download) { add(ToolKind.DOWNLOADS) }
                ToolChip("Clipboard", Icons.Default.ContentPaste) { add(ToolKind.CLIPBOARD) }
                ToolChip("Shortcuts", Icons.Default.Link) { add(ToolKind.SHORTCUTS) }
                ToolChip("Alerts", Icons.Default.Notifications) { add(ToolKind.NOTIFICATIONS) }
                ToolChip("Screenshots", Icons.Default.PhotoCamera) { add(ToolKind.SCREENSHOTS) }
            }
        }
        windows.filterNot { it.minimized }.sortedBy { if (it.id == activeId) 1 else 0 }.forEach { win ->
            FloatingToolWindow(
                win = win,
                active = win.id == activeId,
                onFocus = { activeId = win.id },
                onMove = { dx, dy -> windows = windows.map { if (it.id == win.id) it.copy(x = (it.x + dx).coerceAtLeast(0f), y = (it.y + dy).coerceAtLeast(0f)) else it } },
                onResize = { dx, dy -> windows = windows.map { if (it.id == win.id) it.copy(width = (it.width + dx).coerceIn(270f, 620f), height = (it.height + dy).coerceIn(230f, 650f)) else it } },
                onMinimize = { windows = windows.map { if (it.id == win.id) it.copy(minimized = true) else it } },
                onMaximize = { windows = windows.map { if (it.id == win.id) it.copy(x = 8f, y = 72f, width = 620f, height = 620f) else it }; activeId = win.id },
                onClose = { windows = windows.filterNot { it.id == win.id } },
                content = {
                    when (win.kind) {
                        ToolKind.FILES -> ToolActionList(
                            listOf("Browse files" to Icons.Default.FolderOpen, "Browse folders" to Icons.Default.Folder,
                                "Open recent file" to Icons.Default.History),
                            onClick = { index -> when(index) { 0 -> filePicker.launch(arrayOf("*/*")); 1 -> folderPicker.launch(null); else -> shortcutUri?.let { openUri(context, Uri.parse(it)) } } },
                            footnote = "Android's secure file picker controls which files ANUBIS can access. Selected document access is retained only when Android grants a persistable URI."
                        )
                        ToolKind.DOWNLOADS -> ToolActionList(
                            listOf("Open Downloads folder" to Icons.Default.Download, "Choose a file from Downloads" to Icons.Default.InsertDriveFile),
                            onClick = { index -> if (index == 0) folderPicker.launch(android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")) else filePicker.launch(arrayOf("*/*")) },
                            footnote = "Downloads access uses Android's Storage Access Framework; ANUBIS does not scan private app folders."
                        )
                        ToolKind.CLIPBOARD -> ClipboardTool(clipboardText, { clipboardText = it }, context)
                        ToolKind.SHORTCUTS -> ToolActionList(
                            listOf("Choose a file shortcut" to Icons.Default.AddLink, "Open saved file shortcut" to Icons.Default.OpenInNew),
                            onClick = { index -> if (index == 0) filePicker.launch(arrayOf("*/*")) else shortcutUri?.let { openUri(context, Uri.parse(it)) } },
                            footnote = if (shortcutUri == null) "Choose a file to create a recent desktop shortcut. Android may ask you to confirm access." else "Your last selected file is saved as a quick shortcut on this device."
                        )
                        ToolKind.NOTIFICATIONS -> ToolActionList(
                            listOf("Configure notification access" to Icons.Default.NotificationsActive, "Open notification settings" to Icons.Default.Settings),
                            onClick = { index -> runCatching { context.startActivity(Intent(if (index == 0) Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { if (index == 1) putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName) }) } },
                            footnote = "Notification reading is not enabled automatically. Grant access in Android settings only if you want a future ANUBIS notification inbox to read notifications."
                        )
                        ToolKind.SCREENSHOTS -> ToolActionList(
                            listOf("Open screenshots and photos" to Icons.Default.PhotoLibrary, "Open Android screen capture settings" to Icons.Default.ScreenShare),
                            onClick = { index -> if (index == 0) filePicker.launch(arrayOf("image/*")) else runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } },
                            footnote = "For a full-screen tablet screenshot, use the HONOR system shortcut (usually Power + Volume Down). Android requires a separate user-approved MediaProjection session for in-app screen capture; ANUBIS does not capture your screen silently."
                        )
                    }
                }
            )
        }
        if (windows.isNotEmpty()) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xE51A2B40))
                .border(1.dp, Color.White.copy(.15f), RoundedCornerShape(16.dp)).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                windows.forEach { w ->
                    Text(toolTitle(w.kind), color = if (w.id == activeId) Color(0xFFB7E7E0) else Color.White,
                        fontSize = 10.sp, modifier = Modifier.clip(RoundedCornerShape(9.dp))
                            .background(Color.White.copy(if (w.id == activeId) .14f else .05f))
                            .clickable { windows = windows.map { if (it.id == w.id) it.copy(minimized = false) else it }; activeId = w.id }
                            .padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.ToolChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(.08f))
        .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = Color(0xFFB7E7E0), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun FloatingToolWindow(
    win: ToolWindow, active: Boolean, onFocus: () -> Unit, onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit, onMinimize: () -> Unit, onMaximize: () -> Unit,
    onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = win.width.coerceAtMost(maxWidth.value - 16f).dp
        val h = win.height.coerceAtMost(maxHeight.value - 110f).dp
        Column(Modifier.offset { IntOffset(win.x.roundToInt(), win.y.roundToInt()) }
            .width(w).height(h).shadow(if (active) 24.dp else 12.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp)).background(Color(0xF01B2D43))
            .border(1.dp, Color.White.copy(if (active) .28f else .12f), RoundedCornerShape(18.dp))
            .clickable { onFocus() }) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF263D55)).pointerInput(win.id) {
                detectDragGestures { change, drag -> change.consume(); onMove(drag.x, drag.y) }
            }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(toolTitle(win.kind), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Minimize, "Minimize", tint = Color.White, modifier = Modifier.size(18.dp).clickable(onClick = onMinimize))
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Default.OpenInFull, "Maximize", tint = Color.White, modifier = Modifier.size(17.dp).clickable(onClick = onMaximize))
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp).clickable(onClick = onClose))
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(14.dp), content = content)
            Row(Modifier.fillMaxWidth().pointerInput(win.id) {
                detectDragGestures { change, drag -> change.consume(); onResize(drag.x, drag.y) }
            }.background(Color.White.copy(.05f)).padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.End) {
                Icon(Icons.Default.DragHandle, "Resize window", tint = Color.White.copy(.65f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ToolActionList(actions: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>, onClick: (Int) -> Unit, footnote: String) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(actions.size) { index ->
            val item = actions[index]
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.08f))
                .clickable { onClick(index) }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(item.second, null, tint = Color(0xFFB7E7E0))
                Spacer(Modifier.width(10.dp))
                Text(item.first, color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = Color.White.copy(.5f))
            }
        }
        item { Text(footnote, color = Color.White.copy(.58f), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun ClipboardTool(value: String, onValue: (String) -> Unit, context: Context) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolActionButton("Read clipboard") {
                onValue(manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty())
            }
            ToolActionButton("Copy text") {
                manager.setPrimaryClip(ClipData.newPlainText("ANUBIS", value))
            }
        }
        BasicTextField(value, onValue, modifier = Modifier.fillMaxWidth().weight(1f)
            .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.08f)).padding(12.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp))
        Text("Clipboard content stays in memory in this window and is not saved to disk.", color = Color.White.copy(.55f), fontSize = 10.sp)
    }
}

@Composable
private fun ToolActionButton(label: String, onClick: () -> Unit) {
    Text(label, color = Color(0xFFB7E7E0), fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(9.dp))
        .background(Color.White.copy(.09f)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp))
}

private fun toolTitle(kind: ToolKind) = when (kind) {
    ToolKind.FILES -> "File Manager"
    ToolKind.DOWNLOADS -> "Downloads"
    ToolKind.CLIPBOARD -> "Clipboard"
    ToolKind.SHORTCUTS -> "Shortcuts"
    ToolKind.NOTIFICATIONS -> "Notifications"
    ToolKind.SCREENSHOTS -> "Screenshots"
}

private fun openUri(context: Context, uri: Uri) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        runCatching { context.startActivity(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
