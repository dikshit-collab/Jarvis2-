package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max

// Draws height (cyan) and speed (orange) against time.
class RocketChart(ctx: Context) : View(ctx) {
    var times = DoubleArray(0)
    var heights = DoubleArray(0)
    var speeds = DoubleArray(0)

    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grid = Paint()

    init {
        line.style = Paint.Style.STROKE
        line.strokeWidth = 4f
        text.textSize = 28f
        text.typeface = Typeface.MONOSPACE
        grid.color = Color.parseColor("#2200E5FF")
        grid.strokeWidth = 2f
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val pl = 10f
        val pb = 40f
        val pt = 40f
        c.drawLine(pl, h - pb, w, h - pb, grid)
        c.drawLine(pl, pt, pl, h - pb, grid)
        if (times.size < 2) return
        val tMax = max(times.last(), 0.1)
        val hMax = max(heights.maxOrNull() ?: 1.0, 1.0)
        val vMax = max(speeds.maxOrNull() ?: 1.0, 1.0)
        fun draw(values: DoubleArray, top: Double, color: Int) {
            val p = Path()
            for (i in times.indices) {
                val x = pl + (w - pl - 10f) * (times[i] / tMax).toFloat()
                val y = (h - pb) - (h - pb - pt) * (values[i].coerceAtLeast(0.0) / top).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            line.color = color
            c.drawPath(p, line)
        }
        draw(heights, hMax, Color.parseColor("#00E5FF"))
        draw(speeds, vMax, Color.parseColor("#FFB74D"))
        text.color = Color.parseColor("#00E5FF")
        c.drawText("height  max ${hMax.toInt()} m", pl + 6f, 30f, text)
        text.color = Color.parseColor("#FFB74D")
        c.drawText("speed  max ${vMax.toInt()} m/s", w / 2f, 30f, text)
        text.color = Color.parseColor("#4DB6C4")
        c.drawText("0 s", pl, h - 8f, text)
        c.drawText("${"%.1f".format(tMax)} s", w - 150f, h - 8f, text)
    }
}

// The Rocket Lab: design a model rocket, pick a commercial motor, see how high it goes
// and whether it flies straight.
class RocketActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val dim = Color.parseColor("#4DB6C4")
    private val fields = LinkedHashMap<String, EditText>()
    private var noseShape = NoseShape.OGIVE
    private var fins = 3
    private var motorName = "C6"
    private lateinit var shapeBtn: TextView
    private lateinit var finsBtn: TextView
    private lateinit var motorBtn: TextView
    private lateinit var report: TextView
    private lateinit var chart: RocketChart
    private lateinit var box: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#020B14")
        window.navigationBarColor = Color.parseColor("#020B14")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#020B14"))
        root.setPadding(dp(20), dp(40), dp(20), dp(10))

        val title = TextView(this)
        title.text = "ROCKET LAB"
        title.setTextColor(cyan)
        title.textSize = 22f
        title.typeface = Typeface.MONOSPACE
        title.letterSpacing = 0.3f
        title.gravity = Gravity.CENTER
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Model rockets with ready-made motors. These are first-order estimates for learning and design. They do not replace test flights. Use only certified motors, never change them, and follow your country's model rocket safety code. You can also say \"Jarvis, what is the apogee with a B6 motor?\""
        hint.setTextColor(dim)
        hint.textSize = 11f
        hint.typeface = Typeface.MONOSPACE
        hint.setPadding(0, dp(8), 0, dp(8))
        root.addView(hint)

        val scroll = ScrollView(this)
        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        scroll.addView(box)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        button("LOAD EXAMPLE: ESTES ALPHA III") { fill(RocketLab.alpha3, "C6") }

        field("diameter_mm", "BODY DIAMETER (mm)")
        field("length_mm", "TOTAL LENGTH (mm)")
        field("nose_mm", "NOSE CONE LENGTH (mm)")
        shapeBtn = button("") {
            val all = NoseShape.values()
            noseShape = all[(noseShape.ordinal + 1) % all.size]
            refreshButtons()
        }
        finsBtn = button("") {
            fins = if (fins == 3) 4 else 3
            refreshButtons()
        }
        field("root_mm", "FIN ROOT CHORD (mm)")
        field("tip_mm", "FIN TIP CHORD (mm)")
        field("span_mm", "FIN HEIGHT (mm)")
        field("sweep_mm", "FIN SWEEP (mm)")
        field("mass_g", "ROCKET WEIGHT, NO MOTOR (g)")
        field("cg_mm", "BALANCE POINT FROM NOSE (mm, optional)")
        field("cd", "DRAG COEFFICIENT (optional)")
        field("rod_mm", "LAUNCH ROD LENGTH (mm)")
        motorBtn = button("") { pickMotor() }

