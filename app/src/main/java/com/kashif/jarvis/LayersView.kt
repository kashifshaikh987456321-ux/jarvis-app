package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/**
 * "What do you want to see?" card like the reference: header strip with VISUAL HUB / Ready / tab,
 * corner marks, 3-layer isometric drawing on the left (3D bars, circuit board, dot grid),
 * heading, subtitle and numbered options with dividers on the right. Tapping an option calls onPick.
 */
class HubView(c: Context, private val options: List<String>, private val onPick: (String) -> Unit) : View(c) {
    private val dp = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val panel = PanelBg(Ui.PANEL, Ui.CYAN, 18f * dp, false)
    private val rowTop = FloatArray(options.size)
    private val rowBot = FloatArray(options.size)
    private var rowL = 0f
    private var rowR = 0f

    // current tile geometry (set per layer)
    private var gcx = 0f; private var gyc = 0f; private var ghw = 0f; private var ghh = 0f

    private val circuits = arrayOf(
        floatArrayOf(0.05f, 0.5f, 0.3f, 0.5f, 0.4f, 0.3f, 0.7f, 0.3f, 0.8f, 0.5f, 0.95f, 0.5f),
        floatArrayOf(0.2f, 0.15f, 0.2f, 0.4f, 0.5f, 0.7f, 0.5f, 0.85f),
        floatArrayOf(0.6f, 0.9f, 0.85f, 0.9f, 0.85f, 0.65f)
    )
    private val barPos = arrayOf(
        floatArrayOf(0.24f, 0.32f), floatArrayOf(0.42f, 0.56f), floatArrayOf(0.60f, 0.38f), floatArrayOf(0.78f, 0.58f)
    )

    private fun gx(u: Float, v: Float) = gcx + (u - v) * ghw
    private fun gy(u: Float, v: Float) = gyc + (u + v - 1f) * ghh
    private fun setLayer(cx: Float, yc: Float, hw: Float, hh: Float) { gcx = cx; gyc = yc; ghw = hw; ghh = hh }

    private fun fillPoly(cv: Canvas, color: Int, pts: FloatArray) {
        path.reset()
        path.moveTo(pts[0], pts[1])
        var k = 2
        while (k < pts.size) { path.lineTo(pts[k], pts[k + 1]); k += 2 }
        path.close()
        p.style = Paint.Style.FILL; p.color = color
        cv.drawPath(path, p)
    }

    private fun strokePoly(cv: Canvas, color: Int, width: Float, pts: FloatArray) {
        path.reset()
        path.moveTo(pts[0], pts[1])
        var k = 2
        while (k < pts.size) { path.lineTo(pts[k], pts[k + 1]); k += 2 }
        path.close()
        p.style = Paint.Style.STROKE; p.strokeWidth = width; p.color = color
        cv.drawPath(path, p)
    }

    private fun tracePath(pts: FloatArray) {
        path.reset()
        var k = 0
        while (k < pts.size) {
            val x = gx(pts[k], pts[k + 1]); val y = gy(pts[k], pts[k + 1])
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            k += 2
        }
    }

    /** Top layer: one flat tile with four 3D bars that rise and fall. */
    private fun drawTile(cv: Canvas, fillA: Int, edgeA: Int) {
        val pts = floatArrayOf(gx(0f, 0f), gy(0f, 0f), gx(1f, 0f), gy(1f, 0f), gx(1f, 1f), gy(1f, 1f), gx(0f, 1f), gy(0f, 1f))
        fillPoly(cv, Color.argb(fillA, 14, 60, 80), pts)
        strokePoly(cv, Color.argb(edgeA, 60, 240, 224), 1.6f * dp, pts)
    }

    private fun drawBars(cv: Canvas, t: Long) {
        for ((k, pos) in barPos.withIndex()) {
            val u = pos[0]; val v = pos[1]
            val u0 = u - 0.035f; val u1 = u + 0.035f
            val v0 = v - 0.035f; val v1 = v + 0.035f
            val hgt = ghh * (1.1f + 0.7f * (0.5f + 0.5f * sin(t / 500.0 + k * 1.3).toFloat()))
            // right face (darker), left face (darkest), then the top (brightest)
            fillPoly(cv, Color.argb(200, 30, 150, 170), floatArrayOf(gx(u1, v0), gy(u1, v0), gx(u1, v1), gy(u1, v1), gx(u1, v1), gy(u1, v1) - hgt, gx(u1, v0), gy(u1, v0) - hgt))
            fillPoly(cv, Color.argb(200, 18, 105, 125), floatArrayOf(gx(u0, v1), gy(u0, v1), gx(u1, v1), gy(u1, v1), gx(u1, v1), gy(u1, v1) - hgt, gx(u0, v1), gy(u0, v1) - hgt))
            val top = floatArrayOf(gx(u0, v0), gy(u0, v0) - hgt, gx(u1, v0), gy(u1, v0) - hgt, gx(u1, v1), gy(u1, v1) - hgt, gx(u0, v1), gy(u0, v1) - hgt)
            fillPoly(cv, Color.argb(215, 90, 230, 235), top)
            strokePoly(cv, Color.argb(230, 170, 250, 255), 1.1f * dp, top)
        }
    }

