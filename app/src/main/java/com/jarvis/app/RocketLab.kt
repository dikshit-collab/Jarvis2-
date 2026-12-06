package com.jarvis.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// What Jarvis tells you and shows after a rocket command.
class RocketAnswer(
    val spoken: String,      // what Jarvis says
    val design: String,      // the whole design as JSON, for the 3D screen
    val note: String,        // what changed, for the log in the 3D screen
    val view: String,        // a view command: launch, explode, zoom_in...
    val open: Boolean        // show the 3D screen
)

// Keeps the rocket design you are working on, and runs it for the 3D screen and for voice.
object RocketLab {

    // Estes Alpha III. The length, weight and diameter are Estes's numbers.
    // The nose and fin sizes are close guesses: replace them with your own measurements.
    val alpha3 = RocketSpec(24.8, 307.0, 90.0, NoseShape.OGIVE, 3, 60.0, 25.0, 40.0, 30.0, 34.0, null, null, 900.0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    private val numberKeys = listOf(
        "diameter_mm", "length_mm", "nose_mm", "root_mm", "tip_mm", "span_mm", "mass_g", "rod_mm"
    )

    fun defaultDesign(): JSONObject {
        val o = JSONObject()
        o.put("diameter_mm", alpha3.diameterMm).put("length_mm", alpha3.lengthMm).put("nose_mm", alpha3.noseMm)
        o.put("nose_shape", "ogive").put("fins", 3).put("root_mm", alpha3.rootMm).put("tip_mm", alpha3.tipMm)
        o.put("span_mm", alpha3.spanMm).put("sweep_mm", alpha3.sweepMm).put("mass_g", alpha3.massG)
        o.put("rod_mm", alpha3.railMm).put("motor", "C6")
        o.put("color", "#e8eef5").put("accent_color", "#ff5252").put("parachute", true).put("launch_lug", true)
        return o
    }

    fun loadDesign(ctx: Context): JSONObject {
        val raw = prefs(ctx).getString("rocket_design", null) ?: return defaultDesign()
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            defaultDesign()
        }
    }

    fun saveDesign(ctx: Context, json: String) {
        try {
            JSONObject(json)       // only save text that is real JSON
            prefs(ctx).edit().putString("rocket_design", json).apply()
        } catch (e: Exception) {
        }
    }

    // The physics part of a design.
    fun specOf(o: JSONObject): RocketSpec {
        val base = alpha3
        fun num(key: String, fallback: Double): Double {
            if (!o.has(key) || o.isNull(key)) return fallback
            val v = o.optDouble(key, Double.NaN)
            return if (v.isNaN() || v <= 0.0) fallback else v
        }
        return RocketSpec(
            num("diameter_mm", base.diameterMm),
            num("length_mm", base.lengthMm),
            num("nose_mm", base.noseMm),
            NoseShape.from(o.optString("nose_shape", "ogive")),
            o.optInt("fins", base.finCount).let { if (it in 3..6) it else base.finCount },
            num("root_mm", base.rootMm),
            num("tip_mm", base.tipMm),
            num("span_mm", base.spanMm),
            if (o.has("sweep_mm") && !o.isNull("sweep_mm")) o.optDouble("sweep_mm", base.sweepMm).coerceAtLeast(0.0) else base.sweepMm,
            num("mass_g", base.massG),
            if (o.has("cg_mm") && !o.isNull("cg_mm") && o.optDouble("cg_mm", 0.0) > 0.0) o.optDouble("cg_mm") else null,
            if (o.has("cd") && !o.isNull("cd") && o.optDouble("cd", 0.0) > 0.0) o.optDouble("cd") else null,
            num("rod_mm", base.railMm)
        )
    }

    private fun motorOf(o: JSONObject): Motor = Motors.find(o.optString("motor", "C6")) ?: Motors.all[3]

    // For the 3D screen (called from its buttons and sliders).
    fun simulateJson(json: String): String {
        val o = JSONObject(json)
        val spec = specOf(o)
        if (spec.noseMm >= spec.lengthMm || spec.rootMm > spec.lengthMm) {
            return RocketJson.error("The nose and the fins must be shorter than the whole rocket.")
        }
        val m = motorOf(o)
        return RocketJson.result(spec, m, RocketSim.fly(spec, m))
    }

