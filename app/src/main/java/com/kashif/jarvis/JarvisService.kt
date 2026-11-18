package com.kashif.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class JarvisService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var model: Model? = null
    private var wake: SpeechService? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    @Volatile private var running = true
    @Volatile private var busy = false
    private val history = JSONArray()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("jarvis", "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "jarvis")
            .setContentTitle("Jarvis sun raha hai").setContentText("\"Hey Jarvis\" bolo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)

        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("hi", "IN"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts?.setLanguage(Locale("en", "IN"))
                ttsReady = true
            } else Logx.add("TTS init fail")
        }
        Logx.add("Vosk model load ho raha hai...")
        StorageService.unpack(this, "model", "model",
            { m: Model -> model = m; Logx.add("Model ready. 'Hey Jarvis' bolo."); main.post { startWake() } },
            { e: java.io.IOException -> Logx.add("Model error: ${e.message}") })
        return START_STICKY
    }

    private fun startWake() {
        val m = model ?: return
        if (!running || busy) return
        try {
            val rec = Recognizer(m, 16000f, "[\"jarvis\", \"hey jarvis\", \"[unk]\"]")
            val ss = SpeechService(rec, 16000f)
            wake = ss
            ss.startListening(object : VoskListener {
                private fun check(j: String?) {
                    if (j != null && j.contains("jarvis") && !busy) { busy = true; main.post { onWake() } }
                }
                override fun onPartialResult(h: String?) = check(h)
                override fun onResult(h: String?) = check(h)
                override fun onFinalResult(h: String?) {}
                override fun onError(e: Exception?) { Logx.add("Wake error: ${e?.message}") }
                override fun onTimeout() {}
            })
        } catch (e: Exception) { Logx.add("Wake start fail: ${e.message}") }
    }

    private fun onWake() {
        wake?.stop(); wake?.shutdown(); wake = null
        Logx.add("Wake word suna!")
        worker.execute { session() }
    }

    private fun session() {
        try {
            speak("Haan, boliye.")
            var silent = 0
            var last = System.currentTimeMillis()
            while (running && System.currentTimeMillis() - last < 60000) {
                val said = listenOnce()
                if (said == null) { if (++silent >= 2) break else continue }
                silent = 0; last = System.currentTimeMillis()
                Logx.add("Suna: $said")
                if (isExit(said)) { speak("Theek hai, jab zarurat ho bula lena."); break }
                val reply = think(said)
                Logx.add("Jarvis: $reply")
                speak(reply)
                last = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            Logx.add("Session error: ${e.message}")
        } finally {
            busy = false
            main.post { startWake() }
        }
    }

    private fun isExit(t: String): Boolean {
        val s = t.lowercase()
        return listOf("bye", "band karo", "bas karo", "stop", "ruk jao", "बाय", "बंद करो", "बस करो", "रुक जाओ").any { s.contains(it) }
    }

    private fun think(text: String): String {
        val key = getSharedPreferences("jarvis", MODE_PRIVATE).getString("key", "") ?: ""
        if (key.isBlank()) return "Pehle app mein Gemini key daal do."
        history.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        while (history.length() > 24) history.remove(0)
        try {
            repeat(5) {
                val resp = Gemini.call(key, history)
                val content = resp.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                    ?: return "Mujhe jawab nahi mila, dobara bolo."
                history.put(content)
                val parts = content.optJSONArray("parts") ?: JSONArray()
                val calls = ArrayList<JSONObject>()
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (p.has("functionCall")) calls.add(p.getJSONObject("functionCall"))
                    else if (p.has("text")) sb.append(p.getString("text"))
                }
                if (calls.isEmpty()) return sb.toString().ifBlank { "Theek hai." }
                val out = JSONArray()
                for (c in calls) {
                    val name = c.getString("name")
                    Logx.add("Tool: $name ${c.optJSONObject("args")}")
                    val r = Tools.run(name, c.optJSONObject("args") ?: JSONObject(), this)
                    Logx.add("Result: ${r.take(160)}")
                    out.put(JSONObject().put("functionResponse",
                        JSONObject().put("name", name).put("response", JSONObject().put("result", r))))
                }
                history.put(JSONObject().put("role", "user").put("parts", out))
            }
        } catch (e: Exception) {
            return "Gemini se connect nahi ho paaya, ${e.message ?: "error"}."
        }
        return "Kaam poora nahi ho paaya."
    }

    // ---- helpers used by Tools ----
    fun launch(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (JarvisAccessibility.instance ?: this).startActivity(i)
    }

    fun confirm(q: String): Boolean {
        speak(q)
        val a = (listenOnce() ?: return false).lowercase()
        if (listOf("nahi", "nahin", "no", "mat", "cancel", "नहीं", "मत", "ना ").any { a.contains(it) }) return false
        return listOf("haan", "han", "ha", "yes", "kar do", "bhej", "ok", "theek", "हाँ", "हां", "हा", "जी", "कर दो", "भेज", "ठीक").any { a.contains(it) }
    }

    fun speak(text: String) {
        if (!ttsReady) return
        val latch = CountDownLatch(1)
        val id = System.nanoTime().toString()
        main.post {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(u: String?) {}
                override fun onDone(u: String?) { latch.countDown() }
                @Deprecated("x") override fun onError(u: String?) { latch.countDown() }
            })
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
        latch.await(60, TimeUnit.SECONDS)
    }

    fun listenOnce(): String? {
        val latch = CountDownLatch(1)
        var result: String? = null
        main.post {
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    result = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    sr.destroy(); latch.countDown()
                }
                override fun onError(e: Int) { sr.destroy(); latch.countDown() }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(b: Bundle?) {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            sr.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN"))
        }
        latch.await(15, TimeUnit.SECONDS)
        return result?.takeIf { it.isNotBlank() }
    }

    override fun onDestroy() {
        running = false
        wake?.stop(); wake?.shutdown()
        tts?.shutdown()
        super.onDestroy()
    }
}
