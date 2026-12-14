package com.kashif.jarvis

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object GeminiVoice {
    @Volatile private var cancel = false
    @Volatile var onPlayStart: (() -> Unit)? = null
    @Volatile private var lastPcm: ByteArray? = null
    @Volatile private var lastPos = 0          // kitne frames bol chuka

    fun canResume(): Boolean { val p = lastPcm ?: return false; return lastPos < p.size / 2 - 4800 }
    fun clearResume() { lastPcm = null; lastPos = 0 }

    /** Roke hue jawab ko wahin se (thoda pehle se) dobara bolo */
    fun resume(): Boolean {
        val p = lastPcm ?: return false
        cancel = false
        play(p, maxOf(0, lastPos - 12000))
        return true
    }
    @Volatile private var track: AudioTrack? = null

    /** Beech mein roko */
    fun stop() { cancel = true; try { track?.stop() } catch (e: Exception) {} }

    private const val MODEL = "gemini-2.5-flash-preview-tts"
    val FEMALE = listOf("Leda")
    val MALE = listOf("Charon")

    // Friendly nicknames → actual Gemini voice name
    // Sona=Leda, Nova=Zephyr, Nora=Gacrux, Alex=Algieba, Sam=Sadachbia
    val NICKNAMES: Map<String, String> = mapOf(
        "sona" to "Leda", "sonaa" to "Leda", "सोना" to "Leda",
        "nova" to "Zephyr", "nowa" to "Zephyr", "noha" to "Zephyr",
        "nora" to "Gacrux", "norah" to "Gacrux", "noora" to "Gacrux",
        "alex" to "Algieba", "alexa" to "Algieba", "alix" to "Algieba",
        "sam" to "Sadachbia", "saam" to "Sadachbia", "sama" to "Sadachbia"
    )

    /** bolne mein jo spellings aati hain (lowercase) */
    val ALIASES: Map<String, List<String>> = mapOf(
        "Leda" to listOf("leda", "lida", "leeda", "लीडा", "लेडा", "लेदा", "लिडा",
                         "aria", "ariya", "aaria"),
        "Zephyr" to listOf("zephyr", "zepher", "zefar", "jefar", "ज़ेफ़र", "ज़ेफर", "जेफर", "जेफायर", "ज़ेफ़िर",
                           "nova", "nowa", "noha"),
        "Aoede" to listOf("aoede", "aode", "aoide", "ओडे", "आओडे", "आओइडे", "एओडे", "ओइडे"),
        "Gacrux" to listOf("gacrux", "gacrus", "gakrux", "गक्रक्स", "गैक्रक्स", "गेक्रक्स", "गाक्रक्स", "गैक्रस",
                           "nora", "norah", "noora"),
        "Puck" to listOf("puck", "puk", "पक", "पुक", "पक्क"),
        "Fenrir" to listOf("fenrir", "fenrer", "फेनरिर", "फेन्रिर", "फेनरीर", "फेनरिल", "फ़ेनरिर"),
        "Orus" to listOf("orus", "orous", "ओरस", "ओरुस", "ऑरस", "ओरेस"),
        "Algieba" to listOf("algieba", "algiba", "अल्जीबा", "अल्गीबा", "अलजीबा",
                            "alex", "alexa", "alix"),
        "Iapetus" to listOf("iapetus", "iapetas", "इयापेटस", "आइपेटस", "इपेटस", "आयपेटस"),
        "Umbriel" to listOf("umbriel", "umbrial", "उम्ब्रिएल", "अंब्रियल", "उमब्रिएल", "अम्ब्रियल"),
        "Sadachbia" to listOf("sadachbia", "sadachbiya", "सदाचबिया", "सादाचबिया", "सदाक्बिया",
                              "sam", "saam", "sama"),
        "Achird" to listOf("achird", "akird", "अकर्ड", "अचर्ड", "आचर्ड"),
        "Algenib" to listOf("algenib", "aljenib", "अल्जेनिब", "अल्गेनिब", "अलजेनिब"),
        "Enceladus" to listOf("enceladus", "enselados", "एनसेलाडस", "एनसेलेडस", "एंसेलाडस"),
        "Zubenelgenubi" to listOf("zubenelgenubi", "ज़ुबेनेल्गेनुबी", "जुबेनेलगेनुबी", "जुबेनेल")
    )

    private fun style(gender: String, voice: String = ""): String {
        if (voice == "Charon") return "Speak like Jarvis, the calm, precise, polite AI butler: measured pace, confident, slightly dry wit, a light British tone, in natural Hinglish with clear, correct pronunciation of every word, never spelling out letters or symbols. Say: "
        val who = if (gender == "male") "man" else "woman"
        return "Speak like a warm, expressive young Indian $who talking to a close friend, in natural Hinglish with clear, correct pronunciation of every word, never spelling out letters or symbols. " +
            "Use lively pitch changes, small pauses and soft laughs. Sound genuinely happy for good news, excited for exciting news and gently concerned when something is wrong. Say: "
    }

    private fun pday(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Los_Angeles") }.format(Date())

    @Synchronized
    private fun reserve(ctx: Context, wait: Boolean): Boolean {
        val p = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        val tier1 = p.getBoolean("tier1", false)
        val daily = (if (tier1) 95 else 9) * maxOf(1, Keys.count())
        val gap = if (tier1) 6500L else 21000L           // free: 3/min, tier1: 10/min
        val d = pday()
        val n = if (p.getString("tts_day", "") == d) p.getInt("tts_n", 0) else 0
        if (n >= daily) return false
        val left = gap - (System.currentTimeMillis() - p.getLong("tts_last", 0))
        if (left > 0) { if (wait) Thread.sleep(left) else return false }
        p.edit().putString("tts_day", d).putInt("tts_n", n + 1).putLong("tts_last", System.currentTimeMillis()).apply()
        return true
    }

    /** Saari keys try karo (jo thandi nahi hain). Sab khatam ho to null -> Edge/phone voice. */
    private fun fetchAny(key: String, text: String, voice: String, gender: String): ByteArray? {
        var tries = 0
        for (k in Keys.order(key, "tts")) {
            if (tries >= 2) break   // timeout par bhi do keys tak hi try karo, phir chup
            tries++
            try { return fetch(k, text, voice, gender) }
            catch (q: TtsQuota) { tries-- ; continue }
            catch (e: java.io.IOException) { Logx.add("Gemini awaaz timeout: ${e.javaClass.simpleName}, agli key try"); continue }
        }
        return null
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Plays text in the Gemini voice. Returns false if it could not (caller falls back to phone voice). */
    fun say(ctx: Context, key: String, text: String, wait: Boolean = false): Boolean {
        if (text.isBlank() || text.length > 1500 || Keys.order(key, "tts").isEmpty()) return false
        cancel = false
        return try {
            val sp = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
            val voice = sp.getString("gvoice_name", "Leda") ?: "Leda"
            val gender = sp.getString("gender", "female") ?: "female"
            val f = File(ctx.cacheDir, "v_" + sha(voice + text) + ".pcm")
            var pcm: ByteArray? = if (f.exists()) f.readBytes() else null
            if (pcm == null) {
                if (!reserve(ctx, wait)) { Logx.add("Gemini awaaz ki daily limit khatam, is line ka sirf text dikh raha hai"); return false }
                pcm = fetchAny(key, text, voice, gender) ?: return false
                f.writeBytes(pcm)
            }
            lastPcm = pcm; lastPos = 0
            play(pcm)
            true
        } catch (e: Exception) {
            Logx.add("Gemini voice fail: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun fetch(key: String, text: String, voice: String, gender: String): ByteArray? {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", style(gender, voice) + text)))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                    .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 10000; c.readTimeout = 30000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("x-goog-api-key", key)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val resp = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
        if (code == 429) { Keys.cool(key, "tts", Keys.msToPtMidnight()); Logx.add("Gemini voice 429: key ${Keys.tag(key)} limit, agli key"); throw TtsQuota() }
        if (code !in 200..299) { Logx.add("Gemini voice HTTP $code"); return null }
        val data = JSONObject(resp).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
            ?.optJSONArray("parts")?.optJSONObject(0)?.optJSONObject("inlineData")?.optString("data")
        if (data.isNullOrBlank()) { Logx.add("Gemini voice: audio not found"); return null }
        return Base64.decode(data, Base64.DEFAULT)
    }

    private fun play(full: ByteArray, offsetFrames: Int = 0) {
        val pcm = if (offsetFrames > 0) full.copyOfRange(offsetFrames * 2, full.size) else full
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size)
            .setTransferMode(AudioTrack.MODE_STATIC).build()
        this.track = track
        track.write(pcm, 0, pcm.size)
        if (!cancel) { track.play(); try { onPlayStart?.invoke() } catch (e: Exception) {} }
        val frames = pcm.size / 2
        val deadline = System.currentTimeMillis() + frames * 1000L / 24000 + 3000
        while (!cancel && track.playbackHeadPosition < frames && System.currentTimeMillis() < deadline) Thread.sleep(100)
        val head = try { track.playbackHeadPosition } catch (e: Exception) { 0 }
        lastPos = if (cancel) offsetFrames + head else full.size / 2
        try { track.stop() } catch (e: Exception) {}
        track.release()
        this.track = null
    }
}

private class TtsQuota : Exception()
