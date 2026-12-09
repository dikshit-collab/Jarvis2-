package com.jarvis.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

// What the Academy screen can ask the app to do.
class AcademyBridge(
    private val ctx: Context,
    private val speakText: (String) -> Unit,
    private val stopTalking: () -> Unit,
    private val openLab: () -> Unit
) {
    @JavascriptInterface
    fun loadAcademy(): String = Academy.load(ctx)

    @JavascriptInterface
    fun saveAcademy(json: String) {
        Academy.save(ctx, json)
    }

    @JavascriptInterface
    fun speak(text: String) {
        speakText(text)
    }

    @JavascriptInterface
    fun stopSpeaking() {
        stopTalking()
    }

    @JavascriptInterface
    fun openRocketLab() {
        openLab()
    }
}

// Jarvis Academy: lessons, quizzes, roadmap and progress for the student.
class AcademyActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var engine: JarvisEngine
    private val handler = Handler(Looper.getMainLooper())
    private var loaded = false
    private var queuedGo: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#02070D")
        window.navigationBarColor = Color.parseColor("#02070D")

        // Jarvis's own voice reads the lessons aloud.
        engine = JarvisEngine(this, object : JarvisUi {
            override fun orb(state: Int) {}
            override fun status(text: String) {}
            override fun result(text: String) {}
            override fun idle() {}
        }, { }, { })

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#02070D"))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.setSupportZoom(false)
        web.overScrollMode = WebView.OVER_SCROLL_NEVER
        web.addJavascriptInterface(
            AcademyBridge(
                applicationContext,
                { text ->
                    engine.stopSpeaking()
                    handler.postDelayed({ engine.say(text) }, 350)
                },
                { engine.stopSpeaking() },
                { runOnUiThread { startActivity(Intent(this, RocketActivity::class.java)) } }
            ),
            "Android"
        )
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                loaded = true
                queuedGo?.let { go(it) }
                queuedGo = null
            }
        }
        setContentView(web)
        queuedGo = intent?.getStringExtra("go")
        web.loadUrl("file:///android_asset/academy.html")
    }

    // Jarvis asked for a screen: "today", "next", "quiz", "roadmap", "review", "me" or "lesson:A3".
    private fun go(where: String) {
        if (where.isBlank()) return
        web.evaluateJavascript("window.academy && academy.go(" + JSONObject.quote(where) + ")", null)
    }

    override fun onNewIntent(newIntent: Intent?) {
        super.onNewIntent(newIntent)
        if (newIntent == null) return
        setIntent(newIntent)
        val where = newIntent.getStringExtra("go") ?: return
        if (loaded) go(where) else queuedGo = where
    }

    // Back goes to the Academy's home first, and only then closes the screen.
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        web.evaluateJavascript("window.academy ? academy.back() : false") { result ->
            if (result != "true") super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        super.onPause()
        engine.stopSpeaking()
        web.onPause()
    }

    override fun onDestroy() {
        engine.stopAll()
        web.destroy()
        super.onDestroy()
    }
}
