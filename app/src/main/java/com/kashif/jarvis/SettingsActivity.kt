package com.kashif.jarvis

import android.Manifest
import android.graphics.Color
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.InputType
import android.widget.*

class SettingsActivity : Page() {
    override val heading = "Settings"
    // smaller text and spacing on this screen only (the other screens keep their size)
    override val compact: Boolean get() = true

    override fun build() {
        title("API keys")
        note("Gemini keys (5 tak), OpenRouter aur Groq ki keys ek alag panel mein hain.")
        btn("Open API keys panel") { startActivity(Intent(this, KeysActivity::class.java)) }

        title("Only my voice")
        note("Jarvis learns your voice and ignores other people, TV and background talk.")
        btn("Learn my voice (3 sentences)") {
            try {
                startForegroundService(Intent(this, JarvisService::class.java).setAction("ENROLL"))
                Toast.makeText(this, "Jarvis will ask you to say 3 sentences. Stay in a quiet place.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not start", Toast.LENGTH_SHORT).show()
            }
        }
        check("Listen only to my voice", "onlyme", false)

        title("Permissions (first time)")
        btn("1. Grant permissions") {
            requestPermissions(arrayOf(
                Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
        btn("2. Turn on Accessibility (Jarvis)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        btn("3. Display over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn("4. Keep Jarvis alive in background (battery)") {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:$packageName")))
            }
        }
        btn("3b. Turn on Notification access (Jarvis)") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }
}
