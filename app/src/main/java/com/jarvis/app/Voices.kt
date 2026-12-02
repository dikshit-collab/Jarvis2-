package com.jarvis.app

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// Which voice Jarvis speaks with.
object Voices {

    // The online voices (Groq Orpheus). The first three are male.
    val orpheus = listOf(
        "daniel" to "Daniel (male)",
        "austin" to "Austin (male)",
        "troy" to "Troy (male)",
        "autumn" to "Autumn (female)",
        "diana" to "Diana (female)",
        "hannah" to "Hannah (female)"
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun usePhone(ctx: Context) = prefs(ctx).getString("voice_engine", "orpheus") == "phone"

    fun orpheusName(ctx: Context): String = prefs(ctx).getString("voice_name", "daniel") ?: "daniel"

    // Used to tell the saved greeting voices apart (a new voice needs new greeting audio).
    fun tag(ctx: Context): String = if (usePhone(ctx)) "phone" else "orpheus|" + orpheusName(ctx)

    fun chooseOrpheus(ctx: Context, name: String) {
        prefs(ctx).edit().putString("voice_engine", "orpheus").putString("voice_name", name).apply()
    }

    fun choosePhone(ctx: Context) {
        prefs(ctx).edit().putString("voice_engine", "phone").apply()
    }

    fun label(ctx: Context): String {
        if (usePhone(ctx)) return "PHONE (BRITISH)"
        val n = orpheusName(ctx)
        return (orpheus.firstOrNull { it.first == n }?.second ?: n).uppercase()
    }
}

// The phone's own text-to-speech voice, tuned lower and calmer, with a British accent.
// Works offline and starts instantly.
object PhoneVoice {

    private var tts: TextToSpeech? = null
    private var ready = false

    private fun setup(ctx: Context): TextToSpeech? {
        if (ready && tts != null) return tts
        val latch = CountDownLatch(1)
        var created: TextToSpeech? = null
        Handler(Looper.getMainLooper()).post {
            created = TextToSpeech(ctx.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) ready = true
                latch.countDown()
            }
        }
        latch.await(10, TimeUnit.SECONDS)
        val t = created
        if (!ready || t == null) return null
        tts = t
        try {
            t.language = Locale.UK
            // Prefer a British male voice that works offline.
            val gb = t.voices?.filter { it.locale.language == "en" && it.locale.country == "GB" } ?: emptyList()
            val best = gb.sortedWith(
                compareBy({ !(it.name.contains("gbd") || it.name.contains("gbb")) }, { it.isNetworkConnectionRequired })
            ).firstOrNull()
            if (best != null) t.voice = best
            t.setPitch(0.8f)
            t.setSpeechRate(0.95f)
        } catch (e: Exception) {
        }
        return t
    }

    // Makes the speech as WAV bytes, or null if the phone voice is not available.
    @Synchronized
    fun synth(ctx: Context, text: String): ByteArray? {
        val t = setup(ctx) ?: return null
        val file = File(ctx.cacheDir, "pv_" + System.nanoTime() + ".wav")
        val id = "jv" + System.nanoTime()
        val latch = CountDownLatch(1)
        var ok = false
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId == id) {
                    ok = true
                    latch.countDown()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == id) latch.countDown()
            }
        })
        if (t.synthesizeToFile(text, Bundle(), file, id) != TextToSpeech.SUCCESS) return null
        latch.await(20, TimeUnit.SECONDS)
        val bytes = if (ok && file.exists()) file.readBytes() else null
        file.delete()
        return bytes
    }
}
