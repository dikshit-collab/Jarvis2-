package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Write your own greetings. Jarvis picks one at random each time he wakes up.
class GreetingsActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private lateinit var list: LinearLayout

    // Only used to prepare the saved voices.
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
        title.text = "GREETINGS"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Jarvis picks one of these at random when he wakes up. Keep each short. The voice for each one is saved on your phone, so it plays instantly. Saving needs internet once."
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
        engine.prepareGreetings()
    }

    private fun buildRows() {
        list.removeAllViews()
        val current = Greetings.all(this)
        val usingDefaults = Greetings.custom(this).isEmpty()
        for ((i, g) in current.withIndex()) {
            addRow(g, Color.WHITE) { editGreeting(i, g) }
        }
        if (usingDefaults) {
            addRow("(these are the built-in greetings)", dim) { }
        }
        addRow("+  ADD GREETING", cyan) { editGreeting(-1, "") }
        if (!usingDefaults) {
            addRow("RESET TO BUILT-IN GREETINGS", Color.parseColor("#FFB74D")) {
                Greetings.resetToDefault(this)
                engine.prepareGreetings()
                buildRows()
            }
        }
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

    // index -1 means a new greeting.
    private fun editGreeting(index: Int, old: String) {
        val input = EditText(this)
        input.filters = arrayOf(InputFilter.LengthFilter(Greetings.MAX_CHARS))
        input.hint = "for example: Welcome back, boss!"
        input.setText(old)
        val b = AlertDialog.Builder(this)
            .setTitle(if (index < 0) "New greeting" else "Edit greeting")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) {
                    // The first change turns the built-in list into your own list.
                    val items = ArrayList(Greetings.all(this))
                    if (index < 0) items.add(text) else items[index] = text
                    Greetings.save(this, items)
                    Toast.makeText(this, "Saved. Preparing the voice...", Toast.LENGTH_SHORT).show()
                    engine.prepareGreetings()
                }
                buildRows()
            }
            .setNegativeButton("Cancel", null)
        if (index >= 0) {
            b.setNeutralButton("Delete") { _, _ ->
                val items = ArrayList(Greetings.all(this))
                items.removeAt(index)
                // An empty list goes back to the built-in greetings.
                if (items.isEmpty()) Greetings.resetToDefault(this) else Greetings.save(this, items)
                engine.prepareGreetings()
                buildRows()
            }
        }
        b.show()
    }
}
