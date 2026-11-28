package com.kashif.jarvis

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.*

private const val RAD = 57.29578f

/**
 * Earth texture: real-looking land and ocean on an equirectangular map (0.5 degree cells),
 * built once from simplified continent outlines plus soft clouds.
 */
private object Earth {
    const val W = 720
    const val H = 360

    private val POLYS: List<FloatArray> = listOf(
        intArrayOf(-168,66,-156,71,-140,70,-128,70,-115,68,-95,68,-85,69,-80,63,-94,59,-92,56,-82,55,-78,60,-77,62,-70,60,-64,60,-60,55,-56,52,-66,45,-70,42,-76,38,-76,35,-81,31,-80,26,-82,27,-84,30,-89,30,-94,29,-97,26,-97,21,-95,18,-91,19,-90,21,-87,21,-88,16,-84,15,-83,10,-79,9,-77,8,-80,7,-84,9,-88,13,-92,15,-97,16,-105,20,-110,23,-115,30,-117,33,-121,35,-124,40,-124,47,-127,50,-131,55,-138,59,-146,61,-152,59,-158,57,-164,55,-158,58,-165,61,-165,64),
        intArrayOf(-73,78,-60,82,-30,83,-20,80,-20,70,-30,68,-42,60,-50,63,-54,68,-58,76),
        intArrayOf(-80,73,-65,70,-62,66,-72,64,-80,70),
        intArrayOf(-80,10,-72,12,-62,11,-52,5,-50,0,-35,-5,-39,-14,-41,-22,-48,-26,-53,-34,-58,-38,-65,-41,-68,-50,-70,-55,-75,-50,-73,-40,-71,-30,-70,-18,-76,-14,-81,-5,-80,0,-78,8),
        intArrayOf(-9,37,-9,43,-2,44,-1,46,-4,48,2,51,5,53,8,54,9,57,11,55,14,54,19,55,22,58,24,60,22,62,25,65,22,66,17,62,19,60,16,57,12,56,8,58,5,60,10,64,15,68,20,70,28,71,40,67,44,68,60,69,70,73,80,72,90,76,104,78,112,74,130,72,140,72,160,70,180,69,180,65,178,63,170,60,163,60,156,51,160,54,156,57,143,59,136,54,141,50,140,44,132,43,129,40,127,38,129,35,126,35,126,38,121,40,118,38,122,37,120,32,122,30,118,24,110,21,108,21,106,18,109,12,105,9,100,13,100,8,104,1,101,3,98,8,98,15,94,17,92,22,88,22,80,15,77,8,73,17,72,21,68,24,62,25,57,26,51,28,48,30,50,26,56,25,58,23,59,20,52,16,43,13,39,20,35,28,34,31,35,36,28,37,26,40,23,40,22,37,20,40,19,42,13,45,12,44,16,41,18,40,16,38,12,42,9,44,3,43,0,39,-2,37,-6,36,-9,37),
        intArrayOf(-17,21,-17,15,-16,11,-12,7,-8,4,-2,5,4,6,9,4,9,1,12,-5,13,-12,12,-17,15,-27,18,-34,20,-35,26,-34,32,-29,35,-24,40,-16,40,-10,39,-5,42,0,51,11,44,11,43,13,39,20,35,28,32,31,25,32,20,31,10,34,11,37,3,37,-2,35,-6,36,-10,30,-13,27),
        intArrayOf(114,-22,114,-34,118,-35,124,-33,131,-31,137,-35,140,-38,147,-39,150,-37,153,-28,153,-25,146,-19,142,-11,141,-17,136,-15,137,-12,131,-11,129,-15,122,-18),
        intArrayOf(172,-35,178,-38,175,-41,172,-41,168,-46,167,-45,172,-40),
        intArrayOf(-5,50,1,51,2,53,-2,56,-2,58,-5,58,-6,56,-5,55,-3,54,-5,52),
        intArrayOf(-10,52,-6,52,-6,55,-10,54),
        intArrayOf(-24,65,-14,66,-14,64,-22,63),
        intArrayOf(130,31,135,34,141,38,142,45,141,43,140,40,136,37,131,34),
        intArrayOf(95,5,106,-6,102,-4,96,2),
        intArrayOf(109,1,117,7,119,1,116,-4,110,-3),
        intArrayOf(105,-6,114,-7,114,-8,106,-7),
        intArrayOf(131,-1,141,-3,150,-10,143,-9,138,-8,132,-4),
        intArrayOf(120,18,122,18,125,9,122,7,120,14),
        intArrayOf(44,-25,47,-25,50,-15,49,-12,44,-17),
        intArrayOf(-180,-75,180,-75,180,-90,-180,-90)
    ).map { arr -> FloatArray(arr.size) { arr[it].toFloat() } }

