package com.kashif.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var logView: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("jarvis", MODE_PRIVATE)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }.also { col.addView(it) }

        col.addView(TextView(this).apply { text = "Jarvis v0.1"; textSize = 22f })
        val key = EditText(this).apply {
            hint = "Gemini API key yahan paste karo"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("key", ""))
        }
        col.addView(key)
        btn("Key save karo") {
            prefs.edit().putString("key", key.text.toString().trim()).apply()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        }
        btn("1. Permissions do") {
            requestPermissions(arrayOf(
                Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
        btn("2. Accessibility on karo (Jarvis)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        btn("3. Display over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn("3b. Notification access on karo (Jarvis)") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        btn("4. JARVIS START") {
            prefs.edit().putString("key", key.text.toString().trim()).apply()
            startForegroundService(Intent(this, JarvisService::class.java))
        }
        btn("STOP") { stopService(Intent(this, JarvisService::class.java)) }

        col.addView(TextView(this).apply { text = "Awaaz:"; textSize = 16f; setPadding(0, 32, 0, 0) })
        col.addView(CheckBox(this).apply {
            text = "Gemini awaaz (Leda): briefing aur greeting mein"
            isChecked = prefs.getBoolean("gvoice", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("gvoice", v).apply() }
        })
        col.addView(CheckBox(this).apply {
            text = "Har jawab Gemini awaaz mein (roz ~8 baar hi chalega)"
            isChecked = prefs.getBoolean("gall", false)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("gall", v).apply() }
        })
        btn("Leda awaaz test") {
            Thread {
                val ok = GeminiVoice.say(this, prefs.getString("key", "") ?: "", "Namaste Kashif, main Jarvis hoon. Aaj aap kaise ho?")
                Logx.add("Leda test: " + if (ok) "chala" else "nahi chala")
            }.start()
        }
        col.addView(TextView(this).apply { text = "Phone ki awaaz chuno:"; setPadding(0, 24, 0, 0) })
        val sp = Spinner(this)
        col.addView(sp)
        var tts: TextToSpeech? = null
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val vs = (tts?.voices ?: emptySet()).filter { it.locale.country == "IN" && it.locale.language in listOf("hi", "en") }.sortedBy { it.name }
                runOnUiThread {
                    sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, vs.map { it.name })
                    val cur = prefs.getString("voice", "")
                    val idx = vs.indexOfFirst { it.name == cur }
                    if (idx >= 0) sp.setSelection(idx)
                    sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                            prefs.edit().putString("voice", vs[pos].name).apply()
                        }
                        override fun onNothingSelected(p: AdapterView<*>?) {}
                    }
                }
            }
        }
        btn("Is phone awaaz ka test") {
            val name = prefs.getString("voice", "")
            tts?.voices?.firstOrNull { it.name == name }?.let { tts?.voice = it }
            tts?.setPitch(1.05f)
            tts?.speak("Namaste Kashif, main Jarvis hoon. Aaj aap kaise ho?", TextToSpeech.QUEUE_FLUSH, null, "t")
        }

        logView = TextView(this).apply { textSize = 12f; setPadding(0, 24, 0, 0) }
        col.addView(logView)
        setContentView(ScrollView(this).apply {
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
        val tick = object : Runnable {
            override fun run() { logView.text = Logx.dump(); h.postDelayed(this, 1000) }
        }
        h.post(tick)
    }
}
