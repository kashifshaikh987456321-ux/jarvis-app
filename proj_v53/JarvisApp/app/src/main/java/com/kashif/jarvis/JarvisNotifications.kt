package com.kashif.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

class JarvisNotifications : NotificationListenerService() {
    companion object {
        val items = CopyOnWriteArrayList<String>()
        @Volatile var connected = false
        fun text(): String =
            if (!connected) "NOTIFICATION_ACCESS_OFF"
            else if (items.isEmpty()) "Koi naya notification nahi"
            else items.takeLast(25).joinToString("\n")
    }

    override fun onListenerConnected() {
        connected = true
        try { activeNotifications?.forEach { add(it) } } catch (e: Exception) {}
    }

    override fun onListenerDisconnected() { connected = false }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { if (sbn != null) add(sbn) }

    private fun add(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val e = n.extras
        val title = e.getCharSequence("android.title")?.toString() ?: ""
        val body = e.getCharSequence("android.text")?.toString() ?: ""
        if (title.isBlank() && body.isBlank()) return
        val app = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (x: Exception) { sbn.packageName }
        items.add("$app | $title | ${body.take(140)}")
        while (items.size > 40) items.removeAt(0)
    }
}
