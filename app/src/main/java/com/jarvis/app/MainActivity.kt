package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class KeyException(msg: String) : Exception(msg)

// The full app screen. The real work happens in JarvisEngine.
class MainActivity : Activity(), JarvisUi {

    private lateinit var orb: JarvisOrb
    private lateinit var status: TextView
    private lateinit var result: TextView
    private lateinit var voiceBtn: TextView
    private lateinit var engine: JarvisEngine
    private val cyan = Color.parseColor("#00E5FF")

    // JarvisUi
    override fun orb(state: Int) {
        orb.state = state
    }

    override fun status(text: String) {
        status.text = text
    }

    override fun result(text: String) {
        result.text = text
    }

    override fun idle() {
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("jarvis", MODE_PRIVATE)

    private fun voiceOn() = engine.voiceOn()
    private fun getKeys() = engine.getKeys()

    private fun makeButton(label: String): TextView {
        val b = TextView(this)
        b.text = label
        b.setTextColor(cyan)
        b.textSize = 12f
        b.typeface = Typeface.MONOSPACE
        b.gravity = Gravity.CENTER
        b.setPadding(dp(10), dp(14), dp(10), dp(14))
        return b
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = JarvisEngine(
            this, this,
            { i -> startActivity(i) },
            { p -> requestPermissions(p, 2) }
        )
        volumeControlStream = AudioManager.STREAM_MUSIC
        window.statusBarColor = Color.parseColor("#020B14")
        window.navigationBarColor = Color.parseColor("#020B14")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#020B14"))
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(dp(20), dp(40), dp(20), dp(20))

        val title = TextView(this)
        title.text = "J.A.R.V.I.S"
        title.setTextColor(cyan)
        title.textSize = 26f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        status = TextView(this)
        status.text = "TAP THE CORE TO SPEAK"
        status.setTextColor(Color.parseColor("#4DB6C4"))
        status.textSize = 12f
        status.typeface = Typeface.MONOSPACE
        status.letterSpacing = 0.15f
        status.gravity = Gravity.CENTER
        status.setPadding(0, dp(8), 0, 0)
        root.addView(status)

        orb = JarvisOrb(this)
        root.addView(orb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val scroll = ScrollView(this)
        result = TextView(this)
        result.setTextColor(Color.WHITE)
        result.textSize = 16f
        result.typeface = Typeface.MONOSPACE
        result.gravity = Gravity.CENTER
        scroll.addView(result)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)))

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER

        voiceBtn = makeButton(if (voiceOn()) "[ VOICE: ON ]" else "[ VOICE: OFF ]")
        voiceBtn.setOnClickListener {
            val now = !voiceOn()
            prefs().edit().putBoolean("voice", now).apply()
            voiceBtn.text = if (now) "[ VOICE: ON ]" else "[ VOICE: OFF ]"
            if (!now) {
                stopSpeaking()
            }
        }
        bottom.addView(voiceBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val keyBtn = makeButton("[ SET API KEYS ]")
        keyBtn.setOnClickListener { askKey() }
        bottom.addView(keyBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        root.addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        orb.setOnClickListener { toggle() }
        setContentView(root)

        // The overlay asks the app to show a permission dialog (it cannot do that itself).
        val ask = intent?.getStringArrayExtra("ask_perms")
        if (ask != null) {
            intent.removeExtra("ask_perms")
            requestPermissions(ask, 3)
        }


        orb.post {
            if (ask == null && savedInstanceState == null && getKeys().isNotEmpty()) {
                engine.greet(false)
            }
        }
    }

    private fun toggle() {
        if (getKeys().isEmpty()) {
            askKey()
            return
        }
        if (!engine.hasMic()) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        engine.toggle()
    }

    private fun stopSpeaking() {
        engine.stopSpeaking()
    }

    override fun onNewIntent(newIntent: Intent?) {
        super.onNewIntent(newIntent)
        if (newIntent != null) {
            setIntent(newIntent)
            val ask = newIntent.getStringArrayExtra("ask_perms")
            if (ask != null) {
                newIntent.removeExtra("ask_perms")
                requestPermissions(ask, 3)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        engine.stopAll()
    }

    private fun askKey() {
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
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == 1) {
            if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) {
                status.text = "MIC READY. TAP THE CORE"
            } else {
                status.text = "MIC PERMISSION DENIED"
            }
        } else {
            status.text = "PERMISSION SAVED. DO THE GESTURE AGAIN"
        }
    }
}
