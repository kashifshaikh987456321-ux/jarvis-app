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
 * "What do you want to see?" card, matched to the reference clip: small header with an active tab
 * and a "gestures" tab, a 3-slab isometric stack on the left (bars, wave line, dot grid) with small
 * chevron marks on each slab, and short dash-bullet options on the right. Tapping an option calls onPick.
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

    // current slab geometry (set per layer)
    private var gcx = 0f; private var gyc = 0f; private var ghw = 0f; private var ghh = 0f

    // wavy line on the middle slab, in slab (u, v) units
    private val wave = FloatArray(2 * 25).also { a ->
        for (i in 0..24) {
            a[2 * i] = 0.08f + 0.84f * i / 24f
            a[2 * i + 1] = 0.5f + 0.16f * sin(i * 0.75f)
        }
    }
    private val hatchV = floatArrayOf(0.2f, 0.35f, 0.65f, 0.8f)
    private val barPos = arrayOf(
        floatArrayOf(0.26f, 0.34f), floatArrayOf(0.42f, 0.58f), floatArrayOf(0.60f, 0.36f), floatArrayOf(0.76f, 0.60f)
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

    /** One flat slab (rhombus). */
    private fun drawTile(cv: Canvas, fillA: Int, edgeA: Int) {
        val pts = floatArrayOf(gx(0f, 0f), gy(0f, 0f), gx(1f, 0f), gy(1f, 0f), gx(1f, 1f), gy(1f, 1f), gx(0f, 1f), gy(0f, 1f))
        fillPoly(cv, Color.argb(fillA, 14, 60, 80), pts)
        strokePoly(cv, Color.argb(edgeA, 60, 240, 224), 1.2f * dp, pts)
    }

    /** Top slab: four short 3D bars that rise and fall, kept low so they stay in proportion. */
    private fun drawBars(cv: Canvas, t: Long) {
        for ((k, pos) in barPos.withIndex()) {
            val u = pos[0]; val v = pos[1]
            val u0 = u - 0.028f; val u1 = u + 0.028f
            val v0 = v - 0.028f; val v1 = v + 0.028f
            val hgt = ghh * (0.45f + 0.55f * (0.5f + 0.5f * sin(t / 600.0 + k * 1.3).toFloat()))
            // right face (darker), left face (darkest), then the top (brightest)
            fillPoly(cv, Color.argb(200, 30, 150, 170), floatArrayOf(gx(u1, v0), gy(u1, v0), gx(u1, v1), gy(u1, v1), gx(u1, v1), gy(u1, v1) - hgt, gx(u1, v0), gy(u1, v0) - hgt))
            fillPoly(cv, Color.argb(200, 18, 105, 125), floatArrayOf(gx(u0, v1), gy(u0, v1), gx(u1, v1), gy(u1, v1), gx(u1, v1), gy(u1, v1) - hgt, gx(u0, v1), gy(u0, v1) - hgt))
            val top = floatArrayOf(gx(u0, v0), gy(u0, v0) - hgt, gx(u1, v0), gy(u1, v0) - hgt, gx(u1, v1), gy(u1, v1) - hgt, gx(u0, v1), gy(u0, v1) - hgt)
            fillPoly(cv, Color.argb(215, 90, 230, 235), top)
            strokePoly(cv, Color.argb(230, 170, 250, 255), 1f * dp, top)
        }
    }

    /** Middle slab: faint hatch lines, a wavy line and bright dashes flowing along it. */
    private fun drawWave(cv: Canvas, t: Long) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 0.8f * dp
        p.color = Color.argb(70, 60, 240, 224)
        for (v in hatchV) {
            tracePath(floatArrayOf(0.14f, v, 0.86f, v))
            cv.drawPath(path, p)
        }
        tracePath(wave)
        p.strokeWidth = 1.8f * dp; p.color = Color.argb(180, 60, 240, 224)
        cv.drawPath(path, p)
        p.strokeWidth = 2.2f * dp; p.color = Color.argb(240, 220, 255, 255)
        p.pathEffect = DashPathEffect(floatArrayOf(6f * dp, 50f * dp), -(t % 100000L) / 30f)
        cv.drawPath(path, p)
        p.pathEffect = null
    }

    /** Bottom slab: small dot grid that pulses, kept inside the slab edges. */
    private fun drawGrid(cv: Canvas, t: Long) {
        p.style = Paint.Style.FILL
        for (a in 0..4) for (b in 0..4) {
            val u = 0.2f + 0.6f * a / 4f; val v = 0.2f + 0.6f * b / 4f
            val pulse = ((sin(t / 300.0 + a * 0.7 + b * 0.5) + 1.0) / 2.0).toFloat()
            p.color = Color.argb((50 + pulse * 150).toInt(), 150, 255, 240)
            cv.drawCircle(gx(u, v), gy(u, v), 1.6f * dp, p)
        }
    }

    /** Small "^ > v <" marks just outside the four corners of the current slab. */
    private fun drawChevrons(cv: Canvas) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 1.4f * dp
        p.color = Ui.tint(Ui.CYAN, 220)
        chevron(cv, gx(0f, 0f), gy(0f, 0f), 0f, -1f)  // top corner
        chevron(cv, gx(1f, 0f), gy(1f, 0f), 1f, 0f)   // right corner
        chevron(cv, gx(1f, 1f), gy(1f, 1f), 0f, 1f)   // bottom corner
        chevron(cv, gx(0f, 1f), gy(0f, 1f), -1f, 0f)  // left corner
    }

    private fun chevron(cv: Canvas, x: Float, y: Float, dx: Float, dy: Float) {
        val arm = 4f * dp; val off = 3f * dp
        val ax = x + dx * off; val ay = y + dy * off
        val bx = ax - dx * arm; val by = ay - dy * arm
        val px = -dy * arm; val py = dx * arm
        cv.drawLine(bx + px, by + py, ax, ay, p)
        cv.drawLine(ax, ay, bx - px, by - py, p)
    }

    private fun drawHeader(cv: Canvas, w: Float, h: Float) {
        val mx = 22f * dp
        val hy = 30f * dp
        // status dot + label + status
        p.style = Paint.Style.FILL; p.color = Ui.CYAN
        cv.drawCircle(mx + 3f * dp, hy, 3f * dp, p)
        p.typeface = Ui.MONO; p.textSize = 10f * dp; p.letterSpacing = 0.18f; p.color = Ui.TEXT
        cv.drawText("VISUAL HUB", mx + 12f * dp, hy + 3.5f * dp, p)
        val hubW = p.measureText("VISUAL HUB")
        val readyX = mx + 12f * dp + hubW + 8f * dp
        p.letterSpacing = 0f; p.typeface = Typeface.DEFAULT; p.textSize = 9f * dp
        val readyEnd = readyX + p.measureText("Ready")

        // right side: active tab (rounded pill), "gestures" tab, expand icon
        val ex = w - mx
        p.typeface = Typeface.DEFAULT; p.textSize = 8.5f * dp; p.letterSpacing = 0f
        val tabText = "visual hub"
        val tabW = p.measureText(tabText)
        val gW = p.measureText("gestures")
        val gTextX = ex - 22f * dp - gW
        val gIconX = gTextX - 9f * dp
        val pillR = gIconX - 12f * dp
        val pillL = pillR - (tabW + 20f * dp)
        // "Ready" is drawn only if it fits before the tab, so it never runs into it on narrow phones
        if (readyEnd + 6f * dp < pillL) {
            p.color = Ui.DIM; p.textSize = 9f * dp
            cv.drawText("Ready", readyX, hy + 3.5f * dp, p)
            p.textSize = 8.5f * dp
        }
        val pillT = hy - 9f * dp; val pillB = hy + 9f * dp
        val pillRect = RectF(pillL, pillT, pillR, pillB)
        p.style = Paint.Style.FILL; p.color = Color.argb(60, 60, 240, 224)
        cv.drawRoundRect(pillRect, 9f * dp, 9f * dp, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * dp; p.color = Ui.CYAN
        cv.drawRoundRect(pillRect, 9f * dp, 9f * dp, p)
        p.style = Paint.Style.FILL; p.color = Ui.TEXT
        cv.drawText(tabText, pillL + 10f * dp, hy + 3f * dp, p)

        // "gestures" tab: small ring icon and label
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * dp; p.color = Ui.DIM
        cv.drawCircle(gIconX, hy, 3f * dp, p)
        p.style = Paint.Style.FILL; p.color = Ui.DIM
        cv.drawText("gestures", gTextX, hy + 3f * dp, p)

        // expand icon
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * dp; p.color = Ui.DIM
        cv.drawRect(ex - 8f * dp, hy - 6f * dp, ex, hy + 6f * dp, p)

        // thin divider under the header
        p.strokeWidth = 1f * dp; p.color = Color.argb(60, 60, 240, 224)
        cv.drawLine(mx, hy + 14f * dp, w - mx, hy + 14f * dp, p)
    }

    private fun drawIllustration(cv: Canvas, w: Float, h: Float, t: Long) {
        val cx = w * 0.26f
        val hh = min(w * 0.088f, h * 0.112f)
        val hw = hh * 1.95f   // tile width:height about 2:1, like the reference
        val gap = hh * 1.3f
        val yTop = h * 0.4f
        setLayer(cx, yTop, hw, hh)
        drawTile(cv, 40, 170)
        drawBars(cv, t)
        drawChevrons(cv)
        setLayer(cx, yTop + gap, hw, hh)
        drawTile(cv, 52, 170)
        drawWave(cv, t)
        drawChevrons(cv)
        setLayer(cx, yTop + 2 * gap, hw, hh)
        drawTile(cv, 62, 170)
        drawGrid(cv, t)
        drawChevrons(cv)
    }

    private fun drawRightColumn(cv: Canvas, w: Float, h: Float) {
        val tx = w * 0.47f
        val tr = w - 22f * dp
        val colW = (tr - tx).toInt()
        rowL = tx; rowR = tr
        val top0 = h * 0.24f

        // heading
        val heading = "What do you want to see?"
        tp.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); tp.textSize = 11f * dp
        tp.color = Color.rgb(240, 248, 250); tp.letterSpacing = 0f
        val headLayout = StaticLayout.Builder.obtain(heading, 0, heading.length, tp, colW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        cv.save(); cv.translate(tx, top0); headLayout.draw(cv); cv.restore()

        // subtitle
        val sub = "Tap an option, Jarvis answers."
        tp.typeface = Typeface.DEFAULT; tp.textSize = 8.5f * dp; tp.color = Ui.DIM
        val subLayout = StaticLayout.Builder.obtain(sub, 0, sub.length, tp, colW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        cv.save(); cv.translate(tx, top0 + headLayout.height + 3f * dp); subLayout.draw(cv); cv.restore()

        // options: short green dash bullets, no numbers, no dividers
        // options start right under the subtitle, not at a fixed height
        var yRow = top0 + headLayout.height + 3f * dp + subLayout.height + 16f * dp
        val rh = h * 0.1f
        val txtX = tx + 14f * dp
        for (i in options.indices) {
            val top = yRow; val bot = yRow + rh
            rowTop[i] = top; rowBot[i] = bot
            val mid = top + rh * 0.5f
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 2f * dp; p.color = Ui.GREEN
            cv.drawLine(tx, mid, tx + 8f * dp, mid, p)
            tp.typeface = Typeface.DEFAULT; tp.textSize = 9.5f * dp; tp.color = Ui.TEXT; tp.letterSpacing = 0f
            val shown = TextUtils.ellipsize(options[i], tp, tr - txtX, TextUtils.TruncateAt.END)
            cv.drawText(shown, 0, shown.length, txtX, mid + 3.5f * dp, tp)
            yRow = bot
        }
    }

    /** Thin L-shaped corner marks on the card frame. */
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
