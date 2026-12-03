package com.jarvis.app

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Keeps the last notifications in memory, so Jarvis can tell you what messages came in.
// Nothing is saved to storage and nothing is sent anywhere until you ask Jarvis about them.
class JarvisNotificationService : NotificationListenerService() {

    class Entry(val app: String, val title: String, val text: String, val time: Long)

    companion object {
        private val recent = ArrayList<Entry>()
        @Volatile var connected = false

        @Synchronized
        private fun add(e: Entry) {
            // The same message can be posted again (updates): keep only the newest copy.
            recent.removeAll { it.app == e.app && it.title == e.title && it.text == e.text }
            recent.add(e)
            while (recent.size > 40) recent.removeAt(0)
        }

        // The latest notifications as text lines, newest first.
        @Synchronized
        fun summary(maxChars: Int): String {
            val f = SimpleDateFormat("HH:mm", Locale.ENGLISH)
            val sb = StringBuilder()
            for (e in recent.reversed()) {
                val line = e.app + " | " + e.title + " | " + e.text + " (" + f.format(Date(e.time)) + ")\n"
                if (sb.length + line.length > maxChars) break
                sb.append(line)
            }
            return sb.toString()
        }
    }

    private fun appName(pkg: String): String {
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg.substringAfterLast('.')
        }
    }

    private fun take(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val ex: Bundle = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        var text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        // Chat apps: the last few messages of the conversation.
        try {
            @Suppress("DEPRECATION")
            val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (msgs != null && msgs.isNotEmpty()) {
                val parts = ArrayList<String>()
                for (m in msgs.takeLast(4)) {
                    val b = m as? Bundle ?: continue
                    val t = b.getCharSequence("text")?.toString() ?: continue
                    parts.add(t)
                }
                if (parts.isNotEmpty()) text = parts.joinToString(" / ")
            }
        } catch (e: Exception) {
        }
        if (title.isBlank() && text.isBlank()) return
        add(Entry(appName(sbn.packageName), title.take(80), text.take(300), sbn.postTime))
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        try {
            for (s in activeNotifications) take(s)
        } catch (e: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        connected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) take(sbn)
    }
}

// Collects the text Jarvis is asked to read.
object Reader {

    fun notificationsOn(ctx: Context): Boolean {
        val s = android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: ""
        return s.contains(ctx.packageName)
    }

    fun notifications(): String = JarvisNotificationService.summary(3500)

    fun screen(ctx: Context): String {
        val svc = Access.await(ctx, 2000) ?: return ""
        if (!svc.canReadWindows()) return ""
        return svc.screenText(4000)
    }
}
