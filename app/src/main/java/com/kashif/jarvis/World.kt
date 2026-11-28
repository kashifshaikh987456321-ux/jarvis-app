package com.kashif.jarvis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

private const val RAD = 57.29578f

/**
 * Earth texture (equirectangular): smooth natural land, deserts, ice, deep ocean and soft clouds.
 * Built once from simplified continent outlines plus 3D noise on the sphere (no seams, no blocks).
 */
private object Earth {
    const val W = 640
    const val H = 320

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

    private fun h3(x: Int, y: Int, z: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xffff) / 65535f
    }

    /** Smooth 3D value noise, 0..1. */
    private fun vnoise(x: Float, y: Float, z: Float): Float {
        val fx = floor(x); val fy = floor(y); val fz = floor(z)
        val ix = fx.toInt(); val iy = fy.toInt(); val iz = fz.toInt()
        val tx = x - fx; val ty = y - fy; val tz = z - fz
        val ux = tx * tx * (3f - 2f * tx)
        val uy = ty * ty * (3f - 2f * ty)
        val uz = tz * tz * (3f - 2f * tz)
        val c000 = h3(ix, iy, iz)
        val c100 = h3(ix + 1, iy, iz)
        val c010 = h3(ix, iy + 1, iz)
        val c110 = h3(ix + 1, iy + 1, iz)
        val c001 = h3(ix, iy, iz + 1)
        val c101 = h3(ix + 1, iy, iz + 1)
        val c011 = h3(ix, iy + 1, iz + 1)
        val c111 = h3(ix + 1, iy + 1, iz + 1)
        val x00 = c000 + (c100 - c000) * ux
        val x10 = c010 + (c110 - c010) * ux
        val x01 = c001 + (c101 - c001) * ux
        val x11 = c011 + (c111 - c011) * ux
        val y0 = x00 + (x10 - x00) * uy
        val y1 = x01 + (x11 - x01) * uy
        return y0 + (y1 - y0) * uz
    }

    private fun fbm(x: Float, y: Float, z: Float, oct: Int): Float {
        var s = 0f
        var a = 0.5f
        var f = 1f
        var norm = 0f
        for (o in 0 until oct) {
            s += a * vnoise(x * f, y * f, z * f)
            norm += a
            a *= 0.5f
            f *= 2.03f
        }
        return s / norm
    }

    private fun mixC(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt(),
            (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt(),
            (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        )
    }

    private fun landColor(lat: Float, px: Float, py: Float, pz: Float): Int {
        val al = abs(lat)
        // forests and grassland
        val bio = fbm(px * 3f + 7f, py * 3f, pz * 3f, 4)
        val veg = ((bio - 0.48f) * 3f).coerceIn(0f, 1f)
        var c = mixC(Color.rgb(112, 136, 66), Color.rgb(44, 92, 42), veg)
        // deserts, strongest in the subtropics
        val dryN = fbm(px * 3.6f - 5f, py * 3.6f, pz * 3.6f + 9f, 3)
        val subtrop = (1f - abs(al - 24f) / 20f).coerceIn(0f, 1f)
        val dry = ((dryN - 0.5f) * 4f + 0.5f).coerceIn(0f, 1f) * (0.25f + 0.75f * subtrop)
        c = mixC(c, Color.rgb(186, 158, 106), dry)
        // tundra and then ice near the poles
        c = mixC(c, Color.rgb(126, 128, 106), (al - 56f) / 12f)
        c = mixC(c, Color.rgb(236, 242, 246), (al - 68f) / 7f)
        // fine surface detail
        val det = fbm(px * 16f, py * 16f, pz * 16f, 2) - 0.5f
        return if (det >= 0f) mixC(c, Color.WHITE, det * 0.5f) else mixC(c, Color.BLACK, -det * 0.5f)
    }

    private fun oceanColor(lat: Float, px: Float, py: Float, pz: Float): Int {
        val warm = cos(lat / RAD).coerceIn(0f, 1f)
        val base = mixC(Color.rgb(10, 44, 104), Color.rgb(20, 94, 150), warm * warm)
        val w = fbm(px * 7f, py * 7f, pz * 7f, 2) - 0.5f
        return if (w >= 0f) mixC(base, Color.rgb(70, 140, 190), w * 0.5f) else mixC(base, Color.rgb(4, 24, 70), -w * 0.6f)
    }

    /** How much white cloud covers this point, 0..0.8, soft and patchy. */
    private fun cloudAmount(px: Float, py: Float, pz: Float): Float {
        val cl = fbm(px * 2.4f + 3f, py * 2.4f, pz * 2.4f - 2f, 5)
        return ((cl - 0.52f) / 0.22f).coerceIn(0f, 1f) * 0.8f
    }

    private fun build(): IntArray {
        val rpd = H / 180f
        val cpd = W / 360f
        // 1) land mask from continent outlines (scanline fill, even-odd per outline)
        val mask = BooleanArray(W * H)
        val xs = FloatArray(128)
        for (poly in POLYS) {
            val n = poly.size / 2
            for (row in 0 until H) {
                val lat = 90f - (row + 0.5f) / rpd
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
                    val c0 = ceil((xs[k] + 180f) * cpd - 0.5f).toInt().coerceIn(0, W)
                    val c1 = floor((xs[k + 1] + 180f) * cpd - 0.5f).toInt().coerceIn(-1, W - 1)
                    for (c in c0..c1) mask[row * W + c] = true
                    k += 2
                }
            }
        }
        // 2) colour every cell: land or ocean, then soft clouds on top
        val t = IntArray(W * H)
        for (row in 0 until H) {
            val lat = 90f - (row + 0.5f) / rpd
            val la = lat / RAD
            for (col in 0 until W) {
                val lo = ((col + 0.5f) / cpd - 180f) / RAD
                val cl = cos(la)
                val px = cl * sin(lo)
                val py = sin(la)
                val pz = cl * cos(lo)
                val i = row * W + col
                val base = if (mask[i]) landColor(lat, px, py, pz) else oceanColor(lat, px, py, pz)
                t[i] = mixC(base, Color.WHITE, cloudAmount(px, py, pz))
            }
        }
        return t
    }
}