    /** Middle layer: circuit traces with flowing bright dashes and nodes. */
    private fun drawCircuits(cv: Canvas, t: Long) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = 1.8f * dp; p.color = Color.argb(170, 60, 240, 224)
        for (pts in circuits) { tracePath(pts); cv.drawPath(path, p) }
        p.color = Color.argb(230, 220, 255, 255); p.strokeWidth = 2.2f * dp
        p.pathEffect = DashPathEffect(floatArrayOf(6f * dp, 60f * dp), -(t % 100000L) / 30f)
        for (pts in circuits) { tracePath(pts); cv.drawPath(path, p) }
        p.pathEffect = null
        p.style = Paint.Style.FILL; p.color = Color.argb(255, 200, 255, 250)
        for (pts in circuits) {
            var k = 0
            while (k < pts.size) { cv.drawCircle(gx(pts[k], pts[k + 1]), gy(pts[k], pts[k + 1]), 2.4f * dp, p); k += 2 }
        }
    }

    /** Bottom layer: dot grid that pulses. */
    private fun drawGrid(cv: Canvas, t: Long) {
        p.style = Paint.Style.FILL
        for (a in 0..4) for (b in 0..4) {
            val u = a / 4f; val v = b / 4f
            val pulse = ((sin(t / 300.0 + a * 0.7 + b * 0.5) + 1.0) / 2.0).toFloat()
            p.color = Color.argb((60 + pulse * 170).toInt(), 150, 255, 240)
            cv.drawCircle(gx(u, v), gy(u, v), 2.2f * dp, p)
        }
    }

    private fun drawHeader(cv: Canvas, w: Float, h: Float) {
        val m = w * 0.06f
        val hy = h * 0.075f
        // status dot + label + status
        p.style = Paint.Style.FILL; p.color = Ui.CYAN
        cv.drawCircle(m + 3f * dp, hy, 3f * dp, p)
        p.typeface = Ui.MONO; p.textSize = 10.5f * dp; p.letterSpacing = 0.18f; p.color = Ui.TEXT
        cv.drawText("VISUAL HUB", m + 12f * dp, hy + 4f * dp, p)
        val hubW = p.measureText("VISUAL HUB")
        p.letterSpacing = 0f; p.typeface = Typeface.DEFAULT; p.textSize = 10f * dp; p.color = Ui.DIM
        cv.drawText("Ready", m + 12f * dp + hubW + 10f * dp, hy + 4f * dp, p)
        // tab pill, centre right
        val tabX = w * 0.52f
        val tw = p.measureText("Visual Hub")
        val pill = RectF(tabX, hy - 11f * dp, tabX + tw + 22f * dp, hy + 11f * dp)
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 16, 56, 66)
        cv.drawRoundRect(pill, 11f * dp, 11f * dp, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * dp; p.color = Color.argb(120, 60, 240, 224)
        cv.drawRoundRect(pill, 11f * dp, 11f * dp, p)
        p.style = Paint.Style.FILL; p.color = Ui.TEXT
        cv.drawText("Visual Hub", tabX + 11f * dp, hy + 4f * dp, p)
        // expand icon, top right
        val ex = w - m - 6f * dp
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.3f * dp; p.color = Ui.DIM
        cv.drawRect(ex - 9f * dp, hy - 6f * dp, ex, hy + 6f * dp, p)
        // divider under the header
        p.strokeWidth = 1f * dp; p.color = Color.argb(60, 60, 240, 224)
        cv.drawLine(m, h * 0.14f, w - m, h * 0.14f, p)
    }

    private fun drawIllustration(cv: Canvas, w: Float, h: Float, t: Long) {
        val cx = w * 0.27f
        val hh = min(w * 0.105f, h * 0.121f)
        val hw = hh * 1.9f
        val gap = hh * 1.35f
        val yTop = h * 0.2f + hh * 2.24f
        setLayer(cx, yTop, hw, hh)
        drawTile(cv, 46, 190)
        drawBars(cv, t)
        setLayer(cx, yTop + gap, hw, hh)
        drawTile(cv, 56, 190)
        drawCircuits(cv, t)
        setLayer(cx, yTop + 2 * gap, hw, hh)
        drawTile(cv, 66, 190)
        drawGrid(cv, t)
        // dashed guides joining the layer corners
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * dp; p.color = Color.argb(90, 60, 240, 224)
        p.pathEffect = DashPathEffect(floatArrayOf(4f * dp, 6f * dp), 0f)
        for (i in 0 until 2) {
            val y0 = yTop + i * gap; val y1 = yTop + (i + 1) * gap
            cv.drawLine(cx - hw, y0, cx - hw, y1, p)
            cv.drawLine(cx + hw, y0, cx + hw, y1, p)
        }
        p.pathEffect = null
    }

    private fun drawRightColumn(cv: Canvas, w: Float, h: Float) {
        val tx = w * 0.53f
        val tr = w * 0.94f
        val colW = (tr - tx).toInt()
        rowL = tx; rowR = tr

        // heading
        val heading = "What do you want to see?"
        tp.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); tp.textSize = 14f * dp
        tp.color = Color.rgb(240, 248, 250); tp.letterSpacing = 0f
        val headLayout = StaticLayout.Builder.obtain(heading, 0, heading.length, tp, colW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        cv.save(); cv.translate(tx, h * 0.2f); headLayout.draw(cv); cv.restore()

        // subtitle
        val sub = "Tap an option, Jarvis answers."
        tp.typeface = Typeface.DEFAULT; tp.textSize = 10.5f * dp; tp.color = Ui.DIM
        val subLayout = StaticLayout.Builder.obtain(sub, 0, sub.length, tp, colW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        cv.save(); cv.translate(tx, h * 0.2f + headLayout.height + 4f * dp); subLayout.draw(cv); cv.restore()

        // numbered options with dividers
        var yRow = h * 0.45f
        val rh = h * 0.12f
        val txtX = tx + 26f * dp
        for (i in options.indices) {
            val top = yRow; val bot = yRow + rh
            rowTop[i] = top; rowBot[i] = bot
            val base = top + rh * 0.66f
            tp.typeface = Ui.MONO; tp.textSize = 9.5f * dp; tp.letterSpacing = 0.1f; tp.color = Ui.CYAN
            cv.drawText("%02d".format(i + 1), tx, base, tp)
            tp.letterSpacing = 0f; tp.typeface = Typeface.DEFAULT; tp.textSize = 10.5f * dp; tp.color = Ui.TEXT
            val shown = TextUtils.ellipsize(options[i], tp, tr - txtX, TextUtils.TruncateAt.END)
            cv.drawText(shown, 0, shown.length, txtX, base, tp)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1f * dp; p.color = Color.argb(150, 28, 82, 100)
            cv.drawLine(tx, bot, tr, bot, p)
            yRow = bot
        }
    }

    /** Thin L-shaped corner marks, like the reference frame. */
    private fun drawCorners(cv: Canvas, w: Float, h: Float) {
        val m = 8f * dp; val len = 14f * dp
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * dp; p.color = Ui.tint(Ui.CYAN, 200); p.strokeCap = Paint.Cap.SQUARE
        cv.drawLine(m, m + len, m, m, p); cv.drawLine(m, m, m + len, m, p)
        cv.drawLine(w - m - len, m, w - m, m, p); cv.drawLine(w - m, m, w - m, m + len, p)
        cv.drawLine(m, h - m - len, m, h - m, p); cv.drawLine(m, h - m, m + len, h - m, p)
        cv.drawLine(w - m, h - m - len, w - m, h - m, p); cv.drawLine(w - m - len, h - m, w - m, h - m, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = System.currentTimeMillis()
        panel.setBounds(0, 0, width, height)
        panel.draw(cv)
        drawHeader(cv, w, h)
        drawIllustration(cv, w, h, t)
        drawRightColumn(cv, w, h)
        drawCorners(cv, w, h)
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (e.x >= rowL && e.x <= rowR) {
                for (i in options.indices) {
                    if (e.y >= rowTop[i] && e.y <= rowBot[i]) {
                        onPick(options[i])
                        return true
                    }
                }
            }
            return true
        }
        return super.onTouchEvent(e)
    }
}
