package com.jarvis.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import org.json.JSONObject

// What a command needs: a way to start screens, and a way to ask for permissions.
// It works from the app screen and from the assistant overlay.
class CmdEnv(
    val ctx: Context,
    val launch: (Intent) -> Unit,
    val askPerms: (Array<String>) -> Unit
)

object Commands {

    // Runs a command. Returns a short note if something went wrong, or null if all is fine.
    fun run(a: CmdEnv, action: String, o: JSONObject): String? {
        when (action) {
            "open_app" -> {
                val name = o.optString("app").trim()
                val match = findApp(a, name)
                val intent = match.intent ?: return match.note
                a.launch(intent)
            }
            "youtube_search" -> {
                val q = o.optString("query").trim()
                if (q.isEmpty()) return "No search words heard"
                val uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
                val yt = Intent(Intent.ACTION_VIEW, uri)
                yt.setPackage("com.google.android.youtube")
                if (!startSafe(a, yt) && !startSafe(a, Intent(Intent.ACTION_VIEW, uri))) {
                    return "Could not open YouTube"
                }
            }
            "open_website" -> {
                var u = o.optString("url").trim()
                if (u.isEmpty()) return "No website given"
                if (!u.startsWith("http")) {
                    if (!u.contains(".")) u += ".com"
                    u = "https://" + u
                }
                if (!startSafe(a, Intent(Intent.ACTION_VIEW, Uri.parse(u)))) {
                    return "Could not open the website"
                }
            }
            "system" -> return SystemActions.run(a, o.optString("do"))
            "phone" -> return PhoneControl.run(
                a, o.optString("setting"), o.optString("value"), o.optString("stream")
            )
            "call" -> return doCall(a, o.optString("contact"))
            "set_alarm" -> {
                val h = o.optInt("hour", -1)
                val m = o.optInt("minute", 0)
                if (h !in 0..23 || m !in 0..59) return "I did not understand the alarm time"
                val i = Intent(AlarmClock.ACTION_SET_ALARM)
                i.putExtra(AlarmClock.EXTRA_HOUR, h)
                i.putExtra(AlarmClock.EXTRA_MINUTES, m)
                i.putExtra(AlarmClock.EXTRA_MESSAGE, o.optString("label", "Jarvis"))
                i.putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                if (!startSafe(a, i)) return "Could not set the alarm"
            }
            "set_timer" -> {
                val s = o.optInt("seconds", 0)
                if (s !in 1..86400) return "I did not understand the timer length"
                val i = Intent(AlarmClock.ACTION_SET_TIMER)
                i.putExtra(AlarmClock.EXTRA_LENGTH, s)
                i.putExtra(AlarmClock.EXTRA_MESSAGE, o.optString("label", "Jarvis"))
                i.putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                if (!startSafe(a, i)) return "Could not set the timer"
            }
            "maps_search" -> {
                val q = o.optString("query").trim()
                if (q.isEmpty()) return "No place heard"
                val uri = Uri.parse("geo:0,0?q=" + Uri.encode(q))
                val maps = Intent(Intent.ACTION_VIEW, uri)
                maps.setPackage("com.google.android.apps.maps")
                if (!startSafe(a, maps) && !startSafe(a, Intent(Intent.ACTION_VIEW, uri))) {
                    return "Could not open Maps"
                }
            }
            "directions" -> {
                val d = o.optString("destination").trim()
                if (d.isEmpty()) return "No destination heard"
                val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)))
                nav.setPackage("com.google.android.apps.maps")
                val web = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(d))
                )
                if (!startSafe(a, nav) && !startSafe(a, web)) return "Could not open Maps"
            }
            else -> {
            }
        }
        return null
    }

    private fun startSafe(a: CmdEnv, i: Intent): Boolean {
        return try {
            a.launch(i)
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---------- Finding apps (forgiving: sound and spelling do not have to be perfect) ----------

    private class AppMatch(val intent: Intent?, val note: String)

    // All apps with a launcher icon: (name, package). Jarvis itself is left out.
    fun installedApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN)
        main.addCategory(Intent.CATEGORY_LAUNCHER)
        val out = ArrayList<Pair<String, String>>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg == ctx.packageName) continue
            out.add(Pair(ri.loadLabel(pm).toString(), pkg))
        }
        return out
    }

    private fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    // Spelling that sounds alike becomes the same text ("cloud" and "claude" get close).
    private fun sound(s: String): String {
        return norm(s)
            .replace("ph", "f").replace("ck", "k").replace("c", "k")
            .replace("q", "k").replace("z", "s").replace("x", "ks")
    }

    private fun skeleton(s: String): String = sound(s).filter { it !in "aeiouy" }

    private fun similarity(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            }
        }
        return 100 - (d[a.length][b.length] * 100) / maxOf(a.length, b.length)
    }

    // How well does what you said match this name? 0 to 100.
    private fun scoreName(said: String, label: String): Int {
        val q = norm(said)
        val l = norm(label)
        if (q.isEmpty() || l.isEmpty()) return 0
        if (q == l) return 100
        if (q.length >= 3 && l.startsWith(q)) return 90
        if (q.length >= 3 && l.contains(q)) return 80
        if (l.length >= 4 && q.contains(l)) return 75
        var best = minOf(85, similarity(sound(q), sound(l)))
        val sq = skeleton(q)
        if (sq.length >= 2 && sq == skeleton(l)) best = maxOf(best, 72)
        return best
    }

    // Scores the whole name and each word of it ("Google Maps" also matches "maps").
    private fun scoreLabel(said: String, label: String): Int {
        var best = scoreName(said, label)
        for (w in label.split(" ", "-", ".")) {
            if (w.length >= 3) best = maxOf(best, scoreName(said, w) - 3)
        }
        return best
    }

    private fun findApp(a: CmdEnv, name: String): AppMatch {
        val q = name.trim()
        if (q.isEmpty()) return AppMatch(null, "Which app should I open?")
        val scored = installedApps(a.ctx)
            .map { Triple(it.first, it.second, scoreLabel(q, it.first)) }
            .filter { it.third >= 62 }
            .sortedByDescending { it.third }
        if (scored.isEmpty()) return AppMatch(null, "I could not find an app called $q")
        val top = scored[0]
        val second = scored.firstOrNull { it.second != top.second }
        if (second != null && top.third < 90 && second.third >= top.third - 4) {
            return AppMatch(null, "Did you mean ${top.first} or ${second.first}? Say the name again")
        }
        val intent = a.ctx.packageManager.getLaunchIntentForPackage(top.second)
            ?: return AppMatch(null, "I could not open ${top.first}")
        return AppMatch(intent, "")
    }

    // ---------- Calling (names do not have to be perfect) ----------

    private class PhoneRow(val contactId: Long, val name: String, val number: String, val type: Int)
    private class Resolved(val number: String?, val name: String, val note: String)

    private fun doCall(a: CmdEnv, target: String): String? {
        val t = target.trim()
        if (t.isEmpty()) return "Who should I call?"
        val hasLetters = t.any { it.isLetter() }
        val haveCall = a.ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val haveContacts = a.ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!haveCall || (hasLetters && !haveContacts)) {
            a.askPerms(
                arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)
            )
            return "Allow the permissions, then ask me again"
        }
        var number = t
        var who = ""
        if (hasLetters) {
            val r = resolveContact(a.ctx, t)
            number = r.number ?: return r.note
            who = r.name
        }
        val clean = number.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return "That number does not look right"
        a.launch(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + clean)))
        return if (who.isNotEmpty()) "Calling $who" else null
    }

    private fun loadContacts(ctx: Context): List<PhoneRow> {
        val out = ArrayList<PhoneRow>()
        val cursor = ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE
            ),
            null, null, null
        ) ?: return out
        try {
            while (cursor.moveToNext()) {
                val name = cursor.getString(1) ?: continue
                val num = cursor.getString(2) ?: continue
                out.add(PhoneRow(cursor.getLong(0), name, num, cursor.getInt(3)))
            }
        } finally {
            cursor.close()
        }
        return out
    }

    // Finds the contact you meant: nicknames first, then names by sound and spelling.
    private fun resolveContact(ctx: Context, said: String): Resolved {
        val rows = loadContacts(ctx)
        if (rows.isEmpty()) return Resolved(null, "", "No contacts with phone numbers were found")

        // 1. A nickname you set ("Puppy Boy" means Ranjit)
        var lookFor = said
        var bestNick = 0
        for ((nick, real) in Nicknames.all(ctx)) {
            val sc = scoreName(said, nick)
            if (sc >= 70 && sc > bestNick) {
                bestNick = sc
                lookFor = real
            }
        }

        // 2. Match against contact names (first name, last name or full name)
        val byContact = rows.groupBy { it.contactId }
        val scored = byContact
            .map { Triple(it.key, it.value, scoreLabel(lookFor, it.value[0].name)) }
            .filter { it.third >= 68 }
            .sortedByDescending { it.third }

        if (scored.isEmpty()) {
            return Resolved(null, "", "I could not find a contact like \"$said\"")
        }
        val top = scored[0]
        if (scored.size > 1 && scored[1].third >= top.third - 6) {
            val first = top.second[0].name
            val second = scored[1].second[0].name
            if (first != second) {
                return Resolved(null, "", "Did you mean $first or $second? Say the full name")
            }
        }

        // 3. Prefer the mobile number if the contact has several
        val pick = top.second.firstOrNull { it.type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE }
            ?: top.second[0]
        return Resolved(pick.number, pick.name, "")
    }
}
