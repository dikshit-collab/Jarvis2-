package com.jarvis.app

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

// The small offline speech model used to hear "Hey Jarvis" (about 40 MB, downloaded once).
object WakeModel {
    private const val ZIP_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    fun dir(ctx: Context) = File(ctx.filesDir, "vosk-model")

    fun ready(ctx: Context) = File(dir(ctx), "am").exists()

    private class Counting(input: InputStream) : FilterInputStream(input) {
        var count = 0L
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) count += n
            return n
        }
    }

    fun download(ctx: Context, onProgress: (Int) -> Unit) {
        val tmp = File(ctx.filesDir, "vosk-tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        val conn = URL(ZIP_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        if (conn.responseCode !in 200..299) throw Exception("download failed (" + conn.responseCode + ")")
        val total = conn.contentLength.toLong()
        val counting = Counting(conn.inputStream)
        var lastPct = -1
        ZipInputStream(BufferedInputStream(counting)).use { zin ->
            var entry = zin.nextEntry
            val buf = ByteArray(65536)
            while (entry != null) {
                val out = File(tmp, entry.name)
                if (!out.canonicalPath.startsWith(tmp.canonicalPath)) throw Exception("bad model file")
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fo ->
                        while (true) {
                            val n = zin.read(buf)
                            if (n < 0) break
                            fo.write(buf, 0, n)
                        }
                    }
                }
                if (total > 0) {
                    val pct = (counting.count * 100 / total).toInt().coerceIn(0, 100)
                    if (pct != lastPct) {
                        lastPct = pct
                        onProgress(pct)
                    }
                }
                entry = zin.nextEntry
            }
        }
        val top = tmp.listFiles()?.firstOrNull { it.isDirectory && File(it, "am").exists() }
            ?: throw Exception("model files not found")
        dir(ctx).deleteRecursively()
        if (!top.renameTo(dir(ctx))) throw Exception("could not save the model")
        tmp.deleteRecursively()
    }
}

// Always listening for "Hey Jarvis". When it hears it, it opens the Jarvis overlay.
// It stays quiet when the phone is locked, during calls, and when another app uses the microphone.
class WakeWordService : Service() {

