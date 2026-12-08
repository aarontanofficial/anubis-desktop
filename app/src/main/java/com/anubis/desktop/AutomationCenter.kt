package com.anubis.desktop

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private data class AutomationApp(val packageName: String, val label: String)

@Composable
internal fun AutomationCenter(context: Context) {
    var enabled by remember { mutableStateOf(isAnubisAccessibilityEnabled(context)) }
    var apps by remember { mutableStateOf(loadAutomationApps(context)) }
    var selectedPackage by remember { mutableStateOf("") }
    var tapText by remember { mutableStateOf("") }
    var typeText by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<ApprovedAutomationAction?>(null) }
    var status by remember { mutableStateOf("Actions stay on this tablet and require approval.") }

    LaunchedEffect(Unit) {
        while (true) {
            enabled = isAnubisAccessibilityEnabled(context) && AnubisAccessibilityService.isConnected()
            delay(1200)
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ON-DEVICE AUTOMATION", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("HONOR Pad • Android Accessibility", color = Color.White.copy(.55f), fontSize = 10.sp)
            }
            Text(if (enabled) "READY" else "OFF", color = if (enabled) Color(0xFF8BE0C3) else Color(0xFFFFC27A),
                fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(.07f)).padding(11.dp)) {
            Text(if (enabled) "Accessibility service connected" else "Permission required",
                color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text("Enable ANUBIS manually in Android Accessibility settings. Android will show this service's permissions before activation.",
                color = Color.White.copy(.60f), fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
            SmallAction("Open Accessibility settings", Icons.Default.Accessibility) {
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }

        Text("1  OPEN AN INSTALLED APP", color = Color(0xFFB7E7E0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f, fill = false).heightIn(max = 150.dp)
            .clip(RoundedCornerShape(10.dp)).background(Color.White.copy(.05f))) {
            androidx.compose.foundation.lazy.LazyColumn {
                items(apps.size) { index ->
                    val app = apps[index]
                    Row(Modifier.fillMaxWidth().clickable { selectedPackage = app.packageName }
                        .background(if (selectedPackage == app.packageName) Color.White.copy(.12f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        if (selectedPackage == app.packageName) Text("SELECTED", color = Color(0xFFB7E7E0), fontSize = 8.sp)
                    }
                }
            }
        }
        SmallAction("Review & launch selected app", Icons.Default.Launch) {
            val app = apps.firstOrNull { it.packageName == selectedPackage }
            if (app == null) status = "Select an app first." else pending = ApprovedAutomationAction.LaunchApp(app.packageName)
        }

        Text("2  INTERACT WITH THE CURRENT SCREEN", color = Color(0xFFB7E7E0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        AutomationTextField(tapText, { tapText = it }, "Visible button or text to tap")
        SmallAction("Review tap action", Icons.Default.TouchApp) {
            if (tapText.isBlank()) status = "Enter the exact visible text to tap."
            else pending = ApprovedAutomationAction.TapText(tapText.trim())
        }
        AutomationTextField(typeText, { typeText = it }, "Text to enter in the focused field")
        SmallAction("Review typing action", Icons.Default.Keyboard) {
            if (typeText.isBlank()) status = "Enter the text to type."
            else pending = ApprovedAutomationAction.TypeText(typeText)
        }
        SmallAction("Review Back action", Icons.Default.ArrowBack) { pending = ApprovedAutomationAction.Back }

        Text(status, color = Color.White.copy(.62f), fontSize = 10.sp)
        Text("Safety: no background taps, arbitrary gestures, screen recording, or remote commands. Each action is reviewed here before execution.",
            color = Color.White.copy(.42f), fontSize = 9.sp)
    }

    pending?.let { action ->
        val description = when (action) {
            is ApprovedAutomationAction.LaunchApp -> "Open " + (apps.firstOrNull { it.packageName == action.packageName }?.label ?: action.packageName)
            is ApprovedAutomationAction.TapText -> "Tap the visible control/text: “" + action.text + "”"
            is ApprovedAutomationAction.TypeText -> "Type this into the currently focused editable field: “" + action.text + "”"
            ApprovedAutomationAction.Back -> "Navigate Back in the currently active app"
        }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Approve this action?") },
            text = { Text(description) },
            confirmButton = {
                TextButton(onClick = {
                    val approved = pending
                    pending = null
                    if (!isAnubisAccessibilityEnabled(context) || !AnubisAccessibilityService.isConnected()) {
                        status = "ANUBIS Accessibility is not connected. Enable it in Android settings first."
                    } else {
                        status = if (approved != null && AnubisAccessibilityService.runApproved(approved))
                            "Approved action sent to Android." else "Action could not be completed. Check the active screen and try again."
                    }
                }) { Text("Approve") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AutomationTextField(value: String, onValue: (String) -> Unit, hint: String) {
    BasicTextField(value, onValue, modifier = Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(9.dp)).background(Color.White.copy(.08f)).padding(10.dp),
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 11.sp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, color = Color.White.copy(.38f), fontSize = 11.sp)
                inner()
            }
        })
}

private fun loadAutomationApps(context: Context): List<AutomationApp> =
    runCatching {
        context.packageManager.getInstalledApplications(0)
            .filter { context.packageManager.getLaunchIntentForPackage(it.packageName) != null }
            .map { AutomationApp(it.packageName, context.packageManager.getApplicationLabel(it).toString()) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

private fun isAnubisAccessibilityEnabled(context: Context): Boolean =
    runCatching {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == context.packageName &&
                it.resolveInfo.serviceInfo.name == AnubisAccessibilityService::class.java.name }
    }.getOrDefault(false)
