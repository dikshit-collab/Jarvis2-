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

// Everything Jarvis remembers about you. You can read, edit and delete all of it.
class MemoryActivity : Activity() {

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
        title.text = "MEMORY"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Saved on your phone. A short version is sent to Groq with each question so Jarvis can use it. Do not save passwords or ID numbers."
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

        val summary = Memory.getSummary(this)
        addRow(
            "CHAT SUMMARY",
            if (summary.isEmpty()) "(nothing yet. It builds up as you talk)" else summary,
            Color.WHITE
        ) {
            if (summary.isNotEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("Chat summary")
                    .setMessage(summary)
                    .setPositiveButton("Close", null)
                    .setNegativeButton("Clear") { _, _ ->
                        Memory.setSummary(this, "")
                        buildRows()
                    }
                    .show()
            }
        }

        val notes = Memory.notes(this)
        for ((i, n) in notes.withIndex()) {
            addRow(if (n.auto) "LEARNED" else "YOU SAID", n.text, Color.WHITE) { editNote(i, n) }
        }
        if (notes.isEmpty()) {
            addRow("NOTES", "(none yet. Say \"remember that...\" or just talk to Jarvis)", dim) { }
        }

        addRow("+", "ADD A NOTE", cyan) { editNote(-1, null) }
        addRow("", "CLEAR CHAT HISTORY AND SUMMARY", Color.parseColor("#FFB74D")) {
            AlertDialog.Builder(this)
                .setTitle("Clear chats?")
                .setMessage("Jarvis forgets what you talked about. Your notes and profile stay.")
                .setPositiveButton("Clear") { _, _ ->
                    Memory.clearChats(this)
                    buildRows()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        addRow("", "FORGET EVERYTHING", Color.parseColor("#FF5252")) {
            AlertDialog.Builder(this)
                .setTitle("Forget everything?")
                .setMessage("Deletes your profile, all notes, the summary and the chat history. This cannot be undone.")
                .setPositiveButton("Forget all") { _, _ ->
                    Memory.clearAll(this)
                    buildRows()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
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

    // index -1 means a new note.
    private fun editNote(index: Int, note: Note?) {
        val input = EditText(this)
        input.filters = arrayOf(InputFilter.LengthFilter(140))
        input.hint = "for example: I am vegetarian"
        if (note != null) input.setText(note.text)
        val b = AlertDialog.Builder(this)
            .setTitle(if (note == null) "New note" else "Edit note")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val t = input.text.toString()
                if (note == null) Memory.addNote(this, t, false) else Memory.updateNote(this, index, t)
                buildRows()
            }
            .setNegativeButton("Cancel", null)
        if (note != null) {
            b.setNeutralButton("Delete") { _, _ ->
                Memory.deleteNote(this, index)
                buildRows()
            }
        }
        b.show()
    }
}
