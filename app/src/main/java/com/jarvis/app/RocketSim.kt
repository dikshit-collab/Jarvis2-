package com.jarvis.app

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Model rocket design: stability (Barrowman equations) and a flight simulation straight up.
// No Android code in here, so it can be tested on its own.
// These are first-order estimates for hobby design and learning, not a replacement for test flights.

enum class NoseShape(val label: String, val cpFraction: Double, val cdPressure: Double) {
    CONICAL("conical", 0.667, 0.10),
    OGIVE("ogive", 0.466, 0.05),
    ELLIPTICAL("elliptical", 0.333, 0.06),
    PARABOLIC("parabolic", 0.5, 0.05);

    companion object {
        fun from(s: String): NoseShape {
            val t = s.lowercase()
            return values().firstOrNull { t.contains(it.label) } ?: OGIVE
        }
    }
}

// A commercial model rocket motor. Numbers are the published ones.
class Motor(
    val name: String,
    val maker: String,
    val diameterMm: Int,
    val lengthMm: Int,
    val impulseNs: Double,      // published total impulse
    val peakN: Double,          // published maximum thrust
    val burnS: Double,
    val totalG: Double,         // weight of the motor before use
    val propG: Double,          // weight of the propellant
    val delays: List<Int>,      // delays (seconds) it is sold with
    val maxLiftG: Double,       // maker's maximum liftoff weight (0 = not given)
    val derate: Double          // real motors give a little less than the published impulse
) {
    val effectiveImpulse: Double get() = impulseNs * derate
    val averageThrust: Double get() = effectiveImpulse / burnS

    // Thrust over time: quick peak, then a flat part, then tail-off. The flat part is set so the
    // total impulse comes out right.
    private val plateau: Double
        get() = max(0.2 * averageThrust, (averageThrust - 0.07 * peakN) / 0.85)

    fun thrustAt(t: Double): Double {
        if (t < 0.0 || t >= burnS) return 0.0
        val x = t / burnS
        val l = plateau
        return when {
            x < 0.04 -> peakN * (x / 0.04)
            x < 0.14 -> peakN + (l - peakN) * ((x - 0.04) / 0.10)
            x < 0.88 -> l
            else -> l * (1.0 - (x - 0.88) / 0.12)
        }
    }
}

object Motors {
    // Estes numbers: Estes engine chart. C6-5 weights: Estes. C6 impulse is derated to the
    // measured value (8.82 of 10 N-s). F50: Aerotech's figures, peak thrust estimated.
    val all: List<Motor> = listOf(
        Motor("1/2A3", "Estes", 13, 45, 1.25, 8.3, 0.3, 6.0, 1.75, listOf(2, 4), 28.0, 0.88),
        Motor("A8", "Estes", 18, 70, 2.5, 13.3, 0.5, 17.6, 3.12, listOf(3, 5), 57.0, 0.88),
        Motor("B6", "Estes", 18, 70, 5.0, 12.1, 0.8, 22.1, 6.24, listOf(2, 4, 6), 71.0, 0.88),
        Motor("C6", "Estes", 18, 70, 10.0, 15.3, 1.6, 24.1, 12.2, listOf(3, 5, 7), 113.0, 0.88),
        Motor("C11", "Estes", 18, 70, 10.0, 22.1, 0.8, 32.2, 11.0, listOf(3, 5), 170.0, 0.88),
        Motor("D12", "Estes", 24, 70, 20.0, 32.9, 1.6, 42.2, 24.93, listOf(3, 5, 7), 396.0, 0.88),
        Motor("F50", "Aerotech", 29, 98, 80.0, 60.0, 1.6, 83.0, 38.3, listOf(4), 0.0, 0.95)
    )

    fun find(name: String): Motor? {
        val n = name.uppercase().replace(" ", "").replace("-", "")
        // "C6", "C6-5", "estes c6 5" all find the C6
        return all.firstOrNull { n.startsWith(it.name.uppercase()) }
    }
}

class RocketSpec(
    val diameterMm: Double,
    val lengthMm: Double,       // total length, nose tip to the tail
    val noseMm: Double,
    val noseShape: NoseShape,
    val finCount: Int,
    val rootMm: Double,         // fin root chord
    val tipMm: Double,          // fin tip chord
    val spanMm: Double,         // fin height from the body
    val sweepMm: Double,        // how far the tip's front edge is behind the root's front edge
    val massG: Double,          // rocket without the motor
    val cgMm: Double?,          // balance point of the rocket without motor, from the nose tip
    val cd: Double?,            // drag coefficient (null = estimate)
    val railMm: Double          // launch rod length
)

