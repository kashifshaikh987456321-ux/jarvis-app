package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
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
    private val panelBg = PanelBg(Color.rgb(8, 20, 33), Color.rgb(40, 150, 160), 34f)
    private var sphere = true
    private var prefT = 0L
    private var isMale = false

    // hologram: soft body + wavy hair strands drawn in 3 translucent layers
    private val unitBody = Path()
    private val bodyDraw = Path()
    private val figMat = Matrix()
    private var figMale = false
    private val strandCount = 56
    private val strandSteps = 16
    private val strandPaths = Array(strandCount) { Path() }
    private val strandSeed = FloatArray(strandCount)
    private val strandAng = FloatArray(strandCount)
    private val strandLen = FloatArray(strandCount)
    private val strandX0 = FloatArray(strandCount)
    private val strandY0 = FloatArray(strandCount)
    private val strandAlpha = IntArray(strandCount)
    private val strandW = FloatArray(strandCount)
    private var strandsMale = false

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
        buildBody(false)
        buildStrands(false)
    }

    /** Soft body silhouette in unit space (head at top, shoulders at bottom). Parts are merged into one clean shape. */
    private fun buildBody(male: Boolean) {
        unitBody.reset()
        val parts = ArrayList<Path>()
        if (!male) {
            parts.add(Path().apply { addOval(RectF(-0.21f, -0.62f, 0.21f, -0.20f), Path.Direction.CW) })
            parts.add(Path().apply { addRect(-0.09f, -0.24f, 0.09f, 0.06f, Path.Direction.CW) })
            parts.add(Path().apply {
                moveTo(-0.62f, 1.0f)
                cubicTo(-0.62f, 0.48f, -0.40f, 0.24f, -0.14f, 0.18f)
                lineTo(0.14f, 0.18f)
                cubicTo(0.40f, 0.24f, 0.62f, 0.48f, 0.62f, 1.0f)
                close()
            })
        } else {
            parts.add(Path().apply { addOval(RectF(-0.20f, -0.60f, 0.20f, -0.20f), Path.Direction.CW) })
            parts.add(Path().apply { addRect(-0.11f, -0.24f, 0.11f, 0.08f, Path.Direction.CW) })
            parts.add(Path().apply {
                moveTo(-0.88f, 1.0f)
                cubicTo(-0.88f, 0.42f, -0.68f, 0.18f, -0.30f, 0.14f)
                lineTo(0.30f, 0.14f)
                cubicTo(0.68f, 0.18f, 0.88f, 0.42f, 0.88f, 1.0f)
                close()
            })
        }
        for (q in parts) unitBody.op(q, Path.Op.UNION)
        figMale = male
    }

    /** Hair strands: female = long hair falling past the shoulders, male = short cap plus shoulder wisps. */
    private fun buildStrands(male: Boolean) {
        val rnd = java.util.Random(if (male) 99L else 31L)
        for (k in 0 until strandCount) {
            strandSeed[k] = rnd.nextFloat() * 6.28f
            strandAlpha[k] = 35 + rnd.nextInt(95)
            strandW[k] = 0.9f + rnd.nextFloat() * 1.6f
            if (!male) {
                val a = (PI * (1.02 + rnd.nextDouble() * 0.96)).toFloat()
                strandX0[k] = cos(a) * 0.20f
                strandY0[k] = -0.42f + sin(a) * 0.20f
                strandAng[k] = cos(a)
                strandLen[k] = 0.80f + rnd.nextFloat() * 0.55f
            } else if (k % 3 != 0) {
                val a = (PI * (1.08 + rnd.nextDouble() * 0.84)).toFloat()
                strandX0[k] = cos(a) * 0.18f
                strandY0[k] = -0.44f + sin(a) * 0.18f
                strandAng[k] = cos(a)
                strandLen[k] = 0.16f + rnd.nextFloat() * 0.22f
            } else {
                val side = if (rnd.nextBoolean()) 1f else -1f
                strandX0[k] = side * (0.30f + rnd.nextFloat() * 0.45f)
                strandY0[k] = 0.18f + rnd.nextFloat() * 0.10f
                strandAng[k] = side
                strandLen[k] = 0.45f + rnd.nextFloat() * 0.45f
            }
        }
        strandsMale = male
    }

    /** One wavy strand: sways sideways, and the tip moves more than the root, like hair in air. */
    private fun buildStrandPath(k: Int, path: Path, ox: Float, oy: Float, sc: Float, t: Long, phase: Float) {
        path.reset()
        val sd = strandSeed[k]
        val len = strandLen[k]
        val dirX = strandAng[k]
        for (j in 0..strandSteps) {
            val u = j / strandSteps.toFloat()
            val x = strandX0[k] + dirX * 0.22f * u + sin(t / 420f + sd + phase + u * 4f) * (0.03f + smooth * 0.05f) * u
            val y = strandY0[k] + len * u + sin(t / 650f + phase * 1.3f + sd + x * 6f) * 0.012f * u
            val px = ox + x * sc
            val py = oy + y * sc
            if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
    }

    private fun rgba(c: Int, a: Float): Int = Color.argb(a.coerceIn(0f, 255f).toInt(), Color.red(c), Color.green(c), Color.blue(c))

    private fun mix(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    private fun drawFigure(cv: Canvas, w: Float, h: Float, t: Long, col: Int, dim: Float) {
        if (figMale != isMale) buildBody(isMale)
        if (strandsMale != isMale) buildStrands(isMale)
        val s = min(w * 0.36f, h * 0.44f)
        val cx = w / 2f + sin(t / 2300f) * s * 0.015f
        val cy = h * 0.50f
        val sc = s * (1f + 0.01f * sin(t / 1400f)) * (1f + smooth * 0.03f)
        val u = max(0.7f, s / 150f)
        val base = if (isMale) Color.rgb(60, 230, 190) else Color.rgb(90, 200, 255)
        val tone = mix(base, col, 0.35f)

        // 1. soft halo behind the figure
        val haloY = cy - s * 0.15f
        glow.style = Paint.Style.FILL
        glow.shader = RadialGradient(cx, haloY, s * 1.2f,
            intArrayOf(rgba(tone, (60f + smooth * 70f) * dim), rgba(tone, 0f)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, haloY, s * 1.2f, glow)
        glow.shader = null

        // 2. body: very translucent gradient, no hard outline
        figMat.reset()
        figMat.setScale(sc, sc)
        figMat.postTranslate(cx, cy)
        unitBody.transform(figMat, bodyDraw)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, cy - 0.7f * sc, 0f, cy + 1.0f * sc,
            intArrayOf(rgba(tone, (46f + smooth * 30f) * dim), rgba(base, 6f * dim)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(bodyDraw, p)
        p.shader = null

        // 3. wavy strands in 3 layers (back, middle, front), each with its own phase -> depth and motion
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        for (layer in 0..2) {
            val lsc = sc * (1.05f - layer * 0.035f)
            val lox = cx + (layer - 1) * 0.025f * s
            val loy = cy + (1 - layer) * 0.012f * s
            val la = if (layer == 1) 1f else 0.55f
            val phase = layer * 1.9f
            for (k in 0 until strandCount) {
                buildStrandPath(k, strandPaths[k], lox, loy, lsc, t, phase)
                p.strokeWidth = strandW[k] * u
                p.color = rgba(tone, strandAlpha[k] * la * dim)
                cv.drawPath(strandPaths[k], p)
            }
        }

        // 4. bright face highlight (where the eyes would be)
        val fx = cx + 0.06f * sc
        val fy = cy - 0.44f * sc
        glow.style = Paint.Style.FILL
        glow.shader = RadialGradient(fx, fy, 0.16f * sc,
            intArrayOf(rgba(Color.rgb(230, 250, 255), 170f * dim), rgba(tone, 0f)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx, fy, 0.16f * sc, glow)
        glow.shader = null

        // 5. faint scan line
        val scanY = cy + (-0.85f + ((t / 2600f) % 1f) * 1.9f) * sc
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * u
        p.color = rgba(tone, 70f * dim)
        cv.drawLine(cx - 0.9f * sc, scanY, cx + 0.9f * sc, scanY, p)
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
            sphere = sp?.getBoolean("orb_sphere", true) ?: true
            isMale = (sp?.getString("gender", "female") ?: "female") == "male"
        }
        // dark cut-corner panel so the glow shows up
        panelBg.setBounds(0, 0, width, height)
        panelBg.draw(cv)

        if (!sphere) drawFigure(cv, w, h, t, col, dim) else {
            val cx = w / 2; val cy = h * 0.44f
            val base = min(w, h) * 0.255f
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
        val tw = p.measureText(label)
        val pillW = tw + 60f; val pillH = 44f
        val px = (w - pillW) / 2f; val py = h - pillH - 16f
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 8, 26, 38)
        cv.drawRoundRect(RectF(px, py, px + pillW, py + pillH), pillH / 2, pillH / 2, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Ui.tint(col, (170 * dim).toInt())
        cv.drawRoundRect(RectF(px, py, px + pillW, py + pillH), pillH / 2, pillH / 2, p)
        p.style = Paint.Style.FILL; p.color = col; p.alpha = (255 * dim).toInt()
        cv.drawCircle(px + 22f, py + pillH / 2, 5f, p)
        p.color = Ui.TEXT; p.alpha = 255
        cv.drawText(label, px + 38f, py + pillH / 2 + 8f, p)
        postInvalidateOnAnimation()
    }
}
