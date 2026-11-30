package com.jarvis.app

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.security.MessageDigest

// The greeting lines Jarvis says when he wakes up. The voice for each line is saved on the
// phone, so the greeting plays instantly, with no waiting for the internet.
object Greetings {

    val defaults = listOf(
        "Hi boss, how may I help you?",
        "Hi boss, what's on your mind?"
    )

    const val MAX_CHARS = 120

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    // Greetings you wrote yourself (empty means the defaults are used).
    fun custom(ctx: Context): List<String> {
        val out = ArrayList<String>()
        val raw = prefs(ctx).getString("greetings", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) out.add(s)
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun all(ctx: Context): List<String> {
        val c = custom(ctx)
        return if (c.isEmpty()) defaults else c
    }

    fun save(ctx: Context, list: List<String>) {
        val clean = list.map { it.trim().take(MAX_CHARS) }.filter { it.isNotEmpty() }
        val arr = JSONArray()
        for (s in clean) arr.put(s)
        prefs(ctx).edit().putString("greetings", arr.toString()).apply()
    }

    fun resetToDefault(ctx: Context) {
        prefs(ctx).edit().remove("greetings").apply()
    }

    // Where the saved voice for one greeting lives.
    fun audioFile(ctx: Context, voiceTag: String, text: String): File {
        val dir = File(ctx.filesDir, "greetings")
        dir.mkdirs()
        val md = MessageDigest.getInstance("MD5").digest((voiceTag + "|" + text).toByteArray())
        val name = md.joinToString("") { "%02x".format(it) }
        return File(dir, "$name.wav")
    }

    // Deletes saved voices of greetings that no longer exist.
    fun prune(ctx: Context, voiceTag: String, texts: List<String>) {
        val keep = texts.map { audioFile(ctx, voiceTag, it).name }.toSet()
        File(ctx.filesDir, "greetings").listFiles()?.forEach {
            if (it.name !in keep) it.delete()
        }
    }
}