    companion object {
        @Volatile var running = false
        @Volatile private var instance: WakeWordService? = null
        private const val CHANNEL = "jarvis_wake"
        private const val NOTE_ID = 77
        private const val ACTION_PAUSE = "com.jarvis.app.WAKE_PAUSE"
        private const val ACTION_RESUME = "com.jarvis.app.WAKE_RESUME"
        private const val ACTION_OFF = "com.jarvis.app.WAKE_OFF"

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, WakeWordService::class.java))
            } catch (e: Exception) {
            }
        }

        fun stop(ctx: Context) {
            try {
                ctx.stopService(Intent(ctx, WakeWordService::class.java))
            } catch (e: Exception) {
            }
        }

        // The overlay needs the microphone: step aside while it is open.
        fun overlayOpened() {
            instance?.overlayOpen = true
            instance?.paused = true
        }

        fun overlayClosed() {
            instance?.overlayOpen = false
            instance?.paused = false
        }
    }

    @Volatile var paused = false
    @Volatile var overlayOpen = false
    @Volatile private var pausedUntil = 0L
    @Volatile private var currentSession = 0
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlay: WakeOverlay? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Wake word", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        when (intent?.action) {
            ACTION_PAUSE -> pausedUntil = SystemClock.uptimeMillis() + 3600000L
            ACTION_RESUME -> pausedUntil = 0L
            ACTION_OFF -> {
                getSharedPreferences("jarvis", MODE_PRIVATE).edit().putBoolean("wakeword", false).apply()
                running = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        try {
            val n = buildNote(lastNote)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTE_ID, n)
            }
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            Thread { work() }.start()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        try {
            overlay?.dismiss(true)
        } catch (e: Exception) {
        }
        try {
            wakeLock?.release()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    private var lastNote = "Starting..."

    private fun action(title: String, act: String, code: Int): Notification.Action {
        val pi = PendingIntent.getService(
            this, code, Intent(this, WakeWordService::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), title, pi
        ).build()
    }

    private fun buildNote(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(this, CHANNEL)
            .setContentTitle("Jarvis")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
        if (pausedUntil > SystemClock.uptimeMillis()) {
            b.addAction(action("Resume", ACTION_RESUME, 1))
        } else {
            b.addAction(action("Pause 1 hour", ACTION_PAUSE, 2))
        }
        b.addAction(action("Turn off", ACTION_OFF, 3))
        return b.build()
    }

    private fun note(text: String) {
        lastNote = text
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTE_ID, buildNote(text))
        } catch (e: Exception) {
        }
    }

    private fun work() {
        try {
            if (!WakeModel.ready(this)) {
                note("Downloading the wake word model (about 40 MB)...")
                WakeModel.download(this) { pct -> note("Downloading the wake word model... $pct%") }
            }
            val model = try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                Model(WakeModel.dir(this).absolutePath)
            } catch (e: Exception) {
                WakeModel.dir(this).deleteRecursively()   // broken download: fetch it again next time
                throw e
            }
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:wake")
            note("Say \"Hey Jarvis\" to wake me")
            // Get the overlay ready now, so it appears faster when you say "Hey Jarvis".
            handler.post {
                try {
                    if (overlay == null && Settings.canDrawOverlays(this)) {
                        val o = WakeOverlay(this)
                        overlay = o
                        o.prepare()
                    }
                } catch (e: Exception) {
                }
            }
            listenLoop(model)
        } catch (e: Exception) {
            note("Wake word stopped: " + (e.message ?: "error") + ". Turn it off and on in Settings to retry.")
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        } finally {
            running = false
        }
    }

    // ---------- Deciding which wake phrase was said ----------

    private var vocab = HashSet<String>()
    private var key = "jarvis"        // the name word actually used ("service" if the model lacks "jarvis")

    // Reads the words the model knows. If it does not know "jarvis", it falls back to "service".
    private fun loadVocab() {
        vocab = HashSet()
        try {
            File(WakeModel.dir(this), "graph/words.txt").forEachLine { line ->
                val word = line.substringBefore(' ').trim().lowercase()
                if (word.isNotEmpty()) vocab.add(word)
            }
        } catch (e: Exception) {
        }
        key = if (vocab.isEmpty() || vocab.contains("jarvis")) "jarvis" else "service"
    }

    private fun ph(s: String) = s.replace("jarvis", key)

    // "Jarvis alive back": answer, then keep listening for the next command.
    private fun followPhrases() = listOf("hey jarvis alive back", "hi jarvis alive back", "jarvis alive back").map { ph(it) }

    // "Jarvis alive": answer one command, then close.
    private fun oncePhrases() = listOf("hey jarvis alive", "hi jarvis alive", "jarvis alive").map { ph(it) }

    // "Hey Jarvis" also works, unless you turn it off in Settings.
    private fun heyPhrases() = listOf("hey jarvis", "hi jarvis").map { ph(it) }

    private fun heyEnabled() =
        getSharedPreferences("jarvis", MODE_PRIVATE).getBoolean("wake_hey", true)

    // The recognizer may only choose between the wake phrases, similar-sounding phrases
    // (decoys, so they do not get mistaken for a wake phrase) and "[unk]" for everything else.
    private fun buildGrammar(): String {
        val candidates = followPhrases() + oncePhrases() + heyPhrases() + listOf(
            ph("jarvis"), "hey service", "hey travis", "hey harvest", "hey harvey",
            "hey there", "hey siri", "hey google", "ok google", "okay google", "hey alexa",
            "service", "travis", "harvest", "garbage", "nervous"
        )
        val arr = JSONArray()
        val seen = HashSet<String>()
        for (c in candidates) {
            if (!seen.add(c)) continue
            if (c.split(" ").all { vocab.isEmpty() || vocab.contains(it) }) arr.put(c)
        }
        arr.put("[unk]")
        return arr.toString()
    }

    private fun level(): Int =
        getSharedPreferences("jarvis", MODE_PRIVATE).getInt("wake_level", 1).coerceIn(0, 2)

    // 0 = nothing, 1 = answer once, 2 = answer and keep listening.
    // Only finished results count (half-finished guesses cause false wake-ups).
    // level 0 = strict, 1 = normal, 2 = relaxed
    private fun wakeMode(json: String, finished: Boolean, level: Int): Int {
        if (!finished) return 0
        val o = try {
            JSONObject(json)
        } catch (e: Exception) {
            return 0
        }
        val text = o.optString("text").lowercase().trim()
        if (text.isEmpty()) return 0

        var mode = 0
        var matched = ""
        for (p in followPhrases()) {
            if (text.contains(p)) {
                mode = 2
                matched = p
                break
            }
        }
        if (mode == 0) {
            val once = if (heyEnabled()) oncePhrases() + heyPhrases() else oncePhrases()
            for (p in once) {
                if (text.contains(p)) {
                    mode = 1
                    matched = p
                    break
                }
            }
        }
        if (mode == 0 && level == 2 && heyEnabled() && text.contains(key)) {
            mode = 1
            matched = key
        }
        if (mode == 0) return 0
        if (level == 2) return mode

        // Confidence and speed of the words of the phrase
        val phraseWords = setOf("hey", "hi", key, "alive", "back")
        var minConf = 1.0
        var start = -1.0
        var end = -1.0
        val words = o.optJSONArray("result")
        if (words != null) {
            for (i in 0 until words.length()) {
                val w = words.optJSONObject(i) ?: continue
                if (w.optString("word") in phraseWords) {
                    minConf = minOf(minConf, w.optDouble("conf", 1.0))
                    val s = w.optDouble("start", -1.0)
                    val e = w.optDouble("end", -1.0)
                    if (s >= 0 && (start < 0 || s < start)) start = s
                    if (e > end) end = e
                }
            }
        }
        if (level == 1) return if (minConf >= 0.5) mode else 0

        // Strict: only the wake phrase on its own, said at a normal speed, with good confidence.
        if (text != matched) return 0
        if (minConf < 0.8) return 0
        if (start >= 0 && end > start) {
            val dur = end - start
            if (dur < 0.35 || dur > 2.8) return 0
        }
        return mode
    }

    // ---------- When listening is allowed ----------

    private var lastActiveSeen = 0L
    private var lastOtherMic = 0L

    // True if some other app is recording from the microphone right now.
    private fun otherAppRecording(): Boolean {
        return try {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.activeRecordingConfigurations.any { c ->
                val src = c.clientAudioSource
                // Ignore the phone's own built-in hotword listening ("Hey Google" and similar).
                c.clientAudioSessionId != currentSession && src != 1999 && src != 1998 && src != 1997
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun inCall(): Boolean {
        return try {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.mode != AudioManager.MODE_NORMAL
        } catch (e: Exception) {
            false
        }
    }

    // Returns why Jarvis must NOT listen right now, or null if listening is fine.
    private fun blockReason(): String? {
        val now = SystemClock.uptimeMillis()
        if (pausedUntil > now) return "Paused by you. Tap Resume to listen again"
        if (inCall()) return "Paused during a call"
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isInteractive || km.isKeyguardLocked) return "Paused while the phone is locked"
        if (paused) return "Paused while Jarvis is open"
        if (JarvisEngine.anyActive()) lastActiveSeen = now
        // Also wait a moment after Jarvis finishes talking, so he never hears himself.
        if (now - lastActiveSeen < 2000) return "Paused while Jarvis is working"
        // Another app wants the microphone: let go of it and wait until that app is done.
        if (otherAppRecording()) lastOtherMic = now
        if (now - lastOtherMic < 1500) return "Paused while another app uses the microphone"
        return null
    }

    private fun showStatus(text: String) {
        if (text != lastNote) note(text)
    }

    private fun holdLock(on: Boolean) {
        try {
            val wl = wakeLock ?: return
            if (on && !wl.isHeld) wl.acquire()
            if (!on && wl.isHeld) wl.release()
        } catch (e: Exception) {
        }
    }

    private fun listenLoop(model: Model) {
        loadVocab()
        val rate = 16000
        val rec = Recognizer(model, rate.toFloat(), buildGrammar())
        rec.setWords(true)
        val minBuf = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val buf = ShortArray(2048)
        val shownName = if (key == "jarvis") "Jarvis" else "Service"
        var lastDueCheck = 0L
        while (running) {
            // Run scheduled tasks that were waiting for the phone to be unlocked.
            val t = SystemClock.uptimeMillis()
            if (t - lastDueCheck > 5000) {
                lastDueCheck = t
                handler.post { ScheduleRunner.runDue(this) }
            }
            val reason = blockReason()
            if (reason != null) {
                // Blocked: the microphone is closed and the CPU lock is released.
                holdLock(false)
                currentSession = 0
                showStatus(reason)
                Thread.sleep(300)
                continue
            }
            holdLock(true)
            showStatus("Say \"$shownName alive\" (one command) or \"$shownName alive back\" (keeps listening)")
            val ar = AudioRecord(
                MediaRecorder.AudioSource.MIC, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                Thread.sleep(2000)
                continue
            }
            currentSession = ar.audioSessionId
            ar.startRecording()
            rec.reset()
            var wokeMode = 0
            var lastCheck = SystemClock.uptimeMillis()
            while (running) {
                val now = SystemClock.uptimeMillis()
                if (now - lastCheck > 300) {
                    lastCheck = now
                    if (blockReason() != null) break
                }
                val n = ar.read(buf, 0, buf.size)
                if (n <= 0) continue
                val finished = rec.acceptWaveForm(buf, n)
                val json = if (finished) rec.result else rec.partialResult
                val m = wakeMode(json, finished, level())
                if (m != 0) {
                    wokeMode = m
                    break
                }
            }
            try {
                ar.stop()
            } catch (e: Exception) {
            }
            ar.release()
            currentSession = 0
            if (wokeMode != 0) {
                paused = true
                val keepListening = wokeMode == 2
                handler.post { trigger(keepListening) }
            }
        }
        holdLock(false)
        rec.close()
        model.close()
    }

    // Opens Jarvis. The overlay window is used when "Display over other apps" is allowed;
    // otherwise it tries the assistant screen (needs Jarvis as default assistant).
    private fun trigger(followUp: Boolean) {
        if (Settings.canDrawOverlays(this)) {
            try {
                val o = overlay ?: WakeOverlay(this).also { overlay = it }
                overlayOpen = true
                o.show(followUp)
                return
            } catch (e: Exception) {
                overlayOpen = false
            }
        }
        val shown = JarvisInteractionService.show(followUp)
        if (!shown) {
            note("Allow \"Display over other apps\" for Jarvis so the wake word can open it")
        }
        // If nothing opened, start listening again.
        handler.postDelayed({
            if (!overlayOpen) paused = false
        }, 5000)
    }
}
