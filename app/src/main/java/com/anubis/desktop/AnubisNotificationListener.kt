package com.anubis.desktop

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

class AnubisNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val status = sbn ?: return
        if (status.packageName == packageName) return
        val extras = status.notification.extras
        val title = extras.getCharSequence("android.title")?.toString()?.take(180).orEmpty()
        val body = (extras.getCharSequence("android.bigText") ?: extras.getCharSequence("android.text"))
            ?.toString()?.take(700).orEmpty()
        if (title.isBlank() && body.isBlank()) return

        val prefs = getSharedPreferences("anubis_workspace", MODE_PRIVATE)
        synchronized(AnubisNotificationListener::class.java) {
            val existing = runCatching { JSONArray(prefs.getString("notification_inbox", "[]") ?: "[]") }
                .getOrDefault(JSONArray())
            val next = JSONArray()
            next.put(JSONObject()
                .put("title", title.ifBlank { status.packageName.substringAfterLast('.') })
                .put("body", body)
                .put("source", status.packageName)
                .put("time", status.postTime))
            for (i in 0 until existing.length()) {
                if (next.length() >= 40) break
                val item = existing.optJSONObject(i) ?: continue
                next.put(item)
            }
            prefs.edit().putString("notification_inbox", next.toString()).apply()
        }
    }
}
