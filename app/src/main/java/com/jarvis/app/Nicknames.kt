package com.jarvis.app

import android.content.Context
import org.json.JSONObject

// Nicknames for contacts, for example "Puppy Boy" -> "Ranjit Sharma".
// Saved on the phone only.
object Nicknames {

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    // nickname -> contact name
    fun all(ctx: Context): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val raw = prefs(ctx).getString("nicknames", null) ?: return out
        try {
            val o = JSONObject(raw)
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = o.optString(k)
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun save(ctx: Context, map: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        prefs(ctx).edit().putString("nicknames", o.toString()).apply()
    }

    fun put(ctx: Context, nickname: String, contactName: String) {
        val nick = nickname.trim()
        val name = contactName.trim()
        if (nick.isEmpty() || name.isEmpty()) return
        val m = all(ctx)
        m[nick] = name
        save(ctx, m)
    }

    fun remove(ctx: Context, nickname: String) {
        val m = all(ctx)
        m.remove(nickname)
        save(ctx, m)
    }
}
