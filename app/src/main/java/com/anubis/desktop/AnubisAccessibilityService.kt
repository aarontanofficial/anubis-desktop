package com.anubis.desktop

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Local-only accessibility bridge. Android requires the device owner to enable this
 * service manually in system Settings. It never executes an action without an
 * explicit approval from Automation Center.
 */
class AnubisAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally do not collect or persist screen text/events.
    }

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun execute(action: ApprovedAutomationAction): Boolean {
        return when (action) {
            is ApprovedAutomationAction.LaunchApp -> {
                val launch = packageManager.getLaunchIntentForPackage(action.packageName) ?: return false
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                true
            }
            is ApprovedAutomationAction.TapText -> {
                val root = rootInActiveWindow ?: return false
                val nodes = root.findAccessibilityNodeInfosByText(action.text)
                val target = nodes.firstOrNull { it.isVisibleToUser && it.isClickable }
                    ?: nodes.firstOrNull { it.isVisibleToUser }
                    ?: return false
                val clickable = generateSequence(target) { it.parent }.firstOrNull { it.isClickable } ?: target
                clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            is ApprovedAutomationAction.TypeText -> {
                val root = rootInActiveWindow ?: return false
                val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
                if (!focused.isEditable) return false
                val args = android.os.Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
                }
                focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
            ApprovedAutomationAction.Back -> performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    companion object {
        @Volatile private var instance: AnubisAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun runApproved(action: ApprovedAutomationAction): Boolean =
            instance?.execute(action) ?: false
    }
}

sealed class ApprovedAutomationAction {
    data class LaunchApp(val packageName: String) : ApprovedAutomationAction()
    data class TapText(val text: String) : ApprovedAutomationAction()
    data class TypeText(val text: String) : ApprovedAutomationAction()
    data object Back : ApprovedAutomationAction()
}
