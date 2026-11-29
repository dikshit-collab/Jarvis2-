package com.jarvis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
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

// Always listening for "Hey Jarvis". When it hears it, it opens the Jarvis overlay
// (this needs Jarvis to be set as the default assistant).
class WakeWordService : Service() {

    companion object {
        @Volatile var running = false
        @Volatile private var instance: WakeWordService? = null
        private const val CHANNEL = "jarvis_wake"
        private const val NOTE_ID = 77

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
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null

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
        try {
            val n = buildNote("Starting...")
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
            wakeLock?.release()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    private fun buildNote(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("Jarvis")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun note(text: String) {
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
            wakeLock?.acquire()
            note("Say \"Hey Jarvis\" to wake me")
            listenLoop(model)
        } catch (e: Exception) {
            note("Wake word stopped: " + (e.message ?: "error") + ". Turn it off and on in Settings to retry.")
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        } finally {
            running = false
        }
    }

    private fun heardWakeWord(text: String): Boolean {
        val t = text.lowercase()
        return t.contains("jarvis") || t.contains("hey service")
    }

    private fun listenLoop(model: Model) {
        val rate = 16000
        val grammar = "[\"hey jarvis\", \"jarvis\", \"hey service\", \"[unk]\"]"
        val rec = Recognizer(model, rate.toFloat(), grammar)
        val minBuf = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val buf = ShortArray(2048)
        while (running) {
            if (paused) {
                Thread.sleep(300)
                continue
            }
            val ar = AudioRecord(
                MediaRecorder.AudioSource.MIC, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                Thread.sleep(2000)
                continue
            }
            ar.startRecording()
            rec.reset()
            var woke = false
            while (running && !paused) {
                val n = ar.read(buf, 0, buf.size)
                if (n <= 0) continue
                val finished = rec.acceptWaveForm(buf, n)
                val json = if (finished) rec.result else rec.partialResult
                val text = try {
                    val o = JSONObject(json)
                    if (finished) o.optString("text") else o.optString("partial")
                } catch (e: Exception) {
                    ""
                }
                if (heardWakeWord(text)) {
                    woke = true
                    break
                }
            }
            try {
                ar.stop()
            } catch (e: Exception) {
            }
            ar.release()
            if (woke) {
                paused = true
                handler.post { trigger() }
            }
        }
        rec.close()
        model.close()
    }

    private fun trigger() {
        val shown = JarvisInteractionService.show()
        if (!shown) {
            note("Set Jarvis as your default assistant so the wake word can open it")
        }
        // If the overlay never opened, start listening again.
        handler.postDelayed({
            if (!overlayOpen) paused = false
        }, 5000)
    }
}
