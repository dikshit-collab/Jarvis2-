package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// The Jarvis card that appears over any app when you say "Hey Jarvis".
// It is a normal overlay window ("Display over other apps"), so it needs no screen of its own.
class WakeOverlay(private val ctx: Context) : JarvisUi {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var root: FrameLayout? = null
    private var orbView: JarvisOrb? = null
    private var statusView: TextView? = null
    private var resultView: TextView? = null

    private val engine = JarvisEngine(
        ctx, this,
        { i ->
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        },
        { p -> askInApp(p) }
    )

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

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

    // Close the card a moment after Jarvis finishes.
    override fun idle() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ dismiss(false) }, 3000)
    }

    // Called early: makes sure the greeting voices are saved on the phone.
    fun prepare() {
        engine.prepareGreetings()
    }

    fun show(followUp: Boolean) {
        handler.removeCallbacksAndMessages(null)
        if (root == null) build()
        engine.stopAll()
        engine.allowListening = true
        engine.followUp = followUp
        OverlayHub.hide = { dismiss(false) }
        OverlayHub.passThrough = { on -> setPassThrough(on) }
        status("AT YOUR SERVICE")
        result("")
        if (engine.getKeys().isEmpty()) {
            status("NO API KEY")
            result("Open the Jarvis app, tap the gear icon, then API KEYS")
            return
        }
        if (!engine.hasMic()) {
            status("ALLOW THE MICROPHONE IN THE JARVIS APP")
            askInApp(arrayOf(android.Manifest.permission.RECORD_AUDIO))
            return
        }
        engine.greet(true)
    }

    // cancel = true: stop everything. false: let a reply that is already being worked on finish.
    fun dismiss(cancel: Boolean) {
        handler.removeCallbacksAndMessages(null)
        engine.followUp = false
        OverlayHub.hide = null
        OverlayHub.passThrough = null
        if (cancel) {
            engine.stopAll()
            engine.allowListening = false
        } else {
            engine.overlayClosed()
        }
        val r = root
        if (r != null) {
            try {
                wm.removeView(r)
            } catch (e: Exception) {
            }
        }
        root = null
        orbView = null
        statusView = null
        resultView = null
        WakeWordService.overlayClosed()
    }

    private fun setPassThrough(on: Boolean) {
        val r = root ?: return
        try {
            val lp = r.layoutParams as WindowManager.LayoutParams
            lp.flags = if (on) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            wm.updateViewLayout(r, lp)
        } catch (e: Exception) {
        }
    }

    private fun askInApp(perms: Array<String>) {
        val i = Intent(ctx, MainActivity::class.java)
        i.putExtra("ask_perms", perms)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
        }
    }

    private fun build() {
        val c = ctx
        val r = FrameLayout(c)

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
        orb.setOnClickListener { engine.toggle() }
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

        val m = dp(14)
        val cardLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        cardLp.setMargins(m, m, m, m)
        r.addView(card, cardLp)

        // small close button
        val x = TextView(c)
        x.text = "\u2715"
        x.setTextColor(Color.parseColor("#4DB6C4"))
        x.textSize = 18f
        x.gravity = Gravity.CENTER
        x.setOnClickListener { dismiss(true) }
        val xLp = FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END)
        xLp.setMargins(0, m, m, 0)
        r.addView(x, xLp)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM
        wm.addView(r, lp)
        root = r
    }
}