class Stability(val cpMm: Double, val cgLaunchMm: Double, val cgBurnoutMm: Double, val marginLaunch: Double, val marginBurnout: Double, val cgGuessed: Boolean)

class SimResult(
    val lifts: Boolean,
    val apogeeM: Double,
    val tApogeeS: Double,
    val vMaxMps: Double,
    val machMax: Double,
    val maxG: Double,
    val burnoutAltM: Double,
    val burnoutVelMps: Double,
    val coastS: Double,
    val railExitMps: Double,
    val twr: Double,
    val cdUsed: Double,
    val liftoffMassG: Double,
    val stability: Stability,
    val idealDelayS: Double,
    val bestDelayS: Int,
    val warnings: List<String>,
    val times: DoubleArray,
    val altitudes: DoubleArray,
    val velocities: DoubleArray
) {
    // An unstable rocket tumbles, so a straight-up flight height means nothing.
    val flightValid: Boolean get() = stability.marginLaunch >= 0.0
}

object RocketSim {

    private const val G = 9.80665

    // Air density by height (standard atmosphere, up to 11 km).
    private fun rho(h: Double): Double = 1.225 * (1.0 - 2.25577e-5 * h).coerceAtLeast(0.3).pow(4.25588)

    fun estimateCd(s: RocketSpec): Double {
        val d = s.diameterMm
        val aRef = PI * d * d / 4.0
        val cf = 0.0050
        val bodyLen = max(0.0, s.lengthMm - s.noseMm)
        val wetted = PI * d * bodyLen + PI * d * s.noseMm * 0.55
        val friction = cf * wetted / aRef * 1.1
        val finArea = 0.5 * (s.rootMm + s.tipMm) * s.spanMm
        val fins = cf * 1.3 * (2.0 * s.finCount * finArea) / aRef
        val base = 0.12
        return (friction + fins + base + s.noseShape.cdPressure).coerceIn(0.3, 1.2)
    }

    fun stability(s: RocketSpec, m: Motor): Stability {
        val d = s.diameterMm
        val r = d / 2.0
        val n = s.finCount
        val cr = s.rootMm
        val ct = s.tipMm
        val span = s.spanMm
        val sweep = s.sweepMm

        // Barrowman: nose cone and trapezoid fins (a plain tube adds no lift in this method)
        val cnNose = 2.0
        val xNose = s.noseMm * s.noseShape.cpFraction
        val lf = sqrt(span * span + (sweep + (ct - cr) / 2.0).pow(2))
        val cnFins = (1.0 + r / (span + r)) * (4.0 * n * (span / d).pow(2)) /
            (1.0 + sqrt(1.0 + (2.0 * lf / (cr + ct)).pow(2)))
        val xRoot = s.lengthMm - cr
        val xFin = sweep / 3.0 * (cr + 2.0 * ct) / (cr + ct) + (1.0 / 6.0) * ((cr + ct) - cr * ct / (cr + ct))
        val cnTotal = cnNose + cnFins
        val cp = (cnNose * xNose + cnFins * (xRoot + xFin)) / cnTotal

        val guessed = s.cgMm == null
        val cgEmpty = s.cgMm ?: (0.5 * s.lengthMm)
        val motorCg = s.lengthMm - 0.5 * m.lengthMm
        val mEmpty = s.massG
        val cgLaunch = (mEmpty * cgEmpty + m.totalG * motorCg) / (mEmpty + m.totalG)
        val burntOut = m.totalG - m.propG
        val cgBurnout = (mEmpty * cgEmpty + burntOut * motorCg) / (mEmpty + burntOut)
        return Stability(cp, cgLaunch, cgBurnout, (cp - cgLaunch) / d, (cp - cgBurnout) / d, guessed)
    }

    // How many grams in the nose would give a safe margin (1.5 calibers)? Null if it is not needed
    // or cannot be fixed by weight alone.
    fun noseWeightNeededG(s: RocketSpec, m: Motor, targetCal: Double = 1.5): Double? {
        val st = stability(s, m)
        if (st.marginLaunch >= targetCal) return null
        val total = s.massG + m.totalG
        val targetCg = st.cpMm - targetCal * s.diameterMm
        val xBallast = s.noseMm * 0.5
        if (targetCg <= xBallast + 1.0) return null
        val extra = total * (st.cgLaunchMm - targetCg) / (targetCg - xBallast)
        return if (extra > 0.0) extra else null
    }

