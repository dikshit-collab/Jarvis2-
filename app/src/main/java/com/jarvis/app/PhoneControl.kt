package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.app.NotificationManager
import android.provider.Settings

// Phone controls: flashlight, volume, brightness, ringer, Do Not Disturb, rotation,
// and shortcuts to the Wi-Fi, Bluetooth, mobile data, airplane, hotspot and location screens.
object PhoneControl {

    private var torchOn = false
    private var torchWatching = false

    fun run(a: CmdEnv, setting: String, value: String, stream: String): String? {
        val v = value.trim().lowercase().removeSuffix("%").trim()
        return when (setting.trim().lowercase().replace(" ", "_")) {
            "flashlight", "torch", "flash" -> flashlight(a, v)
            "volume" -> volume(a, v, stream)
            "brightness" -> brightness(a, v)
            "ringer", "sound_mode", "silent" -> ringer(a, if (v.isEmpty()) "silent" else v)
            "dnd", "do_not_disturb" -> dnd(a, v)
            "rotation", "auto_rotate" -> rotation(a, v)
            "wifi", "wi-fi" -> openFirst(
                a, "Wi-Fi",
                Intent("android.settings.panel.action.WIFI"),
                Intent(Settings.ACTION_WIFI_SETTINGS)
            )
            "bluetooth" -> openFirst(a, "Bluetooth", Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "mobile_data", "data" -> openFirst(
                a, "mobile data",
                Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"),
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            )
            "airplane", "airplane_mode" -> openFirst(a, "airplane mode", Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            "hotspot" -> openFirst(
                a, "hotspot",
                Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            )
            "location", "gps" -> openFirst(a, "location", Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> "I do not know how to change \"$setting\" yet"
        }
    }

    // ---------- Status line for the AI (so "what is my battery" works) ----------

    fun batteryLine(ctx: Context): String {
        return try {
            val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return ""
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (level < 0 || scale <= 0) {
                ""
            } else {
                "\nPhone battery: " + (level * 100 / scale) + "% (" +
                    (if (charging) "charging" else "not charging") +
                    "). If asked about the battery, answer from this with action \"answer\"."
            }
        } catch (e: Exception) {
            ""
        }
    }

    // ---------- Special permissions ----------

    fun canWriteSettings(ctx: Context) = Settings.System.canWrite(ctx)

    fun hasDndAccess(ctx: Context): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    private fun needWriteSettings(a: CmdEnv): String {
        try {
            a.launch(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.ctx.packageName)))
        } catch (e: Exception) {
        }
        return "Allow \"Modify system settings\" for Jarvis, then ask me again"
    }

    private fun needDnd(a: CmdEnv): String {
        try {
            a.launch(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } catch (e: Exception) {
        }
        return "Allow Jarvis under \"Do Not Disturb access\", then ask me again"
    }

    // ---------- Controls ----------

    private fun flashlight(a: CmdEnv, v: String): String? {
        return try {
            val cm = a.ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "This phone has no flashlight"
            if (!torchWatching) {
                torchWatching = true
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        torchOn = enabled
                    }
                }, null)
            }
            val on = when (v) {
                "on", "true", "1" -> true
                "off", "false", "0" -> false
                else -> !torchOn
            }
            cm.setTorchMode(id, on)
            torchOn = on
            null
        } catch (e: Exception) {
            "Could not use the flashlight: " + (e.message ?: "error")
        }
    }

    private fun streamOf(name: String): Int = when (name.trim().lowercase()) {
        "ring", "ringer", "ringtone" -> AudioManager.STREAM_RING
        "alarm" -> AudioManager.STREAM_ALARM
        "notification" -> AudioManager.STREAM_NOTIFICATION
        else -> AudioManager.STREAM_MUSIC
    }

    private fun volume(a: CmdEnv, v: String, streamName: String): String? {
        val am = a.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val st = streamOf(streamName)
        val max = am.getStreamMaxVolume(st)
        val cur = am.getStreamVolume(st)
        val step = maxOf(1, Math.round(max * 0.15f))
        val number = v.toIntOrNull()
        val target = when {
            v == "up" || v == "raise" || v == "increase" -> cur + step
            v == "down" || v == "lower" || v == "decrease" -> cur - step
            v == "max" || v == "full" -> max
            v == "min" || v == "mute" -> 0
            number != null -> (number.coerceIn(0, 100) * max + 50) / 100
            else -> return "I did not understand the volume"
        }.coerceIn(0, max)
        return try {
            am.setStreamVolume(st, target, AudioManager.FLAG_SHOW_UI)
            null
        } catch (e: SecurityException) {
            needDnd(a)
        } catch (e: Exception) {
            "Could not change the volume"
        }
    }

    private fun brightness(a: CmdEnv, v: String): String? {
        if (!Settings.System.canWrite(a.ctx)) return needWriteSettings(a)
        return try {
            val cr = a.ctx.contentResolver
            val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
            val pct = cur * 100 / 255
            val number = v.toIntOrNull()
            val target = when {
                v == "up" || v == "increase" || v == "brighter" -> pct + 20
                v == "down" || v == "decrease" || v == "dimmer" -> pct - 20
                v == "max" || v == "full" -> 100
                v == "min" -> 3
                number != null -> number
                else -> return "I did not understand the brightness"
            }.coerceIn(1, 100)
            Settings.System.putInt(
                cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, target * 255 / 100)
            null
        } catch (e: Exception) {
            "Could not change the brightness"
        }
    }

    private fun ringer(a: CmdEnv, v: String): String? {
        val am = a.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mode = when (v) {
            "silent", "mute", "off" -> AudioManager.RINGER_MODE_SILENT
            "vibrate", "vibration" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return try {
            am.ringerMode = mode
            null
        } catch (e: SecurityException) {
            needDnd(a)
        } catch (e: Exception) {
            "Could not change the sound mode"
        }
    }

    private fun dnd(a: CmdEnv, v: String): String? {
        if (!hasDndAccess(a.ctx)) return needDnd(a)
        val nm = a.ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val on = !(v == "off" || v == "false" || v == "0")
        return try {
            nm.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            null
        } catch (e: Exception) {
            "Could not change Do Not Disturb"
        }
    }

    private fun rotation(a: CmdEnv, v: String): String? {
        if (!Settings.System.canWrite(a.ctx)) return needWriteSettings(a)
        val on = !(v == "off" || v == "false" || v == "0" || v == "lock" || v == "locked")
        return try {
            Settings.System.putInt(a.ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
            null
        } catch (e: Exception) {
            "Could not change auto-rotate"
        }
    }

    // Android does not let apps flip these switches, so open the right screen. You tap once.
    private fun openFirst(a: CmdEnv, name: String, vararg intents: Intent): String? {
        for (i in intents) {
            try {
                a.launch(i)
                return null
            } catch (e: Exception) {
            }
        }
        return "Could not open the $name settings"
    }
}
