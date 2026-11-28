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

/** Rounded panel (curved corners), a soft gradient and bright corner marks, like the reference. */
class PanelBg(private val fill: Int, private val stroke: Int, private val cut: Float, private val marks: Boolean = true) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = bounds
        val l = r.left + 2f; val t = r.top + 2f; val rr = r.right - 2f; val b = r.bottom - 2f
        val path = Path().apply { addRoundRect(RectF(l, t, rr, b), cut, cut, Path.Direction.CW) }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, t, 0f, b, Ui.tint(fill, 255), Color.argb(255, max(0, Color.red(fill) - 3), max(0, Color.green(fill) - 8), max(0, Color.blue(fill) - 10)), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Ui.tint(stroke, 150)
        c.drawPath(path, p)
        if (marks) {
            // soft bright arcs on two opposite rounded corners
            p.strokeWidth = 4f; p.color = stroke; p.strokeCap = Paint.Cap.ROUND
            val d = cut * 2
            c.drawArc(RectF(l, t, l + d, t + d), 180f, 90f, false, p)
            c.drawArc(RectF(rr - d, b - d, rr, b), 0f, 90f, false, p)
        }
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
            val ty = h / 2f + (i - 1.5f) * 9f
            val path = Path()
            path.moveTo(0f, y); path.lineTo(w * 0.28f, y); path.lineTo(w * 0.62f, ty); path.lineTo(w, ty)
            p.color = Ui.tint(colors[i], 50); p.strokeWidth = 9f; cv.drawPath(path, p)
            p.color = colors[i]; p.strokeWidth = 2.6f; cv.drawPath(path, p)
            dot.color = colors[i]
            cv.drawCircle(0f, y, 5f, dot); cv.drawCircle(w * 0.28f, y, 4f, dot); cv.drawCircle(w * 0.62f, ty, 4f, dot)
            // data flowing along the line: moving dashes + a glowing comet pulse
            val t = (System.currentTimeMillis() % 100000L) / 1000f
            val pm = PathMeasure(path, false); val len = pm.length
            p.pathEffect = DashPathEffect(floatArrayOf(7f, 15f), -t * 12f)
            p.color = Color.argb(200, 255, 255, 255); p.strokeWidth = 1.4f; cv.drawPath(path, p)
            p.pathEffect = null
            val pos = FloatArray(2)
            val ph = ((t * 0.16f + i * 0.23f) % 1f)
            for (k in 0..6) {
                val f = (ph - k * 0.012f).coerceAtLeast(0f)
                pm.getPosTan(len * f, pos, null)
                dot.color = Ui.tint(Color.WHITE, (230 - k * 32).coerceAtLeast(0))
                cv.drawCircle(pos[0], pos[1], (4.2f - k * 0.45f).coerceAtLeast(1f), dot)
            }
            pm.getPosTan(len * ph, pos, null)
            dot.color = Ui.tint(colors[i], 90); cv.drawCircle(pos[0], pos[1], 9f, dot)
        }
        dot.color = Ui.tint(Ui.CYAN, 60); cv.drawCircle(w, h / 2f, 13f, dot)
        dot.color = Ui.CYAN; cv.drawCircle(w, h / 2f, 6f, dot)
        postInvalidateOnAnimation()
    }
}

