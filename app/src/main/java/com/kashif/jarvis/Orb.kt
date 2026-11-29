package com.kashif.jarvis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.*

/** Live state shared with the orb: what Jarvis is doing and how loud the sound is (0..1). */
object Viz {
    @Volatile var state = "idle"      // idle, listening, thinking, speaking, asleep
    @Volatile var level = 0f
    @Volatile var stamp = 0L
    fun mic(rms: Double) { level = (rms / 5000.0).coerceIn(0.0, 1.0).toFloat(); stamp = System.currentTimeMillis() }
}

/** One hair strand of the hologram: root on the head, control point, tip, and how much it waves (unit space, head centred at y -0.38). */
private class HoloStrand(
    val seed: Float, val alpha: Int, val bright: Boolean,
    val rx: Float, val ry: Float,
    val kx: Float, val ky: Float,
    val tx: Float, val ty: Float,
    val wv: Float
)

class OrbView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val n = 4200
    private val amb = BooleanArray(n)
    private val buf4 = Array(4) { FloatArray(n * 2) }
    private val cnt4 = IntArray(4)
    private val ux = FloatArray(n); private val uy = FloatArray(n); private val uz = FloatArray(n)
    private val rf = FloatArray(n); private val ph = FloatArray(n)
    private var ang = 0f
    private var lastT = 0L
    private var smooth = 0f
    private var on = false
    private val panelBg = PanelBg(Color.rgb(8, 20, 33), Ui.CYAN, 34f, marks = false, glow = 11f, rounded = true)
    private var sphere = true
    private var prefT = 0L
    private var isMale = false

    // hologram: soft smoky figure (hair drawn small and stretched = blur), head, shoulders, dust
    private val hPath = Path()
    private val hairPath = Path()
    private val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var holoBmp: Bitmap? = null
    private var hairMale = false
    private var hairCache: List<HoloStrand> = emptyList()
    private val lightTone = Color.rgb(225, 252, 255)
    private val fTone = Color.rgb(80, 205, 225)
    private val mTone = Color.rgb(70, 225, 190)
    private val dust = FloatArray(70 * 5)   // x, y, radius, alpha, phase per particle

    fun setOn(v: Boolean) { on = v }

    init {
        val rnd = java.util.Random(7)
        for (i in 0 until n) {
            val y = 1 - 2 * (i + 0.5f) / n
            val r = sqrt(1 - y * y)
            val a = i * 2.39996f
            ux[i] = cos(a) * r; uy[i] = y; uz[i] = sin(a) * r
            val q = rnd.nextFloat()
            rf[i] = if (q < 0.74f) 0.94f + 0.06f * rnd.nextFloat() else if (q < 0.95f) 0.55f + 0.39f * rnd.nextFloat() else 0.2f + 0.35f * rnd.nextFloat()
            amb[i] = (abs(y) > 0.72f && rnd.nextFloat() < 0.5f) || rnd.nextFloat() < 0.012f
            ph[i] = rnd.nextFloat() * 6.28f
        }
        val dr = java.util.Random(5)
        for (i in 0 until 70) {
            dust[i * 5] = (dr.nextFloat() * 2f - 1f) * 1.1f
            dust[i * 5 + 1] = dr.nextFloat() * 1.9f - 0.8f
            dust[i * 5 + 2] = 0.5f + dr.nextFloat() * 1.1f
            dust[i * 5 + 3] = 40f + dr.nextFloat() * 110f
            dust[i * 5 + 4] = dr.nextFloat() * 6.28f
        }
        hairCache = buildStrands(false)
    }

    /** Hair strands: female = long hair falling from both sides of the head; male = short cap plus shoulder wisps. */
    private fun buildStrands(male: Boolean): List<HoloStrand> {
        val r = java.util.Random(if (male) 99L else 31L)
        val out = ArrayList<HoloStrand>()
        val count = if (male) 45 else 90
        for (k in 0 until count) {
            val seed = r.nextFloat() * 6.283f
            val alpha = 60 + r.nextInt(160)
            val bright = r.nextFloat() < 0.25f
            if (!male) {
                val phi = if (r.nextBoolean()) PI * (1.0 + r.nextDouble() * 0.25) else PI * (1.75 + r.nextDouble() * 0.25)
                val cs = cos(phi).toFloat(); val sn = sin(phi).toFloat()
                val side = if (cs < 0f) -1f else 1f
                out.add(HoloStrand(seed, alpha, bright,
                    cs * 0.22f, -0.38f + sn * 0.26f,
                    side * (0.36f + r.nextFloat() * 0.10f), -0.05f + sn * 0.05f,
                    side * (0.40f + r.nextFloat() * 0.34f), 0.30f + r.nextFloat() * 0.95f,
                    0.03f + r.nextFloat() * 0.05f))
            } else {
                val phi = PI * (1.10 + r.nextDouble() * 0.80)
                val cs = cos(phi).toFloat(); val sn = sin(phi).toFloat()
                out.add(HoloStrand(seed, alpha, bright,
                    cs * 0.20f, -0.38f + sn * 0.25f,
                    cs * 0.26f, -0.38f + sn * 0.24f,
                    cs * 0.24f, -0.38f + sn * 0.27f + 0.05f + r.nextFloat() * 0.04f,
                    0.03f + r.nextFloat() * 0.05f))
            }
        }
        if (male) {
            for (k in 0 until 10) {
                val side = if (k % 2 == 1) 1f else -1f
                out.add(HoloStrand(r.nextFloat() * 6.283f, 80 + r.nextInt(120), r.nextFloat() < 0.3f,
                    side * 0.18f, -0.26f,
                    side * 0.28f, -0.02f,
                    side * (0.5f + r.nextFloat() * 0.2f), 0.4f + r.nextFloat() * 0.45f,
                    0.04f))
            }
        }
        return out
    }

    /** One side (sg = -1 left, +1 right) of the shoulders, from the neck down to the bottom edge. */
    private fun sidePath(out: Path, sg: Float, male: Boolean, cx: Float, cy: Float, s: Float) {
        val bx = if (male) 0.68f else 0.80f
        out.reset()
        out.moveTo(cx + sg * 0.085f * s, cy - 0.22f * s)
        out.lineTo(cx + sg * 0.085f * s, cy + 0.02f * s)
        if (male) {
            out.cubicTo(cx + sg * 0.24f * s, cy + 0.09f * s, cx + sg * 0.46f * s, cy + 0.16f * s, cx + sg * 0.54f * s, cy + 0.46f * s)
            out.cubicTo(cx + sg * 0.60f * s, cy + 0.66f * s, cx + sg * 0.66f * s, cy + 0.88f * s, cx + sg * bx * s, cy + 1.25f * s)
        } else {
            out.cubicTo(cx + sg * 0.22f * s, cy + 0.10f * s, cx + sg * 0.42f * s, cy + 0.20f * s, cx + sg * 0.60f * s, cy + 0.52f * s)
            out.cubicTo(cx + sg * 0.70f * s, cy + 0.74f * s, cx + sg * 0.76f * s, cy + 0.90f * s, cx + sg * bx * s, cy + 1.25f * s)
        }
    }

    /** One strand as a wavy curve. full = also sway the root end (the animated strands), otherwise only the wave. */
    private fun strandPath(out: Path, st: HoloStrand, phase: Float, t: Long, full: Boolean, cx: Float, cy: Float, s: Float, sm: Float) {
        out.reset()
        for (j in 0..16) {
            val uu = j / 16f
            val a = (1f - uu) * (1f - uu); val b = 2f * (1f - uu) * uu; val c = uu * uu
            var x = a * st.rx + b * st.kx + c * st.tx
            var y = a * st.ry + b * st.ky + c * st.ty
            if (full) x += sin(t / 420.0 + st.seed + phase + uu * 3.2).toFloat() * (0.02f + sm * 0.03f) * uu
            x += sin(uu * 6.0 + st.seed + phase + t / 700.0).toFloat() * st.wv * uu
            if (full) y += sin(t / 650.0 + phase * 1.3f + st.seed + x * 5f).toFloat() * 0.01f * uu
            val px = cx + x * s; val py = cy + y * s
            if (j == 0) out.moveTo(px, py) else out.lineTo(px, py)
        }
    }

    private fun rgba(c: Int, a: Float): Int = Color.argb(a.coerceIn(0f, 255f).toInt(), Color.red(c), Color.green(c), Color.blue(c))

    private fun mix(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    /** Soft round glow: a radial gradient that fades to nothing. */
    private fun blob(cv: Canvas, x: Float, y: Float, r: Float, c: Int, a: Float) {
        glow.style = Paint.Style.FILL
        glow.shader = RadialGradient(x, y, r, intArrayOf(rgba(c, a), rgba(c, 0f)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, r, glow)
        glow.shader = null
    }

    private fun drawFigure(cv: Canvas, w: Float, h: Float, t: Long, dim: Float) {
        if (hairMale != isMale) { hairCache = buildStrands(isMale); hairMale = isMale }
        val male = isMale
        val tone = if (male) mTone else fTone
        val s = min(w * 0.36f, h * 0.44f)
        val cx = w / 2f
        val cy = h * 0.5f + 0.05f * s
        val u = max(0.7f, s / 150f)
        fun xx(v: Float) = cx + v * s
        fun yy(v: Float) = cy + v * s

        // 1. faint background grid
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = rgba(tone, 9f * dim)
        for (i in -7..7) cv.drawLine(xx(i * 0.2f), 0f, xx(i * 0.2f), h, p)
        for (j in -9..9) cv.drawLine(0f, yy(j * 0.2f), w, yy(j * 0.2f), p)

        // 2. soft haze instead of hard outlines
        blob(cv, cx, yy(-0.15f), 1.5f * s, tone, 34f * dim)
        val haze = arrayOf(
            floatArrayOf(-0.5f, 0.25f, 0.35f, 20f), floatArrayOf(0.5f, 0.25f, 0.35f, 20f),
            floatArrayOf(-0.6f, 0.7f, 0.3f, 12f), floatArrayOf(0.6f, 0.7f, 0.3f, 12f),
            floatArrayOf(0f, -0.62f, 0.4f, 14f))
        for (b in haze) blob(cv, xx(b[0]), yy(b[1]), b[2] * s, tone, b[3] * dim * (0.8f + smooth * 0.6f))

        // 3. shoulders: soft gradient that fades toward the bottom
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, yy(-0.2f), 0f, yy(1.25f),
            intArrayOf(rgba(tone, 40f * dim), rgba(tone, 14f * dim), rgba(tone, 0f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        for (sg in floatArrayOf(-1f, 1f)) {
            sidePath(hPath, sg, male, cx, cy, s)
            hPath.lineTo(xx(0f), yy(1.25f)); hPath.lineTo(xx(0f), yy(-0.22f)); hPath.close()
            cv.drawPath(hPath, p)
        }
        p.shader = null

        // 4. head: dark silhouette, no outline
        hPath.reset()
        hPath.addOval(RectF(xx(-0.21f), yy(-0.63f), xx(0.21f), yy(-0.13f)), Path.Direction.CW)
        glow.style = Paint.Style.FILL
        glow.shader = RadialGradient(xx(0.1f), yy(-0.4f), 0.3f * s,
            intArrayOf(Color.argb((200 * dim).toInt(), 10, 44, 56), Color.argb((40 * dim).toInt(), 8, 28, 38)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(hPath, glow)
        glow.shader = null

        // 5. bright glow on one side of the face, and a soft rim light down the right edge
        glow.shader = RadialGradient(xx(0.14f), yy(-0.42f), 0.24f * s,
            intArrayOf(rgba(lightTone, 170f * dim), rgba(tone, 70f * dim), rgba(tone, 0f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(xx(0.14f), yy(-0.42f), 0.24f * s, glow)
        glow.shader = null
        hPath.reset()
        hPath.addArc(RectF(xx(-0.21f), yy(-0.63f), xx(0.21f), yy(-0.13f)), -69f, 126f)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 7f * u; p.color = rgba(tone, 16f * dim); cv.drawPath(hPath, p)
        p.strokeWidth = 1.8f * u; p.color = rgba(lightTone, 70f * dim); cv.drawPath(hPath, p)

        // 6. hair: drawn at 1/4 size into a bitmap and stretched back up, which gives the soft smoky blur
        val bw = max(1, (w / 4f).toInt()); val bh = max(1, (h / 4f).toInt())
        val bmp = holoBmp?.takeIf { it.width == bw && it.height == bh }
            ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also { holoBmp = it }
        bmp.eraseColor(Color.TRANSPARENT)
        val oc = Canvas(bmp)
        oc.save(); oc.scale(0.25f, 0.25f)
        val passW = floatArrayOf(8f, 4.5f, 2.2f, 0.9f)
        val passA = floatArrayOf(0.045f, 0.09f, 0.2f, 0.6f)
        for (layer in arrayOf(floatArrayOf(0.5f, 0f), floatArrayOf(1f, 2.4f))) {
            val la = layer[0]; val phase = layer[1]
            for (st in hairCache) {
                strandPath(hairPath, st, phase, t, true, cx, cy, s, smooth)
                for (k in 0 until 4) {
                    hairPaint.color = rgba(if (st.bright && passW[k] < 3f) lightTone else tone, passA[k] * 255f * (st.alpha / 255f) * la * dim)
                    hairPaint.strokeWidth = passW[k] * u
                    oc.drawPath(hairPath, hairPaint)
                }
            }
        }
        oc.restore()
        bmpPaint.alpha = 242; cv.drawBitmap(bmp, null, RectF(0f, 0f, w, h), bmpPaint)
        bmpPaint.alpha = 89; cv.drawBitmap(bmp, null, RectF(0f, 0f, w, h), bmpPaint)

        // 7. sharp thin highlights on some strands, so the hair keeps detail
        for (st in hairCache) {
            if (!st.bright) continue
            strandPath(hairPath, st, 0f, t, false, cx, cy, s, smooth)
            hairPaint.color = rgba(lightTone, st.alpha * 0.35f * dim); hairPaint.strokeWidth = 0.8f * u
            cv.drawPath(hairPath, hairPaint)
        }

        // 8. chest sweep: soft bright swoosh across the upper chest
        val sweepY = floatArrayOf(0.55f, 0.70f)
        val sweepW = floatArrayOf(9f, 3.2f, 1f)
        val sweepA = floatArrayOf(0.05f, 0.13f, 0.45f)
        for (yy2 in sweepY) {
            hPath.reset()
            hPath.moveTo(xx(-0.78f), yy(yy2))
            hPath.quadTo(xx(0f), yy(yy2 + 0.2f + 0.02f * sin(t / 900.0).toFloat()), xx(0.78f), yy(yy2))
            p.style = Paint.Style.STROKE
            for (k in 0 until 3) {
                p.strokeWidth = sweepW[k] * u
                p.color = rgba(if (sweepW[k] < 2f) lightTone else tone, sweepA[k] * 255f * dim * (0.8f + smooth * 0.5f))
                cv.drawPath(hPath, p)
            }
        }

        // 9. dust particles drifting in the air
        p.style = Paint.Style.FILL
        for (i in 0 until 70) {
            val dph = dust[i * 5 + 4]
            val x = dust[i * 5] + sin(t / 3000.0 + dph).toFloat() * 0.03f
            val y = dust[i * 5 + 1] + sin(t / 2500.0 + dph).toFloat() * 0.04f
            p.color = rgba(tone, dust[i * 5 + 3] * dim)
            cv.drawCircle(xx(x), yy(y), dust[i * 5 + 2] * u, p)
        }
        p.style = Paint.Style.FILL
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = System.currentTimeMillis()
        val st = if (on) Viz.state else "off"
        var lv = Viz.level
        if (t - Viz.stamp > 400) lv = 0f
        when (st) {
            "speaking" -> lv = 0.35f + 0.3f * abs(sin(t / 130f)) * abs(sin(t / 310f))
            "thinking" -> lv = 0.18f + 0.1f * sin(t / 200f)
            "idle", "asleep", "off" -> lv = 0.04f * lv
        }
        val dt = if (lastT == 0L) 0.016f else ((t - lastT) / 1000f).coerceIn(0.001f, 0.05f)
        lastT = t
        smooth += (lv - smooth) * (1f - exp(-dt * 18f))
        val col = when (st) {
            "listening" -> Color.rgb(60, 255, 190)
            "speaking" -> Color.rgb(70, 200, 255)
            "thinking" -> Color.rgb(255, 190, 70)
            "idle" -> Color.rgb(50, 215, 215)
            else -> Color.rgb(110, 125, 135)
        }
        val dim = if (st == "off" || st == "asleep") 0.45f else 1f

        if (t - prefT > 1000) {
            prefT = t
            val sp = try { context.getSharedPreferences("jarvis", 0) } catch (e: Exception) { null }
            sphere = true
            isMale = (sp?.getString("gender", "female") ?: "female") == "male"
        }
        // dark cut-corner panel so the glow shows up
        panelBg.setBounds(0, 0, width, height)
        panelBg.draw(cv)

        if (!sphere) drawFigure(cv, w, h, t, dim) else {
            val cx = w * 0.486f; val cy = h * 0.5f
            val base = min(w, h) * 0.26f
            ang += (0.28f + smooth * 1.6f + (if (st == "thinking") 0.7f else 0f)) * dt
            val sc = (base / 125f).coerceIn(0.8f, 2.2f)

            // big soft glowing core (the volumetric light inside the sphere)
            val cr = base * (1.02f + smooth * 0.35f)
            val a1 = (255 * dim).toInt(); val a2 = (210 * dim * (0.7f + 0.3f * min(1f, smooth * 3f + 0.5f))).toInt()
            glow.shader = RadialGradient(cx, cy, cr, intArrayOf(Color.argb(a1, 225, 255, 255), Color.argb(a2, Color.red(col), Color.green(col), Color.blue(col)), Color.argb((70 * dim).toInt(), Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col))), floatArrayOf(0f, 0.28f, 0.75f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, cr, glow)

            // very fine particle shell: bright at the rim, dim at the back, a few amber sparks
            val ca = cos(ang); val sa = sin(ang)
            val tilt = 0.32f; val ct = cos(tilt); val st2 = sin(tilt)
            cnt4[0] = 0; cnt4[1] = 0; cnt4[2] = 0; cnt4[3] = 0
            for (i in 0 until n) {
                val jitter = 1f + smooth * 0.22f * sin(ph[i] + t / 140f)
                val rr = base * rf[i] * jitter
                val x0 = ux[i] * ca - uz[i] * sa
                val z0 = ux[i] * sa + uz[i] * ca
                val y1 = uy[i] * ct - z0 * st2
                val z1 = uy[i] * st2 + z0 * ct
                val b = if (amb[i]) 3 else if (z1 < -0.45f) 0 else if (abs(z1) < 0.45f) 2 else 1
                val k = cnt4[b]; buf4[b][k] = cx + x0 * rr; buf4[b][k + 1] = cy + y1 * rr; cnt4[b] = k + 2
            }
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            val pc = intArrayOf(mix(Color.rgb(30, 140, 155), col, 0.35f), mix(Color.rgb(90, 235, 220), col, 0.35f), Color.rgb(205, 255, 250), Color.rgb(255, 205, 70))
            val pw = floatArrayOf(1.3f * sc, 1.7f * sc, 2.1f * sc, 2.4f * sc)
            val pa = intArrayOf(95, 150, 255, 255)
            for (b in 0..3) { p.color = pc[b]; p.strokeWidth = pw[b]; p.alpha = (pa[b] * dim).toInt(); cv.drawPoints(buf4[b], 0, cnt4[b], p) }

            // one thin tilted orbit ring
            p.strokeWidth = 1.6f * sc
            cv.save()
            cv.rotate(20f + ang * 8f, cx, cy)
            p.color = col; p.alpha = (120 * dim).toInt()
            val rw = base * (1.38f + 0.08f * smooth); val rh = base * (0.46f + 0.10f * smooth)
            cv.drawOval(RectF(cx - rw, cy - rh, cx + rw, cy + rh), p)
            cv.restore()
        }

        // status pill with live dots
        val base2 = when (st) { "listening" -> "Listening"; "speaking" -> "Speaking"; "thinking" -> "Thinking"; "idle" -> "Say \"Hey Jarvis\""; "asleep" -> "Sleeping"; else -> "Offline" }
        val label = if (st == "listening" || st == "speaking" || st == "thinking") base2 + ".".repeat(1 + ((t / 400) % 3).toInt()) else base2
        p.textSize = 22f; p.typeface = Typeface.DEFAULT; p.textAlign = Paint.Align.LEFT
        // only while Jarvis is off: the OFFLINE pill sits in the TERMINATE spot (x 43, y 122 inside the panel, 54 x 20 dp)
        if (base2 == "Offline") {
            val dn = resources.displayMetrics.density
            val pillW = 60f * dn; val pillH = 20f * dn
            val px = 49f * dn; val py = 140f * dn
            p.style = Paint.Style.FILL; p.color = Color.argb(200, 8, 26, 38)
            cv.drawRoundRect(RectF(px, py, px + pillW, py + pillH), pillH / 2, pillH / 2, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * dn; p.color = Ui.tint(col, (170 * dim).toInt())
            cv.drawRoundRect(RectF(px, py, px + pillW, py + pillH), pillH / 2, pillH / 2, p)
            p.style = Paint.Style.FILL; p.color = col; p.alpha = (255 * dim).toInt()
            cv.drawCircle(px + 9f * dn, py + pillH / 2, 2.2f * dn, p)
            p.textSize = 9f * resources.displayMetrics.scaledDensity
            p.color = Ui.TEXT; p.alpha = 255
            cv.drawText(label, px + 17f * dn, py + pillH / 2 + p.textSize * 0.35f, p)
        }
        // glowing dot where the connector lines meet the panel (layout: x 271, y 163 on the screen)
        val dn2 = resources.displayMetrics.density
        val ex = 11f * dn2; val ey = 79f * dn2
        p.style = Paint.Style.FILL; p.alpha = 255
        p.color = Ui.tint(Ui.CYAN, 60); cv.drawCircle(ex, ey, 4.4f * dn2, p)
        p.color = Ui.CYAN; cv.drawCircle(ex, ey, 2f * dn2, p)
        postInvalidateOnAnimation()
    }
}
