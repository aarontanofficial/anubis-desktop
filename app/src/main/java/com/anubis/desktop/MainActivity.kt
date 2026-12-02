package com.anubis.desktop

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class DesktopApp(val packageName: String, val label: String, val icon: Drawable)
private enum class DesktopPanel { NOTES, CALENDAR, SETTINGS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.Transparent.toArgb()
        window.navigationBarColor = Color.Transparent.toArgb()
        window.decorView.systemUiVisibility =
            (android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
             android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
             android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        setContent { MaterialTheme { AnubisDesktop() } }
    }
}

@Composable
private fun AnubisDesktop() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("anubis_desktop", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf(loadApps(context.packageManager, context.packageName)) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
    var search by remember { mutableStateOf("") }
    var startOpen by remember { mutableStateOf(false) }
    var quickOpen by remember { mutableStateOf(false) }
    var workspaceOpen by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<DesktopPanel?>(null) }
    var note by remember { mutableStateOf(prefs.getString("desktop_note", "Your ideas live here.") ?: "") }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var battery by remember { mutableIntStateOf(readBattery(context)) }
    var running by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            battery = readBattery(context)
            delay(20_000)
        }
    }

    val sortedApps = apps.sortedBy { it.label.lowercase(Locale.getDefault()) }
    val filtered = sortedApps.filter { it.label.contains(search, true) || it.packageName.contains(search, true) }
    val pinned = sortedApps.filter { it.packageName in favorites }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF07101F), Color(0xFF10243B), Color(0xFF263D58), Color(0xFF0A1425)))
        ).padding(WindowInsets.systemBars.asPaddingValues())
    ) {
        val wide = maxWidth > 650.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 28.dp else 16.dp, vertical = 14.dp)) {
            // Desktop menu bar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFB7F5E7), Color(0xFF65BBAF)))),
                        contentAlignment = Alignment.Center) {
                        Text("A", color = Color(0xFF102A35), fontWeight = FontWeight.Black, fontSize = 21.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("ANUBIS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("  DESKTOP", color = Color.White.copy(.52f), fontSize = 10.sp)
                }
                Text(now.format(DateTimeFormatter.ofPattern("EEE, MMM d  h:mm a", Locale.getDefault())),
                    color = Color.White.copy(.88f), fontSize = 12.sp)
                Spacer(Modifier.width(12.dp))
                Row(Modifier.clip(CircleShape).clickable { quickOpen = !quickOpen }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Icon(Icons.Default.BatteryFull, null, tint = Color.White, modifier = Modifier.size(17.dp))
                    Text(" $battery%", color = Color.White, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                // Main workspace
                Column(Modifier.weight(if (wide) 1.7f else 1f).fillMaxHeight()) {
                    Text(greeting(now.hour), color = Color.White.copy(.65f), fontSize = 14.sp)
                    Text("Welcome back.", color = Color.White, fontSize = if (wide) 36.sp else 30.sp,
                        fontWeight = FontWeight.SemiBold)
                    Text("Your space. Your workflow.", color = Color.White.copy(.60f), fontSize = 13.sp)
                    Spacer(Modifier.height(20.dp))
                    SearchField(search, { search = it; startOpen = true }, { search = ""; startOpen = false })
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (search.isBlank()) "Pinned applications" else "Search results",
                            color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.weight(1f))
                        Text("All apps  ↗", color = Color(0xFFB7E7E0), fontSize = 12.sp,
                            modifier = Modifier.clickable { startOpen = true; search = "" })
                    }
                    Spacer(Modifier.height(12.dp))
                    val shown = if (search.isBlank()) pinned else filtered
                    if (shown.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Apps, null, tint = Color.White.copy(.45f), modifier = Modifier.size(32.dp))
                            Text(if (search.isBlank()) "Pin your favorite apps from All apps" else "No matching apps",
                                color = Color.White.copy(.65f), fontSize = 12.sp)
                        }
                    } else {
                        LazyVerticalGrid(columns = GridCells.Adaptive(if (wide) 82.dp else 68.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(shown, key = { it.packageName }) { app ->
                                DesktopIcon(app, app.packageName in favorites,
                                    { launchApp(context, app.packageName); running = running + app.packageName },
                                    {
                                        val next = favorites.toMutableSet()
                                        if (!next.add(app.packageName)) next.remove(app.packageName)
                                        favorites = next
                                        prefs.edit().putStringSet("favorites", next).apply()
                                    })
                            }
                        }
                    }
                }
                // Desktop widgets
                if (wide) {
                    Column(Modifier.width(230.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text(now.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())),
                                color = Color.White.copy(.65f), fontSize = 12.sp)
                            Text(now.format(DateTimeFormatter.ofPattern("d", Locale.getDefault())),
                                color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light)
                            Text(now.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                                color = Color.White.copy(.8f), fontSize = 13.sp)
                        }
                        GlassCard(Modifier.fillMaxWidth().clickable { panel = DesktopPanel.NOTES }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.EditNote, null, tint = Color(0xFFB7E7E0))
                                Spacer(Modifier.width(7.dp))
                                Text("Quick note", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(note.ifBlank { "Tap to write a note…" }, color = Color.White.copy(.65f),
                                fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        GlassCard(Modifier.fillMaxWidth().clickable { panel = DesktopPanel.CALENDAR }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFFB7E7E0))
                                Spacer(Modifier.width(7.dp))
                                Text("Calendar", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Text(now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy")),
                                color = Color.White.copy(.68f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }

            // Floating taskbar / dock
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.shadow(18.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xD91A2B40))
                    .border(1.dp, Color.White.copy(.18f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TaskButton(Icons.Default.GridView, "Start", true) { startOpen = !startOpen; quickOpen = false }
                    Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(.18f)))
                    pinned.take(6).forEach { app ->
                        val bmp = remember(app.packageName) { app.icon.toBitmap(96, 96).asImageBitmap() }
                        Box(Modifier.size(39.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (app.packageName in running) Color.White.copy(.18f) else Color.Transparent)
                            .clickable { launchApp(context, app.packageName); running = running + app.packageName },
                            contentAlignment = Alignment.Center) {
                            Image(bmp, app.label, Modifier.size(30.dp))
                        }
                    }
                    TaskButton(Icons.Default.EditNote, "Notes", false) { panel = DesktopPanel.NOTES }
                    TaskButton(Icons.Default.CalendarMonth, "Calendar", false) { panel = DesktopPanel.CALENDAR }
                    TaskButton(Icons.Default.Tune, "Settings", false) { panel = DesktopPanel.SETTINGS }
                    TaskButton(Icons.Default.FolderOpen, "Workspace", false) { workspaceOpen = !workspaceOpen; startOpen = false; quickOpen = false }
                }
            }
        }

        AnimatedVisibility(startOpen, Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 78.dp)) {
            GlassCard(Modifier.widthIn(max = 390.dp).fillMaxWidth(.88f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Applications", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.Close, "Close", tint = Color.White.copy(.7f),
                        modifier = Modifier.clickable { startOpen = false })
                }
                Spacer(Modifier.height(12.dp))
                SearchField(search, { search = it }, { search = "" })
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(columns = GridCells.Adaptive(76.dp), modifier = Modifier.heightIn(max = 360.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        DesktopIcon(app, app.packageName in favorites,
                            { launchApp(context, app.packageName); running = running + app.packageName; startOpen = false },
                            {
                                val next = favorites.toMutableSet()
                                if (!next.add(app.packageName)) next.remove(app.packageName)
                                favorites = next
                                prefs.edit().putStringSet("favorites", next).apply()
                            })
                    }
                }
            }
        }

        AnimatedVisibility(quickOpen, Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 20.dp)) {
            GlassCard(Modifier.width(260.dp)) {
                Text("Control Center", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("Battery  $battery%", color = Color.White.copy(.65f), fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickTile("Wi-Fi", Icons.Default.Wifi) { openSystem(context, Settings.ACTION_WIFI_SETTINGS) }
                    QuickTile("Bluetooth", Icons.Default.Bluetooth) { openSystem(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickTile("Display", Icons.Default.Brightness6) { openSystem(context, Settings.ACTION_DISPLAY_SETTINGS) }
                    QuickTile("Settings", Icons.Default.Settings) { openSystem(context, Settings.ACTION_SETTINGS) }
                }
            }
        }

        if (panel != null) {
            DesktopWindow(panel!!, note, { note = it; prefs.edit().putString("desktop_note", it).apply() },
                { panel = null }, { openSystem(context, Settings.ACTION_SETTINGS) })
        }
        if (workspaceOpen) {
            ProductivityWorkspace(onClose = { workspaceOpen = false })
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
        .background(Color.White.copy(.11f)).border(1.dp, Color.White.copy(.10f), RoundedCornerShape(15.dp))
        .padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Search, null, tint = Color.White.copy(.65f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search apps and tools…", color = Color.White.copy(.43f), fontSize = 13.sp)
            BasicTextField(value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Icon(Icons.Default.Close, "Clear", tint = Color.White.copy(.7f),
            modifier = Modifier.size(18.dp).clickable(onClick = onClear))
    }
}

@Composable
private fun DesktopIcon(app: DesktopApp, favorite: Boolean, launch: () -> Unit, toggle: () -> Unit) {
    val bitmap: ImageBitmap = remember(app.packageName) { app.icon.toBitmap(112, 112).asImageBitmap() }
    Column(Modifier.clip(RoundedCornerShape(15.dp)).clickable(onClick = launch).padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Image(bitmap, app.label, Modifier.size(42.dp))
            Icon(if (favorite) Icons.Default.Star else Icons.Default.StarBorder, null,
                tint = if (favorite) Color(0xFFFFD477) else Color.White.copy(.48f),
                modifier = Modifier.align(Alignment.TopEnd).size(14.dp).clickable(onClick = toggle))
        }
        Spacer(Modifier.height(5.dp))
        Text(app.label, color = Color.White.copy(.9f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.shadow(16.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
        .background(Color(0xD91A2B40)).border(1.dp, Color.White.copy(.16f), RoundedCornerShape(20.dp))
        .padding(16.dp), content = content)
}

@Composable
private fun TaskButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(39.dp).clip(RoundedCornerShape(12.dp))
        .background(if (selected) Color(0xFFB7E7E0).copy(.22f) else Color.Transparent)
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (selected) Color(0xFFB7E7E0) else Color.White.copy(.88f), modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun RowScope.QuickTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(.10f))
        .clickable(onClick = onClick).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color(0xFFB7E7E0), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun DesktopWindow(panel: DesktopPanel, note: String, onNote: (String) -> Unit, close: () -> Unit, settings: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.32f)), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.fillMaxWidth(.88f).widthIn(max = 520.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(when (panel) { DesktopPanel.NOTES -> "Notes"; DesktopPanel.CALENDAR -> "Calendar"; DesktopPanel.SETTINGS -> "System settings" },
                    color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Close, "Close window", tint = Color.White.copy(.7f), modifier = Modifier.clickable(onClick = close))
            }
            Spacer(Modifier.height(14.dp))
            when (panel) {
                DesktopPanel.NOTES -> {
                    BasicTextField(note, onNote, modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp))
                    Text("Saved automatically on this device", color = Color.White.copy(.48f), fontSize = 10.sp,
                        modifier = Modifier.padding(top = 10.dp))
                }
                DesktopPanel.CALENDAR -> {
                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")),
                        color = Color.White, fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Your calendar widget is ready. Connect a calendar provider in a future ANUBIS release to show synced events.",
                        color = Color.White.copy(.68f), fontSize = 12.sp)
                }
                DesktopPanel.SETTINGS -> {
                    Text("ANUBIS Desktop controls", color = Color.White.copy(.75f), fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().clickable(onClick = settings).padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, null, tint = Color(0xFFB7E7E0))
                        Spacer(Modifier.width(10.dp))
                        Text("Open Android system settings", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun loadApps(pm: PackageManager, ownPackage: String): List<DesktopApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
        val info = ri.activityInfo ?: return@mapNotNull null
        if (info.packageName == ownPackage) return@mapNotNull null
        DesktopApp(info.packageName, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
    }.distinctBy { it.packageName }
}
private fun launchApp(context: Context, packageName: String) {
    context.packageManager.getLaunchIntentForPackage(packageName)?.let {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(it) }
    }
}
private fun readBattery(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) level * 100 / scale else 0
}
private fun openSystem(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}
