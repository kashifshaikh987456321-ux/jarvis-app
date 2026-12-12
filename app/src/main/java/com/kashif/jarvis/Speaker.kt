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

    fun save(p: SharedPreferences, v: DoubleArray) {
        val s = v.joinToString(",")
        p.edit().putString("voiceprint", s).putString("voiceprint_anchor", s).apply()
    }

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

    /** Do vector ki doori (0 = bilkul same). isMine ke liye public. */
    fun dist(a: DoubleArray, b: DoubleArray): Double = cos(a, b)

    private fun unit(v: DoubleArray): DoubleArray {
        var n = 0.0
        for (x in v) n += x * x
        n = sqrt(n) + 1e-9
        return DoubleArray(v.size) { v[it] / n }
    }

    private fun anchorOf(p: SharedPreferences): DoubleArray? =
        p.getString("voiceprint_anchor", null)?.split(",")?.mapNotNull { it.toDoubleOrNull() }?.toDoubleArray()?.takeIf { it.size > 10 }

    /**
     * Saaf match par voiceprint ko bahut dheere (5%) aage khiskaata hai. Shart:
     * doori threshold ke 60% se kam, awaaz lambi (2.5 sec+), aur voiceprint original (anchor) se threshold ke 80% ke andar.
     * Return true agar update hua.
     */
    fun adapt(p: SharedPreferences, v: DoubleArray, d: Double, th: Double, longEnough: Boolean): Boolean {
        if (!longEnough || d >= th * 0.6) return false
        val me = saved(p) ?: return false
        if (me.size != v.size) return false
        val anchor = anchorOf(p) ?: me
        if (anchor.size != me.size) return false
        val nm = unit(me)
        val nv = unit(v)
        val blended = DoubleArray(nm.size) { 0.95 * nm[it] + 0.05 * nv[it] }
        if (dist(unit(anchor), unit(blended)) > th * 0.8) return false
        p.edit().putString("voiceprint", blended.joinToString(",")).putString("voiceprint_anchor", anchor.joinToString(",")).apply()
        return true
    }
}
