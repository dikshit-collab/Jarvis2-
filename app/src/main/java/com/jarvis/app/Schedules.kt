package com.jarvis.app

import android.Manifest
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.app.Notification
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Something Jarvis will do later, at a time you said.
class Schedule(
    val id: Long,
    val whenMs: Long,
    val kind: String,        // "message", "call", "remind" or "command"
    val app: String,         // message: "whatsapp" or "instagram"
    val name: String,        // who it is for (shown to you)
    val target: String,      // message: number or username. call: number
    val text: String,        // message text or reminder text
    val summary: String,     // a few words describing the task
    val command: String,     // kind "command": the command as JSON
    var status: String       // "waiting", "due", "done" or "missed"
) {
    fun line(): String = summary + " (" + Schedules.describeTime(whenMs) + ")"
}

class Built(val schedule: Schedule?, val confirmText: String, val error: String?)

object Schedules {

    private const val ACTION_DUE = "com.jarvis.app.SCHEDULE_DUE"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    // ---------- Saved list ----------

    @Synchronized
    fun all(ctx: Context): List<Schedule> {
        val out = ArrayList<Schedule>()
        val raw = prefs(ctx).getString("schedules", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    Schedule(
                        o.optLong("id"), o.optLong("when"), o.optString("kind"), o.optString("app"),
                        o.optString("name"), o.optString("target"), o.optString("text"),
                        o.optString("summary"), o.optString("command"), o.optString("status", "waiting")
                    )
                )
            }
        } catch (e: Exception) {
        }
        return out.sortedBy { it.whenMs }
    }

    private fun save(ctx: Context, list: List<Schedule>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject().put("id", s.id).put("when", s.whenMs).put("kind", s.kind).put("app", s.app)
                    .put("name", s.name).put("target", s.target).put("text", s.text)
                    .put("summary", s.summary).put("command", s.command).put("status", s.status)
            )
        }
        prefs(ctx).edit().putString("schedules", arr.toString()).apply()
    }

    @Synchronized
    fun get(ctx: Context, id: Long): Schedule? = all(ctx).firstOrNull { it.id == id }

    @Synchronized
    fun setStatus(ctx: Context, id: Long, status: String) {
        val list = all(ctx)
        list.firstOrNull { it.id == id }?.status = status
        save(ctx, prune(list))
    }

    @Synchronized
    fun remove(ctx: Context, id: Long) {
        cancelAlarm(ctx, id)
        save(ctx, all(ctx).filter { it.id != id })
    }

    // Keeps the finished ones short.
    private fun prune(list: List<Schedule>): List<Schedule> {
        val finished = list.filter { it.status == "done" || it.status == "missed" }
            .sortedByDescending { it.whenMs }.take(10).map { it.id }.toSet()
        return list.filter { (it.status != "done" && it.status != "missed") || it.id in finished }
    }

    // ---------- Alarms ----------

    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    private fun alarmIntent(ctx: Context, id: Long): PendingIntent {
        val i = Intent(ctx, ScheduleReceiver::class.java)
        i.action = ACTION_DUE
        i.putExtra("id", id)
        i.data = Uri.parse("jarvis://schedule/$id")
        return PendingIntent.getBroadcast(
            ctx, (id % 1000000000L).toInt(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun setAlarm(ctx: Context, s: Schedule) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmIntent(ctx, s.id)
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.whenMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.whenMs, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.whenMs, pi)
        }
    }

    private fun cancelAlarm(ctx: Context, id: Long) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(alarmIntent(ctx, id))
        } catch (e: Exception) {
        }
    }

    // After a restart: set the alarms again, and handle the ones that came due meanwhile.
    fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        for (s in all(ctx)) {
            if (s.status == "waiting" && s.whenMs > now) setAlarm(ctx, s)
        }
        Handler(Looper.getMainLooper()).post { ScheduleRunner.runDue(ctx) }
    }

    // ---------- Time helpers ----------

    private fun parseWhen(s: String): Long? {
        val formats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss")
        for (f in formats) {
            try {
                val df = SimpleDateFormat(f, Locale.US)
                df.isLenient = false
                val d = df.parse(s.trim())
                if (d != null) return d.time
            } catch (e: Exception) {
            }
        }
        return null
    }

    // "today at 9:00 AM", "tomorrow at 9:00 AM" or "Thursday, 3 December at 9:00 AM".
    fun describeTime(ms: Long): String {
        val t = Calendar.getInstance()
        t.timeInMillis = ms
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance()
        tomorrow.add(Calendar.DAY_OF_YEAR, 1)
        val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(ms))
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(t, today) -> "today at $clock"
            same(t, tomorrow) -> "tomorrow at $clock"
            else -> SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date(ms)) + " at " + clock
        }
    }

    // ---------- Building a schedule from what the AI understood ----------

    // Nothing is saved here. The user has to say "yes" first.
    fun build(a: CmdEnv, reply: JSONObject): Built {
        val now = System.currentTimeMillis()
        val ms = parseWhen(reply.optString("when")) ?: return Built(null, "", "I did not understand the date and time")
        if (ms < now + 30000L) return Built(null, "", "That time has already passed")
        if (ms > now + 400L * 24 * 3600 * 1000) return Built(null, "", "That is too far ahead")
        val task = reply.optJSONObject("task") ?: return Built(null, "", "I did not understand what to do then")
        val action = task.optString("action").trim().lowercase()
        val whenText = describeTime(ms)
        val id = now

        when (action) {
            "message" -> {
                val prep = Messaging.prepare(a, task.optString("app"), task.optString("contact"), task.optString("text"))
                val m = prep.msg ?: return Built(null, "", prep.error ?: "I could not prepare that message")
                val appName = if (m.app == "instagram") "Instagram" else "WhatsApp"
                val s = Schedule(id, ms, "message", m.app, m.displayName, m.target, m.text, "$appName message to ${m.displayName}", "", "waiting")
                return Built(s, "Scheduling a $appName message to ${m.displayName} for $whenText: ${m.text}. Say yes to confirm.", null)
            }
            "call" -> {
                val who = task.optString("contact").trim()
                if (who.isEmpty()) return Built(null, "", "Who should I call?")
                if (a.ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    a.askPerms(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE))
                    return Built(null, "", "Allow the permissions, then ask me again")
                }
                val digitsOnly = who.none { it.isLetter() }
                var shownName = who
                var number = who
                if (!digitsOnly) {
                    val r = Commands.resolveContact(a.ctx, who)
                    number = r.number ?: return Built(null, "", r.note)
                    shownName = r.name
                }
                val s = Schedule(id, ms, "call", "", shownName, number, "", "Call to $shownName", "", "waiting")
                return Built(s, "Scheduling a call to $shownName for $whenText. Say yes to confirm.", null)
            }
            "remind", "reminder" -> {
                val text = task.optString("text").trim()
                if (text.isEmpty()) return Built(null, "", "What should I remind you about?")
                val s = Schedule(id, ms, "remind", "", "", "", text, "Reminder: $text", "", "waiting")
                return Built(s, "Scheduling a reminder for $whenText: $text. Say yes to confirm.", null)
            }
            "", "answer", "schedule" -> return Built(null, "", "I did not understand what to do then")
            else -> {
                val summary = reply.optString("summary").trim().ifEmpty { action }
                val s = Schedule(id, ms, "command", "", "", "", "", summary, task.toString(), "waiting")
                return Built(s, "Scheduling: $summary, for $whenText. Say yes to confirm.", null)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        return Built(null, "", "I could not set that up")
    }

    // The user said yes: save it and set the alarm. Returns what to say, and an optional note.
    fun confirm(ctx: Context, s: Schedule, askPerms: (Array<String>) -> Unit): Pair<String, String?> {
        val list = ArrayList(all(ctx))
        list.add(s)
        save(ctx, prune(list))
        setAlarm(ctx, s)
        var note: String? = null
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askPerms(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            note = "Allow notifications so Jarvis can tell you when it runs"
        } else if (!canExact(ctx)) {
            note = "Allow exact alarms in Jarvis Settings so it runs exactly on time"
        }
        return Pair("Done, boss. I will do it ${describeTime(s.whenMs)}.", note)
    }
}