        button("SIMULATE") { simulate() }

        report = TextView(this)
        report.setTextColor(Color.WHITE)
        report.textSize = 12f
        report.typeface = Typeface.MONOSPACE
        report.setPadding(0, dp(12), 0, dp(8))
        box.addView(report)

        chart = RocketChart(this)
        box.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))

        val (spec, motor) = RocketLab.load(this)
        fill(spec, motor)
        simulate()
    }

    private fun field(key: String, label: String) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4), 0, dp(4))
        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.WHITE)
        l.textSize = 11f
        l.typeface = Typeface.MONOSPACE
        row.addView(l, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val e = EditText(this)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        e.setTextColor(cyan)
        e.textSize = 14f
        e.typeface = Typeface.MONOSPACE
        e.gravity = Gravity.END
        e.setSingleLine()
        row.addView(e, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(row)
        fields[key] = e
    }

    private fun button(text: String, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(cyan)
        t.textSize = 13f
        t.typeface = Typeface.MONOSPACE
        t.setPadding(dp(4), dp(14), dp(4), dp(14))
        t.setOnClickListener { onClick() }
        box.addView(t)
        return t
    }

    private fun num(key: String): Double? = fields[key]?.text?.toString()?.trim()?.toDoubleOrNull()

    private fun fill(s: RocketSpec, motor: String) {
        fun put(key: String, v: Double?) {
            fields[key]?.setText(if (v == null) "" else (if (v == Math.floor(v)) v.toInt().toString() else "%.1f".format(v)))
        }
        put("diameter_mm", s.diameterMm)
        put("length_mm", s.lengthMm)
        put("nose_mm", s.noseMm)
        put("root_mm", s.rootMm)
        put("tip_mm", s.tipMm)
        put("span_mm", s.spanMm)
        put("sweep_mm", s.sweepMm)
        put("mass_g", s.massG)
        put("cg_mm", s.cgMm)
        put("cd", s.cd)
        put("rod_mm", s.railMm)
        noseShape = s.noseShape
        fins = s.finCount
        motorName = motor
        refreshButtons()
    }

    private fun refreshButtons() {
        shapeBtn.text = "NOSE SHAPE: " + noseShape.label.uppercase() + "   (tap to change)"
        finsBtn.text = "NUMBER OF FINS: $fins   (tap to change)"
        val m = Motors.find(motorName)
        motorBtn.text = "MOTOR: " + (if (m != null) m.maker + " " + m.name else motorName) + "   (tap to change)"
    }

    private fun pickMotor() {
        val names = Motors.all.map { it.maker + " " + it.name + "  (" + it.diameterMm + " mm)" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Motor")
            .setItems(names) { _, i ->
                motorName = Motors.all[i].name
                refreshButtons()
            }
            .show()
    }

    private fun simulate() {
        val d = num("diameter_mm")
        val l = num("length_mm")
        val n = num("nose_mm")
        val r = num("root_mm")
        val t = num("tip_mm")
        val sp = num("span_mm")
        val w = num("mass_g")
        if (d == null || l == null || n == null || r == null || t == null || sp == null || w == null || d <= 0 || l <= 0 || w <= 0) {
            report.text = "Fill in the sizes and the weight first."
            return
        }
        if (n >= l || r > l) {
            report.text = "The nose and the fins must be shorter than the whole rocket."
            return
        }
        val spec = RocketSpec(
            d, l, n, noseShape, fins, r, t, sp, num("sweep_mm") ?: 0.0, w,
            num("cg_mm"), num("cd")?.takeIf { it > 0 }, num("rod_mm") ?: 900.0
        )
        val motor = Motors.find(motorName) ?: Motors.all[3]
        RocketLab.save(this, spec, motor.name)
        val res = RocketSim.fly(spec, motor)
        report.text = RocketReport.screen(spec, motor, res)
        if (res.flightValid) {
            chart.times = res.times
            chart.heights = res.altitudes
            chart.speeds = res.velocities
        } else {
            chart.times = DoubleArray(0)
        }
        chart.invalidate()
    }
}
