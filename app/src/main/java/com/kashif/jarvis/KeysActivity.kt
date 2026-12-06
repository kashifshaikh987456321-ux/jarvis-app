package com.kashif.jarvis

import android.graphics.Color
import android.text.InputType
import android.widget.*

/** Sab API keys ka alag panel: 5 Gemini, OpenRouter, Groq. Settings ke button se khulta hai. */
class KeysActivity : Page() {
    override val heading = "API keys"

    override fun build() {
        note("Gemini ki har key ALAG Google project se honi chahiye, kyunki ek project ki keys ek hi limit share karti hain. Keys sirf is phone mein save hoti hain, chat mein nahi.")

        title("Gemini keys (5 tak)")
        val boxes = Keys.SLOTS.mapIndexed { i, slot ->
            val e = EditText(this)
            e.hint = "Gemini key ${i + 1} (AIza...)"
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            e.setText(prefs.getString(slot, ""))
            e.textSize = 12f
            col.addView(e)
            e
        }
        val result = TextView(this)
        result.textSize = 12f
        result.setTextColor(Color.LTGRAY)
        col.addView(result)

        btn("Save Gemini keys") {
            val ed = prefs.edit()
            Keys.SLOTS.forEachIndexed { i, slot -> ed.putString(slot, boxes[i].text.toString().trim()) }
            ed.apply()
            Keys.normalize(this)
            Toast.makeText(this, "Gemini keys saved: ${boxes.count { it.text.toString().isNotBlank() }}", Toast.LENGTH_SHORT).show()
        }
        btn("Test Gemini keys (ek-ek karke)") {
            val list = boxes.mapIndexed { i, e -> Pair(i + 1, e.text.toString().trim()) }.filter { it.second.isNotBlank() }
            result.text = "Testing..."
            Thread {
                val lines = list.map { (n, k) ->
                    try { Gemini.ping(k); "Key $n: OK" }
                    catch (e: Exception) { "Key $n: " + (e.message ?: "error").take(60) }
                }
                runOnUiThread { result.text = if (lines.isEmpty()) "Koi key nahi daali" else lines.joinToString("\n") }
            }.start()
        }
        title("OpenRouter key (brain backup)")
        val orKey = EditText(this)
        orKey.hint = "Paste your OpenRouter key here (sk-or-...)"
        orKey.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        orKey.setText(prefs.getString("openrouter_key", ""))
        orKey.textSize = 12f
        col.addView(orKey)
        btn("Save OpenRouter key") {
            prefs.edit().putString("openrouter_key", orKey.text.toString().trim()).apply()
            Toast.makeText(this, "OpenRouter key saved", Toast.LENGTH_SHORT).show()
        }

        title("Groq key (brain backup 2)")
        val groqKey = EditText(this)
        groqKey.hint = "Paste your Groq API key here (gsk_...)"
        groqKey.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        groqKey.setText(prefs.getString("groq_key", ""))
        groqKey.textSize = 12f
        col.addView(groqKey)
        btn("Save Groq key") {
            prefs.edit().putString("groq_key", groqKey.text.toString().trim()).apply()
            Toast.makeText(this, "Groq key saved", Toast.LENGTH_SHORT).show()
        }
    }
}
