package com.jarvis.app

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings

// Tells apart "Accessibility is off" from "Accessibility is on, but Jarvis is not connected yet".
// The second case happens on phones that stop apps in the background (Xiaomi, for example).
object Access {

    fun enabledInSystem(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return s.split(':').any { it.startsWith(ctx.packageName + "/") }
    }

    fun connected(): Boolean = JarvisAccessibilityService.instance != null

    // The service, if it is connected. When it was just switched on, waits a moment for it.
    // (Never waits on the main thread: the connection arrives on that thread.)
    fun await(ctx: Context, ms: Long): JarvisAccessibilityService? {
        var svc = JarvisAccessibilityService.instance
        if (svc != null || !enabledInSystem(ctx)) return svc
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val end = SystemClock.uptimeMillis() + ms
        while (svc == null && SystemClock.uptimeMillis() < end) {
            Thread.sleep(150)
            svc = JarvisAccessibilityService.instance
        }
        return svc
    }

    fun label(ctx: Context): String = when {
        connected() -> "CONNECTED"
        enabledInSystem(ctx) -> "ON, NOT CONNECTED"
        else -> "OFF"
    }

    // What to tell the user when the service is missing.
    fun explain(ctx: Context): String {
        return if (!enabledInSystem(ctx)) {
            "Turn on Jarvis in Accessibility settings, then ask me again."
        } else {
            "Accessibility is on, but Jarvis is not connected. Turn it off and on again. " +
                "On Xiaomi phones also allow Autostart and no battery limits for Jarvis, in Settings, Background permissions."
        }
    }
}
