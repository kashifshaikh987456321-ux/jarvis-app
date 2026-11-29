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

    /** PCM16 mono 16kHz, ya null agar kuch bola hi nahi gaya. road=true: shor wali jagah, zyada sakht. */
    fun record(maxMs: Int = 20000, waitMs: Int = 7000, endSilenceMs: Int = 2000, road: Boolean = true): ByteArray? {
        val minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SR, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, SR))
        } catch (e: Exception) { Logx.add("Mic error: ${e.javaClass.simpleName}"); return null }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); Logx.add("Mic init fail"); return null }
        var ns: NoiseSuppressor? = null
        try { if (NoiseSuppressor.isAvailable()) { ns = NoiseSuppressor.create(rec.audioSessionId); ns?.enabled = true } } catch (e: Exception) {}

        val out = ByteArrayOutputStream()
        val ring = ArrayDeque<ByteArray>()
        val buf = ShortArray(CHUNK)
        var started = false
        var loud = 0
        var loudSum = 0.0
        var loudRun = 0
        var silentMs = 0
        var noise = -1.0           // aas-paas ka shor (dheere dheere seekhta rehta hai)
        val mult = if (road) 2.8 else 2.4
        val floor = if (road) 600.0 else 500.0
        val t0 = System.currentTimeMillis()
        try {
            rec.startRecording()
            while (true) {
                val got = rec.read(buf, 0, CHUNK)
                if (got <= 0) break
                if (Viz.muted) buf.fill(0.toShort(), 0, got)   // mic muted from the orb panel: feed silence
                var sum = 0.0
                for (i in 0 until got) sum += buf[i].toDouble() * buf[i]
                val rms = sqrt(sum / got)
                Viz.mic(rms)
                val bytes = ByteArray(got * 2)
                for (i in 0 until got) { bytes[i * 2] = (buf[i].toInt() and 0xff).toByte(); bytes[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }

                val thr = maxOf(floor, (if (noise < 0) 0.0 else noise) * mult)
                val elapsed = System.currentTimeMillis() - t0
                val isLoud = rms > thr
                // shor ka level: sirf shant (bina bole) hisse se seekho
                if (!started && !isLoud) noise = if (noise < 0) rms else noise * 0.9 + rms * 0.1

                if (isLoud) {
                    loudRun++; silentMs = 0
                    if (!started && loudRun >= 2) { started = true; ring.forEach { out.write(it) }; ring.clear() }
                    if (started) { loud++; loudSum += rms }
                } else {
                    loudRun = 0
                    if (started && rms < thr * 0.85) silentMs += 100
                }

                if (started) out.write(bytes)
                else { ring.addLast(bytes); while (ring.size > 8) ring.removeFirst() }

                if (started && silentMs >= endSilenceMs) break
                if (started && elapsed > maxMs) break
                if (!started && elapsed > waitMs) break
            }
        } catch (e: Exception) {
            Logx.add("Mic read error: ${e.javaClass.simpleName}")
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release(); ns?.release()
        }
        // door ki / peeche ki dheemi awaaz (doosre log, TV) ko chhodo: tumhari awaaz mic ke paas hoti hai, zyada tez
        val near = loud > 0 && (loudSum / loud) >= maxOf(floor, (if (noise < 0) 0.0 else noise) * mult) * 1.35
        return if (started && loud >= 5 && near) out.toByteArray() else null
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
                if (Viz.muted) buf.fill(0.toShort(), 0, got)   // mic muted from the orb panel: feed silence
                var sum = 0.0
                for (i in 0 until got) sum += buf[i].toDouble() * buf[i]
                val rms = sqrt(sum / got)
                val bytes = ByteArray(got * 2)
                for (i in 0 until got) { bytes[i * 2] = (buf[i].toInt() and 0xff).toByte(); bytes[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }

                if (!triggered) {
                    ring.addLast(bytes); while (ring.size > 8) ring.removeFirst()
                    if (n < 5) { baseline = maxOf(baseline, rms); n++; continue }   // pehle 0.5s: Jarvis ke echo ka level
                    val thr = maxOf(1600.0, baseline * 2.2)
                    if (rms > thr) loudRun++ else { loudRun = 0; baseline = maxOf(baseline * 0.99, rms) }
                    if (loudRun >= 3) {
                        triggered = true
                        ring.forEach { out.write(it) }; ring.clear()
                        Logx.add("Interrupted")
                        onTrigger()
                    }
                } else {
                    out.write(bytes)
                    if (rms > 800.0) { silentMs = 0; loud++ } else silentMs += 100
                    if (silentMs >= 1700 || out.size() > 16000 * 2 * 15) break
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
