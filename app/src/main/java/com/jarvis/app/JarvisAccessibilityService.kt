package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// Lets Jarvis press Home and Back, lock the screen, take screenshots, and press "Send"
// in WhatsApp or Instagram after you confirmed a message.
// It ignores all screen events. It only looks at the screen of WhatsApp or Instagram
// for a few seconds after you say "yes" to a message, to find the message box and the Send button.
class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
    }

    // False if the service was switched on before this ability existed (turn it off and on once).
    fun canReadWindows(): Boolean {
        return try {
            (serviceInfo.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT) != 0
        } catch (e: Exception) {
            false
        }
    }

    // Waits for the chat of "pkg" to appear. If typeText is given, puts it in the message box.
    // Then presses Send. Gives up after 12 seconds.
    fun autoSend(pkg: String, typeText: String?) {
        Thread {
            val end = SystemClock.uptimeMillis() + 12000
            var typed = typeText == null
            while (SystemClock.uptimeMillis() < end) {
                try {
                    Thread.sleep(500)
                    val root = rootInActiveWindow ?: continue
                    if (root.packageName?.toString() != pkg) continue
                    if (!typed) {
                        val field = findEditable(root, 0)
                        if (field != null) {
                            val args = Bundle()
                            args.putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, typeText
                            )
                            typed = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                            Thread.sleep(500)
                        }
                        continue
                    }
                    val send = findSend(root, 0)
                    if (send != null) {
                        var n: AccessibilityNodeInfo? = send
                        var depth = 0
                        while (n != null && depth < 4) {
                            if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return@Thread
                            n = n.parent
                            depth++
                        }
                    }
                } catch (e: Exception) {
                }
            }
        }.start()
    }

    private fun findEditable(n: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (n == null || depth > 25) return null
        if (n.isEditable && n.className?.toString()?.contains("EditText") == true) return n
        for (i in 0 until n.childCount) {
            val r = findEditable(n.getChild(i), depth + 1)
            if (r != null) return r
        }
        return null
    }

    private fun findSend(n: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (n == null || depth > 25) return null
        val desc = n.contentDescription?.toString()?.trim()
        val text = n.text?.toString()?.trim()
        val id = n.viewIdResourceName ?: ""
        if (desc.equals("send", true) || text.equals("send", true) || id.endsWith(":id/send")) return n
        for (i in 0 until n.childCount) {
            val r = findSend(n.getChild(i), depth + 1)
            if (r != null) return r
        }
        return null
    }
}