// Receives the alarm when a schedule is due.
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        if (id == 0L) return
        // Keep the app alive for a few seconds, so the task can start and finish.
        val pending = goAsync()
        ScheduleRunner.onDue(ctx.applicationContext, id)
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                pending.finish()
            } catch (e: Exception) {
            }
        }, 9000)
    }
}

// After a restart or an app update: set the alarms again.
class ScheduleBootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Schedules.rescheduleAll(ctx.applicationContext)
    }
}

// Does the scheduled tasks when they are due.
object ScheduleRunner {

    private const val CHANNEL = "jarvis_schedule"

    fun unlocked(ctx: Context): Boolean {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isInteractive && !km.isKeyguardLocked
    }

    // How late a task may still run (a birthday message late is fine, a call hours late is not).
    private fun maxLate(kind: String): Long =
        if (kind == "message" || kind == "remind") 12L * 3600 * 1000 else 60L * 60 * 1000

    fun onDue(ctx: Context, id: Long) {
        val s = Schedules.get(ctx, id) ?: return
        if (s.status != "waiting") return
        Schedules.setStatus(ctx, id, "due")
        runDue(ctx)
    }

    // Runs everything that is due, if the phone is unlocked. If it is locked, Jarvis
    // leaves a notification and runs the task as soon as you unlock the phone.
    fun runDue(ctx: Context) {
        val now = System.currentTimeMillis()
        val due = Schedules.all(ctx).filter { it.status == "due" || (it.status == "waiting" && it.whenMs <= now) }
        for (s in due) {
            if (now - s.whenMs > maxLate(s.kind)) {
                Schedules.setStatus(ctx, s.id, "missed")
                notifyUser(ctx, s.id.toInt(), "Missed: " + s.summary, "Jarvis could not do this on time.")
                continue
            }
            if (!unlocked(ctx)) {
                Schedules.setStatus(ctx, s.id, "due")
                notifyUser(ctx, s.id.toInt(), "Scheduled: " + s.summary, "Unlock your phone and Jarvis will do it.")
                continue
            }
            execute(ctx, s)
        }
    }

