package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import org.json.JSONObject

// One task that Jarvis is doing on the screen, for example
// "open YouTube, search Mr Beast and subscribe to his channel".
class AgentRun(val goal: String, val readOnly: Boolean = false) {
    val history = ArrayList<String>()
    var steps = 0
    var errors = 0
    var pending: JSONObject? = null     // an action that waits for the user's "yes"
}

// kind: "done", "fail", "confirm" (waiting for yes) or "stopped"
class AgentOutcome(val kind: String, val say: String)

// Looks at the screen, asks the AI what to do next, does it, and repeats.
object ScreenAgent {

    private const val MAX_STEPS = 20

    private val risky = Regex(
        "\\b(pay|payment|buy|purchase|order|checkout|transfer|send money|delete|remove|uninstall|erase|" +
            "reset|format|sign out|log out|logout|donate|withdraw)\\b",
        RegexOption.IGNORE_CASE
    )
    private val priceLike = Regex("[$€£₹]\\s?\\d|per month|/\\s?month|/\\s?year|free trial", RegexOption.IGNORE_CASE)

    private fun systemPrompt(goal: String, readOnly: Boolean): String = """
You control an Android phone to reach this goal: "$goal"

Each turn you get the current screen as lines: id|kind|label|state. Kinds: B = button or tappable, I = text input, S = scrollable area, T = text. State can include "top" or "bottom" (where on the screen it is, for example the bottom navigation bar).
Reply with ONE JSON object and nothing else. Choices:
{"do":"open_app","app":"YouTube"}
{"do":"click","id":12}
{"do":"type","id":5,"text":"mr beast"}
{"do":"enter"}   (presses the keyboard Search/Enter key)
{"do":"scroll","dir":"down"}   (or "up")
{"do":"back"}
{"do":"home"}
{"do":"wait"}   (the screen is still loading)
{"do":"done","say":"what to tell the user"}   (the goal is finished, or the answer the user asked for is on screen: put it in say)
{"do":"fail","say":"why it cannot be done"}

Rules:
- One action per turn. Use ids only from the current screen.
- If the app is not open yet, use open_app first.
- To search: tap the search icon or box, type the words, then press enter or tap the search suggestion.
- Check the screen after each action. Use "done" only when you can see the goal is achieved (for example the button now says "Subscribed").
- Never type passwords, card numbers or one-time codes. If a login or payment is needed, use "fail".
- Keep "say" short, spoken English in English letters.
""".trimIndent() + (if (readOnly) "\n- READ-ONLY task: only look and read. Never type, never tap Send, Reply, Post, Call or Share. Finish with done and put what you read in say." else "")

    private fun parse(raw: String): JSONObject? {
        val a = raw.indexOf('{')
        val b = raw.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return try {
            JSONObject(raw.substring(a, b + 1))
        } catch (e: Exception) {
            null
        }
    }

    // Is this tap something that could cost money or delete things, which the user did not ask for?
    private fun needsApproval(label: String, goal: String): Boolean {
        val m = risky.find(label)
        if (m != null && !goal.contains(m.value, true)) return true
        return priceLike.containsMatchIn(label) && !priceLike.containsMatchIn(goal)
    }

