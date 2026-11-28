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

    // hologram: one soft silhouette per gender, built once and then moved/scaled each frame
    private val unitFig = Path()
    private val drawFig = Path()
    private val wisp = Path()
    private val figMat = Matrix()
    private var figMale = false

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
        buildUnit(false)
    }

    /** Silhouette in unit space: head at top (y about -0.6), shoulders at bottom (y = 1). Parts are merged so the outline is clean. */
    private fun buildUnit(male: Boolean) {
        unitFig.reset()
        val parts = ArrayList<Path>()
        if (!male) {
            parts.add(Path().apply { addOval(RectF(-0.21f, -0.62f, 0.21f, -0.20f), Path.Direction.CW) })   // head
            parts.add(Path().apply {                                                                      // long hair
                moveTo(-0.30f, -0.42f)
                cubicTo(-0.36f, -0.82f, 0.36f, -0.82f, 0.30f, -0.42f)
                cubicTo(0.34f, -0.12f, 0.42f, 0.22f, 0.30f, 0.48f)
                lineTo(-0.30f, 0.48f)
                cubicTo(-0.42f, 0.22f, -0.34f, -0.12f, -0.30f, -0.42f)
                close()
            })
            parts.add(Path().apply { addRect(-0.09f, -0.24f, 0.09f, 0.06f, Path.Direction.CW) })           // neck
            parts.add(Path().apply {                                                                      // shoulders
                moveTo(-0.62f, 1.0f)
                cubicTo(-0.62f, 0.48f, -0.40f, 0.24f, -0.14f, 0.18f)
                lineTo(0.14f, 0.18f)
                cubicTo(0.40f, 0.24f, 0.62f, 0.48f, 0.62f, 1.0f)
                close()
            })
        } else {
            parts.add(Path().apply { addOval(RectF(-0.20f, -0.60f, 0.20f, -0.20f), Path.Direction.CW) })  // head
            parts.add(Path().apply {                                                                       // short hair cap
                moveTo(-0.22f, -0.42f)
                cubicTo(-0.24f, -0.74f, 0.24f, -0.74f, 0.22f, -0.42f)
                close()
            })
            parts.add(Path().apply { addRect(-0.11f, -0.24f, 0.11f, 0.08f, Path.Direction.CW) })          // thick neck
            parts.add(Path().apply {                                                                       // broad shoulders
                moveTo(-0.88f, 1.0f)
                cubicTo(-0.88f, 0.42f, -0.68f, 0.18f, -0.30f, 0.14f)
                lineTo(0.30f, 0.14f)
                cubicTo(0.68f, 0.18f, 0.88f, 0.42f, 0.88f, 1.0f)
                close()
            })
        }
        for (q in parts) unitFig.op(q, Path.Op.UNION)
        figMale = male
    }

    private fun rgba(c: Int, a: Float): Int = Color.argb(a.coerceIn(0f, 255f).toInt(), Color.red(c), Color.green(c), Color.blue(c))

    private fun mix(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    private fun drawFigure(cv: Canvas, w: Float, h: Float, t: Long, col: Int, dim: Float) {
        if (figMale != isMale) buildUnit(isMale)
        val s = min(w * 0.36f, h * 0.44f)
        val cx = w / 2f + sin(t / 2300f) * s * 0.015f
        val cy = h * 0.50f
        val breathe = (1f + 0.012f * sin(t / 1400f)) * (1f + smooth * 0.04f)
        val sc = s * breathe
        val u = max(0.8f, s / 150f)
        val base = if (isMale) Color.rgb(60, 230, 190) else Color.rgb(90, 200, 255)
        val tone = mix(base, col, 0.35f)

        // 1. soft halo behind the figure
        val haloY = cy - s * 0.15f
        glow.style = Paint.Style.FILL
        glow.shader = RadialGradient(cx, haloY, s * 1.25f,
            intArrayOf(rgba(tone, (70f + smooth * 80f) * dim), rgba(tone, 0f)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, haloY, s * 1.25f, glow)
        glow.shader = null

        // 2. silhouette body: translucent glowing fill
        figMat.reset()
        figMat.setScale(sc, sc)
        figMat.postTranslate(cx, cy)
        unitFig.transform(figMat, drawFig)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, cy - 0.8f * sc, 0f, cy + 1.0f * sc,
            intArrayOf(rgba(tone, (140f + smooth * 60f) * dim), rgba(base, 35f * dim)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(drawFig, p)
        p.shader = null

        // 3. neon edge: wide faint strokes, then a thin bright core line
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 24f * u; p.color = rgba(tone, 22f * dim); cv.drawPath(drawFig, p)
        p.strokeWidth = 12f * u; p.color = rgba(tone, 60f * dim); cv.drawPath(drawFig, p)
        p.strokeWidth = 4f * u; p.color = rgba(Color.rgb(200, 250, 255), (200f + smooth * 55f) * dim); cv.drawPath(drawFig, p)

        // 4. scan line sweeping down the figure
        val scanY = cy + (-0.85f + ((t / 2600f) % 1f) * 1.9f) * sc
        p.strokeWidth = 2f * u; p.color = rgba(tone, 150f * dim)
        cv.drawLine(cx - 0.95f * sc, scanY, cx + 0.95f * sc, scanY, p)

        // 5. flowing wisps drifting off both sides
        for (side in intArrayOf(-1, 1)) for (j in 0..2) {
            val wob = sin(t / 500.0 + j * 1.7 + side).toFloat() * 0.10f
            wisp.reset()
            wisp.moveTo(cx + side * 0.7f * sc, cy + (0.35f + j * 0.18f) * sc)
            wisp.cubicTo(cx + side * (1.0f + wob) * sc, cy + (0.0f + j * 0.1f) * sc,
                cx + side * (1.15f - wob) * sc, cy + (0.6f + j * 0.1f) * sc,
                cx + side * 0.95f * sc, cy + (1.1f + j * 0.05f) * sc)
            p.strokeWidth = 2.2f * u; p.color = rgba(tone, (110f + smooth * 80f) * dim)
            cv.drawPath(wisp, p)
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
