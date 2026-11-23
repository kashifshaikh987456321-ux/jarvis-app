package com.kashif.jarvis

import android.content.SharedPreferences
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.SpeakerModel
import kotlin.math.sqrt

/** Sirf tumhari awaaz pehchanne ke liye: awaaz ka "voiceprint" (x-vector) nikalta hai aur tumhare saved voiceprint se milata hai. */
object Speaker {
    @Volatile private var spk: SpeakerModel? = null
    @Volatile var ready = false

    fun load(path: String) {
        try { spk = SpeakerModel(path); ready = true; Logx.add("Speaker model ready") }
        catch (e: Throwable) { Logx.add("Speaker model load fail: ${e.javaClass.simpleName}") }
    }

    fun vector(model: Model, pcm: ByteArray): DoubleArray? {
        val sm = spk ?: return null
        return try {
            val r = Recognizer(model, 16000f, sm)
            r.acceptWaveForm(pcm, pcm.size)
            val j = JSONObject(r.finalResult)
            r.close()
            val a = j.optJSONArray("spk") ?: return null
            if (j.optInt("spk_frames", 0) < 50) return null
            DoubleArray(a.length()) { a.getDouble(it) }
        } catch (e: Throwable) { Logx.add("Speaker vector fail: ${e.javaClass.simpleName}"); null }
    }

    private fun cos(a: DoubleArray, b: DoubleArray): Double {
        var d = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return 1.0 - d / (sqrt(na) * sqrt(nb) + 1e-9)
    }

    fun save(p: SharedPreferences, v: DoubleArray) { p.edit().putString("voiceprint", v.joinToString(",")).apply() }

    fun saved(p: SharedPreferences): DoubleArray? =
        p.getString("voiceprint", null)?.split(",")?.mapNotNull { it.toDoubleOrNull() }?.toDoubleArray()?.takeIf { it.size > 10 }

    fun enrolled(p: SharedPreferences) = saved(p) != null

    fun average(list: List<DoubleArray>): DoubleArray {
        val n = list[0].size
        val out = DoubleArray(n)
        for (v in list) {
            var norm = 0.0; for (x in v) norm += x * x
            norm = sqrt(norm) + 1e-9
            for (i in 0 until n) out[i] += v[i] / norm
        }
        return out
    }

    /** distance (0 = bilkul same, bada = alag insaan), ya null agar check nahi ho paya */
    fun distance(model: Model, p: SharedPreferences, pcm: ByteArray): Double? {
        val me = saved(p) ?: return null
        val v = vector(model, pcm) ?: return null
        return cos(me, v)
    }

    fun threshold(p: SharedPreferences): Double {
        val base = when (p.getInt("spk_strict", 1)) { 0 -> 0.70; 2 -> 0.45; else -> 0.58 }
        return base + 0.05   // shor mein voiceprint bigadta hai, thoda narm
    }
}
