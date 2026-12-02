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
import android.widget.FrameLayout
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

    private fun getKeys() = engine.getKeys()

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

        // Title in the middle, settings gear at the top right.
        val topBar = FrameLayout(this)
        topBar.addView(
            title,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        val gear = TextView(this)
        gear.text = "\u2699\uFE0E"
        gear.setTextColor(cyan)
        gear.textSize = 28f
        gear.gravity = Gravity.CENTER
        gear.setPadding(dp(12), dp(4), dp(4), dp(4))
        gear.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        topBar.addView(
            gear,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL)
        )
        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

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

        orb.setOnClickListener { toggle() }

        // If the wake word is on, make sure it is listening.
        if (prefs().getBoolean("wakeword", false) && !WakeWordService.running && engine.hasMic()) {
            WakeWordService.start(this)
        }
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

    // Used by the screenshot command, so Jarvis is not in the picture.
    private val hideSelf: () -> Unit = { moveTaskToBack(true) }

    override fun onPause() {
        super.onPause()
        if (OverlayHub.hide === hideSelf) OverlayHub.hide = null
    }

    override fun onResume() {
        super.onResume()
        OverlayHub.hide = hideSelf
        ScheduleRunner.runDue(this)
        // Saves the voice of the greetings on the phone, so they play instantly.
        engine.prepareGreetings()
    }

    private fun toggle() {
        if (getKeys().isEmpty()) {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra("open_keys", true))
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
