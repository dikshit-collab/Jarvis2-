package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// Lets Jarvis press Home and Back, lock the screen, take screenshots, press "Send" after
// you confirmed a message, and do tasks on the screen (tap, type, scroll) or read it when you ask.
// It ignores all screen events. It only looks at the screen when you gave Jarvis a task.
class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
    }

    // When you unlock the phone, scheduled tasks that were waiting for it are done.
    // This service stays alive in the background, so it can listen for the unlock.
    private var unlockReceiver: BroadcastReceiver? = null

    private fun listenForUnlock() {
        if (unlockReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                Handler(Looper.getMainLooper()).postDelayed({
                    ScheduleRunner.runDue(applicationContext)
                }, 1500)
            }
        }
        try {
            registerReceiver(r, IntentFilter(Intent.ACTION_USER_PRESENT))
            unlockReceiver = r
        } catch (e: Exception) {
        }
    }

    private fun stopListeningForUnlock() {
        try {
            unlockReceiver?.let { unregisterReceiver(it) }
        } catch (e: Exception) {
        }
        unlockReceiver = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        listenForUnlock()
        // Anything that came due while Jarvis was not connected.
        Handler(Looper.getMainLooper()).postDelayed({ ScheduleRunner.runDue(applicationContext) }, 3000)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        stopListeningForUnlock()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        stopListeningForUnlock()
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
    // retryIntent: if the app has not appeared after a few seconds (Android blocked the first
    // start), Jarvis opens it once more from here.
    fun autoSend(pkg: String, typeText: String?, retryIntent: Intent? = null) {
        Thread {
            val begin = SystemClock.uptimeMillis()
            val end = begin + 20000
            var typed = typeText == null
            var retried = false
            while (SystemClock.uptimeMillis() < end) {
                try {
                    Thread.sleep(500)
                    val root = rootInActiveWindow
                    if (root == null || root.packageName?.toString() != pkg) {
                        if (!retried && retryIntent != null && SystemClock.uptimeMillis() - begin > 3500) {
                            retried = true
                            try {
                                retryIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                startActivity(retryIntent)
                            } catch (e: Exception) {
                            }
                        }
                        continue
                    }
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

    // ---------- Seeing and using the screen (only when you ask Jarvis for a task) ----------

    class UiItem(
        val id: Int,
        val kind: Char,          // B button, I input, S scrollable, T text
        val label: String,
        val state: String,
        val node: AccessibilityNodeInfo,
        val cx: Int,
        val cy: Int
    )

    class Snapshot(val pkg: String, val items: List<UiItem>) {
        fun byId(id: Int): UiItem? = items.firstOrNull { it.id == id }
        fun byLabel(label: String): UiItem? = items.firstOrNull { it.label.equals(label, true) }
        fun asText(): String = items.joinToString("\n") {
            it.id.toString() + "|" + it.kind + "|" + it.label + (if (it.state.isNotEmpty()) "|" + it.state else "")
        }
    }

    private fun childText(n: AccessibilityNodeInfo?, depth: Int): String {
        if (n == null || depth > 3) return ""
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val t = c.text?.toString() ?: c.contentDescription?.toString() ?: ""
            if (t.isNotBlank() && !c.isPassword) return t
            val deeper = childText(c, depth + 1)
            if (deeper.isNotBlank()) return deeper
        }
        return ""
    }

    // A short list of what is on the screen right now: id, kind, label, state.
    // Everything on the screen is collected first (top to bottom). Only if there is too much,
    // plain text is dropped before buttons, so the buttons at the bottom are never cut off.
    fun snapshot(maxItems: Int = 80): Snapshot {
        val root = rootInActiveWindow ?: return Snapshot("", emptyList())
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val raw = ArrayList<UiItem>()
        val seen = HashSet<String>()
        var visited = 0

        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || visited > 1800) return
            visited++
            val r = Rect()
            n.getBoundsInScreen(r)
            // Judged by position, not by isVisibleToUser: other windows (like Jarvis's own card)
            // can make Android report the bottom of the screen as "not visible".
            val onScreen = r.width() > 0 && r.height() > 0 && r.right > 0 && r.bottom > 0 &&
                r.left < screenW && r.top < screenH
            if (onScreen) {
                val kind = when {
                    n.isEditable -> 'I'
                    n.isClickable || n.isCheckable -> 'B'
                    n.isScrollable -> 'S'
                    else -> 'T'
                }
                var label = if (n.isPassword) "(password field)" else
                    (n.text?.toString() ?: n.contentDescription?.toString() ?: n.hintText?.toString() ?: "")
                if (label.isBlank() && kind == 'B') label = childText(n, 0)
                if (label.isBlank()) {
                    label = (n.viewIdResourceName ?: "").substringAfter(":id/", "")
                }
                label = label.replace('\n', ' ').trim().take(60)
                val add = when (kind) {
                    'I', 'B' -> label.isNotEmpty()
                    'S' -> true
                    else -> label.isNotEmpty() && !seen.contains(label)
                }
                if (add) {
                    seen.add(label)
                    var state = ""
                    if (n.isCheckable) state = if (n.isChecked) "on" else "off"
                    if (n.isSelected) state = (state + " selected").trim()
                    if (n.isFocused) state = (state + " focused").trim()
                    val zone = when {
                        r.centerY() > screenH * 0.85f -> "bottom"
                        r.centerY() < screenH * 0.12f -> "top"
                        else -> ""
                    }
                    if (zone.isNotEmpty()) state = (state + " " + zone).trim()
                    raw.add(UiItem(0, kind, label, state, n, r.centerX().coerceIn(1, screenW - 1), r.centerY().coerceIn(1, screenH - 1)))
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)

        var kept: List<UiItem> = raw
        if (raw.size > maxItems) {
            // Too many: keep every button, input and scroll area, and fill the rest with text.
            val keepIdx = HashSet<Int>()
            for ((i, it) in raw.withIndex()) if (it.kind != 'T') keepIdx.add(i)
            var room = maxItems - keepIdx.size
            for ((i, it) in raw.withIndex()) {
                if (room <= 0) break
                if (it.kind == 'T') {
                    keepIdx.add(i)
                    room--
                }
            }
            kept = raw.filterIndexed { i, _ -> i in keepIdx }.take(maxItems + 40)
        }
        val items = kept.mapIndexed { i, it -> UiItem(i + 1, it.kind, it.label, it.state, it.node, it.cx, it.cy) }
        return Snapshot(root.packageName?.toString() ?: "", items)
    }

    // All the text on the screen, for "read my screen". If it is too long, the start and the
    // end are both kept, so the bottom of the screen is not lost.
    fun screenText(maxChars: Int): String {
        val root = rootInActiveWindow ?: return ""
        val dm = resources.displayMetrics
        val lines = ArrayList<String>()
        var last = ""
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || visited > 2500) return
            visited++
            val r = Rect()
            n.getBoundsInScreen(r)
            val onScreen = r.width() > 0 && r.height() > 0 && r.right > 0 && r.bottom > 0 &&
                r.left < dm.widthPixels && r.top < dm.heightPixels
            if (onScreen && !n.isPassword) {
                val t = (n.text?.toString() ?: n.contentDescription?.toString() ?: "").replace('\n', ' ').trim()
                if (t.isNotEmpty() && t != last) {
                    lines.add(t)
                    last = t
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        val all = lines.joinToString("\n")
        if (all.length <= maxChars) return all
        val head = all.take(maxChars * 6 / 10)
        val tail = all.takeLast(maxChars * 4 / 10)
        return head + "\n...\n" + tail
    }

    fun tap(x: Int, y: Int): Boolean {
        val p = Path()
        p.moveTo(x.toFloat(), y.toFloat())
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build()
        return dispatchGesture(g, null, null)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val p = Path()
        p.moveTo(x1, y1)
        p.lineTo(x2, y2)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build()
        return dispatchGesture(g, null, null)
    }

    // Taps an item: its own click, a clickable parent, or a tap at its position.
    fun clickItem(item: UiItem): Boolean {
        var n: AccessibilityNodeInfo? = item.node
        var d = 0
        while (n != null && d < 5) {
            if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            n = n.parent
            d++
        }
        return tap(item.cx, item.cy)
    }

    fun typeInto(item: UiItem, text: String): Boolean {
        if (item.node.isPassword) return false
        item.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        item.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return item.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    // The keyboard's Enter / Search key (Android 11 and newer).
    fun pressEnter(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    private fun findScrollable(n: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (n == null || depth > 25) return null
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = findScrollable(n.getChild(i), depth + 1)
            if (r != null) return r
        }
        return null
    }

    fun scroll(down: Boolean): Boolean {
        val root = rootInActiveWindow
        val target = findScrollable(root, 0)
        if (target != null) {
            val act = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (target.performAction(act)) return true
        }
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val top = dm.heightPixels * 0.3f
        val bottom = dm.heightPixels * 0.7f
        return if (down) swipe(x, bottom, x, top) else swipe(x, top, x, bottom)
    }

    fun global(action: Int): Boolean = performGlobalAction(action)

    // ---------- Power menu: switch off or restart ----------

    private fun allRoots(): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        try {
            for (w in windows) {
                val r = w.root
                if (r != null) out.add(r)
            }
        } catch (e: Exception) {
        }
        val a = rootInActiveWindow
        if (a != null) out.add(a)
        return out
    }

    private fun findByWords(n: AccessibilityNodeInfo?, words: List<String>, depth: Int): AccessibilityNodeInfo? {
        if (n == null || depth > 30) return null
        val t = (n.text?.toString() ?: n.contentDescription?.toString() ?: "").lowercase().trim()
        if (t.isNotEmpty() && t.length < 30 && words.any { t == it || t.startsWith(it) }) return n
        for (i in 0 until n.childCount) {
            val r = findByWords(n.getChild(i), words, depth + 1)
            if (r != null) return r
        }
        return null
    }

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        var c: AccessibilityNodeInfo? = n
        var d = 0
        while (c != null && d < 5) {
            if (c.isClickable && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            c = c.parent
            d++
        }
        val r = Rect()
        n.getBoundsInScreen(r)
        return tap(r.centerX(), r.centerY())
    }

    // Opens the power menu and taps "Power off" or "Restart". Takes a few seconds.
    fun powerMenu(restart: Boolean): Boolean {
        if (!performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)) return false
        val words = if (restart) listOf("restart", "reboot") else listOf("power off", "shut down", "switch off", "turn off")
        var clicked = false
        for (attempt in 0 until 12) {
            Thread.sleep(500)
            for (root in allRoots()) {
                val n = findByWords(root, words, 0)
                if (n != null && clickNode(n)) {
                    clicked = true
                    break
                }
            }
            if (clicked) break
        }
        if (!clicked) return false
        // Some phones ask once more ("Power off" / "Restart").
        Thread.sleep(1500)
        for (root in allRoots()) {
            val n = findByWords(root, words, 0)
            if (n != null) {
                clickNode(n)
                break
            }
        }
        return true
    }
}