    val tex: IntArray = build()

    private fun hash(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xffff) / 65535f
    }

    private fun mixC(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt(),
            (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt(),
            (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        )
    }

    private fun ocean(lat: Float, n: Float): Int {
        val warm = 0.5f + 0.5f * cos(lat * 0.017453f)
        val base = mixC(Color.rgb(12, 62, 140), Color.rgb(24, 98, 176), warm)
        return mixC(base, Color.rgb(6, 30, 92), n * 0.35f)
    }

    private fun land(lat: Float, col: Int, row: Int): Int {
        val n = hash(col / 9, row / 9)
        val jit = hash(col, row) - 0.5f
        var c = mixC(Color.rgb(60, 110, 46), Color.rgb(102, 132, 62), n)
        c = mixC(c, Color.rgb(136, 108, 72), ((n - 0.42f) * 2.6f).coerceIn(0f, 1f))
        val a = abs(lat)
        c = mixC(c, Color.rgb(120, 118, 100), (a - 52f) / 14f)
        c = mixC(c, Color.rgb(236, 242, 246), (a - 68f) / 6f)
        return if (jit >= 0f) mixC(c, Color.WHITE, jit * 0.25f) else mixC(c, Color.BLACK, -jit * 0.25f)
    }

    private fun build(): IntArray {
        val t = IntArray(W * H)
        for (row in 0 until H) {
            val lat = 90f - (row + 0.5f) / 2f
            for (col in 0 until W) {
                t[row * W + col] = ocean(lat, hash(col / 6 + 100, row / 6 + 100))
            }
        }
        val xs = FloatArray(128)
        for (poly in POLYS) {
            val n = poly.size / 2
            for (row in 0 until H) {
                val lat = 90f - (row + 0.5f) / 2f
                var cnt = 0
                for (i in 0 until n) {
                    val j = (i + 1) % n
                    val lo0 = poly[2 * i]; val la0 = poly[2 * i + 1]
                    val lo1 = poly[2 * j]; val la1 = poly[2 * j + 1]
                    if ((la0 <= lat && la1 > lat) || (la1 <= lat && la0 > lat)) {
                        if (cnt < xs.size) {
                            xs[cnt] = lo0 + (lat - la0) * (lo1 - lo0) / (la1 - la0)
                            cnt++
                        }
                    }
                }
                java.util.Arrays.sort(xs, 0, cnt)
                var k = 0
                while (k + 1 < cnt) {
                    val c0 = ceil((xs[k] + 180f) * 2f - 0.5f).toInt().coerceIn(0, W)
                    val c1 = floor((xs[k + 1] + 180f) * 2f - 0.5f).toInt().coerceIn(-1, W - 1)
                    for (c in c0..c1) t[row * W + c] = land(lat, c, row)
                    k += 2
                }
            }
        }
        // soft clouds, blended in white
        val rnd = java.util.Random(21)
        for (q in 0 until 70) {
            val cLat = asin(rnd.nextFloat() * 1.8f - 0.9f) * RAD
            val cLon = rnd.nextFloat() * 360f - 180f
            val rad = 3f + rnd.nextFloat() * 8f
            val strength = 0.35f + rnd.nextFloat() * 0.45f
            val rowC = ((90f - cLat) * 2f).toInt()
            val colC = ((cLon + 180f) * 2f).toInt()
            val rr = (rad * 2f).toInt()
            val cosL = max(0.3f, cos(cLat / RAD))
            val rLon = (rad / cosL * 2f).toInt()
            for (dr in -rr..rr) {
                val row = rowC + dr
                if (row < 0 || row >= H) continue
                val dLat = dr / 2f
                for (dc in -rLon..rLon) {
                    val col = Math.floorMod(colC + dc, W)
                    val dLon = (dc / 2f) * cosL
                    val d = sqrt(dLat * dLat + dLon * dLon) / rad
                    if (d >= 1f) continue
                    val a = strength * (1f - d) * (1f - d)
                    t[row * W + col] = mixC(t[row * W + col], Color.WHITE, a)
                }
            }
        }
        return t
    }
}

