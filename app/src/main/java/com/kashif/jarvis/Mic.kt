package com.kashif.jarvis

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/** Apni awaaz record karta hai: bolna shuru hone se rukne tak. Transcription Gemini karta hai. */
object Mic {
    private const val SR = 16000
    private const val CHUNK = 1600   // 100 ms

    /** PCM16 mono 16kHz, ya None agar kuch bola hi nahi gaya. */
    fun record(maxMs: Int = 15000, waitMs: Int = 7000, endSilenceMs: Int = 1300): ByteArray? {
        val minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SR, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, SR))
        } catch (e: Exception) { Logx.add("Mic error: ${e.javaClass.simpleName}"); return null }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); Logx.add("Mic init fail"); return null }

        val out = ByteArrayOutputStream()
        val ring = ArrayDeque<ByteArray>()      // thoda pehle ka hissa, taaki shuruaat na kate
        val buf = ShortArray(CHUNK)
        var started = false
        var loud = 0
        var silentMs = 0
        var ambient = 0.0
        var n = 0
        val t0 = System.currentTimeMillis()
        try {
            rec.startRecording()
            while (true) {
                val got = rec.read(buf, 0, CHUNK)
                if (got <= 0) break
                var sum = 0.0
                for (i in 0 until got) sum += buf[i].toDouble() * buf[i]
                val rms = sqrt(sum / got)
                val bytes = ByteArray(got * 2)
                for (i in 0 until got) { bytes[i * 2] = (buf[i].toInt() and 0xff).toByte(); bytes[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }

                if (n < 3) { ambient = maxOf(ambient, rms); n++ }
                val thr = maxOf(800.0, ambient * 2.5)
                val elapsed = System.currentTimeMillis() - t0

                if (rms > thr) {
                    if (!started) { started = true; ring.forEach { out.write(it) }; ring.clear() }
                    loud++; silentMs = 0
                } else if (started) silentMs += 100

                if (started) out.write(bytes)
                else { ring.addLast(bytes); while (ring.size > 3) ring.removeFirst() }

                if (started && silentMs >= endSilenceMs) break
                if (started && elapsed > maxMs) break
                if (!started && elapsed > waitMs) break
            }
        } catch (e: Exception) {
            Logx.add("Mic read error: ${e.javaClass.simpleName}")
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release()
        }
        return if (started && loud >= 2) out.toByteArray() else null
    }

    fun wav(pcm: ByteArray): ByteArray {
        val total = pcm.size + 36
        val h = ByteArray(44)
        fun w32(o: Int, v: Int) { for (i in 0..3) h[o + i] = ((v shr (8 * i)) and 0xff).toByte() }
        fun w16(o: Int, v: Int) { h[o] = (v and 0xff).toByte(); h[o + 1] = ((v shr 8) and 0xff).toByte() }
        "RIFF".toByteArray().copyInto(h, 0); w32(4, total)
        "WAVEfmt ".toByteArray().copyInto(h, 8); w32(16, 16); w16(20, 1); w16(22, 1)
        w32(24, SR); w32(28, SR * 2); w16(32, 2); w16(34, 16)
        "data".toByteArray().copyInto(h, 36); w32(40, pcm.size)
        return h + pcm
    }
}


/**
 * Jarvis bolte waqt mic sunta hai (echo cancel ke saath). User bolna shuru kare to onTrigger() chalta hai
 * (jo Jarvis ko chup karata hai) aur user ki poori baat record hoke pcm mein mil jaati hai.
 */
class BargeIn(private val onTrigger: () -> Unit) {
    @Volatile private var finish = false
    @Volatile private var triggered = false
    @Volatile var pcm: ByteArray? = null
    private var th: Thread? = null

    fun start() { th = Thread { loop() }.also { it.isDaemon = true; it.start() } }

    /** Jarvis ka bolna khatam. User beech mein bola ho to uski baat poori hone tak ruko. */
    fun stop(): ByteArray? {
        finish = true
        try { th?.join(20000) } catch (e: Exception) {}
        return pcm
    }

    private fun loop() {
        val sr = 16000
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sr, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, sr))
        } catch (e: Exception) { Logx.add("Barge mic error: ${e.javaClass.simpleName}"); return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return }
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        try { if (AcousticEchoCanceler.isAvailable()) { aec = AcousticEchoCanceler.create(rec.audioSessionId); aec?.enabled = true } } catch (e: Exception) {}
        try { if (NoiseSuppressor.isAvailable()) { ns = NoiseSuppressor.create(rec.audioSessionId); ns?.enabled = true } } catch (e: Exception) {}

        val buf = ShortArray(1600)
        val ring = ArrayDeque<ByteArray>()
        val out = ByteArrayOutputStream()
        var baseline = 0.0
        var n = 0
        var loudRun = 0
        var silentMs = 0
        var loud = 0
        try {
            rec.startRecording()
            while (true) {
                if (finish && !triggered) break
                val got = rec.read(buf, 0, 1600)
                if (got <= 0) break
                var sum = 0.0
                for (i in 0 until got) sum += buf[i].toDouble() * buf[i]
                val rms = sqrt(sum / got)
                val bytes = ByteArray(got * 2)
                for (i in 0 until got) { bytes[i * 2] = (buf[i].toInt() and 0xff).toByte(); bytes[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }

                if (!triggered) {
                    ring.addLast(bytes); while (ring.size > 8) ring.removeFirst()
                    if (n < 5) { baseline = maxOf(baseline, rms); n++; continue }   // pehle 0.5s: Jarvis ke echo ka level
                    val thr = maxOf(1800.0, baseline * 2.5)
                    if (rms > thr) loudRun++ else { loudRun = 0; baseline = maxOf(baseline * 0.99, rms) }
                    if (loudRun >= 3) {
                        triggered = true
                        ring.forEach { out.write(it) }; ring.clear()
                        Logx.add("Beech mein bola")
                        onTrigger()
                    }
                } else {
                    out.write(bytes)
                    if (rms > 800.0) { silentMs = 0; loud++ } else silentMs += 100
                    if (silentMs >= 1300 || out.size() > 16000 * 2 * 15) break
                }
            }
        } catch (e: Exception) {
            Logx.add("Barge error: ${e.javaClass.simpleName}")
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release(); aec?.release(); ns?.release()
        }
        if (triggered && loud >= 2) pcm = out.toByteArray()
    }
}
