package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Everything Jarvis will do later. You create schedules by voice, for example:
// "message Komal happy birthday day after tomorrow at 9 am".
class SchedulesActivity : Activity() {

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
        title.text = "SCHEDULES"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Tell Jarvis, for example: \"Message Komal happy birthday day after tomorrow at 9 am\". He reads it back and you say yes. If the phone is locked at that time, he waits and does it as soon as you unlock."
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

    private fun label(status: String) = when (status) {
        "waiting" -> "WAITING"
        "due" -> "READY. WAITING FOR YOU TO UNLOCK"
        "done" -> "DONE"
        else -> "MISSED"
    }

    private fun buildRows() {
        list.removeAllViews()
        if (Build.VERSION.SDK_INT >= 31 && !Schedules.canExact(this)) {
            addRow("EXACT ALARMS NOT ALLOWED", "Tap to allow, so schedules run exactly on time", Color.parseColor("#FFB74D")) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                }
            }
        }
        val all = Schedules.all(this)
        for (s in all) {
            val color = if (s.status == "done" || s.status == "missed") dim else Color.WHITE
            addRow(label(s.status), s.summary + "\n" + Schedules.describeTime(s.whenMs), color) { options(s) }
        }
        if (all.isEmpty()) {
            addRow("", "(nothing scheduled yet)", dim) { }
        }
        if (all.any { it.status == "done" || it.status == "missed" }) {
            addRow("", "CLEAR FINISHED", Color.parseColor("#FFB74D")) {
                for (s in all) {
                    if (s.status == "done" || s.status == "missed") Schedules.remove(this, s.id)
                }
                buildRows()
            }
        }
    }

    private fun options(s: Schedule) {
        val b = AlertDialog.Builder(this)
            .setTitle(s.summary)
            .setMessage(Schedules.describeTime(s.whenMs) + (if (s.text.isNotEmpty()) "\n\n" + s.text else ""))
            .setPositiveButton("Close", null)
            .setNeutralButton("Delete") { _, _ ->
                Schedules.remove(this, s.id)
                buildRows()
            }
        if (s.status == "waiting" || s.status == "due") {
            b.setNegativeButton("Run now") { _, _ ->
                if (ScheduleRunner.unlocked(this)) {
                    Schedules.remove(this, s.id)
                    ScheduleRunner.execute(this, s)
                } else {
                    Toast.makeText(this, "Unlock the phone first", Toast.LENGTH_SHORT).show()
                }
                buildRows()
            }
        }
        b.show()
    }

    private fun addRow(tag: String, text: String, color: Int, onClick: () -> Unit) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(4), dp(14), dp(4), dp(14))
        if (tag.isNotEmpty()) {
            val t = TextView(this)
            t.text = tag
            t.setTextColor(dim)
            t.textSize = 10f
            t.typeface = Typeface.MONOSPACE
            t.letterSpacing = 0.15f
            box.addView(t)
        }
        val v = TextView(this)
        v.text = text
        v.setTextColor(color)
        v.textSize = 14f
        v.typeface = Typeface.MONOSPACE
        box.addView(v)
        box.setOnClickListener { onClick() }
        list.addView(box)
        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#2200E5FF"))
        list.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
    }
}