    fun execute(ctx: Context, s: Schedule) {
        Schedules.setStatus(ctx, s.id, "done")
        val launch: (Intent) -> Unit = { i ->
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
        val env = CmdEnv(ctx, launch) { p ->
            val i = Intent(ctx, MainActivity::class.java)
            i.putExtra("ask_perms", p)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            try {
                ctx.startActivity(i)
            } catch (e: Exception) {
            }
        }
        // Show the card first. Android only lets an app open other apps from the background
        // when it has a window on screen, so the task starts a moment later.
        ScheduleNotice.show(ctx, "JARVIS SCHEDULE\n" + s.summary, 9000)
        Handler(Looper.getMainLooper()).postDelayed({ doTask(ctx, s, env, launch) }, 1000)
    }

    private fun doTask(ctx: Context, s: Schedule, env: CmdEnv, launch: (Intent) -> Unit) {
        var note: String? = null
        var tap: Intent? = null
        try {
            when (s.kind) {
                "message" -> {
                    val pm = PendingMsg(s.app, s.name, s.target, s.text, System.currentTimeMillis())
                    tap = Messaging.chatIntent(pm)
                    val r = Messaging.send(env, pm)
                    note = r.note ?: r.spoken
                }
                "call" -> note = Commands.run(env, "call", JSONObject().put("contact", s.target))
                "remind" -> {
                    val engine = JarvisEngine(ctx, object : JarvisUi {
                        override fun orb(state: Int) {}
                        override fun status(text: String) {}
                        override fun result(text: String) {}
                        override fun idle() {}
                    }, launch, { })
                    engine.say("Reminder, boss. " + s.text)
                    note = s.text
                }
                else -> {
                    val o = JSONObject(s.command)
                    note = Commands.run(env, o.optString("action"), o)
                }
            }
        } catch (e: Exception) {
            note = "failed: " + (e.message ?: "error")
        }
        notifyUser(ctx, s.id.toInt(), "Jarvis did: " + s.summary, note ?: "Done", tap)
    }

    private fun notifyUser(ctx: Context, id: Int, title: String, text: String, tap: Intent? = null) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Schedules", NotificationManager.IMPORTANCE_HIGH))
            // If Android blocked the app from opening on its own, tapping the notification opens it.
            val target = tap?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val open = PendingIntent.getActivity(
                ctx, id, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = Notification.Builder(ctx, CHANNEL)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(id, n)
        } catch (e: Exception) {
        }
    }
}

// A small card shown on top of everything for a few seconds, while a schedule runs.
object ScheduleNotice {
    fun show(ctx: Context, text: String, ms: Long) {
        try {
            if (!Settings.canDrawOverlays(ctx)) return
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val d = ctx.resources.displayMetrics.density
            val tv = TextView(ctx)
            tv.text = text
            tv.setTextColor(Color.WHITE)
            tv.textSize = 14f
            tv.typeface = Typeface.MONOSPACE
            tv.gravity = Gravity.CENTER
            val bg = GradientDrawable()
            bg.setColor(Color.parseColor("#E6020B14"))
            bg.cornerRadius = 24 * d
            bg.setStroke((1 * d).toInt(), Color.parseColor("#3300E5FF"))
            tv.background = bg
            tv.setPadding((20 * d).toInt(), (14 * d).toInt(), (20 * d).toInt(), (14 * d).toInt())
            val lp = WindowManager.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            lp.y = (40 * d).toInt()
            wm.addView(tv, lp)
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    wm.removeView(tv)
                } catch (e: Exception) {
                }
            }, ms)
        } catch (e: Exception) {
        }
    }
}
