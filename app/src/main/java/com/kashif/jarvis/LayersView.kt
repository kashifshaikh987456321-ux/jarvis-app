package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.*

/** Isometric 3-layer panel like the reference: bar chart on top, circuit traces in the middle, dot grid at the bottom. */
class LayersView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    // current tile geometry (set per layer)
    private var gcx = 0f; private var gyc = 0f; private var ghw = 0f; private var ghh = 0f
    private val ycs = FloatArray(3)

    // circuit traces in tile space (u,v pairs)
    private val circuits = arrayOf(
        floatArrayOf(0.05f, 0.5f, 0.3f, 0.5f, 0.4f, 0.3f, 0.7f, 0.3f, 0.8f, 0.5f, 0.95f, 0.5f),
        floatArrayOf(0.2f, 0.15f, 0.2f, 0.4f, 0.5f, 0.7f, 0.5f, 0.85f),
        floatArrayOf(0.6f, 0.9f, 0.85f, 0.9f, 0.85f, 0.65f)
    )

    private fun gx(u: Float, v: Float) = gcx + (u - v) * ghw
    private fun gy(u: Float, v: Float) = gyc + (u + v - 1f) * ghh

    private fun setLayer(cx: Float, yc: Float, hw: Float, hh: Float) {
        gcx = cx; gyc = yc; ghw = hw; ghh = hh
    }

    private fun drawTile(cv: Canvas, alphaFill: Int, alphaEdge: Int) {
        path.reset()
        path.moveTo(gx(0f, 0f), gy(0f, 0f))
        path.lineTo(gx(1f, 0f), gy(1f, 0f))
        path.lineTo(gx(1f, 1f), gy(1f, 1f))
        path.lineTo(gx(0f, 1f), gy(0f, 1f))
        path.close()
        p.style = Paint.Style.FILL
        p.color = Color.argb(alphaFill, 14, 60, 80)
        cv.drawPath(path, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = Color.argb(alphaEdge, 60, 240, 224)
        cv.drawPath(path, p)
    }

    private fun drawBars(cv: Canvas, t: Long) {
        val bw = ghh * 0.30f
        val pos = arrayOf(floatArrayOf(0.22f, 0.30f), floatArrayOf(0.40f, 0.52f), floatArrayOf(0.58f, 0.36f), floatArrayOf(0.76f, 0.56f))
        for ((k, ps) in pos.withIndex()) {
            val x = gx(ps[0], ps[1])
            val y = gy(ps[0], ps[1])
            val bh = ghh * (1.1f + 0.7f * (0.5f + 0.5f * sin(t / 500.0 + k * 1.3).toFloat()))
            p.style = Paint.Style.FILL
            p.color = Color.argb(90, 40, 200, 220)
            cv.drawRect(x - bw / 2f, y - bh, x + bw / 2f, y, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.5f
            p.color = Color.argb(220, 120, 255, 240)
            cv.drawRect(x - bw / 2f, y - bh, x + bw / 2f, y, p)
        }
    }

    private fun tracePath(pts: FloatArray) {
        path.reset()
        var k = 0
        while (k < pts.size) {
            val x = gx(pts[k], pts[k + 1])
            val y = gy(pts[k], pts[k + 1])
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            k += 2
        }
    }

    private fun drawCircuits(cv: Canvas, t: Long) {
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 2f
        p.color = Color.argb(170, 60, 240, 224)
        for (pts in circuits) {
            tracePath(pts)
            cv.drawPath(path, p)
        }
        // bright dashes flowing along the traces
        p.color = Color.argb(230, 220, 255, 255)
        p.strokeWidth = 2.4f
        p.pathEffect = DashPathEffect(floatArrayOf(6f, 60f), -(t % 100000L) / 30f)
        for (pts in circuits) {
            tracePath(pts)
            cv.drawPath(path, p)
        }
        p.pathEffect = null
        // nodes
        p.style = Paint.Style.FILL
        p.color = Color.argb(255, 200, 255, 250)
        for (pts in circuits) {
            var k = 0
            while (k < pts.size) {
                cv.drawCircle(gx(pts[k], pts[k + 1]), gy(pts[k], pts[k + 1]), 2.6f, p)
                k += 2
            }
        }
    }

    private fun drawGrid(cv: Canvas, t: Long, i: Int) {
        p.style = Paint.Style.FILL
        for (a in 0..4) for (b in 0..4) {
            val u = a / 4f
            val v = b / 4f
            val pulse = ((sin(t / 300.0 + a * 0.7 + b * 0.5 + i) + 1.0) / 2.0).toFloat()
            p.color = Color.argb((60 + pulse * 170).toInt(), 150, 255, 240)
            cv.drawCircle(gx(u, v), gy(u, v), 2.2f, p)
        }
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = System.currentTimeMillis()
        val cx = w / 2f
        val hh = min(w * 0.17f, h / 6.2f)      // half height of one tile
        val hw = hh * 1.9f                     // half width of one tile
        val gap = hh * 1.35f
        val top = (h - (2 * gap + 2 * hh)) / 2f
        for (i in 0 until 3) ycs[i] = top + hh + i * gap + sin(t / 900.0 + i * 0.8).toFloat() * hh * 0.06f

        // top layer is drawn first so the lower layers sit in front of it
        for (i in 0 until 3) {
            setLayer(cx, ycs[i], hw, hh)
            drawTile(cv, 50 + i * 10, 210 - i * 40)
            when (i) {
                0 -> drawBars(cv, t)
                1 -> drawCircuits(cv, t)
                else -> drawGrid(cv, t, i)
            }
        }

        // dashed guides joining the corners of the layers
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = Color.argb(90, 60, 240, 224)
        p.pathEffect = DashPathEffect(floatArrayOf(4f, 6f), 0f)
        for (i in 0 until 2) {
            cv.drawLine(cx - hw, ycs[i], cx - hw, ycs[i + 1], p)
            cv.drawLine(cx + hw, ycs[i], cx + hw, ycs[i + 1], p)
        }
        p.pathEffect = null
        postInvalidateOnAnimation()
    }
}
