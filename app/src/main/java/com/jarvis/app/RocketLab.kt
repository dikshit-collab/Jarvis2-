package com.jarvis.app

import android.content.Context
import org.json.JSONObject

// Saves the rocket design you are working on, and lets Jarvis change it by voice.
object RocketLab {

    // Estes Alpha III. The length, weight and diameter are Estes's numbers.
    // The nose and fin sizes are close guesses: replace them with your own measurements.
    val alpha3 = RocketSpec(24.8, 307.0, 90.0, NoseShape.OGIVE, 3, 60.0, 25.0, 40.0, 30.0, 34.0, null, null, 900.0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun toJson(s: RocketSpec, motor: String): JSONObject {
        val o = JSONObject()
        o.put("diameter_mm", s.diameterMm).put("length_mm", s.lengthMm).put("nose_mm", s.noseMm)
        o.put("nose_shape", s.noseShape.label).put("fins", s.finCount).put("root_mm", s.rootMm)
        o.put("tip_mm", s.tipMm).put("span_mm", s.spanMm).put("sweep_mm", s.sweepMm).put("mass_g", s.massG)
        o.put("rod_mm", s.railMm).put("motor", motor)
        if (s.cgMm != null) o.put("cg_mm", s.cgMm)
        if (s.cd != null) o.put("cd", s.cd)
        return o
    }

    // Takes the values in "o" and uses the old design for anything that is missing.
    fun fromJson(o: JSONObject, base: RocketSpec): RocketSpec {
        fun num(key: String, fallback: Double): Double {
            if (!o.has(key) || o.isNull(key)) return fallback
            val v = o.optDouble(key, Double.NaN)
            return if (v.isNaN() || v <= 0.0) fallback else v
        }
        return RocketSpec(
            num("diameter_mm", base.diameterMm),
            num("length_mm", base.lengthMm),
            num("nose_mm", base.noseMm),
            if (o.has("nose_shape")) NoseShape.from(o.optString("nose_shape")) else base.noseShape,
            o.optInt("fins", base.finCount).let { if (it in 3..4) it else base.finCount },
            num("root_mm", base.rootMm),
            num("tip_mm", base.tipMm),
            num("span_mm", base.spanMm),
            if (o.has("sweep_mm")) o.optDouble("sweep_mm", base.sweepMm).coerceAtLeast(0.0) else base.sweepMm,
            num("mass_g", base.massG),
            if (o.has("cg_mm") && o.optDouble("cg_mm", 0.0) > 0.0) o.optDouble("cg_mm") else base.cgMm,
            if (o.has("cd") && o.optDouble("cd", 0.0) > 0.0) o.optDouble("cd") else base.cd,
            num("rod_mm", base.railMm)
        )
    }

    fun load(ctx: Context): Pair<RocketSpec, String> {
        val raw = prefs(ctx).getString("rocket_design", null) ?: return Pair(alpha3, "C6")
        return try {
            val o = JSONObject(raw)
            Pair(fromJson(o, alpha3), o.optString("motor", "C6"))
        } catch (e: Exception) {
            Pair(alpha3, "C6")
        }
    }

    fun save(ctx: Context, s: RocketSpec, motor: String) {
        prefs(ctx).edit().putString("rocket_design", toJson(s, motor).toString()).apply()
    }

    // The voice command. Anything not said keeps the previous design.
    fun answer(ctx: Context, reply: JSONObject): String {
        val (old, oldMotor) = load(ctx)
        val spec = fromJson(reply, old)
        val motorSaid = reply.optString("motor", "").trim()
        if (motorSaid.equals("all", true) || motorSaid.equals("compare", true) || motorSaid.contains("best", true)) {
            save(ctx, spec, oldMotor)
            return RocketReport.compare(spec)
        }
        val motor = (if (motorSaid.isNotEmpty()) Motors.find(motorSaid) else null) ?: Motors.find(oldMotor) ?: Motors.all[3]
        if (motorSaid.isNotEmpty() && Motors.find(motorSaid) == null) {
            return "I do not know the motor $motorSaid. I know " + Motors.all.joinToString(", ") { it.name } + "."
        }
        save(ctx, spec, motor.name)
        return RocketReport.spoken(motor, RocketSim.fly(spec, motor))
    }
}