    fun fly(s: RocketSpec, m: Motor): SimResult {
        val cd = s.cd ?: estimateCd(s)
        val d = s.diameterMm / 1000.0
        val aRef = PI * d * d / 4.0
        val mDry = (s.massG + m.totalG - m.propG) / 1000.0
        val mProp = m.propG / 1000.0
        val ie = m.effectiveImpulse
        val liftoffMass = (s.massG + m.totalG) / 1000.0
        val stab = stability(s, m)
        val warnings = ArrayList<String>()

        val dt = 0.002
        var t = 0.0
        var h = 0.0
        var v = 0.0
        var used = 0.0
        var vMax = 0.0
        var maxG = 0.0
        var railV = -1.0
        var burnAlt = 0.0
        var burnVel = 0.0
        var burnDone = false
        val ts = ArrayList<Double>()
        val hs = ArrayList<Double>()
        val vs = ArrayList<Double>()
        var nextSample = 0.0
        val twr = m.averageThrust / (liftoffMass * G)
        var lifts = m.thrustAt(0.05) > liftoffMass * G * 0.9 || m.averageThrust > liftoffMass * G
        val rail = s.railMm / 1000.0
        var apogeeT = 0.0

        while (t < 900.0) {
            val thrust = m.thrustAt(t)
            val mass = mDry + mProp * (1.0 - min(1.0, used / ie))
            val weight = mass * G
            val drag = 0.5 * rho(h) * cd * aRef * v * kotlin.math.abs(v)
            var net = thrust - weight - drag
            if (h <= 0.0 && v <= 0.0 && net < 0.0) net = 0.0     // still sitting on the pad
            val a = net / mass
            if (t >= nextSample) {
                ts.add(t); hs.add(h); vs.add(v)
                nextSample += 0.05
            }
            v += a * dt
            h += v * dt
            if (h < 0.0) {
                h = 0.0
                if (v < 0.0) v = 0.0
            }
            used += thrust * dt
            maxG = max(maxG, (thrust - drag) / weight)
            vMax = max(vMax, v)
            if (railV < 0.0 && h >= rail) railV = v
            if (!burnDone && t >= m.burnS) {
                burnDone = true
                burnAlt = h
                burnVel = v
            }
            t += dt
            if (t > m.burnS && v <= 0.0) {
                apogeeT = t
                break
            }
            if (t > 3.0 && h <= 0.0 && v <= 0.0 && t > m.burnS) break
        }
        ts.add(t); hs.add(h); vs.add(v)
        val flew = h > 1.0 || vMax > 1.0
        lifts = lifts && flew
        if (railV < 0.0) railV = 0.0

        val coast = max(0.0, apogeeT - m.burnS)
        val best = m.delays.minByOrNull { kotlin.math.abs(it - coast) } ?: 0

        // Warnings that matter for a safe, good flight
        if (!lifts) warnings.add("This motor is too weak: the rocket does not lift off.")
        if (stab.marginLaunch < 1.0) {
            val fix = noseWeightNeededG(s, m)
            val fixText = if (fix != null) " Adding about ${fix.roundToInt()} g of weight in the nose would give 1.5 calibers." else ""
            warnings.add(
                if (stab.marginLaunch < 0.0) "UNSTABLE: the center of pressure is ahead of the balance point. It will tumble.$fixText Or use bigger fins."
                else "Marginal stability. Aim for at least 1 caliber.$fixText Or use bigger fins."
            )
        }
        if (stab.marginLaunch > 3.0) warnings.add("Very stable (over 3 calibers). It may turn into the wind; smaller fins or less nose weight help.")
        if (twr < 5.0) warnings.add("Thrust-to-weight is low (${"%.1f".format(twr)}). About 5 or more is recommended.")
        if (lifts && railV < 15.0) warnings.add("Slow leaving the launch rod (${"%.0f".format(railV)} m/s). A stronger motor or a longer rod helps. Around 15 m/s or more is recommended.")
        if (m.maxLiftG > 0.0 && liftoffMass * 1000.0 > m.maxLiftG) warnings.add("Heavier than the motor maker's maximum liftoff weight (${m.maxLiftG.toInt()} g).")
        if (s.diameterMm < m.diameterMm) warnings.add("The motor (${m.diameterMm} mm) is wider than the body.")
        if (stab.cgGuessed) warnings.add("The balance point was guessed. Balance your real rocket on a finger with the motor in, and tell me the distance from the nose tip.")

        return SimResult(
            lifts, h.coerceAtLeast(0.0).let { max(it, hs.maxOrNull() ?: it) }, apogeeT, vMax, vMax / 343.0, maxG,
            burnAlt, burnVel, coast, railV, twr, cd, liftoffMass * 1000.0, stab, coast, best, warnings,
            ts.toDoubleArray(), hs.toDoubleArray(), vs.toDoubleArray()
        )
    }
}