    fun compareJson(json: String): String = RocketJson.compare(specOf(JSONObject(json)))

    // A line for Jarvis's brain, so "make the nose longer" can be turned into a real number.
    fun promptLine(ctx: Context): String {
        if (prefs(ctx).getString("rocket_design", null) == null) return ""
        val o = loadDesign(ctx)
        val keep = JSONObject()
        for (k in listOf(
            "diameter_mm", "length_mm", "nose_mm", "nose_shape", "fins", "root_mm", "tip_mm", "span_mm",
            "sweep_mm", "mass_g", "motor", "color"
        )) if (o.has(k)) keep.put(k, o.get(k))
        return "\nThe rocket currently in the Rocket Lab: " + keep.toString() +
            ". For a change like \"longer nose\", give the new full value in the rocket field."
    }

    private val labels = mapOf(
        "diameter_mm" to "body diameter", "length_mm" to "length", "nose_mm" to "nose length",
        "nose_shape" to "nose shape", "fins" to "fins", "root_mm" to "fin root", "tip_mm" to "fin tip",
        "span_mm" to "fin height", "sweep_mm" to "fin sweep", "mass_g" to "weight", "motor" to "motor",
        "color" to "color", "accent_color" to "accent color", "cg_mm" to "balance point", "cd" to "drag",
        "rod_mm" to "launch rod", "parachute" to "parachute", "launch_lug" to "launch lug"
    )

    private fun show(v: Any?): String {
        if (v == null || v == JSONObject.NULL) return "auto"
        if (v is Double) return if (v == Math.floor(v)) v.toInt().toString() else "%.1f".format(v)
        return v.toString()
    }

    // The voice command. Anything not said keeps the previous design.
    fun answer(ctx: Context, reply: JSONObject): RocketAnswer {
        val design = loadDesign(ctx)
        val before = JSONObject(design.toString())

        for (k in numberKeys + listOf("sweep_mm", "cg_mm", "cd")) {
            if (reply.has(k) && !reply.isNull(k)) {
                val v = reply.optDouble(k, Double.NaN)
                if (!v.isNaN() && v > 0.0) design.put(k, v)
            }
        }
        if (reply.has("fins")) {
            val f = reply.optInt("fins", 0)
            if (f in 3..6) design.put("fins", f)
        }
        if (reply.has("nose_shape") && reply.optString("nose_shape").isNotBlank()) {
            design.put("nose_shape", NoseShape.from(reply.optString("nose_shape")).label)
        }
        for (k in listOf("color", "accent_color")) {
            val c = reply.optString(k, "").trim()
            if (c.isNotEmpty()) design.put(k, c)
        }
        for (k in listOf("parachute", "launch_lug")) {
            if (reply.has(k) && !reply.isNull(k)) design.put(k, reply.optBoolean(k, true))
        }

        val motorSaid = reply.optString("motor", "").trim()
        val compare = motorSaid.equals("all", true) || motorSaid.equals("compare", true) || motorSaid.contains("best", true)
        var unknownMotor = ""
        if (motorSaid.isNotEmpty() && !compare) {
            val m = Motors.find(motorSaid)
            if (m != null) design.put("motor", m.name) else unknownMotor = motorSaid
        }
        val view = reply.optString("view", "").trim()

        // What changed, in plain words
        val changes = ArrayList<String>()
        val it = design.keys()
        while (it.hasNext()) {
            val k = it.next()
            val a = show(before.opt(k))
            val b = show(design.opt(k))
            if (a != b) changes.add((labels[k] ?: k) + " " + a + " → " + b)
        }
        val note = changes.joinToString("; ")
        saveDesign(ctx, design.toString())

        val spec = specOf(design)
        val motor = motorOf(design)
        if (unknownMotor.isNotEmpty()) {
            return RocketAnswer(
                "I do not know the motor $unknownMotor. I know " + Motors.all.joinToString(", ") { m -> m.name } + ".",
                design.toString(), note, view, false
            )
        }
        val spoken = when {
            compare -> RocketReport.compare(spec)
            changes.isNotEmpty() || (view.isEmpty()) -> RocketReport.spoken(motor, RocketSim.fly(spec, motor))
            else -> ""     // only a view command, like "zoom in": nothing to calculate
        }
        return RocketAnswer(spoken, design.toString(), note, view, true)
    }
}
