package com.jarvis.app

import android.content.Context
import org.json.JSONObject

// Jarvis Academy: the lessons and the student's progress. The screens are in academy.html.
// This file keeps the progress and turns Jarvis into a tutor.
object Academy {

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun load(ctx: Context): String = prefs(ctx).getString("academy_progress", "") ?: ""

    fun save(ctx: Context, json: String) {
        try {
            JSONObject(json)       // only keep real JSON
            prefs(ctx).edit().putString("academy_progress", json).apply()
        } catch (e: Exception) {
        }
    }

    private fun progress(ctx: Context): JSONObject? {
        val raw = load(ctx)
        if (raw.isEmpty()) return null
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            null
        }
    }

    fun tutorOn(ctx: Context): Boolean = prefs(ctx).getBoolean("tutor", true)

    fun hasStudent(ctx: Context): Boolean = progress(ctx)?.optString("name", "")?.isNotBlank() == true

    // Added to Jarvis's instructions, so he teaches the way a good tutor does.
    fun promptLine(ctx: Context): String {
        if (!tutorOn(ctx)) return ""
        val p = progress(ctx) ?: return ""
        val name = p.optString("name", "").trim()
        if (name.isEmpty()) return ""
        val done = p.optInt("done_count", 0)
        val total = p.optInt("total", 0)
        val next = p.optString("current_title", "")
        return "\nTUTOR MODE: Besides being an assistant, you are the personal tutor of $name, an 18-year-old Class 11 student " +
            "who is a complete beginner in rockets and aerospace and is preparing for JEE. His goal is to build real engineering skill, step by step. " +
            "Teach in simple words, one idea at a time, with a short everyday example (sometimes an Iron Man style one) when it helps. " +
            "Check his understanding with a small question instead of giving long lectures. " +
            "When he is stuck on a problem, give a hint first, and the full solution only if he asks again. " +
            "When he gives an answer, check it kindly and explain any mistake. " +
            "Connect ideas to his JEE physics and maths when it fits. " +
            "Keep spoken answers short (3 to 5 sentences) and offer to go deeper. " +
            "If he asks to see his lessons, quiz, roadmap or progress, use the academy action. " +
            "For anything about building or launching rockets, only talk about certified commercial model rocket motors, " +
            "always with an adult and the model rocketry safety code. Never describe how to make propellants or motors. " +
            "His progress: $done of $total lessons finished" + (if (next.isNotEmpty()) "; next lesson: $next" else "") + ".\n"
    }
}
