package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// All of Jarvis's options live here.
class SettingsActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private lateinit var list: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("jarvis", MODE_PRIVATE)

    private fun getKeys(): List<String> {
        val saved = prefs().getString("keys", null) ?: prefs().getString("key", "") ?: ""
        return saved.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#020B14")
        window.navigationBarColor = Color.parseColor("#020B14")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#020B14"))
        root.setPadding(dp(20), dp(40), dp(20), dp(20))

        val title = TextView(this)
        title.text = "SETTINGS"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        title.setPadding(0, 0, 0, dp(16))
        root.addView(title)

        val scroll = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        buildRows()
        if (intent?.getBooleanExtra("open_keys", false) == true) {
            intent.removeExtra("open_keys")
            askKeys()
        }
    }

    override fun onResume() {
        super.onResume()
        buildRows()
    }

    private fun buildRows() {
        list.removeAllViews()

        val voice = prefs().getBoolean("voice", true)
        addRow("VOICE", if (voice) "ON" else "OFF") {
            prefs().edit().putBoolean("voice", !voice).apply()
            buildRows()
        }

        addRow("VOICE SELECTION", Voices.label(this)) {
            startActivity(Intent(this, VoiceActivity::class.java))
        }

        val greeting = prefs().getBoolean("greeting", true)
        addRow("GREETING (\"HI BOSS\")", if (greeting) "ON" else "OFF") {
            prefs().edit().putBoolean("greeting", !greeting).apply()
            buildRows()
        }

        val profile = Memory.getProfile(this)
        addRow("ABOUT ME", if (profile.isBlank()) "EMPTY" else "SAVED") { askProfile() }

        val noteCount = Memory.notes(this).size
        addRow("MEMORY", if (noteCount == 0) "EMPTY" else "$noteCount NOTES") {
            startActivity(Intent(this, MemoryActivity::class.java))
        }

        val learn = prefs().getBoolean("autolearn", true)
        addRow("AUTO-LEARNING", if (learn) "ON" else "OFF") {
            prefs().edit().putBoolean("autolearn", !learn).apply()
            buildRows()
        }

        val wake = prefs().getBoolean("wakeword", false)
        addRow("WAKE WORD (\"HEY JARVIS\")", if (wake) "ON" else "OFF") { toggleWake(!wake) }

        val hey = prefs().getBoolean("wake_hey", true)
        addRow("ALSO ACCEPT \"HEY JARVIS\"", if (hey) "ON" else "OFF") {
            prefs().edit().putBoolean("wake_hey", !hey).apply()
            buildRows()
        }

        val level = prefs().getInt("wake_level", 1).coerceIn(0, 2)
        addRow("WAKE WORD SENSITIVITY", listOf("STRICT", "NORMAL", "RELAXED")[level]) {
            val next = (level + 1) % 3
            prefs().edit().putInt("wake_level", next).apply()
            val tip = when (next) {
                0 -> "STRICT: fewest false wake-ups. Say only \"Hey Jarvis\" clearly."
                1 -> "NORMAL: a balance. Works even inside a longer sentence."
                else -> "RELAXED: wakes most easily, but may react to other words."
            }
            Toast.makeText(this, tip, Toast.LENGTH_LONG).show()
            buildRows()
        }

        val overlayOk = Settings.canDrawOverlays(this)
        addRow("DISPLAY OVER OTHER APPS", if (overlayOk) "ALLOWED" else "NOT ALLOWED") { openOverlaySettings() }

        val notifOn = Reader.notificationsOn(this)
        addRow("NOTIFICATION ACCESS (READ MESSAGES)", if (notifOn) "ON" else "OFF") {
            AlertDialog.Builder(this)
                .setTitle("Notification access")
                .setMessage("This lets Jarvis read your notifications when you ask, for example \"what was the message from Rahul?\". Notifications stay in memory only. They are sent to Groq only when you ask Jarvis about them.\n\nIf the switch is greyed out, go to the phone's Settings, Apps, Jarvis, tap the three dots at the top right and choose \"Allow restricted settings\", then try again.")
                .setPositiveButton("Open settings") { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (e: Exception) {
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }

        addRow("ACCESSIBILITY (SCREEN CONTROL)", Access.label(this)) { showAccessibilityHelp() }

        addRow("SYSTEM CHECK", "TAP") { showSystemCheck() }

        addRow("BACKGROUND PERMISSIONS", "TAP") { showBackgroundHelp() }

        val canWrite = PhoneControl.canWriteSettings(this)
        addRow("MODIFY SYSTEM SETTINGS", if (canWrite) "ALLOWED" else "NOT ALLOWED") {
            Toast.makeText(this, "Needed for brightness and auto-rotate", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
            }
        }

        val dndOk = PhoneControl.hasDndAccess(this)
        addRow("DO NOT DISTURB ACCESS", if (dndOk) "ALLOWED" else "NOT ALLOWED") {
            Toast.makeText(this, "Needed for silent mode and Do Not Disturb", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            } catch (e: Exception) {
            }
        }

        val isDefault = isDefaultAssistant()
        addRow("DEFAULT ASSISTANT", if (isDefault) "JARVIS \u2713" else "NOT SET") {
            openAssistantSettings()
        }

        addRow("ACADEMY (LEARN ROCKETS)", "OPEN") {
            startActivity(Intent(this, AcademyActivity::class.java))
        }

        val tutor = prefs().getBoolean("tutor", true)
        addRow("TUTOR MODE", if (tutor) "ON" else "OFF") {
            prefs().edit().putBoolean("tutor", !tutor).apply()
            Toast.makeText(
                this,
                if (!tutor) "Jarvis teaches like a tutor once the student's name is saved in the Academy" else "Tutor mode off",
                Toast.LENGTH_LONG
            ).show()
            buildRows()
        }

        addRow("SANDBOX (CODE AND FILES)", "OPEN") {
            startActivity(Intent(this, SandboxActivity::class.java))
        }

        addRow("SKILLS (FOR SANDBOX)", "OPEN") {
            startActivity(Intent(this, SandboxActivity::class.java).putExtra("tab", "skills"))
        }

        addRow("DESIGN LAB (ROCKETS)", "OPEN") {
            startActivity(Intent(this, RocketActivity::class.java))
        }

        val waitingCount = Schedules.all(this).count { it.status == "waiting" || it.status == "due" }
        addRow("SCHEDULES", if (waitingCount == 0) "NONE" else "$waitingCount UPCOMING") {
            startActivity(Intent(this, SchedulesActivity::class.java))
        }

        val instaCount = InstagramNames.all(this).size
        addRow("INSTAGRAM USERNAMES", if (instaCount == 0) "NONE" else "$instaCount SAVED") {
            startActivity(Intent(this, InstagramActivity::class.java))
        }

        val customGreetings = Greetings.custom(this).size
        addRow("GREETING MESSAGES", if (customGreetings == 0) "DEFAULT" else "$customGreetings CUSTOM") {
            startActivity(Intent(this, GreetingsActivity::class.java))
        }

        val n = getKeys().size
        addRow("API KEYS", if (n == 0) "NOT SET" else "$n SAVED") { askKeys() }

        val nicks = Nicknames.all(this).size
        addRow("CONTACT NICKNAMES", if (nicks == 0) "NONE" else "$nicks SAVED") {
            startActivity(Intent(this, NicknamesActivity::class.java))
        }
    }

    private fun addRow(label: String, value: String, onClick: () -> Unit) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(4), dp(18), dp(4), dp(18))

        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.WHITE)
        l.textSize = 14f
        l.typeface = Typeface.MONOSPACE
        row.addView(l, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val v = TextView(this)
        v.text = value
        v.setTextColor(cyan)
        v.textSize = 13f
        v.typeface = Typeface.MONOSPACE
        row.addView(v)

        row.setOnClickListener { onClick() }
        list.addView(row)

        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#2200E5FF"))
        list.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
    }

    // Is Jarvis the phone's digital assistant right now?
    private fun isDefaultAssistant(): Boolean {
        return try {
            val a = Settings.Secure.getString(contentResolver, "assistant") ?: ""
            a.startsWith("$packageName/")
        } catch (e: Exception) {
            false
        }
    }

    // Opens the phone's "Digital assistant app" screen, so Jarvis can be picked there.
    private fun openAssistantSettings() {
        Toast.makeText(this, "Choose Jarvis as the Digital assistant app", Toast.LENGTH_LONG).show()
        val tries = listOf(
            Settings.ACTION_VOICE_INPUT_SETTINGS,
            Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            Settings.ACTION_SETTINGS
        )
        for (action in tries) {
            try {
                startActivity(Intent(action))
                return
            } catch (e: Exception) {
            }
        }
    }

    // The user writes who they are, so Jarvis knows them from the first word.
    private fun askProfile() {
        val input = EditText(this)
        input.filters = arrayOf(InputFilter.LengthFilter(600))
        input.hint = "Name, work or studies, interests, family, how you like answers..."
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.setMinLines(5)
        input.gravity = Gravity.TOP
        input.setText(Memory.getProfile(this))
        AlertDialog.Builder(this)
            .setTitle("About me")
            .setMessage("Saved on your phone. A short version is sent to Groq with each question. Do not write passwords or ID numbers.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                Memory.setProfile(this, input.text.toString())
                buildRows()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Wake word ----------

    private fun toggleWake(on: Boolean) {
        if (!on) {
            prefs().edit().putBoolean("wakeword", false).apply()
            WakeWordService.stop(this)
            buildRows()
            return
        }
        val need = ArrayList<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (need.isNotEmpty()) {
            requestPermissions(need.toTypedArray(), 20)
            return
        }
        enableWake()
    }

    private fun enableWake() {
        prefs().edit().putBoolean("wakeword", true).apply()
        WakeWordService.start(this)
        val msg = StringBuilder()
        msg.append("Jarvis will listen in the background. A small notification stays on while it does.\n\n")
        msg.append("- Say \"Jarvis alive\" (or \"Hi Jarvis alive\") for one command.\n")
        msg.append("- Say \"Jarvis alive back\" and he keeps listening for your next command. Say goodbye or stay quiet to end it.\n")
        msg.append("- The first time, it downloads a 40 MB voice model, so keep internet on.\n")
        if (!Settings.canDrawOverlays(this)) {
            msg.append("- Allow DISPLAY OVER OTHER APPS (option here) so the wake word can show Jarvis on top of other apps.\n")
        }
        msg.append("- It pauses by itself when the phone is locked, during calls, and while another app uses the microphone.\n")
        msg.append("- It uses some battery. For best results set Jarvis to \"Unrestricted\" in the phone's battery settings.\n")
        msg.append("- After restarting the phone, open Jarvis once to start it again.")
        AlertDialog.Builder(this)
            .setTitle("Wake word is on")
            .setMessage(msg.toString())
            .setPositiveButton("OK", null)
            .show()
        buildRows()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == 20) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                enableWake()
            } else {
                Toast.makeText(this, "The wake word needs the microphone permission", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun tryOpen(vararg intents: Intent) {
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (e: Exception) {
            }
        }
    }

    private fun appInfoIntent() =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))

    // Opens the page where Xiaomi phones keep "Autostart", "pop-up windows" and similar switches.
    private fun showBackgroundHelp() {
        val msg = "Phones from Xiaomi, Redmi and POCO (and some others) stop apps in the background. " +
            "That can disconnect Jarvis's Accessibility, hide scheduled tasks and block the wake word. Please set all of these for Jarvis:\n\n" +
            "1. Autostart: ON\n" +
            "2. Battery saver: No restrictions\n" +
            "3. Display pop-up windows while running in the background: Allow\n" +
            "4. Lock Jarvis in the recent apps list (long-press its card, tap the lock)\n\n" +
            "Then turn Accessibility off and on once."
        AlertDialog.Builder(this)
            .setTitle("Background permissions")
            .setMessage(msg)
            .setPositiveButton("Permissions") { _, _ ->
                val miui = Intent("miui.intent.action.APP_PERM_EDITOR")
                miui.setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                miui.putExtra("extra_pkgname", packageName)
                tryOpen(miui, appInfoIntent())
            }
            .setNeutralButton("Autostart") { _, _ ->
                val auto = Intent()
                auto.setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
                tryOpen(auto, appInfoIntent())
            }
            .setNegativeButton("Battery") { _, _ ->
                tryOpen(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appInfoIntent())
            }
            .show()
    }

    // A list of what works and what does not, to see what is wrong.
    private fun showSystemCheck() {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val sb = StringBuilder()
        fun line(name: String, ok: Boolean) {
            sb.append(if (ok) "\u2713  " else "\u2717  ").append(name).append("\n")
        }
        line("Accessibility turned on", Access.enabledInSystem(this))
        line("Accessibility connected", Access.connected())
        line("Notification access turned on", Reader.notificationsOn(this))
        line("Notification access connected", JarvisNotificationService.connected)
        line("Display over other apps", Settings.canDrawOverlays(this))
        line("Exact alarms", Schedules.canExact(this))
        line("No battery limits", pm.isIgnoringBatteryOptimizations(packageName))
        line("Default assistant", isDefaultAssistant())
        line("Microphone", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        line("Contacts", checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
        line("Wake word running", WakeWordService.running)
        sb.append("\nA cross means that feature may not work. \"Connected\" lines show whether Android has really started Jarvis's service. ")
        sb.append("If something is turned on but not connected, use BACKGROUND PERMISSIONS and then switch it off and on.")
        AlertDialog.Builder(this)
            .setTitle("System check")
            .setMessage(sb.toString())
            .setPositiveButton("Close", null)
            .setNeutralButton("Fix background") { _, _ -> showBackgroundHelp() }
            .show()
    }

    private fun showAccessibilityHelp() {
        val msg = "Status: " + Access.label(this) + "\n\n" +
            (if (Access.enabledInSystem(this) && !Access.connected())
                "Accessibility is switched on, but Android has not started Jarvis's service. Switch it off and on again. If that does not help, use BACKGROUND PERMISSIONS (Autostart and no battery limits), then switch it off and on.\n\n" else "") +
            "This lets Jarvis use your phone when you ask: tap, type and scroll to finish a task, read what is on your screen, lock the phone, take screenshots, open the power menu, and press Send after you say yes to a message.\n\n" +
            "Jarvis does not watch your screen on his own. Only when you give him a task or ask him to read the screen, the text on the screen is sent to Groq so the AI can decide what to do. Never use this on screens with private information you do not want shared. Jarvis never types passwords and asks you before tapping things that look like payments or deleting.\n\n" +
            "If you turned this on before, switch Jarvis off and on again once so the new ability starts.\n\n" +
            "1. Tap \"Open settings\", find Jarvis and switch it on.\n\n" +
            "If the switch is greyed out or says \"restricted setting\" (common for apps installed outside the Play Store): " +
            "go to your phone's Settings, Apps, Jarvis, tap the three dots at the top right, and choose \"Allow restricted settings\". Then try again."
        AlertDialog.Builder(this)
            .setTitle("Accessibility")
            .setMessage(msg)
            .setPositiveButton("Open settings") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openOverlaySettings() {
        Toast.makeText(this, "Allow Jarvis to display over other apps", Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
            }
        }
    }

    private fun askKeys() {
        val input = EditText(this)
        input.hint = "gsk_...\ngsk_..."
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.setMinLines(4)
        input.gravity = Gravity.TOP
        input.setText(getKeys().joinToString("\n"))
        AlertDialog.Builder(this)
            .setTitle("Groq API keys")
            .setMessage("One key per line. Use keys from different Groq accounts. Get them at console.groq.com")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                prefs().edit()
                    .putString("keys", input.text.toString())
                    .putInt("idx", 0)
                    .apply()
                Toast.makeText(this, "${getKeys().size} key(s) saved", Toast.LENGTH_SHORT).show()
                buildRows()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
