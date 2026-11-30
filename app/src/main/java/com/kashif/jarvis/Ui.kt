package com.kashif.jarvis

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import kotlin.math.*

/** Dark HUD look used on every screen. */
object Ui {
    val BG = Color.rgb(4, 10, 17)
    val PANEL = Color.rgb(9, 22, 35)
    val LINE = Color.rgb(28, 82, 100)
    val CYAN = Color.rgb(60, 240, 224)
    val GREEN = Color.rgb(61, 220, 132)
    val RED = Color.rgb(255, 90, 90)
    val GRAY = Color.rgb(176, 190, 197)
    val TEXT = Color.rgb(214, 234, 242)
    val DIM = Color.rgb(124, 151, 166)
    val MONO: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun tint(col: Int, a: Int) = Color.argb(a, Color.red(col), Color.green(col), Color.blue(col))

    fun box(c: Context, fill: Int, stroke: Int, radiusDp: Int = 14): GradientDrawable = GradientDrawable().apply {
        setColor(fill); setStroke(dp(c, 1) + 1, stroke); cornerRadius = dp(c, radiusDp).toFloat()
    }
}

/** Panel with chamfered (cut) corners, a soft gradient and straight bright corner marks, like the reference. */
class PanelBg(private val fill: Int, private val stroke: Int, private val cut: Float, private val marks: Boolean = true, private val cutBottomRight: Boolean = false, private val glow: Float = 5f, private val rounded: Boolean = false) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = bounds
        val l = r.left + 2f; val t = r.top + 2f; val rr = r.right - 2f; val b = r.bottom - 2f
        val k = cut
        // box type from the second reference: top-left corner cut, square other corners
        val path = Path().apply {
            if (rounded) {
                // whole box with smoothly curved corners
                addRoundRect(RectF(l, t, rr, b), k, k, Path.Direction.CW)
            } else if (cutBottomRight) {
                // bottom-right corner is a smooth curve instead of a straight cut
                moveTo(l, t); lineTo(rr, t); lineTo(rr, b - k); quadTo(rr, b, rr - k, b); lineTo(l, b); close()
            } else {
                moveTo(l, b); lineTo(l, t + k); lineTo(l + k, t); lineTo(rr, t); lineTo(rr, b); close()
            }
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, t, 0f, b, Ui.tint(fill, 255), Color.argb(255, max(0, Color.red(fill) - 3), max(0, Color.green(fill) - 8), max(0, Color.blue(fill) - 10)), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null
        // soft glow under a brighter thin outline, like the reference
        p.style = Paint.Style.STROKE; p.strokeWidth = glow; p.color = Ui.tint(stroke, 40)
        c.drawPath(path, p)
        p.strokeWidth = 1.6f; p.color = Ui.tint(stroke, 235)
        c.drawPath(path, p)
        // outline kept thin like the reference, no thick bar
        if (marks) {
            // straight bright corner marks (L shapes) on two opposite corners, like the reference
            p.strokeWidth = 3f; p.color = stroke; p.strokeCap = Paint.Cap.SQUARE
            val s = 9f; val len = 24f
            // marks moved to the top-right and bottom-left so they do not sit on the cut corner
            c.drawLine(rr - s, t + s + len, rr - s, t + s, p); c.drawLine(rr - s, t + s, rr - s - len, t + s, p)
            c.drawLine(l + s, b - s - len, l + s, b - s, p); c.drawLine(l + s, b - s, l + s + len, b - s, p)
        }
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Angled tag shapes from the reference image.
 * shape 0: slanted left edge, straight right edge. shape 1: parallelogram. shape 2: notched right edge.
 * shape 3: top-left corner cut diagonally, square bottom-left, straight right edge (second reference shape).
 */
fun tagPath(l: Float, t: Float, r: Float, b: Float, shape: Int, c: Float, vcFrac: Float = 0.54f): Path {
    val m = (t + b) / 2f
    if (shape == 3) {
        val vc = (b - t) * vcFrac
        return Path().apply {
            moveTo(l, b); lineTo(l, t + vc); lineTo(l + c, t); lineTo(r, t); lineTo(r, b); close()
        }
    }
    if (shape == 4) {
        // top-left and bottom-right corners cut, square bottom-left and top-right (same as the tabs)
        return Path().apply {
            moveTo(l, b); lineTo(l, t + c); lineTo(l + c, t); lineTo(r, t); lineTo(r, b - c); lineTo(r - c, b); close()
        }
    }
    return Path().apply {
        moveTo(l + c, t)
        lineTo(r, t)
        when (shape) {
            1 -> { lineTo(r - c, b); lineTo(l, b) }
            2 -> { lineTo(r - c, m); lineTo(r, b); lineTo(l, b) }
            else -> { lineTo(r, b); lineTo(l, b) }
        }
        close()
    }
}

/** Background drawable with one of the angled tag shapes. */
class TagBg(private val fill: Int, private val stroke: Int, private val shape: Int, private val cut: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = bounds
        val path = tagPath(r.left + 2f, r.top + 2f, r.right - 2f, r.bottom - 2f, shape, cut)
        p.style = Paint.Style.FILL; p.color = fill
        c.drawPath(path, p)
        // one outline line with a light, soft glow around the whole button
        p.style = Paint.Style.STROKE
        p.strokeWidth = 7f; p.color = Ui.tint(stroke, 45); c.drawPath(path, p)
        p.strokeWidth = 1.6f; p.color = Ui.tint(stroke, 240); c.drawPath(path, p)
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Screen background: deep space gradient with stars and subtle cyan nebula glow. */
class BgDrawable : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rnd = java.util.Random(11)
    private val xs = FloatArray(120) { rnd.nextFloat() }
    private val ys = FloatArray(120) { rnd.nextFloat() }
    private val rs = FloatArray(120) { 0.6f + rnd.nextFloat() * 2.2f }
    private val as_ = IntArray(120) { 30 + rnd.nextInt(170) }
    override fun draw(c: Canvas) {
        val r = bounds; val w = r.width().toFloat(); val h = r.height().toFloat()
        // deep space base gradient
        p.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(Color.rgb(2, 5, 10), Color.rgb(4, 12, 22), Color.rgb(6, 18, 32), Color.rgb(3, 10, 20)),
            floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        // subtle cyan nebula cloud (top-right corner)
        p.shader = RadialGradient(w * 0.78f, h * 0.18f, w * 0.55f,
            intArrayOf(Color.argb(28, 40, 220, 200), Color.argb(10, 20, 150, 180), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        // subtle warm glow bottom-left
        p.shader = RadialGradient(w * 0.15f, h * 0.82f, w * 0.45f,
            intArrayOf(Color.argb(18, 30, 80, 180), Color.TRANSPARENT),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        // stars — varied brightness
        p.style = Paint.Style.FILL
        for (i in xs.indices) {
            p.color = Color.argb(as_[i], 160, 220, 240)
            c.drawCircle(w * xs[i], h * ys[i], rs[i], p)
        }
        // a few bright star dots
        p.color = Color.argb(220, 220, 240, 255)
        c.drawCircle(w * 0.82f, h * 0.07f, 2.8f, p)
        c.drawCircle(w * 0.21f, h * 0.14f, 2.2f, p)
        c.drawCircle(w * 0.63f, h * 0.31f, 1.8f, p)
        c.drawCircle(w * 0.44f, h * 0.58f, 1.6f, p)
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Glowing coloured lines from the four nodes to the Jarvis panel: flat, diagonal, flat, with joint dots. */
class LinesView(c: Context, private val colors: IntArray) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val n = colors.size
        for (i in 0 until n) {
            val y = h * (i + 0.5f) / n
            // each line enters the orb panel at its own height, spread out like the reference
            val ty = h / 2f + (i - 1.5f) * h * 0.036f
            val path = Path()
            path.moveTo(0f, y); path.lineTo(w * 0.28f, y); path.lineTo(w * 0.62f, ty); path.lineTo(w, ty)
            p.color = Ui.tint(colors[i], 40); p.strokeWidth = 6f; cv.drawPath(path, p)
            p.color = colors[i]; p.strokeWidth = 1.8f; cv.drawPath(path, p)
            dot.color = colors[i]
            // dots at the tab edge, at the bends and at the orb panel edge (fully visible, not clipped)
            val den = resources.displayMetrics.density
            // each dot has the same size and glow as the dots inside the tabs
            fun glowDot(x: Float, yy: Float) {
                dot.color = Ui.tint(colors[i], 60); cv.drawCircle(x, yy, 2f * den, dot)
                dot.color = colors[i]; cv.drawCircle(x, yy, 0.9f * den, dot)
            }
            glowDot(2f * den, y); glowDot(w * 0.28f, y); glowDot(w * 0.62f, ty)
            glowDot(w - 2.5f * den, ty)
            // one glowing dot travels along each line (no white dashes or trail)
            val t = (System.currentTimeMillis() % 100000L) / 1000f
            val pm = PathMeasure(path, false); val len = pm.length
            val pos = FloatArray(2)
            val ph = ((t * 0.16f + i * 0.23f) % 1f)
            pm.getPosTan(len * ph, pos, null)
            glowDot(pos[0], pos[1])
        }
        // the cyan dot at the orb panel edge is drawn by MainActivity, so it is not clipped here
        postInvalidateOnAnimation()
    }
}

/** Connector lines for the four menu tabs, with the v58 look: each line leaves its tab, takes one short step,
 *  then runs straight into the Jarvis panel's left edge. Solid dots at the tab end and at the bends. Along each line
 *  white dashes flow, followed by a fading comet trail and a glowing head, all moving from the tab to the panel.
 *  Points are in dp on the 360 x 276 board. tabY is the tab's centre (tab top + 12.5, see MainActivity); entryY is on the panel's left edge. */
class ConnectorsView(c: Context) : View(c) {
    private class Line(val tabY: Float, val entryY: Float, val color: Int)
    private val lines = listOf(
        Line(91.5f, 144f, Ui.CYAN),    // memory
        Line(132.5f, 150f, Ui.GREEN),  // skills
        Line(173.5f, 156f, Ui.RED),    // character
        Line(215.5f, 162f, Ui.GRAY)    // setting
    )
    private val tabEnd = 112f     // right end of the tabs (x 12 + width 100)
    private val step1 = 131f      // where the first bend starts
    private val step2 = 154f      // where the second bend ends
    private val panelX = 180f     // left edge of the Jarvis panel
    private val path = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val measure = PathMeasure()
    private val pos = FloatArray(2)

    // keeps the view redrawing every frame, so the moving parts really move on the phone
    private val ticker = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = android.animation.ValueAnimator.INFINITE
        addUpdateListener { invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); ticker.start() }
    override fun onDetachedFromWindow() { ticker.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(cv: Canvas) {
        val den = resources.displayMetrics.density
        // seconds in a 100000 s window: a small number, so the float keeps the motion smooth
        val t = (System.currentTimeMillis() % 100000L) / 1000f
        for ((i, s) in lines.withIndex()) {
            path.reset()
            path.moveTo(tabEnd * den, s.tabY * den)
            path.lineTo(step1 * den, s.tabY * den)
            path.lineTo(step2 * den, s.entryY * den)
            path.lineTo(panelX * den, s.entryY * den)
            // soft glow under a thin coloured line
            line.pathEffect = null
            line.color = Ui.tint(s.color, 50); line.strokeWidth = 3f * den; cv.drawPath(path, line)
            line.color = s.color; line.strokeWidth = 1f * den; cv.drawPath(path, line)
            // solid dots at the tab end and at the two bends
            dot.color = s.color
            cv.drawCircle(tabEnd * den, s.tabY * den, 1.7f * den, dot)
            cv.drawCircle(step1 * den, s.tabY * den, 1.3f * den, dot)
            cv.drawCircle(step2 * den, s.entryY * den, 1.3f * den, dot)
            // data flowing along the line: moving white dashes, a fading comet trail and a glowing head
            measure.setPath(path, false)
            val len = measure.length
            if (len > 0f) {
                val ph = (t * 0.16f + i * 0.23f) % 1f
                line.pathEffect = DashPathEffect(floatArrayOf(2.3f * den, 5f * den), -t * 4f * den)
                line.color = Ui.tint(s.color, 200); line.strokeWidth = 0.5f * den   // dashes in the line's own colour
                cv.drawPath(path, line)
                line.pathEffect = null
                for (k in 0..6) {
                    val f = (ph - k * 0.012f).coerceAtLeast(0f)
                    measure.getPosTan(len * f, pos, null)
                    dot.color = Ui.tint(s.color, (230 - k * 32).coerceAtLeast(0))   // comet dots in the line's colour
                    cv.drawCircle(pos[0], pos[1], (1.4f - k * 0.15f).coerceAtLeast(0.6f) * den, dot)
                }
                measure.getPosTan(len * ph, pos, null)
                dot.color = Ui.tint(s.color, 90); cv.drawCircle(pos[0], pos[1], 3f * den, dot)
            }
        }
        postInvalidateOnAnimation()
    }
}

/** Menu node: cut-corner tag with a small drawn icon, name and a glowing end dot. kind: 0 memory, 1 skills, 2 character, 3 settings */
class NodeView(c: Context, private val label: String, private val color: Int, private val kind: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        // tab shape from the third reference: top-left and bottom-right corners cut, square bottom-left and top-right
        val cut = h * 0.25f; val pl = 1f; val pt = 1f; val pr = w - 1f; val pb = h - 1f
        val path = Path().apply {
            moveTo(pl, pb); lineTo(pl, pt + cut); lineTo(pl + cut, pt); lineTo(pr, pt); lineTo(pr, pb - cut); lineTo(pr - cut, pb); close()
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, w, 0f, Ui.tint(color, 80), Ui.tint(color, 14), Shader.TileMode.CLAMP)
        cv.drawPath(path, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Ui.tint(color, 30); cv.drawPath(path, p)
        p.strokeWidth = 1.6f; p.color = Ui.tint(color, 230); cv.drawPath(path, p)
        // glowing dot inside the tab, near its right edge, where its line starts (like the reference)
        val dx = w - h * 0.45f; val dy = h / 2f
        p.style = Paint.Style.FILL; p.shader = null
        // small fixed-size dot (it used to grow with the tab height)
        val dpx = resources.displayMetrics.density
        p.color = Ui.tint(color, 70); cv.drawCircle(dx, dy, 2.6f * dpx, p)
        p.color = color; cv.drawCircle(dx, dy, 1.3f * dpx, p)
        // icon box
        // icon box, sized and inset like the reference; its top-left corner stays inside the chamfer
        val s = h * 0.7f; val ix = h * 0.42f; val iy = (h - s) / 2f
        p.style = Paint.Style.FILL; p.color = Ui.tint(color, 40)
        cv.drawRoundRect(RectF(ix, iy, ix + s, iy + s), 9f, 9f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; p.color = Ui.tint(color, 210)
        cv.drawRoundRect(RectF(ix, iy, ix + s, iy + s), 9f, 9f, p)
        val cx = ix + s / 2; val cy = iy + s / 2; val u = s / 2
        p.strokeWidth = 2.4f; p.color = color; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = (h * 0.036f).coerceAtLeast(2.6f); p.strokeJoin = Paint.Join.ROUND
        val k = u * 0.82f
        when (kind) {
            0 -> { // memory: brain
                val lb = Path().apply {
                    moveTo(cx - 0.05f * k, cy - 0.72f * k)
                    cubicTo(cx - 0.50f * k, cy - 0.98f * k, cx - 0.98f * k, cy - 0.45f * k, cx - 0.80f * k, cy - 0.08f * k)
                    cubicTo(cx - 1.06f * k, cy + 0.22f * k, cx - 0.82f * k, cy + 0.66f * k, cx - 0.42f * k, cy + 0.58f * k)
                    cubicTo(cx - 0.32f * k, cy + 0.88f * k, cx - 0.05f * k, cy + 0.82f * k, cx - 0.05f * k, cy + 0.60f * k)
                    close() }
                val rb = Path().apply {
                    moveTo(cx + 0.05f * k, cy - 0.72f * k)
                    cubicTo(cx + 0.50f * k, cy - 0.98f * k, cx + 0.98f * k, cy - 0.45f * k, cx + 0.80f * k, cy - 0.08f * k)
                    cubicTo(cx + 1.06f * k, cy + 0.22f * k, cx + 0.82f * k, cy + 0.66f * k, cx + 0.42f * k, cy + 0.58f * k)
                    cubicTo(cx + 0.32f * k, cy + 0.88f * k, cx + 0.05f * k, cy + 0.82f * k, cx + 0.05f * k, cy + 0.60f * k)
                    close() }
                cv.drawPath(lb, p); cv.drawPath(rb, p)
                cv.drawArc(RectF(cx - 0.62f * k, cy - 0.40f * k, cx - 0.22f * k, cy), 200f, 220f, false, p)
                cv.drawArc(RectF(cx + 0.22f * k, cy - 0.40f * k, cx + 0.62f * k, cy), 120f, 220f, false, p)
                cv.drawArc(RectF(cx - 0.62f * k, cy + 0.05f * k, cx - 0.22f * k, cy + 0.42f * k), 200f, 200f, false, p)
                cv.drawArc(RectF(cx + 0.22f * k, cy + 0.05f * k, cx + 0.62f * k, cy + 0.42f * k), 140f, 200f, false, p)
            }
            1 -> { // skills: open book with text lines
                val l = Path().apply { moveTo(cx, cy - 0.30f * k); quadTo(cx - 0.40f * k, cy - 0.62f * k, cx - 0.86f * k, cy - 0.46f * k); lineTo(cx - 0.86f * k, cy + 0.50f * k); quadTo(cx - 0.40f * k, cy + 0.34f * k, cx, cy + 0.66f * k) }
                val r = Path().apply { moveTo(cx, cy - 0.30f * k); quadTo(cx + 0.40f * k, cy - 0.62f * k, cx + 0.86f * k, cy - 0.46f * k); lineTo(cx + 0.86f * k, cy + 0.50f * k); quadTo(cx + 0.40f * k, cy + 0.34f * k, cx, cy + 0.66f * k) }
                cv.drawPath(l, p); cv.drawPath(r, p); cv.drawLine(cx, cy - 0.30f * k, cx, cy + 0.66f * k, p)
                for (j in 0..1) { val yy = cy - 0.12f * k + j * 0.22f * k
                    cv.drawLine(cx - 0.62f * k, yy, cx - 0.22f * k, yy + 0.04f * k, p); cv.drawLine(cx + 0.22f * k, yy + 0.04f * k, cx + 0.62f * k, yy, p) }
            }
            2 -> { // character: mask
                val m = Path().apply { moveTo(cx - 0.66f * k, cy - 0.52f * k); quadTo(cx, cy - 0.78f * k, cx + 0.66f * k, cy - 0.52f * k); lineTo(cx + 0.60f * k, cy + 0.08f * k)
                    quadTo(cx + 0.44f * k, cy + 0.72f * k, cx, cy + 0.80f * k); quadTo(cx - 0.44f * k, cy + 0.72f * k, cx - 0.60f * k, cy + 0.08f * k); close() }
                cv.drawPath(m, p)
                cv.drawArc(RectF(cx - 0.46f * k, cy - 0.34f * k, cx - 0.10f * k, cy - 0.04f * k), 195f, 150f, false, p)
                cv.drawArc(RectF(cx + 0.10f * k, cy - 0.34f * k, cx + 0.46f * k, cy - 0.04f * k), 195f, 150f, false, p)
                cv.drawArc(RectF(cx - 0.30f * k, cy + 0.02f * k, cx + 0.30f * k, cy + 0.46f * k), 25f, 130f, false, p)
            }
            else -> { // setting: gear
                val g = Path()
                for (i in 0 until 8) {
                    val a0 = i * 45.0
                    val pts = listOf(a0 - 14 to 0.60f, a0 - 8 to 0.80f, a0 + 8 to 0.80f, a0 + 14 to 0.60f)
                    for ((j, pr) in pts.withIndex()) {
                        val ang = Math.toRadians(pr.first); val rr = pr.second * k
                        val x = cx + (cos(ang) * rr).toFloat(); val y = cy + (sin(ang) * rr).toFloat()
                        if (i == 0 && j == 0) g.moveTo(x, y) else g.lineTo(x, y)
                    }
                }
                g.close(); cv.drawPath(g, p); cv.drawCircle(cx, cy, k * 0.26f, p)
            }
        }
        // label: shrunk if needed so it always stays inside the tab, clear of the thick right bar
        val textX = ix + s + h * 0.23f
        val avail = w - textX - h * 0.8f
        p.style = Paint.Style.FILL; p.color = Ui.TEXT; p.typeface = Typeface.create(Ui.MONO, Typeface.BOLD); p.textSize = h * 0.26f; p.letterSpacing = 0.1f
        val tw = p.measureText(label)
        if (tw > avail) p.textSize *= avail / tw
        cv.drawText(label, textX, h / 2f + p.textSize * 0.35f, p)
        p.letterSpacing = 0f
    }
}

/** Mic icon for the orb panel, drawn like the reference: filled capsule, thick holder arc, stem and base.
 *  off = true (Jarvis is off) adds a red slash with a dark gap, like the second icon. Display only, no tap. */
class MicGlyph(c: Context) : View(c) {
    var off: Boolean = false
        set(v) { if (field != v) { field = v; invalidate() } }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Ui.CYAN }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Ui.CYAN }
    private val gap = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.rgb(8, 20, 33) }
    private val slash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.rgb(255, 90, 96) }
    override fun onDraw(cv: Canvas) {
        // the icon is drawn on a 24 x 24 grid, scaled to the view and centred
        val k = min(width, height) / 24f
        cv.save()
        cv.translate((width - 24f * k) / 2f, (height - 24f * k) / 2f)
        cv.scale(k, k)
        cv.drawRoundRect(RectF(8f, 0f, 16f, 16f), 4f, 4f, fill)            // capsule
        ink.strokeWidth = 2.2f
        cv.drawArc(RectF(5.5f, 4.8f, 18.5f, 17.8f), 0f, 180f, false, ink)  // holder arc
        ink.strokeWidth = 1.7f
        cv.drawLine(12f, 17.8f, 12f, 21.6f, ink)                           // stem
        ink.strokeWidth = 1.9f
        cv.drawLine(7.5f, 22.8f, 16.5f, 22.8f, ink)                        // base
        if (off) {
            gap.strokeWidth = 5f; cv.drawLine(3f, 21f, 21f, 3f, gap)       // dark gap, like the reference
            slash.strokeWidth = 2.2f; cv.drawLine(3f, 21f, 21f, 3f, slash)
        }
        cv.restore()
    }
}

/** Small logo mark. */
class LogoView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = min(cx, cy) * 0.85f
        p.style = Paint.Style.FILL; p.color = Ui.tint(Ui.CYAN, 50); cv.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Ui.CYAN; cv.drawCircle(cx, cy, r * 0.8f, p)
        p.style = Paint.Style.FILL; cv.drawCircle(cx, cy, r * 0.28f, p)
    }
}

