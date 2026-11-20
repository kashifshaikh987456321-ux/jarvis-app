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

        col.addView(TextView(this).apply { text = "Awaaz (Gemini, emotion ke saath):"; textSize = 16f; setPadding(0, 32, 0, 0) })
        col.addView(CheckBox(this).apply {
            text = "Gemini awaaz on (off karo to phone ki awaaz)"
            isChecked = prefs.getBoolean("gvoice", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("gvoice", v).apply() }
        })
        col.addView(CheckBox(this).apply {
            text = "Meri Gemini billing Tier 1 hai (zyada awaaz/din)"
            isChecked = prefs.getBoolean("tier1", false)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("tier1", v).apply() }
        })
        col.addView(CheckBox(this).apply {
            text = "Jarvis bolte waqt beech mein bolo to ruk jaye (galat ruke to off karo)"
            isChecked = prefs.getBoolean("barge", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("barge", v).apply() }
        })
        val all = GeminiVoice.FEMALE + GeminiVoice.MALE
        val names = GeminiVoice.FEMALE.mapIndexed { i, n -> "Female ${i + 1} - $n" } + GeminiVoice.MALE.mapIndexed { i, n -> "Male ${i + 1} - $n" }
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        val cur = all.indexOf(prefs.getString("gvoice_name", "Leda"))
        if (cur >= 0) sp.setSelection(cur)
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val nf = GeminiVoice.FEMALE.size
                prefs.edit().putString("gvoice_name", all[pos]).putString("gender", if (pos >= nf) "male" else "female").putInt("vidx", if (pos >= nf) pos - nf else pos).apply()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        col.addView(sp)
        btn("Is awaaz ka test") {
            Thread {
                val ok = GeminiVoice.say(this, prefs.getString("key", "") ?: "", "Namaste Kashif, main Jarvis hoon. Aaj aap kaise ho?", true)
                Logx.add("Awaaz test: " + if (ok) "chala" else "nahi chala")
            }.start()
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
