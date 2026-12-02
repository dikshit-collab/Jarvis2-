package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

// Lets the commands hide whatever Jarvis screen is showing (the overlay or the app),
// so a screenshot does not catch Jarvis itself.
object OverlayHub {
    @Volatile
    var hide: (() -> Unit)? = null

    // While Jarvis taps on the screen, his own card must not catch the taps.
    @Volatile
    var passThrough: ((Boolean) -> Unit)? = null
}

// Home, back, recents, lock, screenshot and the notification shade.
object SystemActions {

    private fun needAccessibility(a: CmdEnv): String {
        try {
            a.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: Exception) {
        }
        return "Turn on Jarvis in Accessibility settings, then ask me again"
    }

    // Switches the phone off or restarts it, through the power menu.
    fun power(a: CmdEnv, restart: Boolean): String? {
        val svc = JarvisAccessibilityService.instance ?: return needAccessibility(a)
        return if (svc.powerMenu(restart)) null else "I could not use the power menu on this phone"
    }

    fun run(a: CmdEnv, what: String): String? {
        val w = what.trim().lowercase().replace(" ", "_")

        // Going home needs no permission.
        if (w == "home" || w == "home_screen") {
            val i = Intent(Intent.ACTION_MAIN)
            i.addCategory(Intent.CATEGORY_HOME)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                a.launch(i)
                null
            } catch (e: Exception) {
                val svc = JarvisAccessibilityService.instance ?: return needAccessibility(a)
                if (svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) null else "Could not go home"
            }
        }

        val code = when (w) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "recents", "recent_apps" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "power_menu", "power" -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            "lock", "lock_screen" -> {
                if (Build.VERSION.SDK_INT < 28) return "Locking the phone needs Android 9 or newer"
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            }
            "screenshot" -> {
                if (Build.VERSION.SDK_INT < 28) return "Screenshots need Android 9 or newer"
                AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            }
            else -> return "I do not know how to do \"$what\""
        }

        val svc = JarvisAccessibilityService.instance ?: return needAccessibility(a)

        if (w == "screenshot") {
            // Hide Jarvis first, so he is not in the picture.
            OverlayHub.hide?.invoke()
            Handler(Looper.getMainLooper()).postDelayed({ svc.performGlobalAction(code) }, 900)
            return null
        }
        return if (svc.performGlobalAction(code)) null else "Android did not allow that"
    }
}
