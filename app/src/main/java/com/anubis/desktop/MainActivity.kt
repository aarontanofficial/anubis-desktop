package com.anubis.desktop

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class DesktopApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.Transparent.toArgb()
        window.navigationBarColor = Color.Transparent.toArgb()
        setContent {
            MaterialTheme {
                AnubisDesktop()
            }
        }
    }
}

@Composable
private fun AnubisDesktop() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("anubis_desktop", Context.MODE_PRIVATE)
    }
    var apps by remember { mutableStateOf(loadApps(context.packageManager, context.packageName)) }
    var favorites by remember {
        mutableStateOf(preferences.getStringSet("favorites", emptySet())?.toSet() ?: emptySet())
    }
    var search by remember { mutableStateOf("") }
    var showAllApps by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var battery by remember { mutableIntStateOf(readBattery(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            battery = readBattery(context)
            delay(30_000)
        }
    }

    val visibleApps = apps.filter {
        it.label.contains(search, ignoreCase = true) ||
            it.packageName.contains(search, ignoreCase = true)
    }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    val favoriteApps = apps.filter { it.packageName in favorites }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF101A2B), Color(0xFF172A40), Color(0xFF263B50), Color(0xFF101827))
                )
            )
            .padding(WindowInsets.navigationBars.asPaddingValues())
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp)
        ) {
            TopBar(now, battery)
            Spacer(Modifier.height(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Good " + greeting(now.hour),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp
                )
                Text(
                    "Welcome back.",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your space. Your workflow.",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(24.dp))
                SearchBox(
                    value = search,
                    onValueChange = {
                        search = it
                        if (it.isNotBlank()) showAllApps = true
                    },
                    onClear = {
                        search = ""
                        showAllApps = false
                    }
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (showAllApps || search.isNotBlank()) "All applications" else "Pinned applications",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (showAllApps) "Desktop" else "View all  →",
                        color = Color(0xFFB7D9FF),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            showAllApps = !showAllApps
                            search = ""
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
                val displayed = if (showAllApps || search.isNotBlank()) visibleApps else favoriteApps
                if (displayed.isEmpty()) {
                    EmptyAppsMessage(
                        allApps = showAllApps || search.isNotBlank(),
                        onShowAll = { showAllApps = true }
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = when {
                            maxWidth >= 720.dp -> 6
                            maxWidth >= 480.dp -> 5
                            else -> 4
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(displayed, key = { it.packageName }) { app ->
                                AppTile(
                                    app = app,
                                    isFavorite = app.packageName in favorites,
                                    onLaunch = { launchApp(context, app.packageName) },
                                    onToggleFavorite = {
                                        val updated = favorites.toMutableSet()
                                        if (app.packageName in updated) updated.remove(app.packageName)
                                        else updated.add(app.packageName)
                                        favorites = updated
                                        preferences.edit().putStringSet("favorites", updated).apply()
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Dock(
                apps = favoriteApps.take(7),
                onOpenAll = {
                    showAllApps = true
                    search = ""
                },
                onLaunch = { launchApp(context, it) }
            )
        }
    }
}

@Composable
private fun TopBar(now: LocalDateTime, battery: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Text("A", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text("ANUBIS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("  DESKTOP", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                now.format(DateTimeFormatter.ofPattern("EEE, MMM d  h:mm a", Locale.getDefault())),
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 12.sp
            )
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Default.BatteryFull, contentDescription = "Battery",
                tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
            Text(" $battery%", color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SearchBox(value: String, onValueChange: (String) -> Unit, onClear: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.White.copy(alpha = 0.7f))
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text("Search apps", color = Color.White.copy(alpha = 0.48f), fontSize = 14.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        AnimatedVisibility(visible = value.isNotEmpty()) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Clear search",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp).clickable(onClick = onClear)
            )
        }
    }
}

@Composable
private fun AppTile(
    app: DesktopApp,
    isFavorite: Boolean,
    onLaunch: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val iconBitmap: ImageBitmap = remember(app.packageName) {
        app.icon.toBitmap(112, 112).asImageBitmap()
    }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.055f))
            .clickable(onClick = onLaunch)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Image(bitmap = iconBitmap, contentDescription = app.label, modifier = Modifier.size(43.dp))
            Icon(
                if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = if (isFavorite) "Unpin app" else "Pin app",
                tint = if (isFavorite) Color(0xFFFFD477) else Color.White.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.TopEnd).size(15.dp).clickable(onClick = onToggleFavorite)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            app.label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyAppsMessage(allApps: Boolean, onShowAll: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Apps, contentDescription = null,
            tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            if (allApps) "No matching apps found" else "Your dock is waiting",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp
        )
        if (!allApps) {
            Text(
                "Open View all and tap a star to pin apps here.",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp).clickable(onClick = onShowAll)
            )
        }
    }
}

@Composable
private fun Dock(apps: List<DesktopApp>, onOpenAll: () -> Unit, onLaunch: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp))
            .background(Color.White.copy(alpha = 0.13f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        apps.forEach { app ->
            val iconBitmap = remember(app.packageName) {
                app.icon.toBitmap(96, 96).asImageBitmap()
            }
            Box(
                modifier = Modifier.padding(horizontal = 7.dp).size(42.dp)
                    .clip(RoundedCornerShape(13.dp)).clickable { onLaunch(app.packageName) },
                contentAlignment = Alignment.Center
            ) {
                Image(bitmap = iconBitmap, contentDescription = app.label, modifier = Modifier.size(36.dp))
            }
        }
        Box(
            modifier = Modifier.padding(start = 8.dp).size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color.White.copy(alpha = 0.15f))
                .clickable(onClick = onOpenAll),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Apps, contentDescription = "All apps",
                tint = Color.White, modifier = Modifier.size(23.dp))
        }
    }
}

private fun loadApps(packageManager: PackageManager, ownPackage: String): List<DesktopApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager.queryIntentActivities(intent, 0)
        .mapNotNull { resolveInfo ->
            val info = resolveInfo.activityInfo ?: return@mapNotNull null
            if (info.packageName == ownPackage) return@mapNotNull null
            DesktopApp(
                packageName = info.packageName,
                label = resolveInfo.loadLabel(packageManager).toString(),
                icon = resolveInfo.loadIcon(packageManager)
            )
        }
        .distinctBy { it.packageName }
}

private fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

private fun readBattery(context: Context): Int {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) level * 100 / scale else 0
}

private fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "morning"
    in 12..17 -> "afternoon"
    else -> "evening"
}
