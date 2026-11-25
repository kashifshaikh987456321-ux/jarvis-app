package com.kashif.jarvis

import android.view.View
import android.widget.*

class CharacterActivity : Page() {
    override val heading = "Character (voice)"
    override fun build() {
        check("Use Gemini voice (turn off for the phone voice)", "gvoice", true)
        check("My Gemini billing is Tier 1 (more voice replies per day)", "tier1", false)
        check("Show the sphere (turn off for the hologram figure)", "orb_sphere", true)
        title("Choose a voice")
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
                Memory.syncSettings(this@CharacterActivity)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        col.addView(sp)
        btn("Test this voice") {
            Thread {
                val ok = GeminiVoice.say(this, prefs.getString("key", "") ?: "", "Namaste Kashif, main Jarvis hoon. Aaj aap kaise ho?", true)
                Logx.add("Voice test: " + if (ok) "played" else "failed")
            }.start()
        }
        note("You can also switch by voice: say \"female version\", \"male version\" or the voice name.")
    }
}
