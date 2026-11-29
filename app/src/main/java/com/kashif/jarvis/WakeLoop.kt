package com.kashif.jarvis

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import org.vosk.Model
import org.vosk.Recognizer
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * "Jarvis" sunne wala loop. Apna mic chalata hai aur awaaz ko automatically tez (gain) karta hai,
 * taaki dheemi ya door se boli awaaz bhi pakdi jaye.
 */
class WakeLoop(private val model: Model, private val road: Boolean, private val finalOnly: () -> Boolean,
               private val verify: (ByteArray) -> Boolean, private val onWake: () -> Unit) {
    @Volatile private var run = true
    private var th: Thread? = null

    fun start() {
        th = Thread { loop() }.also { it.isDaemon = true; it.start() }
    }

    fun stop() { run = false }
    fun shutdown() { run = false; try { th?.join(1500) } catch (e: Exception) {} }

    private fun hit(j: String?): Boolean {
        if (j == null) return false
        val o = try { org.json.JSONObject(j) } catch (e: Exception) { return false }
        val t = o.optString("text").lowercase()
        if (t.isBlank()) return false
        if (finalOnly()) {
            // so raha ho to sirf saaf bulane wale vakya se jage (baat-cheet mein naam aane se nahi)
            return Regex("(hey|hi|ok|okay) jarvis|jarvis on|turn on jarvis|jarvis start|wake up|are you there|good morning jarvis").containsMatchIn(t)
        }
        if (!t.contains("jarvis")) return false
        // pakka pehchana hua ho: "jarvis" shabd ka confidence kam ho to ignore (galat trigger se bachne ke liye)
        val ws = o.optJSONArray("result") ?: return true
        for (i in 0 until ws.length()) {
            val w = ws.getJSONObject(i)
            if (w.optString("word") == "jarvis" && w.optDouble("conf", 1.0) >= 0.9) return true
        }
        return false
    }

    private fun loop() {
        val sr = 16000
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sr, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, sr * 2))
        } catch (e: Exception) { Logx.add("Wake mic error: ${e.javaClass.simpleName}"); return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); Logx.add("Wake mic init fail"); return }
        var ns: android.media.audiofx.NoiseSuppressor? = null
        try { if (android.media.audiofx.NoiseSuppressor.isAvailable()) { ns = android.media.audiofx.NoiseSuppressor.create(rec.audioSessionId); ns?.enabled = true } } catch (e: Exception) {}
        val grammar = "[\"jarvis\", \"hey jarvis\", \"hi jarvis\", \"ok jarvis\", \"wake up jarvis\", \"jarvis wake up\", \"are you there jarvis\", \"good morning jarvis\", \"jarvis on\", \"turn on jarvis\", \"jarvis start\", \"service\", \"harvest\", \"marvel\", \"travis\", \"garvis\", \"carve\", \"starve\", \"nervous\", \"curfew\", \"[unk]\"]"
        val recog = Recognizer(model, sr.toFloat(), grammar)
        recog.setWords(true)
        val buf = ShortArray(1600)
        val t0 = System.currentTimeMillis()
        var gain = 2.0
        var noise = -1.0
        val ring = ArrayDeque<ByteArray>()      // pichli ~3 second ki awaaz, dobara jaanchne ke liye
        var cool = 0L
        try {
            rec.startRecording()
            while (run) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                if (Viz.muted) buf.fill(0.toShort(), 0, n)   // mic muted from the orb panel: feed silence
                var sum = 0.0
                for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                val rms = sqrt(sum / n)
                if (Viz.state != "speaking" && Viz.state != "thinking") Viz.mic(rms)
                // dheemi awaaz = zyada gain, tez = kam. Shor (bahut dheema) ko nahi badhate.
                // shor (road/traffic) ko tez nahi karte: gain tabhi badhta hai jab shor kam ho
                if (noise < 0) noise = rms
                if (rms < noise * 1.4 + 20) noise = noise * 0.97 + rms * 0.03
                val maxGain = if (road) 1.5 else if (noise > 500) 2.0 else if (noise > 250) 4.0 else 8.0
                val target = if (rms < 60) 1.5 else (4000.0 / rms).coerceIn(1.0, maxGain)
                gain = gain * 0.9 + target * 0.1
                for (i in 0 until n) {
                    val v = (buf[i] * gain).toInt()
                    buf[i] = v.coerceIn(-32768, 32767).toShort()
                }
                val chunk = ByteArray(n * 2)
                for (i in 0 until n) { chunk[i * 2] = (buf[i].toInt() and 0xff).toByte(); chunk[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }
                ring.addLast(chunk); while (ring.size > 30) ring.removeFirst()
                val done = recog.acceptWaveForm(buf, n)
                if (!done) continue                       // sirf poora hua result dekhte hain (partial mein galat trigger zyada)
                val j = recog.result
                val armed = System.currentTimeMillis() - t0 > 1500        // shuru ke 1.5 sec ignore
                // so jaane (off) ke baad sirf poora pakka suna hua "Jarvis" maana jaye
                if (armed && System.currentTimeMillis() > cool && hit(j)) {
                    // doosri jaanch: kya sach mein kisi ne "Jarvis" bol ke bulaya? (galat trigger ruk jaye)
                    val total = ring.sumOf { it.size }
                    val all = ByteArray(total); var o = 0
                    for (c in ring) { c.copyInto(all, o); o += c.size }
                    val ok = verify(all)
                    Logx.add("WAKE sun'ne mein: \"${try { org.json.JSONObject(j).optString("text") } catch (e: Exception) { "?" }}\" | shor-level=${noise.toInt()} gain=${"%.1f".format(gain)} | Gemini jaanch=${if (ok) "HAAN" else "NAHI"}")
                    if (ok) {
                        run = false
                        onWake()
                        break
                    } else {
                        Logx.add("(false wake, ignored)")
                        cool = System.currentTimeMillis() + 1500
                        ring.clear()
                    }
                }
            }
        } catch (e: Exception) {
            Logx.add("Wake error: ${e.javaClass.simpleName}")
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release()
            try { recog.close() } catch (e: Exception) {}
            ns?.release()
        }
    }
}
