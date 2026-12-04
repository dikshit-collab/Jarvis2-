package com.jarvis.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import org.json.JSONObject
import java.util.Locale

// A message that is waiting for the user to say "yes".
class PendingMsg(
    val app: String,          // "whatsapp" or "instagram"
    val displayName: String,  // who it goes to, as shown to the user
    val target: String,       // WhatsApp: phone number (digits). Instagram: username
    val text: String,
    val at: Long
)

class Prepared(val msg: PendingMsg?, val error: String?)

class SendResult(val spoken: String, val note: String?)

// Instagram usernames you save for your contacts, for example "Rahul" -> "rahul_123".
object InstagramNames {

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun all(ctx: Context): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val raw = prefs(ctx).getString("insta_names", null) ?: return out
        try {
            val o = JSONObject(raw)
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = o.optString(k)
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun save(ctx: Context, map: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        prefs(ctx).edit().putString("insta_names", o.toString()).apply()
    }

    fun put(ctx: Context, name: String, username: String) {
        val n = name.trim()
        val u = username.trim().removePrefix("@")
        if (n.isEmpty() || u.isEmpty()) return
        val m = all(ctx)
        m[n] = u
        save(ctx, m)
    }

    fun remove(ctx: Context, name: String) {
        val m = all(ctx)
        m.remove(name)
        save(ctx, m)
    }

    // Finds the username for a name you said (nicknames and small spelling mistakes are fine).
    fun find(ctx: Context, said: String): Pair<String, String>? {
        val names = ArrayList<String>()
        names.add(said)
        for ((nick, real) in Nicknames.all(ctx)) {
            if (Commands.scoreName(said, nick) >= 70) names.add(real)
        }
        var best: Pair<String, String>? = null
        var bestScore = 0
        for ((key, user) in all(ctx)) {
            for (n in names) {
                val sc = Commands.scoreLabel(n, key)
                if (sc >= 70 && sc > bestScore) {
                    bestScore = sc
                    best = Pair(key, user)
                }
            }
        }
        return best
    }
}

// Sending messages in WhatsApp and Instagram. Nothing is sent before the user says "yes".
object Messaging {

    private const val WHATSAPP = "com.whatsapp"
    private const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    private const val INSTAGRAM = "com.instagram.android"

    private fun installed(ctx: Context, pkg: String): Boolean {
        return try {
            ctx.packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (e: Exception) {
            false
        }
    }

    // WhatsApp wants the full international number, digits only.
    private fun whatsappNumber(ctx: Context, raw: String): String {
        val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val iso = (tm?.simCountryIso?.takeIf { it.isNotEmpty() }
            ?: tm?.networkCountryIso?.takeIf { it.isNotEmpty() }
            ?: Locale.getDefault().country).uppercase()
        val e164 = try {
            PhoneNumberUtils.formatNumberToE164(raw, iso)
        } catch (e: Exception) {
            null
        }
        return (e164 ?: raw).filter { it.isDigit() }
    }

    // Step 1: find who the message goes to. Nothing is sent here.
    fun prepare(a: CmdEnv, appRaw: String, contact: String, text: String): Prepared {
        val app = if (appRaw.lowercase().contains("insta")) "instagram" else "whatsapp"
        if (text.isBlank()) return Prepared(null, "I did not catch the message")
        if (contact.isBlank()) return Prepared(null, "Who should I message?")

        if (app == "instagram") {
            val found = InstagramNames.find(a.ctx, contact)
                ?: return Prepared(
                    null,
                    "I do not have an Instagram username for $contact. Add it in Settings, Instagram usernames"
                )
            if (!installed(a.ctx, INSTAGRAM)) return Prepared(null, "Instagram is not installed")
            return Prepared(PendingMsg("instagram", found.first, found.second, text.trim(), now()), null)
        }

        if (a.ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            a.askPerms(arrayOf(Manifest.permission.READ_CONTACTS))
            return Prepared(null, "Allow the contacts permission, then ask me again")
        }
        if (!installed(a.ctx, WHATSAPP) && !installed(a.ctx, WHATSAPP_BUSINESS)) {
            return Prepared(null, "WhatsApp is not installed")
        }
        val r = Commands.resolveContact(a.ctx, contact)
        val number = r.number ?: return Prepared(null, r.note)
        val digits = whatsappNumber(a.ctx, number)
        if (digits.length < 7) return Prepared(null, "${r.name} does not have a usable phone number")
        return Prepared(PendingMsg("whatsapp", r.name, digits, text.trim(), now()), null)
    }

    private fun now() = System.currentTimeMillis()

    // Step 2: the user said yes. Open the chat and (if allowed) press Send.
    fun send(a: CmdEnv, p: PendingMsg): SendResult {
        appCtx = a.ctx.applicationContext
        val svc = Access.await(a.ctx, 1500)
        val canTap = svc != null && svc.canReadWindows()

        if (p.app == "instagram") {
            try {
                val cm = a.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Jarvis message", p.text))
            } catch (e: Exception) {
            }
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/" + p.target))
            i.setPackage(INSTAGRAM)
            try {
                a.launch(i)
            } catch (e: Exception) {
                return SendResult("I could not open Instagram.", "Could not open Instagram")
            }
            return if (canTap) {
                svc!!.autoSend(INSTAGRAM, p.text, i)
                SendResult("Sending it to ${p.displayName}.", "Instagram message to ${p.displayName}")
            } else {
                SendResult(
                    "I opened the chat and copied your message. Paste it and tap send.",
                    accessibilityHint(svc)
                )
            }
        }

        val pkg = if (installed(a.ctx, WHATSAPP)) WHATSAPP else WHATSAPP_BUSINESS
        val uri = Uri.parse("https://wa.me/" + p.target + "?text=" + Uri.encode(p.text))
        val i = Intent(Intent.ACTION_VIEW, uri)
        i.setPackage(pkg)
        try {
            a.launch(i)
        } catch (e: Exception) {
            return SendResult("I could not open WhatsApp.", "Could not open WhatsApp")
        }
        return if (canTap) {
            svc!!.autoSend(pkg, null, i)
            SendResult("Sending it to ${p.displayName}.", "WhatsApp message to ${p.displayName}")
        } else {
            SendResult("I opened the chat with your message. Tap send.", accessibilityHint(svc))
        }
    }

    private fun accessibilityHint(svc: JarvisAccessibilityService?): String {
        return if (svc == null) {
            "Jarvis could not press send: " + Access.explain(appCtx)
        } else {
            "Turn Jarvis off and on again in Accessibility settings, so it can press send"
        }
    }

    private lateinit var appCtx: Context

    // The chat of this message, so a notification can open it with one tap.
    fun chatIntent(p: PendingMsg): Intent {
        return if (p.app == "instagram") {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/" + p.target)).setPackage(INSTAGRAM)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + p.target + "?text=" + Uri.encode(p.text)))
        }
    }
}
