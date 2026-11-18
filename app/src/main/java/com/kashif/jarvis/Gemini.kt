package com.kashif.jarvis

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    const val MODEL = "gemini-flash-lite-latest"

    const val SYSTEM = """Tum Jarvis ho, Kashif ke phone ka personal AI assistant. Ek warm, friendly ladki ki tarah baat karo.
Hinglish mein jawab do (Roman script, Hindi + English natural mix, jaise dost se baat karte hain). Jawab chhote rakho, 1-3 vakya, kyunki tumhara jawab bolkar sunaya jata hai. Emoji, markdown, bullet points mat use karo.
Kuch karne ko kaha jaye (app kholna, call, SMS, WhatsApp, alarm) to tool use karo. Tool ka result dekhkar sach batao; agar fail hua to fail bolo, jhooth mat bolo.
Weather puchne par city na batayi ho to get_weather ko city khali chhodkar bulao, wo phone ki location khud use karta hai. Kabhi user se location mat poochho.
Kabhi-kabhi kaam ki chhoti suggestion de sakti ho, par zyada nahi."""

    fun call(key: String, contents: JSONArray): JSONObject {
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
            .put("contents", contents)
            .put("tools", JSONArray().put(JSONObject().put("function_declarations", Tools.declarations())))
        var last = ""
        for (attempt in 0..2) {
            try {
                val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
                    .openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("x-goog-api-key", key)
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = c.responseCode
                val text = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
                if (code in 200..299) return JSONObject(text)
                last = "HTTP $code"
                Logx.add("Gemini $last: ${text.take(150)}")
                if (code != 429 && code != 503) break
            } catch (e: Exception) {
                last = e.javaClass.simpleName
                Logx.add("Gemini error: $last")
            }
            Thread.sleep(1500L * (attempt + 1))
        }
        throw RuntimeException(last)
    }
}

object Logx {
    private val lines = ArrayDeque<String>()
    @Synchronized fun add(s: String) {
        lines.addLast(s)
        while (lines.size > 25) lines.removeFirst()
    }
    @Synchronized fun dump(): String = lines.joinToString("\n")
}
