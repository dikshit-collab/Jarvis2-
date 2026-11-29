package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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

        val isDefault = isDefaultAssistant()
        addRow("DEFAULT ASSISTANT", if (isDefault) "JARVIS \u2713" else "NOT SET") {
            openAssistantSettings()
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