/** Country names with a rough centre point (latitude, longitude). */
private val COUNTRIES = listOf<Triple<String, Float, Float>>(
    Triple("United States", 39.8f, -98.6f), Triple("Canada", 56.1f, -106.3f), Triple("Mexico", 23.6f, -102.5f),
    Triple("Cuba", 21.5f, -77.8f), Triple("Greenland", 72.0f, -40.0f), Triple("Iceland", 64.9f, -19.0f),
    Triple("Brazil", -14.2f, -51.9f), Triple("Argentina", -38.4f, -63.6f), Triple("Chile", -35.7f, -71.5f),
    Triple("Peru", -9.2f, -75.0f), Triple("Colombia", 4.6f, -74.1f), Triple("Venezuela", 6.4f, -66.6f),
    Triple("Bolivia", -16.3f, -63.6f), Triple("Paraguay", -23.4f, -58.4f), Triple("Ecuador", -1.8f, -78.2f),
    Triple("United Kingdom", 55.4f, -3.4f), Triple("Ireland", 53.4f, -8.2f), Triple("France", 46.2f, 2.2f),
    Triple("Spain", 40.5f, -3.7f), Triple("Portugal", 39.4f, -8.2f), Triple("Germany", 51.2f, 10.5f),
    Triple("Italy", 41.9f, 12.6f), Triple("Norway", 60.5f, 8.5f), Triple("Sweden", 60.1f, 18.6f),
    Triple("Finland", 61.9f, 25.7f), Triple("Poland", 51.9f, 19.1f), Triple("Ukraine", 48.4f, 31.2f),
    Triple("Greece", 39.1f, 21.8f), Triple("Turkey", 38.9f, 35.2f), Triple("Russia", 61.5f, 105.3f),
    Triple("Kazakhstan", 48.0f, 66.9f), Triple("Mongolia", 46.9f, 103.8f), Triple("China", 35.9f, 104.2f),
    Triple("Japan", 36.2f, 138.3f), Triple("South Korea", 35.9f, 127.8f), Triple("Saudi Arabia", 23.9f, 45.1f),
    Triple("UAE", 23.4f, 53.8f), Triple("Israel", 31.0f, 34.9f), Triple("Iran", 32.4f, 53.7f),
    Triple("Iraq", 33.2f, 43.7f), Triple("Egypt", 26.8f, 30.8f), Triple("Libya", 26.3f, 17.2f),
    Triple("Algeria", 28.0f, 1.7f), Triple("Morocco", 31.8f, -7.1f), Triple("Nigeria", 9.1f, 8.7f),
    Triple("Ethiopia", 9.1f, 40.5f), Triple("Kenya", 0.0f, 37.9f), Triple("Tanzania", -6.4f, 34.9f),
    Triple("South Africa", -30.6f, 22.9f), Triple("Angola", -11.2f, 17.9f), Triple("DR Congo", -4.0f, 21.8f),
    Triple("Madagascar", -18.8f, 46.9f), Triple("Pakistan", 30.4f, 69.3f), Triple("Afghanistan", 33.9f, 67.7f),
    Triple("India", 20.6f, 78.9f), Triple("Nepal", 28.4f, 84.1f), Triple("Bangladesh", 23.7f, 90.4f),
    Triple("Sri Lanka", 7.9f, 80.8f), Triple("Myanmar", 21.9f, 95.9f), Triple("Thailand", 15.9f, 100.9f),
    Triple("Vietnam", 14.1f, 108.3f), Triple("Malaysia", 4.2f, 101.9f), Triple("Indonesia", -0.8f, 113.9f),
    Triple("Philippines", 12.9f, 121.8f), Triple("Papua New Guinea", -6.3f, 143.9f), Triple("Australia", -25.3f, 133.8f),
    Triple("New Zealand", -40.9f, 174.9f), Triple("Antarctica", -80.0f, 0.0f)
)

/**
 * Globe for the "your world" panel. Draws the Earth texture on a sphere, with a bright blue
 * atmosphere rim. Drag with a finger to spin it; it keeps turning slowly on its own.
 * labels = true (full page): country names are drawn on the globe.
 * A tap (no drag) calls onTap with the screen position.
 */
