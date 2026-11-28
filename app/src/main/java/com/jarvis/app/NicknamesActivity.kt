package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Add nicknames for contacts, like "Puppy Boy" for Ranjit.
class NicknamesActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private lateinit var list: LinearLayout
    private var pendingNick = ""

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
        title.text = "NICKNAMES"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Give a contact a nickname, then just say \"call Puppy Boy\". Contacts without a nickname are found by name, even if the spelling is a bit off."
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
        for ((nick, real) in Nicknames.all(this)) {
            addRow("$nick  →  $real", Color.WHITE) {
                AlertDialog.Builder(this)
                    .setTitle(nick)
                    .setMessage("Remove this nickname for $real?")
                    .setPositiveButton("Remove") { _, _ ->
                        Nicknames.remove(this, nick)
                        buildRows()
                    }
                    .setNegativeButton("Keep", null)
                    .show()
            }
        }
        addRow("+  ADD NICKNAME", cyan) { askNickname() }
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

    // Step 1: type the nickname. Step 2: pick the contact.
    private fun askNickname() {
        val input = EditText(this)
        input.hint = "for example: Puppy Boy"
        AlertDialog.Builder(this)
            .setTitle("Nickname")
            .setView(input)
            .setPositiveButton("Pick contact") { _, _ ->
                val nick = input.text.toString().trim()
                if (nick.isEmpty()) {
                    Toast.makeText(this, "Type a nickname first", Toast.LENGTH_SHORT).show()
                } else {
                    pendingNick = nick
                    pickContact()
                }
            }
            .setNeutralButton("Type name") { _, _ ->
                val nick = input.text.toString().trim()
                if (nick.isEmpty()) {
                    Toast.makeText(this, "Type a nickname first", Toast.LENGTH_SHORT).show()
                } else {
                    pendingNick = nick
                    typeContactName()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickContact() {
        try {
            val i = Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI)
            startActivityForResult(i, 10)
        } catch (e: Exception) {
            typeContactName()
        }
    }

    private fun typeContactName() {
        val input = EditText(this)
        input.hint = "contact name, as saved in your phone"
        AlertDialog.Builder(this)
            .setTitle("Contact for \"$pendingNick\"")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                Nicknames.put(this, pendingNick, input.text.toString())
                buildRows()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 10 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        var name: String? = null
        try {
            val c = contentResolver.query(
                uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null
            )
            if (c != null) {
                try {
                    if (c.moveToFirst()) name = c.getString(0)
                } finally {
                    c.close()
                }
            }
        } catch (e: Exception) {
        }
        if (name.isNullOrBlank()) {
            typeContactName()
        } else {
            Nicknames.put(this, pendingNick, name)
            Toast.makeText(this, "$pendingNick  →  $name", Toast.LENGTH_SHORT).show()
            buildRows()
        }
    }
}
