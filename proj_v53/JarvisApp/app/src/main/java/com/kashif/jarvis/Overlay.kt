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
            val cy = hh / 2
            p.style = Paint.Style.FILL; p.color = Color.BLACK
            cv.drawRoundRect(RectF(0f, 0f, w, hh), hh / 2, hh / 2, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = Color.argb(70, 60, 240, 224)
            cv.drawRoundRect(RectF(d, d, w - d, hh - d), hh / 2, hh / 2, p)
            // left of camera hole: orb + short label (hole sits in the middle gap)
            val gap = 22 * d
            val cx = w / 2 - gap - 8 * d - 60 * d
            val pulse = if (state == "listening") 1f + 0.12f * sin(t * 6).toFloat() else 1f
            val r = hh * 0.22f * pulse
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.5f, intArrayOf(Color.rgb(156, 255, 244), Color.rgb(34, 214, 200), Color.rgb(6, 50, 60)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, r, p); p.shader = null
            p.color = Color.WHITE; p.textSize = 11.5f * d; p.typeface = Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.LEFT
            cv.drawText(label, cx + r + 6 * d, cy + 4 * d, p)
            // right of camera hole: live bars
            val bx = w / 2 + gap + 14 * d
            p.color = Color.rgb(60, 240, 224)
            for (i in 0..4) {
                val amp = when (state) { "speaking" -> 0.5 + 0.45 * sin(t * 9 + i * 1.3); "listening" -> 0.25 + Viz.level * 0.75; else -> 0.3 + 0.15 * sin(t * 3 + i) }
                val bh = (hh * 0.55f * amp.toFloat()).coerceAtLeast(3 * d)
                val x = bx + i * 6 * d
                cv.drawRoundRect(RectF(x, cy - bh / 2, x + 3 * d, cy + bh / 2), 2 * d, 2 * d, p)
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
        val label = when (st) { "listening" -> "Listening"; "thinking" -> "Thinking"; else -> "Speaking" }
        if (view == null) show(c)
        view?.let { it.label = label; it.state = st }
    }

    private fun show(c: Context) {
        val d = c.resources.displayMetrics.density
        val v = PillView(c)
        val lp = WindowManager.LayoutParams((240 * d).toInt(), (38 * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = (10 * d).toInt()
        try { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(v, lp); view = v } catch (e: Exception) { Logx.add("Overlay fail: ${e.message}") }
    }

    fun hide(c: Context) {
        val v = view ?: return
        try { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Exception) {}
        view = null
    }
}
