package com.jarvis.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Note(val text: String, val auto: Boolean, val time: Long)

// Jarvis's memory of the user. Everything is saved on the phone:
//  - profile: what the user wrote about themselves
//  - notes: short facts (told by the user, or learned automatically)
//  - summary: what earlier conversations were about
//  - history: the last few messages, kept between sessions
object Memory {

    private const val MAX_NOTES = 60
    private const val MAX_NOTE_CHARS = 140
    private const val MAX_PROFILE_CHARS = 600
    private const val MAX_SUMMARY_CHARS = 800

    private fun p(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    private val sensitiveWords = Regex(
        "(password|passcode|\\botp\\b|\\bpin\\b|\\bcvv\\b|card number|aadhaar|aadhar|passport|\\bssn\\b|" +
            "account number|bank account|upi pin|secret key|api key)",
        RegexOption.IGNORE_CASE
    )

    // Passwords, card numbers, ID numbers and the like are never saved.
    fun looksSensitive(t: String): Boolean {
        if (sensitiveWords.containsMatchIn(t)) return true
        return t.count { it.isDigit() } >= 9
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    // ---------- Profile ----------

    @Synchronized
    fun getProfile(ctx: Context): String = p(ctx).getString("mem_profile", "") ?: ""

    @Synchronized
    fun setProfile(ctx: Context, text: String) {
        p(ctx).edit().putString("mem_profile", text.trim().take(MAX_PROFILE_CHARS)).apply()
    }

    // ---------- Notes ----------

    @Synchronized
    fun notes(ctx: Context): List<Note> {
        val out = ArrayList<Note>()
        val raw = p(ctx).getString("mem_notes", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Note(o.optString("t"), o.optBoolean("a"), o.optLong("ts")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun saveNotes(ctx: Context, list: List<Note>) {
        val arr = JSONArray()
        for (n in list) {
            arr.put(JSONObject().put("t", n.text).put("a", n.auto).put("ts", n.time))
        }
        p(ctx).edit().putString("mem_notes", arr.toString()).apply()
    }

    // Returns null if saved, or a short reason if it was not saved.
    @Synchronized
    fun addNote(ctx: Context, raw: String, auto: Boolean): String? {
        val text = raw.trim().take(MAX_NOTE_CHARS)
        if (text.length < 4) return null
        if (looksSensitive(text)) return "not saved: it looks private (password, PIN or ID number)"
        val list = ArrayList(notes(ctx))
        val n = norm(text)
        for (old in list) {
            val o = norm(old.text)
            if (o == n || (n.length > 15 && o.contains(n)) || (o.length > 15 && n.contains(o))) return null
        }
        list.add(Note(text, auto, System.currentTimeMillis()))
        // Too many notes: drop the oldest learned one first, then the oldest of all.
        while (list.size > MAX_NOTES) {
            val idx = list.indexOfFirst { it.auto }
            list.removeAt(if (idx >= 0) idx else 0)
        }
        saveNotes(ctx, list)
        return null
    }

    @Synchronized
    fun updateNote(ctx: Context, index: Int, text: String) {
        val list = ArrayList(notes(ctx))
        if (index !in list.indices) return
        val t = text.trim().take(MAX_NOTE_CHARS)
        if (t.isEmpty() || looksSensitive(t)) return
        list[index] = Note(t, false, list[index].time)
        saveNotes(ctx, list)
    }

    @Synchronized
    fun deleteNote(ctx: Context, index: Int) {
        val list = ArrayList(notes(ctx))
        if (index !in list.indices) return
        list.removeAt(index)
        saveNotes(ctx, list)
    }

    // "Forget my mom's birthday": removes notes that contain at least half of the keywords.
    @Synchronized
    fun forget(ctx: Context, keywords: String): Int {
        val words = keywords.lowercase().split(" ", ",", ".").map { norm(it) }.filter { it.length >= 3 }
        if (words.isEmpty()) return 0
        val need = (words.size + 1) / 2
        val list = ArrayList(notes(ctx))
        val keep = list.filter { n ->
            val t = n.text.lowercase()
            words.count { t.contains(it) } < need
        }
        val removed = list.size - keep.size
        if (removed > 0) saveNotes(ctx, keep)
        return removed
    }

    // ---------- Conversation summary and recent history ----------

    @Synchronized
    fun getSummary(ctx: Context): String = p(ctx).getString("mem_summary", "") ?: ""

    @Synchronized
    fun setSummary(ctx: Context, text: String) {
        p(ctx).edit().putString("mem_summary", text.trim().take(MAX_SUMMARY_CHARS)).apply()
    }

    @Synchronized
    fun loadHistory(ctx: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val raw = p(ctx).getString("mem_history", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Pair(o.optString("r"), o.optString("c")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    @Synchronized
    fun saveHistory(ctx: Context, list: List<Pair<String, String>>) {
        val arr = JSONArray()
        for (m in list) arr.put(JSONObject().put("r", m.first).put("c", m.second))
        p(ctx).edit()
            .putString("mem_history", arr.toString())
            .putLong("mem_last", System.currentTimeMillis())
            .apply()
    }

    @Synchronized
    fun clearChats(ctx: Context) {
        p(ctx).edit().remove("mem_history").remove("mem_summary").remove("mem_last").apply()
    }

    @Synchronized
    fun clearAll(ctx: Context) {
        p(ctx).edit()
            .remove("mem_history").remove("mem_summary").remove("mem_last")
            .remove("mem_notes").remove("mem_profile").apply()
    }

    // ---------- Text added to the AI's instructions ----------

    @Synchronized
    fun promptBlock(ctx: Context): String {
        val sb = StringBuilder()
        val prof = getProfile(ctx)
        if (prof.isNotBlank()) {
            sb.append("\nABOUT THE USER (written by the user):\n").append(prof).append("\n")
        }
        val ns = notes(ctx)
        if (ns.isNotEmpty()) {
            sb.append("\nTHINGS YOU REMEMBER ABOUT THE USER:\n")
            val lines = ArrayList<String>()
            var used = 0
            for (n in ns.reversed()) {
                if (used + n.text.length > 3000) break
                lines.add("- " + n.text)
                used += n.text.length + 3
            }
            lines.reverse()
            for (l in lines) sb.append(l).append("\n")
        }
        val sum = getSummary(ctx)
        if (sum.isNotBlank()) {
            sb.append("\nSUMMARY OF EARLIER CONVERSATIONS WITH THE USER:\n").append(sum).append("\n")
        }
        val last = p(ctx).getLong("mem_last", 0L)
        if (last > 0L) {
            val f = SimpleDateFormat("EEEE, d MMMM, HH:mm", Locale.ENGLISH)
            sb.append("\nThe last conversation with the user was on ").append(f.format(Date(last))).append(".\n")
        }
        return sb.toString()
    }
}
