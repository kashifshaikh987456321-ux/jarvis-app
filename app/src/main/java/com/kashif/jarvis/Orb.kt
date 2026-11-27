package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
    private val buf = Array(3) { FloatArray(n * 2) }
    private val cnt = IntArray(3)
    private var ang = 0f
    private var lastT = 0L
    private var smooth = 0f
    private var on = false
    private val panelBg = PanelBg(Color.rgb(8, 20, 33), Color.rgb(40, 150, 160), 34f)
    private var dots = 0
    private var sphere = true
    private var prefT = 0L
    private val fn = 2600
    private val fx = FloatArray(fn); private val fy = FloatArray(fn); private val fw = FloatArray(fn); private val fph = FloatArray(fn)
    private val fbuf = Array(3) { FloatArray(fn * 2) }
    private val fcnt = IntArray(3)

    /** Female hologram: head, long hair, neck, shoulders */
    private fun shapeFemale(x: Float, y: Float): Float {
        val hx = x / 0.29f; val hy = (y + 0.38f) / 0.35f; val head = hx * hx + hy * hy
        if (head <= 1f) return 0.82f + 0.18f * (1f - head)
        if (abs(x) < 0.10f && y > -0.08f && y < 0.28f) return 0.5f
        val gx = x / 0.42f; val gy = (y + 0.30f) / 0.52f; val hair = gx * gx + gy * gy
        if (hair <= 1f) return 0.28f + 0.22f * (1f - hair)
        if (y in 0.18f..0.64f && abs(x) in 0.13f..(0.40f - 0.12f * (y - 0.18f) / 0.46f)) return 0.30f
        val sx = x / 0.85f; val sy = (y - 1.0f) / 0.78f; val sh = sx * sx + sy * sy
        if (sh <= 1f && y > 0.2f) return 0.30f + 0.20f * (1f - sh)
        return -1f
    }
    /** Male hologram: wider jaw, broader shoulders, short hair, defined neck */
    private fun shapeMale(x: Float, y: Float): Float {
        // head — slightly wider/squarer jaw
        val hx = x / 0.32f; val hy = (y + 0.36f) / 0.33f; val head = hx * hx + hy * hy
        if (head <= 1f) return 0.82f + 0.18f * (1f - head)
        // neck — thicker
        if (abs(x) < 0.13f && y > -0.06f && y < 0.26f) return 0.55f
        // short hair — tight cap on top
        val ghx = x / 0.34f; val ghy = (y + 0.52f) / 0.22f; val shortHair = ghx * ghx + ghy * ghy
        if (shortHair <= 1f) return 0.35f + 0.20f * (1f - shortHair)
        // broad shoulders
        val sx = x / 1.05f; val sy = (y - 0.90f) / 0.65f; val sh = sx * sx + sy * sy
        if (sh <= 1f && y > 0.18f) return 0.30f + 0.20f * (1f - sh)
        // chest / torso
        if (y in 0.20f..0.75f && abs(x) in 0.0f..(0.52f - 0.10f * (y - 0.20f) / 0.55f)) return 0.28f
        return -1f
    }
    private fun shape(x: Float, y: Float): Float = if (isMale) shapeMale(x, y) else shapeFemale(x, y)
    fun setOn(v: Boolean) { on = v }
    private var isMale = false

    private var figureIsMale = false

    private fun buildFigureDots(male: Boolean) {
        val rnd = java.util.Random(if (male) 42 else 7)
        var k = 0
        while (k < fn) {
            val x = (rnd.nextFloat() * 2f - 1f) * 0.85f; val y = -0.85f + rnd.nextFloat() * 1.85f
            val wt = if (male) shapeMale(x, y) else shapeFemale(x, y)
            if (wt >= 0f && rnd.nextFloat() < 0.35f + 0.65f * wt) { fx[k] = x; fy[k] = y; fw[k] = wt; fph[k] = rnd.nextFloat() * 6.28f; k++ }
        }
        figureIsMale = male
    }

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
        buildFigureDots(false)
    }

    private fun mix(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    private fun drawFigure(cv: Canvas, w: Float, h: Float, t: Long, col: Int, dim: Float) {
        val s = min(w * 0.36f, h * 0.44f)
        val cx = w / 2f + sin(t / 2300f) * s * 0.015f
        val cy = h * 0.50f
        val breathe = 1f + 0.012f * sin(t / 1400f)
        // soft halo behind
        glow.shader = RadialGradient(cx, cy - s * 0.25f, s * 1.05f, Color.argb((95 * dim).toInt(), Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy - s * 0.25f, s * 1.05f, glow)
        val scanY = -0.9f + ((t / 2600f) % 1f) * 1.95f
        fcnt[0] = 0; fcnt[1] = 0; fcnt[2] = 0
        val amp = 0.007f * (1f + smooth * 4f)
        for (i in 0 until fn) {
            val ph = fph[i]
            val ox = sin(ph * 3f + t / 900f) * amp; val oy = cos(ph * 2f + t / 1100f) * amp
            val y = fy[i]
            var wd = fw[i] * (0.62f + 0.38f * sin(t / 350f + ph))
            if (abs(y - scanY) < 0.045f) wd += 0.5f
            wd += smooth * (if (fw[i] > 0.7f) 0.45f else 0.15f)
            val b = if (wd < 0.36f) 0 else if (wd < 0.72f) 1 else 2
            val k = fcnt[b]
            fbuf[b][k] = cx + (fx[i] + ox) * s * breathe; fbuf[b][k + 1] = cy + (y + oy) * s * breathe; fcnt[b] = k + 2
        }
        val sc = s / 150f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        val cols = if (isMale)
            intArrayOf(Color.rgb(0, 160, 120), mix(Color.rgb(40, 230, 180), col, 0.4f), Color.rgb(180, 255, 235))
        else
            intArrayOf(Color.rgb(25, 90, 200), mix(Color.rgb(60, 175, 255), col, 0.4f), Color.rgb(200, 245, 255))
        val ws = floatArrayOf(2.2f * sc, 3.0f * sc, 3.8f * sc); val al = intArrayOf(120, 195, 255)
        for (b in 0..2) { p.color = cols[b]; p.strokeWidth = ws[b].coerceAtLeast(1.8f); p.alpha = (al[b] * dim).toInt(); cv.drawPoints(fbuf[b], 0, fcnt[b], p) }
        // eyes (blink every ~4 s) and mouth that opens with the voice
        p.style = Paint.Style.FILL
        val blink = ((t / 1000f) % 4f) > 3.88f
        for (sx in intArrayOf(-1, 1)) {
            val ex = cx + sx * 0.11f * s; val ey = cy - 0.42f * s * breathe
            p.color = Color.argb((90 * dim).toInt(), 160, 235, 255); cv.drawCircle(ex, ey, 9f * sc, p)
            p.color = Color.argb((255 * dim).toInt(), 235, 252, 255)
            if (blink) cv.drawRect(ex - 6f * sc, ey - 1f * sc, ex + 6f * sc, ey + 1f * sc, p) else cv.drawCircle(ex, ey, 3.2f * sc, p)
        }
        val my = cy - 0.20f * s * breathe; val mo = (0.012f + smooth * 0.13f) * s
        p.color = Color.argb((230 * dim).toInt(), 220, 250, 255)
        cv.drawOval(RectF(cx - 0.07f * s, my - mo / 2f, cx + 0.07f * s, my + mo / 2f), p)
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
            val newMale = (sp?.getString("gender", "female") ?: "female") == "male"
            if (newMale != isMale) { isMale = newMale; buildFigureDots(newMale) }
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

        // status pill with live dots, like "Opening the voice channel..."
        val base2 = when (st) { "listening" -> "Listening"; "speaking" -> "Speaking"; "thinking" -> "Thinking"; "idle" -> "Say \"Hey Jarvis\""; "asleep" -> "Sleeping"; else -> "Offline" }
        val label = if (st == "listening" || st == "speaking" || st == "thinking") base2 + ".".repeat(1 + ((t / 400) % 3).toInt()) else base2
        p.textSize = 22f; p.typeface = Typeface.DEFAULT; p.textAlign = Paint.Align.LEFT
        val tw = p.measureText(label)
        val pw = tw + 60f; val ph = 44f
        val px = (w - pw) / 2f; val py = h - ph - 16f
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 8, 26, 38)
        cv.drawRoundRect(RectF(px, py, px + pw, py + ph), ph / 2, ph / 2, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Ui.tint(col, (170 * dim).toInt())
        cv.drawRoundRect(RectF(px, py, px + pw, py + ph), ph / 2, ph / 2, p)
        p.style = Paint.Style.FILL; p.color = col; p.alpha = (255 * dim).toInt()
        cv.drawCircle(px + 22f, py + ph / 2, 5f, p)
        p.color = Ui.TEXT; p.alpha = 255
        cv.drawText(label, px + 38f, py + ph / 2 + 8f, p)
        postInvalidateOnAnimation()
    }
}
