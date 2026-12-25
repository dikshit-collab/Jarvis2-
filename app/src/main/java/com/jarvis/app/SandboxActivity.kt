package com.jarvis.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Jarvis writes Python, you read it, and it runs on this phone.
// The screen lives in its own process, so STOP can end a script that never finishes.
class SandboxActivity : Activity() {

    private val cyan = Color.parseColor("#00E5FF")
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var box: LinearLayout
    private lateinit var taskBox: EditText
    private lateinit var nameBox: EditText
    private lateinit var codeBox: EditText
    private lateinit var urlBox: EditText
    private lateinit var output: TextView
    private lateinit var files: LinearLayout
    private var busy = false
    private var approved = ""

    private val workspace by lazy { File(filesDir, "sandbox").apply { mkdirs() } }
    private val log by lazy { File(cacheDir, "sandbox.log") }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("jarvis", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))

        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(40), dp(16), dp(30))
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#020B14"))
        scroll.addView(box)
        setContentView(scroll)

        label("SANDBOX", 20f, cyan).gravity = Gravity.CENTER
        label("Python on your phone. Read code before you run it: it runs with Jarvis's permissions.", 11f, Color.parseColor("#4DB6C4"))

        taskBox = field("What should Jarvis make?", 2)
        button("WRITE CODE") { writeCode(null) }
        nameBox = field("file name", 1)
        codeBox = field("code", 12)
        codeBox.setHorizontallyScrolling(true)
        button("RUN") { confirmRun() }
        button("FIX THE ERROR") { writeCode(output.text.toString().takeLast(2500)) }
        button("SAVE") { if (saveCode()) toast("Saved") }
        button("STOP") { stopEverything() }
        output = label("", 12f, Color.WHITE)
        output.setTextIsSelectable(true)
        urlBox = field("https:// link to download", 1)
        button("DOWNLOAD") { download() }
        label("FILES (tap one)", 12f, cyan)
        files = LinearLayout(this)
        files.orientation = LinearLayout.VERTICAL
        box.addView(files)

        nameBox.setText(prefs().getString("sandbox_name", "main.py"))
        val old = File(workspace, nameBox.text.toString())
        if (old.isFile) codeBox.setText(old.readText())
        listFiles()
        takeTask(intent)
    }

    override fun onNewIntent(newIntent: Intent?) {
        super.onNewIntent(newIntent)
        if (newIntent != null) takeTask(newIntent)
    }

    private fun takeTask(i: Intent) {
        val task = i.getStringExtra("task") ?: return
        i.removeExtra("task")
        if (task.isBlank()) return
        taskBox.setText(task)
        codeBox.setText("")
        writeCode(null)
    }

    private fun label(text: String, size: Float, color: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        t.typeface = Typeface.MONOSPACE
        t.setPadding(0, dp(6), 0, dp(6))
        box.addView(t, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return t
    }

    private fun field(hint: String, lines: Int): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setHintTextColor(Color.parseColor("#336677"))
        e.setTextColor(Color.WHITE)
        e.textSize = 12f
        e.typeface = Typeface.MONOSPACE
        e.inputType = if (lines > 1) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        e.minLines = lines
        if (lines > 1) e.maxLines = 20
        e.gravity = Gravity.TOP
        box.addView(e)
        return e
    }

    private fun button(text: String, onClick: () -> Unit) {
        val t = label("[ $text ]", 14f, cyan)
        t.gravity = Gravity.CENTER
        t.setPadding(0, dp(12), 0, dp(12))
        t.setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun fileName(): String {
        val n = nameBox.text.toString().trim().replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.')
        return n.ifEmpty { "main.py" }
    }

    private fun saveCode(): Boolean {
        if (codeBox.text.isBlank()) return false
        File(workspace, fileName()).writeText(codeBox.text.toString())
        prefs().edit().putString("sandbox_name", fileName()).apply()
        listFiles()
        return true
    }

    // ---------- Writing code with Groq ----------

    private fun writeCode(error: String?) {
        val task = taskBox.text.toString().trim()
        if (busy) return toast("Please wait")
        if (task.isEmpty() && error == null) return toast("Say what to make")
        val saved = prefs().getString("keys", null) ?: prefs().getString("key", "") ?: ""
        val keys = saved.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (keys.isEmpty()) return toast("Add an API key in Settings first")
        val current = codeBox.text.toString()
        busy = true
        output.text = "Jarvis is writing..."
        Thread {
            var result: String? = null
            var problem = "no reply"
            for (key in keys) {
                try {
                    result = ask(key, task, current, error)
                    break
                } catch (e: Exception) {
                    problem = e.message ?: "error"
                }
            }
            handler.post {
                busy = false
                val code = result
                if (code.isNullOrBlank()) {
                    output.text = "Could not write the code: $problem"
                } else {
                    codeBox.setText(code)
                    output.text = "Code is ready. Read it, then tap RUN."
                }
            }
        }.start()
    }

    private fun ask(key: String, task: String, current: String, error: String?): String {
        val system = "You write ONE complete Python 3.11 script that runs inside an Android app. " +
            "Available: the standard library, numpy, Pillow, requests, and a built-in function download(url, filename) for https files. " +
            "No pip, no subprocess, no input(), no GUI windows, no ffmpeg. Save results as files in the current folder and print what you did. " +
            "Never read files outside the current folder and never use the java module. Reply with only the code."
        var user = "Task: $task"
        if (error != null) user += "\n\nThis script failed:\n$current\n\nOutput:\n$error\n\nReturn the whole fixed script."
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", "openai/gpt-oss-120b").put("messages", messages)
            .put("max_tokens", 6000).put("temperature", 0.2).put("reasoning_effort", "low")
        val c = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 15000
        c.readTimeout = 90000
        c.setRequestProperty("Authorization", "Bearer $key")
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode !in 200..299) throw Exception("Groq error ${c.responseCode}")
        val choice = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("choices").getJSONObject(0)
        if (choice.optString("finish_reason") == "length") throw Exception("the script was too long, ask for something smaller")
        val text = choice.getJSONObject("message").optString("content").trim()
        val fenced = Regex("```(?:python)?\\s*\\n([\\s\\S]*?)```").find(text)
        return (fenced?.groupValues?.get(1) ?: text).trim() + "\n"
    }

    // ---------- Running ----------

    private fun confirmRun() {
        if (busy) return toast("Please wait")
        if (!saveCode()) return toast("No code yet")
        val code = codeBox.text.toString()
        if (code == approved) return runJob("run", fileName())
        AlertDialog.Builder(this)
            .setTitle("Run this code?")
            .setMessage("It can use the internet, the phone's processor, and anything Jarvis is allowed to do, including reading Jarvis's saved data. Run it only if you have read it and trust it.")
            .setPositiveButton("Run") { _, _ ->
                approved = code
                runJob("run", fileName())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun download() {
        val url = urlBox.text.toString().trim()
        if (busy) return toast("Please wait")
        if (!url.startsWith("https://")) return toast("Paste a link that starts with https://")
        runJob("download", url)
    }

    private fun runJob(kind: String, value: String) {
        busy = true
        log.writeText("")
        output.text = "Working..."
        val tick = object : Runnable {
            override fun run() {
                if (!busy) return
                showLog()
                handler.postDelayed(this, 500)
            }
        }
        handler.postDelayed(tick, 500)
        Thread {
            var failure: String? = null
            try {
                val py = Python.getInstance().getModule("sandbox")
                if (kind == "run") {
                    py.callAttr("run", workspace.absolutePath, value, log.absolutePath)
                } else {
                    py.callAttr("download", workspace.absolutePath, value, "", log.absolutePath)
                }
            } catch (e: Exception) {
                failure = e.message
            }
            handler.post {
                busy = false
                showLog()
                if (failure != null) output.text = "Failed: $failure"
                listFiles()
            }
        }.start()
    }

    private fun showLog() {
        if (log.isFile) output.text = log.readText().takeLast(6000)
    }

    private fun stopEverything() {
        saveCode()
        finish()
        Process.killProcess(Process.myPid())
    }

    // ---------- Files ----------

    private fun listFiles() {
        files.removeAllViews()
        for (f in workspace.walkTopDown().filter { it.isFile }.sortedBy { it.name }) {
            val t = TextView(this)
            val name = f.relativeTo(workspace).path
            t.text = "$name  (${f.length() / 1024} KB)"
            t.setTextColor(Color.WHITE)
            t.typeface = Typeface.MONOSPACE
            t.setPadding(0, dp(10), 0, dp(10))
            t.setOnClickListener { fileMenu(f, name) }
            files.addView(t)
        }
    }

    private fun fileMenu(f: File, name: String) {
        AlertDialog.Builder(this)
            .setTitle(name)
            .setItems(arrayOf("Open in editor", "Copy to Downloads", "Delete")) { _, i ->
                when (i) {
                    0 -> if (f.length() > 200_000 || f.parentFile != workspace) {
                        toast("This file cannot be edited here")
                    } else {
                        nameBox.setText(name)
                        codeBox.setText(f.readText())
                    }
                    1 -> export(f)
                    else -> {
                        f.delete()
                        listFiles()
                    }
                }
            }
            .show()
    }

    private fun export(f: File) {
        if (Build.VERSION.SDK_INT < 29) return toast("Needs Android 10 or newer")
        try {
            val values = ContentValues()
            values.put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Jarvis")
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw Exception("no file")
            contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            toast("Copied to Downloads/Jarvis")
        } catch (e: Exception) {
            toast("Could not copy: ${e.message}")
        }
    }
}
