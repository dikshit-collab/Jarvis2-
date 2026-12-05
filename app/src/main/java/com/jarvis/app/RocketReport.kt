package com.jarvis.app

import kotlin.math.roundToInt

// Turns simulation results into sentences (spoken) and a text report (screen).
object RocketReport {

    private fun ft(m: Double) = (m * 3.28084).roundToInt()

    fun verdict(margin: Double): String = when {
        margin < 0.0 -> "unstable, it will tumble"
        margin < 1.0 -> "marginal, add nose weight or bigger fins"
        margin <= 3.0 -> "stable"
        else -> "very stable, it may turn into the wind"
    }

    // One short answer for the voice.
    fun spoken(m: Motor, r: SimResult): String {
        if (!r.lifts) return "With the ${m.name} motor, this rocket does not lift off. The motor is too weak for its weight."
        if (!r.flightValid) {
            val fix = r.warnings.firstOrNull { it.startsWith("UNSTABLE") } ?: "It is unstable."
            return "This design is unstable, so it would tumble and I will not give a flight height. " +
                fix.removePrefix("UNSTABLE: ").replaceFirstChar { it.uppercase() }
        }
        val sb = StringBuilder()
        sb.append("With the ${m.name} motor, it reaches about ${r.apogeeM.roundToInt()} metres, ${ft(r.apogeeM)} feet, ")
        sb.append("in ${r.tApogeeS.roundToInt()} seconds. Top speed ${r.vMaxMps.roundToInt()} metres per second. ")
        sb.append("Stability is ${"%.1f".format(r.stability.marginLaunch)} calibers: ${verdict(r.stability.marginLaunch)}. ")
        if (m.delays.isNotEmpty()) sb.append("Best delay is ${r.bestDelayS} seconds. ")
        // Only the most important warning is spoken; the rest are on the Rocket Lab screen.
        val important = r.warnings.firstOrNull { it.startsWith("UNSTABLE") || it.startsWith("Marginal") || it.startsWith("Heavier") || it.startsWith("Slow") }
        if (important != null) sb.append(important)
        return sb.toString().trim()
    }

    // Which motors suit this rocket? The best three that fly stable.
    fun compare(spec: RocketSpec): String {
        val rows = ArrayList<Pair<Motor, SimResult>>()
        for (m in Motors.all) {
            if (m.diameterMm > spec.diameterMm - 2.0) continue
            val r = RocketSim.fly(spec, m)
            if (!r.lifts || r.stability.marginLaunch < 1.0) continue
            if (m.maxLiftG > 0.0 && r.liftoffMassG > m.maxLiftG) continue
            if (r.railExitMps < 10.0) continue
            rows.add(Pair(m, r))
        }
        if (rows.isEmpty()) return "None of the motors I know both lift this rocket and keep it stable. Check the weight and the fins."
        val top = rows.sortedByDescending { it.second.apogeeM }.take(3)
        val sb = StringBuilder("Best motors for this rocket: ")
        for ((i, p) in top.withIndex()) {
            sb.append(p.first.name).append(" about ").append(p.second.apogeeM.roundToInt()).append(" metres")
            sb.append(if (i < top.size - 1) ", " else ". ")
        }
        sb.append("All three are stable. Higher is not always better: check the wind and your field size.")
        return sb.toString()
    }

    // The full report on the Rocket Lab screen.
    fun screen(spec: RocketSpec, m: Motor, r: SimResult): String {
        val st = r.stability
        val sb = StringBuilder()
        sb.append("MOTOR  ${m.maker} ${m.name}  (${m.diameterMm} mm)\n\n")
        if (!r.lifts) {
            sb.append("DOES NOT LIFT OFF\n")
        } else if (!r.flightValid) {
            sb.append("UNSTABLE: IT WOULD TUMBLE.\nNo flight height is given for an unstable rocket.\n")
        } else {
            sb.append("APOGEE        ${r.apogeeM.roundToInt()} m  (${ft(r.apogeeM)} ft)\n")
            sb.append("TIME TO TOP   ${"%.1f".format(r.tApogeeS)} s\n")
            sb.append("TOP SPEED     ${r.vMaxMps.roundToInt()} m/s  (Mach ${"%.2f".format(r.machMax)})\n")
            sb.append("MAX G         ${"%.1f".format(r.maxG)}\n")
            sb.append("BURNOUT       ${r.burnoutAltM.roundToInt()} m, ${r.burnoutVelMps.roundToInt()} m/s\n")
            sb.append("COAST         ${"%.1f".format(r.coastS)} s  (best delay ${r.bestDelayS} s)\n")
            sb.append("OFF THE ROD   ${"%.0f".format(r.railExitMps)} m/s\n")
            sb.append("THRUST/WEIGHT ${"%.1f".format(r.twr)}\n")
        }
        sb.append("LIFTOFF MASS  ${"%.0f".format(r.liftoffMassG)} g\n")
        sb.append("DRAG (Cd)     ${"%.2f".format(r.cdUsed)}${if (spec.cd == null) " (estimated)" else ""}\n\n")
        sb.append("STABILITY\n")
        sb.append("CENTER OF PRESSURE  ${"%.0f".format(st.cpMm)} mm from nose\n")
        sb.append("BALANCE POINT       ${"%.0f".format(st.cgLaunchMm)} mm${if (st.cgGuessed) " (guessed)" else ""}\n")
        sb.append("MARGIN AT LAUNCH    ${"%.2f".format(st.marginLaunch)} calibers: ${verdict(st.marginLaunch)}\n")
        sb.append("MARGIN AT BURNOUT   ${"%.2f".format(st.marginBurnout)} calibers\n")
        if (r.warnings.isNotEmpty()) {
            sb.append("\nNOTES\n")
            for (w in r.warnings) sb.append("- ").append(w).append("\n")
        }
        return sb.toString()
    }
}
