package com.kashif.jarvis

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.sin

/** Floating status pill ("Listening / Thinking / Speaking") shown over other apps while Jarvis is active. */
object Overlay {
    @Volatile var appVisible = false
    private val h = Handler(Looper.getMainLooper())
    private var view: PillView? = null
    private var started = false

    private class PillView(c: Context) : View(c) {
        private val d = c.resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var label = ""; var state = "idle"
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val hh = height.toFloat(); val t = System.currentTimeMillis() / 1000.0
            p.style = Paint.Style.FILL; p.color = Color.argb(235, 5, 12, 20)
            cv.drawRoundRect(RectF(0f, 0f, w, hh), hh / 2, hh / 2, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.color = Color.argb(150, 60, 240, 224)
            cv.drawRoundRect(RectF(d, d, w - d, hh - d), hh / 2, hh / 2, p)
            // mini orb
            val cx = hh / 2; val cy = hh / 2; val pulse = if (state == "listening") 1f + 0.08f * sin(t * 6).toFloat() else 1f
            val r = hh * 0.30f * pulse
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.4f, intArrayOf(Color.rgb(156, 255, 244), Color.rgb(34, 214, 200), Color.rgb(6, 50, 60)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, r, p); p.shader = null
            p.color = Color.WHITE; p.textSize = 14f * d; p.typeface = Typeface.DEFAULT_BOLD
            cv.drawText(label, hh + 4 * d, cy + 5 * d, p)
            // right side: bars
            val bx = w - 26 * d
            p.color = Color.rgb(60, 240, 224)
            for (i in 0..3) {
                val amp = when (state) { "speaking" -> 0.35 + 0.35 * sin(t * 9 + i * 1.3); "listening" -> 0.2 + Viz.level * 0.8; else -> 0.2 + 0.1 * sin(t * 3 + i) }
                val bh = (hh * 0.5f * amp.toFloat()).coerceAtLeast(2 * d)
                cv.drawRoundRect(RectF(bx + i * 5 * d, cy - bh / 2, bx + i * 5 * d + 3 * d, cy + bh / 2), 2 * d, 2 * d, p)
            }
            postInvalidateOnAnimation()
        }
    }

    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        h.post(object : Runnable {
            override fun run() {
                try { tick(app) } catch (e: Exception) {}
                h.postDelayed(this, 350)
            }
        })
    }

    private fun tick(c: Context) {
        val st = Viz.state
        val want = !appVisible && (st == "listening" || st == "thinking" || st == "speaking") && Settings.canDrawOverlays(c)
        if (!want) { hide(c); return }
        val label = when (st) { "listening" -> "Listening..."; "thinking" -> "Jarvis is thinking"; else -> "Jarvis is speaking" }
        if (view == null) show(c)
        view?.let { it.label = label; it.state = st }
    }

    private fun show(c: Context) {
        val d = c.resources.displayMetrics.density
        val v = PillView(c)
        val lp = WindowManager.LayoutParams((250 * d).toInt(), (44 * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = (36 * d).toInt()
        try { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(v, lp); view = v } catch (e: Exception) { Logx.add("Overlay fail: ${e.message}") }
    }

    fun hide(c: Context) {
        val v = view ?: return
        try { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Exception) {}
        view = null
    }
}
