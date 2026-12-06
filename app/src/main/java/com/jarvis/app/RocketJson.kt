package com.jarvis.app

import java.util.Locale

// The results as JSON text for the 3D screen. Written by hand, so it can be tested without Android.
object RocketJson {

    private fun q(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                else -> if (c.code < 32) sb.append(' ') else sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    private fun n(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "0"
        return String.format(Locale.US, "%.3f", v)
    }

    fun motors(): String =
        Motors.all.joinToString(",", "[", "]") {
            "{\"name\":" + q(it.name) + ",\"maker\":" + q(it.maker) + ",\"diameter\":" + it.diameterMm +
                ",\"length\":" + it.lengthMm + ",\"impulse\":" + n(it.impulseNs) + ",\"burn\":" + n(it.burnS) +
                ",\"delays\":" + it.delays.joinToString(",", "[", "]") + "}"
        }

    fun result(spec: RocketSpec, m: Motor, r: SimResult): String {
        val st = r.stability
        val sb = StringBuilder("{\"ok\":true")
        sb.append(",\"motor\":").append(q(m.name))
        sb.append(",\"lifts\":").append(r.lifts)
        sb.append(",\"valid\":").append(r.flightValid)
        sb.append(",\"apogee_m\":").append(n(r.apogeeM))
        sb.append(",\"t_apogee_s\":").append(n(r.tApogeeS))
        sb.append(",\"vmax_mps\":").append(n(r.vMaxMps))
        sb.append(",\"mach\":").append(n(r.machMax))
        sb.append(",\"max_g\":").append(n(r.maxG))
        sb.append(",\"burnout_alt_m\":").append(n(r.burnoutAltM))
        sb.append(",\"burnout_v\":").append(n(r.burnoutVelMps))
        sb.append(",\"coast_s\":").append(n(r.coastS))
        sb.append(",\"rail_mps\":").append(n(r.railExitMps))
        sb.append(",\"twr\":").append(n(r.twr))
        sb.append(",\"cd\":").append(n(r.cdUsed))
        sb.append(",\"mass_g\":").append(n(r.liftoffMassG))
        sb.append(",\"cp_mm\":").append(n(st.cpMm))
        sb.append(",\"cg_mm\":").append(n(st.cgLaunchMm))
        sb.append(",\"cg_guessed\":").append(st.cgGuessed)
        sb.append(",\"margin\":").append(n(st.marginLaunch))
        sb.append(",\"margin_burnout\":").append(n(st.marginBurnout))
        sb.append(",\"verdict\":").append(q(RocketReport.verdict(st.marginLaunch)))
        sb.append(",\"delay_best\":").append(r.bestDelayS)
        sb.append(",\"burn_s\":").append(n(m.burnS))
        sb.append(",\"warnings\":").append(r.warnings.joinToString(",", "[", "]") { q(it) })
        // at most about 260 points for the graph
        val total = r.times.size
        val stride = if (total > 260) (total / 260) + 1 else 1
        val idx = (0 until total step stride).toMutableList()
        if (idx.last() != total - 1) idx.add(total - 1)
        sb.append(",\"series\":{\"t\":").append(idx.joinToString(",", "[", "]") { n(r.times[it]) })
        sb.append(",\"h\":").append(idx.joinToString(",", "[", "]") { n(r.altitudes[it]) })
        sb.append(",\"v\":").append(idx.joinToString(",", "[", "]") { n(r.velocities[it]) })
        sb.append("}}")
        return sb.toString()
    }

    fun error(message: String): String = "{\"ok\":false,\"error\":" + q(message) + "}"

    // Every motor in this rocket: height, and whether it flies straight.
    fun compare(spec: RocketSpec): String {
        val parts = ArrayList<String>()
        for (m in Motors.all) {
            if (m.diameterMm > spec.diameterMm - 2.0) continue
            val r = RocketSim.fly(spec, m)
            val stable = r.stability.marginLaunch >= 1.0
            parts.add(
                "{\"name\":" + q(m.name) + ",\"lifts\":" + (r.lifts && r.flightValid) +
                    ",\"apogee_m\":" + n(if (r.flightValid) r.apogeeM else 0.0) + ",\"stable\":" + stable + "}"
            )
        }
        return parts.joinToString(",", "[", "]")
    }
}
