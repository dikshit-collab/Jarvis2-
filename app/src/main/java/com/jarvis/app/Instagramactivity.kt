package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Instagram usernames of your friends, so "message Rahul on Instagram" knows who to open.
class InstagramActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private lateinit var list: LinearLayout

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
        title.text = "INSTAGRAM"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Instagram does not share usernames with other apps. Add the name you say and their Instagram username. Then \"message Rahul on Instagram, I will be late\" works."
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

    private fun buildRows() {
        list.removeAllViews()
        for ((name, user) in InstagramNames.all(this)) {
            addRow("$name  →  @$user", Color.WHITE) {
                AlertDialog.Builder(this)
                    .setTitle(name)
                    .setMessage("Remove @$user?")
                    .setPositiveButton("Remove") { _, _ ->
                        InstagramNames.remove(this, name)
                        buildRows()
                    }
                    .setNegativeButton("Keep", null)
                    .show()
            }
        }
        addRow("+  ADD INSTAGRAM USERNAME", cyan) { askNew() }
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

    private fun askNew() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val name = EditText(this)
        name.hint = "name you say, for example: Rahul"
        val user = EditText(this)
        user.hint = "Instagram username, for example: rahul_123"
        box.addView(name)
        box.addView(user)
        AlertDialog.Builder(this)
            .setTitle("Instagram username")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                InstagramNames.put(this, name.text.toString(), user.text.toString())
                buildRows()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
