package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.*

/** Floating isometric layers with pulsing grid dots (the "what do you want to see" panel). */
class LayersView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = System.currentTimeMillis()
        val cx = w / 2f
        val hh = min(w * 0.16f, h / 6.4f)      // half height of one tile
        val hw = hh * 1.9f                     // half width of one tile
        val gap = hh * 1.25f
        val top = (h - (3 * gap + 2 * hh)) / 2f
        for (i in 0 until 4) {
            val lift = sin(t / 900.0 + i * 0.8).toFloat() * hh * 0.08f
            val yc = top + hh + i * gap + lift
            val tx = cx; val ty = yc - hh
            val rx = cx + hw; val ry = yc
            val lx = cx - hw; val ly = yc
            path.reset()
            path.moveTo(tx, ty); path.lineTo(rx, ry); path.lineTo(cx, yc + hh); path.lineTo(lx, ly); path.close()
            p.style = Paint.Style.FILL
            p.color = Color.argb(60 + i * 12, 14, 60, 80)
            cv.drawPath(path, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f
            p.color = Color.argb(200 - i * 30, 60, 240, 224)
            cv.drawPath(path, p)
            // grid dots on the tile, pulsing
            p.style = Paint.Style.FILL
            for (a in 0..4) for (b in 0..4) {
                val u = a / 4f; val v = b / 4f
                val x = tx + u * (rx - tx) + v * (lx - tx)
                val y = ty + u * (ry - ty) + v * (ly - ty)
                val pulse = ((sin(t / 300.0 + a * 0.7 + b * 0.5 + i) + 1.0) / 2.0).toFloat()
                p.color = Color.argb((60 + pulse * 170).toInt(), 150, 255, 240)
                cv.drawCircle(x, y, 2.2f, p)
            }
        }
        postInvalidateOnAnimation()
    }
}