class GlobeView(c: Context, private val labels: Boolean) : View(c) {
    var onTap: ((Float, Float) -> Unit)? = null

    private val dp = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val used = ArrayList<RectF>()

    private val tilt = 0.3f
    private val ct = cos(tilt)
    private val st = sin(tilt)
    private val step = if (labels) 2f else 1f   // bitmap pixel size on screen

    private var angle = 0f          // rotation, radians
    private var vel = 0f            // rotation speed, radians per millisecond
    private var dragging = false
    private var lastX = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var lastMoveT = 0L
    private var lastT = 0L
    private val autoVel = (2.0 * PI / 30000.0).toFloat()

    private var cx = 0f
    private var cy = 0f
    private var r = 0f

    private var built = false
    private var hb = 0
    private var dSize = 0
    private var ox = 0f
    private var oy = 0f
    private var bmp: Bitmap? = null
    private var out = IntArray(0)
    private var pIdx = IntArray(0)
    private var pRow = IntArray(0)
    private var pCol = IntArray(0)
    private var pCount = 0

    private var sx = 0f
    private var sy = 0f
    private var sz = 0f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        cx = w / 2f
        cy = h / 2f
        r = min(w, h) * (if (labels) 0.46f else 0.44f)
        built = false
        super.onSizeChanged(w, h, ow, oh)
    }

    /** Screen position (sx, sy) and depth (sz, positive = facing us) of a lon/lat point. */
    private fun project(lonDeg: Float, latDeg: Float) {
        val la = latDeg / RAD
        val lo = lonDeg / RAD + angle
        val cl = cos(la)
        val x3 = cl * sin(lo)
        val y3 = sin(la) * ct - cl * cos(lo) * st
        val z3 = sin(la) * st + cl * cos(lo) * ct
        sx = cx + r * x3
        sy = cy - r * y3
        sz = z3
    }

    /** For each screen pixel inside the disk, remember its texture row and (unrotated) longitude column. */
    private fun buildPixels() {
        hb = ceil(r / step).toInt() + 1
        dSize = 2 * hb
        ox = cx - hb * step
        oy = cy - hb * step
        bmp = Bitmap.createBitmap(dSize, dSize, Bitmap.Config.ARGB_8888)
        out = IntArray(dSize * dSize)
        val n = dSize * dSize
        pIdx = IntArray(n)
        pRow = IntArray(n)
        pCol = IntArray(n)
        pCount = 0
        for (j in 0 until dSize) {
            for (i in 0 until dSize) {
                val x = step * ((i + 0.5f) - hb) / r
                val y = step * (hb - (j + 0.5f)) / r
                val rr = x * x + y * y
                if (rr > 1f) continue
                val z = sqrt(1f - rr)
                val py0 = (y * ct + z * st).coerceIn(-1f, 1f)
                val pz0 = -y * st + z * ct
                val lat = asin(py0) * RAD
                val lo = atan2(x, pz0) * RAD
                pIdx[pCount] = j * dSize + i
                pRow[pCount] = ((90f - lat) * 2f).toInt().coerceIn(0, Earth.H - 1)
                pCol[pCount] = floor((lo + 180f) * 2f).toInt()
                pCount++
            }
        }
        built = true
    }

    private fun renderGlobe() {
        val b = bmp ?: return
        val shift = Math.round(angle * RAD * 2f)
        val tex = Earth.tex
        for (k in 0 until pCount) {
            var c = (pCol[k] - shift) % Earth.W
            if (c < 0) c += Earth.W
            out[pIdx[k]] = tex[pRow[k] * Earth.W + c]
        }
        b.setPixels(out, 0, dSize, 0, 0, dSize, dSize)
    }

    private fun drawLabels(cv: Canvas) {
        used.clear()
        val fs = 11f * dp
        tp.textSize = fs
        for ((name, la, lon) in COUNTRIES) {
            project(lon, la)
            if (sz < 0.18f) continue
            val a = ((sz - 0.18f) / 0.5f).coerceIn(0.25f, 1f)
            dot.color = Ui.tint(Ui.CYAN, (255 * a).toInt())
            cv.drawCircle(sx, sy, 2.2f * dp, dot)
            val w = tp.measureText(name)
            val rect = RectF(sx - w / 2 - 3 * dp, sy - fs - 3 * dp, sx + w / 2 + 3 * dp, sy + 3 * dp)
            var clash = false
            for (u in used) {
                if (RectF.intersects(u, rect)) { clash = true; break }
            }
            if (clash) continue
            used.add(rect)
            tp.color = Color.argb((255 * a).toInt(), 240, 248, 252)
            tp.setShadowLayer(4 * dp, 0f, 0f, Color.argb(220, 2, 10, 20))
            cv.drawText(name, sx, sy - 4 * dp, tp)
        }
    }

    /** Name of the country whose label is under (x, y), or null. */
    fun countryAt(x: Float, y: Float): String? {
        var best: String? = null
        var bestD = 40f * dp
        for ((name, la, lon) in COUNTRIES) {
            project(lon, la)
            if (sz < 0.2f) continue
            val dx = sx - x
            val dy = sy - y
            val d = sqrt(dx * dx + dy * dy)
            if (d < bestD) { bestD = d; best = name }
        }
        return best
    }

    override fun onDraw(cv: Canvas) {
        if (r <= 1f) return
        val now = System.currentTimeMillis()
        val dt = if (lastT == 0L) 16f else min(64f, (now - lastT).toFloat())
        lastT = now
        if (!dragging) {
            vel += (autoVel - vel) * (1f - exp(-dt / 700f))
            angle += vel * dt
        }
        if (!built) buildPixels()

        // atmosphere glow just outside the rim
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.16f,
            intArrayOf(Color.argb(0, 90, 200, 255), Color.argb(215, 90, 200, 255), Color.argb(0, 90, 200, 255)),
            floatArrayOf(0.86f, 0.975f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.16f, p)
        p.shader = null

        renderGlobe()
        val b = bmp
        if (b != null) cv.drawBitmap(b, null, RectF(ox, oy, ox + dSize * step, oy + dSize * step), bmpPaint)

        // darker toward the edge so the sphere curves away
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(150, 2, 12, 34)), floatArrayOf(0.62f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // bright rim
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * dp; p.color = Color.argb(230, 150, 225, 255)
        cv.drawCircle(cx, cy, r, p)

        if (labels) drawLabels(cv)
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                moved = false
                lastX = e.x; downX = e.x; downY = e.y
                lastMoveT = System.currentTimeMillis()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val now = System.currentTimeMillis()
                val d = (e.x - lastX) * 0.009f
                lastX = e.x
                angle += d
                vel = (d / max(1L, now - lastMoveT).toFloat()).coerceIn(-0.0015f, 0.0015f)
                lastMoveT = now
                if (abs(e.x - downX) + abs(e.y - downY) > 16f * dp) moved = true
                return true
            }
            MotionEvent.ACTION_UP -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (!moved) onTap?.invoke(e.x, e.y)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}

