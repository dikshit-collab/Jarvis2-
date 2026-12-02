package com.jarvis.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Pick Jarvis's voice. Tap one to hear it.
class VoiceActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private lateinit var list: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

    private val engine by lazy {
        JarvisEngine(this, object : JarvisUi {
            override fun orb(state: Int) {}
            override fun status(text: String) {}
            override fun result(text: String) {}
            override fun idle() {}
        }, { }, { })
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#020B14")
        window.navigationBarColor = Color.parseColor("#020B14")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#020B14"))
        root.setPadding(dp(20), dp(40), dp(20), dp(20))

        val title = TextView(this)
        title.text = "VOICE"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Tap a voice to hear it and choose it. The male voices are online (they need internet and an API key). The phone voice is British, lower and calmer, and works offline, but it depends on your phone's Google voice settings."
        hint.setTextColor(dim)
        hint.textSize = 12f
        hint.typeface = Typeface.MONOSPACE
        hint.setPadding(0, dp(10), 0, dp(10))
        root.addView(hint)

        val scroll = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        buildRows()
    }

    override fun onPause() {
        super.onPause()
        engine.stopSpeaking()
        // The greeting voices are saved per voice, so make the ones for this voice.
        engine.prepareGreetings()
    }

    private fun buildRows() {
        list.removeAllViews()
        val phone = Voices.usePhone(this)
        val current = Voices.orpheusName(this)
        for ((id, name) in Voices.orpheus) {
            val selected = !phone && id == current
            addRow((if (selected) "✓  " else "    ") + name, if (selected) cyan else Color.WHITE) {
                Voices.chooseOrpheus(this, id)
                preview()
                buildRows()
            }
        }
        addRow((if (phone) "✓  " else "    ") + "Phone voice (British male, offline)", if (phone) cyan else Color.WHITE) {
            Voices.choosePhone(this)
            preview()
            buildRows()
        }
    }

    private fun preview() {
        if (getSharedPreferences("jarvis", MODE_PRIVATE).getString("keys", "").isNullOrBlank()) {
            Toast.makeText(this, "Add an API key first to hear the voice", Toast.LENGTH_SHORT).show()
            return
        }
        engine.stopSpeaking()
        handler.postDelayed({ engine.say("Good evening, boss. All systems are online, and I am at your service.") }, 400)
    }

    private fun addRow(text: String, color: Int, onClick: () -> Unit) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(color)
        t.textSize = 14f
        t.typeface = Typeface.MONOSPACE
        t.setPadding(dp(4), dp(18), dp(4), dp(18))
        t.setOnClickListener { onClick() }
        list.addView(t)
        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#2200E5FF"))
        list.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
    }
}
