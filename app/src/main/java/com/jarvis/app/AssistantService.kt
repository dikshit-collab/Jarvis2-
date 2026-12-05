package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Makes Jarvis show up in Android's "default assistant" list.
class JarvisInteractionService : VoiceInteractionService() {

    companion object {
        @Volatile
        private var instance: JarvisInteractionService? = null

        // Opens the Jarvis overlay without any touch (used by the wake word).
        fun show(followUp: Boolean = false): Boolean {
            val s = instance ?: return false
            return try {
                val args = Bundle()
                args.putBoolean("wake", true)
                args.putBoolean("followup", followUp)
                s.showSession(args, 0)
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override fun onReady() {
        super.onReady()
        instance = this
    }

    override fun onShutdown() {
        instance = null
        super.onShutdown()
    }
}

class JarvisSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return JarvisSession(this)
    }
}

// Runs when you do the assistant gesture. Jarvis works right here on top of
// whatever you are doing (YouTube, games, any orientation). No app is opened.
class JarvisSession(private val ctx: Context) : VoiceInteractionSession(ctx), JarvisUi {

    private val handler = Handler(Looper.getMainLooper())
    private var orbView: JarvisOrb? = null
    private var statusView: TextView? = null
    private var resultView: TextView? = null
    private var engine: JarvisEngine? = null

    private fun dp(v: Int): Int {
        return (v * ctx.resources.displayMetrics.density).toInt()
    }

    // JarvisUi
    override fun orb(state: Int) {
        orbView?.state = state
    }

    override fun status(text: String) {
        statusView?.text = text
    }

    override fun result(text: String) {
        resultView?.text = text
        resultView?.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    // Close the overlay a moment after Jarvis finishes.
    override fun idle() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ hide() }, 3000)
    }

    override fun onCreate() {
        super.onCreate()
        engine = JarvisEngine(
            ctx, this,
            { i -> launchFromOverlay(i) },
            { p -> askPermissionsInApp(p) }
        )
    }

    // A small floating card at the bottom of the screen. It is built with dp
    // sizes and a bottom gravity, so it also fits in landscape.
    override fun onCreateContentView(): View {
        val c = ctx
        val root = FrameLayout(c)
        root.setBackgroundColor(Color.TRANSPARENT)
        // tap outside the card to close
        root.setOnClickListener {
            engine?.stopAll()
            engine?.allowListening = false
            hide()
        }

        val card = LinearLayout(c)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.isClickable = true
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#E6020B14"))
        bg.cornerRadius = dp(24).toFloat()
        bg.setStroke(dp(1), Color.parseColor("#3300E5FF"))
        card.background = bg
        card.setPadding(dp(16), dp(10), dp(16), dp(14))

        val orb = JarvisOrb(c)
        card.addView(orb, LinearLayout.LayoutParams(dp(120), dp(120)))
        orb.setOnClickListener { engine?.toggle() }
        orbView = orb

        val st = TextView(c)
        st.text = "AT YOUR SERVICE"
        st.setTextColor(Color.parseColor("#4DB6C4"))
        st.textSize = 11f
        st.typeface = Typeface.MONOSPACE
        st.letterSpacing = 0.12f
        st.gravity = Gravity.CENTER
        card.addView(st)
        statusView = st

        val res = TextView(c)
        res.setTextColor(Color.WHITE)
        res.textSize = 14f
        res.typeface = Typeface.MONOSPACE
        res.gravity = Gravity.CENTER
        res.maxLines = 5
        res.visibility = View.GONE
        res.setPadding(0, dp(8), 0, 0)
        card.addView(res)
        resultView = res

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        val m = dp(14)
        lp.setMargins(m, m, m, m)
        root.addView(card, lp)
        return root
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        WakeWordService.overlayOpened()
        OverlayHub.hide = { hide() }
        OverlayHub.passThrough = { on ->
            try {
                val w = window?.window
                if (on) w?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                else w?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            } catch (e: Exception) {
            }
        }
        handler.removeCallbacksAndMessages(null)
        try {
            val w = window?.window
            w?.setGravity(Gravity.BOTTOM)
            w?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        } catch (ex: Exception) {
        }
        val e = engine ?: return
        e.stopAll()
        e.allowListening = true
        e.followUp = args?.getBoolean("followup", false) == true
        statusView?.text = "AT YOUR SERVICE"
        resultView?.text = ""
        resultView?.visibility = View.GONE
        if (e.getKeys().isEmpty()) {
            status("NO API KEY")
            result("Open the Jarvis app and tap SET API KEYS")
            return
        }
        if (!e.hasMic()) {
            status("ALLOW THE MICROPHONE, THEN DO THE GESTURE AGAIN")
            askPermissionsInApp(arrayOf(android.Manifest.permission.RECORD_AUDIO))
            return
        }
        e.greet(true)
    }

    override fun onHide() {
        super.onHide()
        handler.removeCallbacksAndMessages(null)
        engine?.overlayClosed()
        OverlayHub.hide = null
        OverlayHub.passThrough = null
        WakeWordService.overlayClosed()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        WakeWordService.overlayClosed()
        engine?.stopAll()
        super.onDestroy()
    }

    // Starts an app or screen for a command (open YouTube, maps, and so on).
    private fun launchFromOverlay(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
            try {
                startAssistantActivity(intent)
            } catch (e2: Exception) {
                throw e2
            }
        }
    }

    // Permission dialogs can only come from an app screen, so open it just for that.
    private fun askPermissionsInApp(perms: Array<String>) {
        val i = Intent(ctx, MainActivity::class.java)
        i.putExtra("ask_perms", perms)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
            try {
                startAssistantActivity(i)
            } catch (e2: Exception) {
            }
        }
    }
}

// Android requires every assistant to include this. Jarvis does not use it.
class JarvisRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        try {
            listener?.error(SpeechRecognizer.ERROR_CLIENT)
        } catch (e: Exception) {
        }
    }

    override fun onCancel(listener: Callback?) {
    }

    override fun onStopListening(listener: Callback?) {
    }
}