/**
 * Globe for the "your world" panel: realistic Earth on a sphere with a bright blue atmosphere rim.
 * Drag left/right to spin it, drag up/down to tilt it. It keeps turning slowly on its own.
 */
class GlobeView(c: Context) : View(c) {
    private val dp = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private var angle = 0f          // spin, radians
    private var pitch = 0.3f        // tilt (how far the north pole leans toward us), radians
    private var vel = 0f            // spin speed, radians per millisecond
    private var dragging = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastMoveT = 0L
    private var lastT = 0L
    private val autoVel = (2.0 * PI / 30000.0).toFloat()

    private var cx = 0f
    private var cy = 0f
    private var r = 0f

    private var allocated = false
    private var builtPitch = 99f
    private var lastBuildT = 0L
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

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        cx = w / 2f
        cy = h / 2f
        r = min(w, h) * 0.44f
        allocated = false
        builtPitch = 99f
        super.onSizeChanged(w, h, ow, oh)
    }

    private fun allocate() {
        hb = ceil(r).toInt() + 1
        dSize = 2 * hb
        ox = cx - hb
        oy = cy - hb
        bmp = Bitmap.createBitmap(dSize, dSize, Bitmap.Config.ARGB_8888)
        val n = dSize * dSize
        out = IntArray(n)
        pIdx = IntArray(n)
        pRow = IntArray(n)
        pCol = IntArray(n)
        allocated = true
    }

    /** For each screen pixel inside the disk, find its texture row and (unspun) longitude column. */
    private fun mapPixels() {
        val ct = cos(pitch)
        val st = sin(pitch)
        val rpd = Earth.H / 180f
        val cpd = Earth.W / 360f
        pCount = 0
        for (j in 0 until dSize) {
            for (i in 0 until dSize) {
                val x = ((i + 0.5f) - hb) / r
                val y = (hb - (j + 0.5f)) / r
                val rr = x * x + y * y
                if (rr > 1f) continue
                val z = sqrt(1f - rr)
                val py0 = (y * ct + z * st).coerceIn(-1f, 1f)
                val pz0 = -y * st + z * ct
                val lat = asin(py0) * RAD
                val lo = atan2(x, pz0) * RAD
                pIdx[pCount] = j * dSize + i
                pRow[pCount] = ((90f - lat) * rpd).toInt().coerceIn(0, Earth.H - 1)
                pCol[pCount] = floor((lo + 180f) * cpd).toInt()
                pCount++
            }
        }
        builtPitch = pitch
    }

    private fun renderGlobe() {
        val b = bmp ?: return
        val shift = Math.round(angle * RAD * (Earth.W / 360f))
        val tex = Earth.tex
        for (k in 0 until pCount) {
            var c = (pCol[k] - shift) % Earth.W
            if (c < 0) c += Earth.W
            out[pIdx[k]] = tex[pRow[k] * Earth.W + c]
        }
        b.setPixels(out, 0, dSize, 0, 0, dSize, dSize)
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
        if (!allocated) allocate()
        if (abs(pitch - builtPitch) > 0.01f && (builtPitch > 90f || now - lastBuildT > 50L)) {
            mapPixels()
            lastBuildT = now
        }

        // atmosphere glow just outside the rim
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.16f,
            intArrayOf(Color.argb(0, 90, 200, 255), Color.argb(215, 90, 200, 255), Color.argb(0, 90, 200, 255)),
            floatArrayOf(0.86f, 0.975f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.16f, p)
        p.shader = null

        // the Earth
        renderGlobe()
        val b = bmp
        if (b != null) cv.drawBitmap(b, null, RectF(ox, oy, ox + dSize, oy + dSize), null)

        // darker toward the edge so the sphere curves away
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(150, 2, 12, 34)), floatArrayOf(0.62f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // bright rim
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f * dp
        p.color = Color.argb(230, 150, 225, 255)
        cv.drawCircle(cx, cy, r, p)

        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                lastX = e.x
                lastY = e.y
                lastMoveT = System.currentTimeMillis()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val now = System.currentTimeMillis()
                val dx = e.x - lastX
                val dy = e.y - lastY
                lastX = e.x
                lastY = e.y
                val spin = dx * 0.009f
                angle += spin
                pitch = (pitch + dy * 0.006f).coerceIn(-1.3f, 1.3f)
                vel = (spin / max(1L, now - lastMoveT).toFloat()).coerceIn(-0.0015f, 0.0015f)
                lastMoveT = now
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}