    // Runs until the goal is reached, something needs approval, or it gives up.
    // approved = true continues with the action that was waiting for "yes".
    fun run(
        ctx: Context,
        env: CmdEnv,
        run: AgentRun,
        approved: Boolean,
        llm: (String, String) -> String,
        progress: (String) -> Unit,
        stopped: () -> Boolean
    ): AgentOutcome {
        val svc = Access.await(ctx, 2500)
            ?: return AgentOutcome("fail", Access.explain(ctx))
        if (!svc.canReadWindows()) {
            return AgentOutcome("fail", "Turn Jarvis off and on again in Accessibility settings, so it can use the screen.")
        }

        // The action that was waiting for the user's yes.
        val waiting = run.pending
        run.pending = null
        if (waiting != null && approved) {
            val snap = svc.snapshot()
            val note = perform(svc, env, snap, waiting)
            run.history.add(describe(snap, waiting) + " -> " + note)
            Thread.sleep(1000)
        }

        while (run.steps < MAX_STEPS) {
            if (stopped()) return AgentOutcome("stopped", "Okay, I stopped.")
            run.steps++
            val snap = svc.snapshot()
            val user = StringBuilder()
            user.append("Step ").append(run.steps).append(" of ").append(MAX_STEPS).append(". App on screen: ")
            user.append(if (snap.pkg.isEmpty()) "(unknown)" else snap.pkg).append("\n")
            if (run.history.isNotEmpty()) {
                user.append("Actions so far:\n")
                for (h in run.history.takeLast(6)) user.append("- ").append(h).append("\n")
            }
            user.append("Screen:\n").append(snap.asText())

            val raw = try {
                llm(systemPrompt(run.goal, run.readOnly), user.toString())
            } catch (e: Exception) {
                return AgentOutcome("fail", "I could not work that out right now. " + (e.message ?: ""))
            }
            val act = parse(raw)
            if (act == null) {
                run.errors++
                if (run.errors >= 3) return AgentOutcome("fail", "I got confused and stopped.")
                run.history.add("(my last reply was not valid)")
                continue
            }

            when (act.optString("do").lowercase()) {
                "done" -> return AgentOutcome("done", act.optString("say", "Done, boss."))
                "fail" -> return AgentOutcome("fail", act.optString("say", "I could not do that."))
            }

            // Read-only tasks never type or send anything.
            if (run.readOnly) {
                val d = act.optString("do").lowercase()
                val label = if (d == "click") (snap.byId(act.optInt("id"))?.label ?: "") else ""
                if (d == "type" || d == "enter" || Regex("\\b(send|reply|post|call|share)\\b", RegexOption.IGNORE_CASE).containsMatchIn(label)) {
                    run.history.add("$d -> not allowed, this task is read-only")
                    continue
                }
            }

            // Ask first before something that could cost money or delete things.
            if (act.optString("do").lowercase() == "click") {
                val item = snap.byId(act.optInt("id"))
                if (item != null && needsApproval(item.label, run.goal)) {
                    act.put("label", item.label)
                    run.pending = act
                    return AgentOutcome("confirm", "I am about to tap \"" + item.label + "\". Say yes to confirm.")
                }
            }

            val desc = describe(snap, act)
            progress("STEP " + run.steps + ": " + desc)
            val note = perform(svc, env, snap, act)
            run.history.add("$desc -> $note")

            val pause = when (act.optString("do").lowercase()) {
                "open_app" -> 2500L
                "wait" -> 1500L
                "type" -> 700L
                else -> 1000L
            }
            Thread.sleep(pause)
        }
        return AgentOutcome("fail", "That took too many steps, so I stopped.")
    }

    private fun describe(snap: JarvisAccessibilityService.Snapshot, act: JSONObject): String {
        return when (val d = act.optString("do").lowercase()) {
            "click" -> "tap \"" + (snap.byId(act.optInt("id"))?.label ?: act.optString("label")) + "\""
            "type" -> "type \"" + act.optString("text") + "\""
            "open_app" -> "open " + act.optString("app")
            "scroll" -> "scroll " + act.optString("dir", "down")
            else -> d
        }
    }

    // Does one action. Returns a short result for the history.
    private fun perform(
        svc: JarvisAccessibilityService,
        env: CmdEnv,
        snap: JarvisAccessibilityService.Snapshot,
        act: JSONObject
    ): String {
        return try {
            when (act.optString("do").lowercase()) {
                "open_app" -> {
                    val note = Commands.run(env, "open_app", JSONObject().put("app", act.optString("app")))
                    note ?: "ok"
                }
                "click" -> {
                    val item = snap.byId(act.optInt("id")) ?: snap.byLabel(act.optString("label"))
                        ?: return "that id is not on the screen"
                    if (svc.clickItem(item)) "ok" else "tap failed"
                }
                "type" -> {
                    val item = snap.byId(act.optInt("id")) ?: return "that id is not on the screen"
                    if (svc.typeInto(item, act.optString("text"))) "ok" else "typing failed"
                }
                "enter" -> if (svc.pressEnter()) "ok" else "enter key not available, tap the search button or a suggestion"
                "scroll" -> if (svc.scroll(act.optString("dir", "down") != "up")) "ok" else "scroll failed"
                "back" -> if (svc.global(AccessibilityService.GLOBAL_ACTION_BACK)) "ok" else "failed"
                "home" -> if (svc.global(AccessibilityService.GLOBAL_ACTION_HOME)) "ok" else "failed"
                "wait" -> "ok"
                else -> "unknown action"
            }
        } catch (e: Exception) {
            "error " + (e.message ?: "")
        }
    }
}
