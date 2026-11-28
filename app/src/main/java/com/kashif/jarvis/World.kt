package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** Simplified continent outlines (lon, lat in degrees), plus a south polar cap. */
private object World {
    private val raw: List<IntArray> = listOf(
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
        intArrayOf(-180,-75,180,-75,180,-90,-180,-90)   // Antarctica
    )

    /** Each continent as a closed ring of (lon, lat) pairs. */
    val polys: List<FloatArray> = raw.map { arr -> FloatArray(arr.size) { arr[it].toFloat() } }

    /** Land colour per continent: green near the equator, brown further out, white near the poles. */
    val polyCol: IntArray

    /** Soft cloud patches: latitude and longitude in degrees, size as a fraction of the globe radius. */
    val cloudCount: Int
    val cloudLat: FloatArray
    val cloudLon: FloatArray
    val cloudSize: FloatArray

    private fun lerpc(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).toInt()

    init {
        polyCol = IntArray(polys.size) { k ->
            val p = polys[k]
            val n = p.size / 2
            var sum = 0f
            for (i in 0 until n) sum += p[2 * i + 1]
            val latAvg = sum / n
            val t = (abs(latAvg) / 60f).coerceIn(0f, 1f)
            if (abs(latAvg) > 68f) Color.rgb(228, 234, 238)
            else Color.rgb(lerpc(78, 140, t), lerpc(118, 116, t), lerpc(52, 84, t))
        }
        val rc = java.util.Random(21)
        cloudCount = 40
        cloudLat = FloatArray(cloudCount) { asin(rc.nextFloat() * 1.6f - 0.8f) * 57.2958f }
        cloudLon = FloatArray(cloudCount) { rc.nextFloat() * 360f - 180f }
        cloudSize = FloatArray(cloudCount) { 0.05f + rc.nextFloat() * 0.07f }
    }
}

/**
 * Earth-like globe for the "your world" panel: deep blue ocean, solid green and brown continents,
 * soft drifting clouds and a bright blue atmosphere rim. Drag with a finger to spin it; it keeps
 * turning slowly on its own when you let go.
 */
class GlobeView(c: Context) : View(c) {
    private val dp = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloud = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val path = Path()
    private val pt = FloatArray(2)
    private var lastZ = 0f

    private val tilt = 0.3f
    private val ct = cos(tilt)
    private val st = sin(tilt)

    private var angle = 0f          // current rotation, radians
    private var vel = 0f            // rotation speed, radians per millisecond
    private var dragging = false
    private var lastX = 0f
    private var lastMoveT = 0L
    private var lastT = 0L
    private val autoVel = (2.0 * PI / 30000.0).toFloat()

    /** Projects a lon/lat point onto the screen. Result in pt; lastZ is the depth (positive = facing us). */
    private fun project(lonDeg: Float, latDeg: Float, rot: Float, cx: Float, cy: Float, r: Float) {
        val la = latDeg * 0.017453f
        val lo = lonDeg * 0.017453f + rot
        val cl = cos(la)
        var x = cl * sin(lo)
        var y = sin(la) * ct - (cl * cos(lo)) * st
        val z = sin(la) * st + (cl * cos(lo)) * ct
        lastZ = z
        if (z < 0f) {
            // back side: push onto the rim so a continent does not fold over the front
            val len = sqrt(x * x + y * y)
            if (len > 1e-4f) { x /= len; y /= len }
        }
        pt[0] = cx + r * x
        pt[1] = cy - r * y
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = min(w, h) * 0.44f

        val now = System.currentTimeMillis()
        val dt = if (lastT == 0L) 16f else min(64f, (now - lastT).toFloat())
        lastT = now
        if (!dragging) {
            vel += (autoVel - vel) * (1f - exp(-dt / 700f))
            angle += vel * dt
        }
        val rot = angle

        // bright atmosphere glow just outside the rim
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.14f,
            intArrayOf(Color.argb(0, 90, 200, 255), Color.argb(210, 90, 200, 255), Color.argb(0, 90, 200, 255)),
            floatArrayOf(0.86f, 0.975f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.14f, p)
        p.shader = null

        // ocean: deep blue, lighter toward the upper left
        p.shader = RadialGradient(cx - 0.3f * r, cy - 0.35f * r, 1.9f * r,
            intArrayOf(Color.rgb(34, 104, 196), Color.rgb(12, 48, 118), Color.rgb(3, 16, 46)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // continents: each one filled as a single solid shape
        for (k in World.polys.indices) {
            val poly = World.polys[k]
            val n = poly.size / 2
            path.reset()
            var first = true
            for (i in 0 until n) {
                val j = (i + 1) % n
                val lo0 = poly[2 * i]; val la0 = poly[2 * i + 1]
                val lo1 = poly[2 * j]; val la1 = poly[2 * j + 1]
                val steps = max(1, ceil(max(abs(lo1 - lo0), abs(la1 - la0)) / 4f).toInt())
                for (s in 0 until steps) {
                    val f = s.toFloat() / steps
                    project(lo0 + (lo1 - lo0) * f, la0 + (la1 - la0) * f, rot, cx, cy, r)
                    if (first) { path.moveTo(pt[0], pt[1]); first = false } else path.lineTo(pt[0], pt[1])
                }
            }
            path.close()
            p.style = Paint.Style.FILL; p.color = World.polyCol[k]
            cv.drawPath(path, p)
        }

        // clouds: soft and patchy, drifting a little faster than the land
        for (i in 0 until World.cloudCount) {
            project(World.cloudLon[i], World.cloudLat[i], rot * 1.15f, cx, cy, r)
            val z = lastZ
            if (z < 0.05f) continue
            val rr = r * World.cloudSize[i] * (0.4f + 0.6f * z)
            cloud.alpha = (48f * z).toInt().coerceIn(0, 255)
            cv.drawCircle(pt[0], pt[1], rr, cloud)
            cloud.alpha = (72f * z).toInt().coerceIn(0, 255)
            cv.drawCircle(pt[0], pt[1], rr * 0.55f, cloud)
        }

        // darken toward the edge so the sphere curves away
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(160, 2, 12, 34)), floatArrayOf(0.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // bright rim
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * dp; p.color = Color.argb(230, 150, 225, 255)
        cv.drawCircle(cx, cy, r, p)
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                lastX = e.x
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