/** Menu node: cut-corner tag with a small drawn icon, name and a glowing end dot. kind: 0 memory, 1 skills, 2 character, 3 settings */
class NodeView(c: Context, private val label: String, private val color: Int, private val kind: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cut = h * 0.28f
        val path = Path().apply { addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), cut, cut, Path.Direction.CW) }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, w, 0f, Ui.tint(color, 120), Ui.tint(color, 30), Shader.TileMode.CLAMP)
        cv.drawPath(path, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Ui.tint(color, 40); cv.drawPath(path, p)
        p.strokeWidth = 2.4f; p.color = Ui.tint(color, 220); cv.drawPath(path, p)
        // icon box
        val s = h * 0.56f; val ix = h * 0.18f; val iy = (h - s) / 2f
        p.style = Paint.Style.FILL; p.color = Ui.tint(color, 55)
        cv.drawRoundRect(RectF(ix, iy, ix + s, iy + s), 12f, 12f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f; p.color = Ui.tint(color, 230)
        cv.drawRoundRect(RectF(ix, iy, ix + s, iy + s), 12f, 12f, p)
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
        p.style = Paint.Style.FILL; p.color = Ui.TEXT; p.typeface = Typeface.create(Ui.MONO, Typeface.BOLD); p.textSize = h * 0.29f; p.letterSpacing = 0.12f
        cv.drawText(label, ix + s + h * 0.2f, h / 2f + p.textSize * 0.35f, p)
        p.letterSpacing = 0f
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

/** Slowly turning dotted globe for the "your world" panel. */
class GlobeView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gx: FloatArray; private val gy: FloatArray; private val gz: FloatArray
    private val n: Int
    private val bufB: FloatArray; private val bufF: FloatArray
    init {
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val zs = ArrayList<Float>()
        var lat = -78
        while (lat <= 78) {
            val la = Math.toRadians(lat.toDouble())
            val step = max(3.0, 4.0 / cos(la))
            var lon = 0.0
            while (lon < 360.0) {
                val lo = Math.toRadians(lon)
                val land = sin(la * 3.1 + lo * 1.7) + sin(la * 5.3 - lo * 2.3 + 1.0) + 0.8 * sin(lo * 0.9 + la * 1.3 + 2.0)
                if (land > 0.35) {
                    xs.add((cos(la) * sin(lo)).toFloat()); ys.add((-sin(la)).toFloat()); zs.add((cos(la) * cos(lo)).toFloat())
                }
                lon += step
            }
            lat += 4
        }
        n = xs.size
        gx = xs.toFloatArray(); gy = ys.toFloatArray(); gz = zs.toFloatArray()
        bufB = FloatArray(n * 2); bufF = FloatArray(n * 2)
    }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2; val cy = h / 2; val r = min(w, h) * 0.46f
        val ang = (System.currentTimeMillis() % 40000L) / 40000f * 2f * PI.toFloat()
        val ca = cos(ang); val sa = sin(ang)
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.25f, intArrayOf(Ui.tint(Ui.CYAN, 55), Ui.tint(Ui.CYAN, 18), Color.TRANSPARENT), floatArrayOf(0.5f, 0.85f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.25f, p); p.shader = null
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.4f, r * 1.9f,
            intArrayOf(Color.rgb(70, 150, 235), Color.rgb(18, 52, 118), Color.rgb(4, 12, 30)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p); p.shader = null
        var nb = 0; var nf = 0
        for (i in 0 until n) {
            val x = gx[i] * ca + gz[i] * sa
            val z = -gx[i] * sa + gz[i] * ca
            if (z < -0.05f) continue
            val px = cx + x * r; val py = cy + gy[i] * r
            if (z < 0.45f) { bufB[nb++] = px; bufB[nb++] = py } else { bufF[nf++] = px; bufF[nf++] = py }
        }
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.color = Color.rgb(200, 240, 255)
        p.strokeWidth = 2f; p.alpha = 110; cv.drawPoints(bufB, 0, nb, p)
        p.strokeWidth = 2.6f; p.alpha = 220; cv.drawPoints(bufF, 0, nf, p)
        // glowing rim and a tilted orbit ring
        p.alpha = 255; p.strokeWidth = 3f; p.color = Ui.tint(Ui.CYAN, 170); cv.drawCircle(cx, cy, r, p)
        p.strokeWidth = 1.2f; p.color = Ui.tint(Ui.CYAN, 110)
        cv.save(); cv.rotate(-18f, cx, cy)
        cv.drawOval(RectF(cx - r * 1.3f, cy - r * 0.38f, cx + r * 1.3f, cy + r * 0.38f), p)
        cv.restore()
        postInvalidateOnAnimation()
    }
}
