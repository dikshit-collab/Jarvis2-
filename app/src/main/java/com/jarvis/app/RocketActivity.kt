package com.jarvis.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

// What the 3D screen can ask the app to do.
class RocketBridge(private val ctx: Context, private val closeScreen: () -> Unit) {

    @JavascriptInterface
    fun simulate(json: String): String = try {
        RocketLab.simulateJson(json)
    } catch (e: Exception) {
        RocketJson.error("Could not calculate: " + (e.message ?: "error"))
    }

    @JavascriptInterface
    fun compare(json: String): String = try {
        RocketLab.compareJson(json)
    } catch (e: Exception) {
        "[]"
    }

    @JavascriptInterface
    fun motors(): String = RocketJson.motors()

    @JavascriptInterface
    fun saveDesign(json: String) {
        RocketLab.saveDesign(ctx, json)
    }

    @JavascriptInterface
    fun loadDesign(): String = RocketLab.loadDesign(ctx).toString()

    @JavascriptInterface
    fun close() {
        closeScreen()
    }
}

// The Rocket Lab: a 3D screen. Drag to rotate, pinch to zoom. Jarvis changes the model by voice.
class RocketActivity : Activity() {

    private lateinit var web: WebView
    private var loaded = false
    private var queued: Intent? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#02070D")
        window.navigationBarColor = Color.parseColor("#02070D")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#02070D"))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.setSupportZoom(false)
        web.overScrollMode = WebView.OVER_SCROLL_NEVER
        web.addJavascriptInterface(RocketBridge(applicationContext) { runOnUiThread { finish() } }, "Android")
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                loaded = true
                queued?.let { push(it) }
                queued = null
            }
        }
        setContentView(web)
        queued = intent
        web.loadUrl("file:///android_asset/rocket_lab.html")
    }

    // Jarvis sent a new design (or a view command like "launch"): show it.
    private fun push(i: Intent) {
        val design = i.getStringExtra("design")
        val note = i.getStringExtra("note") ?: ""
        val view = i.getStringExtra("view") ?: ""
        if (design == null) return
        i.removeExtra("design")
        val js = "window.jarvis && jarvis.apply(" + JSONObject.quote(design) + "," +
            JSONObject.quote(note) + "," + JSONObject.quote(view) + ")"
        web.evaluateJavascript(js, null)
    }

    override fun onNewIntent(newIntent: Intent?) {
        super.onNewIntent(newIntent)
        if (newIntent == null) return
        setIntent(newIntent)
        if (loaded) push(newIntent) else queued = newIntent
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        super.onPause()
        web.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