/** Opens Google Maps (or any maps app) on the tapped country. */
private fun openMap(ctx: Context, name: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(name))))
    } catch (e: Exception) {
        Toast.makeText(ctx, "Map app nahi mila", Toast.LENGTH_SHORT).show()
    }
}

/** Full-screen page with the big running globe, country names and tap-to-map. */
fun openWorldPage(ctx: Context) {
    val dlg = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    val root = FrameLayout(ctx)
    root.setBackgroundColor(Color.rgb(3, 8, 14))
    val globe = GlobeView(ctx, true)
    globe.onTap = { x, y -> globe.countryAt(x, y)?.let { openMap(ctx, it) } }
    root.addView(globe, FrameLayout.LayoutParams(-1, -1))
    val title = TextView(ctx).apply {
        text = "TAP A COUNTRY"
        textSize = 10f
        typeface = Ui.MONO
        letterSpacing = 0.2f
        setTextColor(Ui.CYAN)
    }
    root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
        leftMargin = Ui.dp(ctx, 20); topMargin = Ui.dp(ctx, 44)
    })
    val close = TextView(ctx).apply {
        text = "✕"
        textSize = 18f
        setTextColor(Ui.TEXT)
        setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8))
        setOnClickListener { dlg.dismiss() }
    }
    root.addView(close, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
        topMargin = Ui.dp(ctx, 36); rightMargin = Ui.dp(ctx, 12)
    })
    dlg.setContentView(root)
    dlg.show()
}
