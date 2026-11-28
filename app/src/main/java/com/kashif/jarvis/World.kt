package com.kashif.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.*

/** Simplified continent outlines (lon, lat in degrees). Used only to place the land on the globe. */
private object World {
    private val raw: List<IntArray> = listOf(
        // North America
        intArrayOf(-168,66,-156,71,-140,70,-128,70,-115,68,-95,68,-85,69,-80,63,-94,59,-92,56,-82,55,-78,60,-77,62,-70,60,-64,60,-60,55,-56,52,-66,45,-70,42,-76,38,-76,35,-81,31,-80,26,-82,27,-84,30,-89,30,-94,29,-97,26,-97,21,-95,18,-91,19,-90,21,-87,21,-88,16,-84,15,-83,10,-79,9,-77,8,-80,7,-84,9,-88,13,-92,15,-97,16,-105,20,-110,23,-115,30,-117,33,-121,35,-124,40,-124,47,-127,50,-131,55,-138,59,-146,61,-152,59,-158,57,-164,55,-158,58,-165,61,-165,64),
        // Greenland, Baffin, South America
        intArrayOf(-73,78,-60,82,-30,83,-20,80,-20,70,-30,68,-42,60,-50,63,-54,68,-58,76),
        intArrayOf(-80,73,-65,70,-62,66,-72,64,-80,70),
        intArrayOf(-80,10,-72,12,-62,11,-52,5,-50,0,-35,-5,-39,-14,-41,-22,-48,-26,-53,-34,-58,-38,-65,-41,-68,-50,-70,-55,-75,-50,-73,-40,-71,-30,-70,-18,-76,-14,-81,-5,-80,0,-78,8),
        // Eurasia
        intArrayOf(-9,37,-9,43,-2,44,-1,46,-4,48,2,51,5,53,8,54,9,57,11,55,14,54,19,55,22,58,24,60,22,62,25,65,22,66,17,62,19,60,16,57,12,56,8,58,5,60,10,64,15,68,20,70,28,71,40,67,44,68,60,69,70,73,80,72,90,76,104,78,112,74,130,72,140,72,160,70,180,69,180,65,178,63,170,60,163,60,156,51,160,54,156,57,143,59,136,54,141,50,140,44,132,43,129,40,127,38,129,35,126,35,126,38,121,40,118,38,122,37,120,32,122,30,118,24,110,21,108,21,106,18,109,12,105,9,100,13,100,8,104,1,101,3,98,8,98,15,94,17,92,22,88,22,80,15,77,8,73,17,72,21,68,24,62,25,57,26,51,28,48,30,50,26,56,25,58,23,59,20,52,16,43,13,39,20,35,28,34,31,35,36,28,37,26,40,23,40,22,37,20,40,19,42,13,45,12,44,16,41,18,40,16,38,12,42,9,44,3,43,0,39,-2,37,-6,36,-9,37),
        // Africa
        intArrayOf(-17,21,-17,15,-16,11,-12,7,-8,4,-2,5,4,6,9,4,9,1,12,-5,13,-12,12,-17,15,-27,18,-34,20,-35,26,-34,32,-29,35,-24,40,-16,40,-10,39,-5,42,0,51,11,44,11,43,13,39,20,35,28,32,31,25,32,20,31,10,34,11,37,3,37,-2,35,-6,36,-10,30,-13,27),
        // Australia, New Zealand
        intArrayOf(114,-22,114,-34,118,-35,124,-33,131,-31,137,-35,140,-38,147,-39,150,-37,153,-28,153,-25,146,-19,142,-11,141,-17,136,-15,137,-12,131,-11,129,-15,122,-18),
        intArrayOf(172,-35,178,-38,175,-41,172,-41,168,-46,167,-45,172,-40),
        // Britain, Ireland, Iceland, Japan
        intArrayOf(-5,50,1,51,2,53,-2,56,-2,58,-5,58,-6,56,-5,55,-3,54,-5,52),
        intArrayOf(-10,52,-6,52,-6,55,-10,54),
        intArrayOf(-24,65,-14,66,-14,64,-22,63),
        intArrayOf(130,31,135,34,141,38,142,45,141,43,140,40,136,37,131,34),
        // Indonesia, Philippines, Papua, Madagascar
        intArrayOf(95,5,106,-6,102,-4,96,2),
        intArrayOf(109,1,117,7,119,1,116,-4,110,-3),
        intArrayOf(105,-6,114,-7,114,-8,106,-7),
        intArrayOf(131,-1,141,-3,150,-10,143,-9,138,-8,132,-4),
        intArrayOf(120,18,122,18,125,9,122,7,120,14),
        intArrayOf(44,-25,47,-25,50,-15,49,-12,44,-17)
    )
    private val polys: List<FloatArray> = raw.map { arr -> FloatArray(arr.size) { arr[it].toFloat() } }

    private fun inPoly(x: Float, y: Float, p: FloatArray): Boolean {
        var c = false
        var j = p.size / 2 - 1
        for (i in 0 until p.size / 2) {
            val xi = p[2 * i]; val yi = p[2 * i + 1]
            val xj = p[2 * j]; val yj = p[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }

    private fun isLand(lon: Float, lat: Float): Boolean {
        if (lat < -74f) return true           // Antarctica
        for (p in polys) if (inPoly(lon, lat, p)) return true
        return false
    }

    private fun lerpc(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).toInt()

    /** Land dot positions, built once: cos(lat), sin(lat), lon in radians, and a colour per dot. */
    val cosLat: FloatArray
    val sinLat: FloatArray
    val lon: FloatArray
    val landCol: IntArray
    val count: Int

    /** Soft white cloud patches: latitude, longitude (radians), size (fraction of the globe radius). */
    val cloudLat: FloatArray
    val cloudLon: FloatArray
    val cloudSize: FloatArray
    val cloudCount: Int

    init {
        val cl = ArrayList<Float>(); val sl = ArrayList<Float>(); val ll = ArrayList<Float>()
        var lat = -84f
        while (lat <= 84f) {
            val la = Math.toRadians(lat.toDouble())
            val nLon = max(8, Math.round(360.0 * cos(la) / 2.6).toInt())
            for (j in 0 until nLon) {
                val lo = -180f + j * 360f / nLon
                if (isLand(lo, lat)) {
                    cl.add(cos(la).toFloat()); sl.add(sin(la).toFloat())
                    ll.add(Math.toRadians(lo.toDouble()).toFloat())
                }
            }
            lat += 2.6f
        }
        cosLat = cl.toFloatArray(); sinLat = sl.toFloatArray(); lon = ll.toFloatArray(); count = cl.size

        // green near the equator, brown and grey toward the poles
        landCol = IntArray(count) { i ->
            val latDeg = asin(sinLat[i]) * 57.2958f
            val t = (abs(latDeg) / 70f).coerceIn(0f, 1f)
            Color.rgb(lerpc(92, 150, t), lerpc(124, 118, t), lerpc(58, 96, t))
        }

        val rc = java.util.Random(21)
        cloudCount = 48
        cloudLat = FloatArray(cloudCount) { asin(rc.nextFloat() * 1.7f - 0.85f) }
        cloudLon = FloatArray(cloudCount) { (rc.nextFloat() * 2f - 1f) * PI.toFloat() }
        cloudSize = FloatArray(cloudCount) { 0.10f + rc.nextFloat() * 0.16f }
    }
}

/** Earth-like globe for the "your world" panel: dark blue ocean, green and brown land, drifting clouds and a glowing blue atmosphere rim. */
class GlobeView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cloud = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = min(w, h) * 0.40f
        val rot = (System.currentTimeMillis() % 30000L) / 30000f * 2f * PI.toFloat()
        val tilt = 0.35f; val ct = cos(tilt); val st = sin(tilt)

        // outer blue glow of the atmosphere (drawn first, sits behind the planet)
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.16f,
            intArrayOf(Color.argb(0, 60, 170, 255), Color.argb(160, 60, 170, 255), Color.argb(0, 60, 170, 255)),
            floatArrayOf(0.84f, 0.97f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.16f, p)
        p.shader = null

        // ocean: deep blue, lighter upper left
        p.shader = RadialGradient(cx - 0.3f * r, cy - 0.35f * r, 1.9f * r,
            intArrayOf(Color.rgb(34, 98, 186), Color.rgb(12, 44, 110), Color.rgb(4, 18, 52)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // land: dense coloured dots that read as solid continents
        for (i in 0 until World.count) {
            val lo = World.lon[i] + rot
            val x = World.cosLat[i] * sin(lo)
            val y0 = World.sinLat[i]
            val z0 = World.cosLat[i] * cos(lo)
            val y = y0 * ct - z0 * st
            val z = y0 * st + z0 * ct
            if (z < 0f) continue                  // back side
            dot.color = World.landCol[i]
            dot.alpha = (255f * (0.3f + 0.7f * z)).toInt()
            cv.drawCircle(cx + r * x, cy - r * y, r * 0.021f * (0.5f + 0.5f * z), dot)
        }

        // clouds: drift a little faster than the land, so they look like a separate layer
        for (i in 0 until World.cloudCount) {
            val lo = World.cloudLon[i] + rot * 1.15f
            val la = World.cloudLat[i]
            val cosL = cos(la); val sinL = sin(la)
            val x = cosL * sin(lo)
            val z0 = cosL * cos(lo)
            val y = sinL * ct - z0 * st
            val z = sinL * st + z0 * ct
            if (z < 0.02f) continue
            val rr = r * World.cloudSize[i] * (0.4f + 0.6f * z)
            val px = cx + r * x; val py = cy - r * y
            cloud.alpha = (70f * z).toInt().coerceIn(0, 255)
            cv.drawCircle(px, py, rr, cloud)
            cloud.alpha = (120f * z).toInt().coerceIn(0, 255)
            cv.drawCircle(px, py, rr * 0.6f, cloud)
        }

        // limb darkening, so the edge falls off into the dark like the photo
        p.shader = RadialGradient(cx, cy, r,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(150, 2, 10, 30)), floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null

        // bright atmosphere rim and a faint tilted orbit ring
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.argb(200, 120, 210, 255)
        cv.drawCircle(cx, cy, r, p)
        p.strokeWidth = 1.2f; p.color = Ui.tint(Ui.CYAN, 60)
        cv.save(); cv.rotate(-18f, cx, cy)
        cv.drawOval(RectF(cx - r * 1.3f, cy - r * 0.38f, cx + r * 1.3f, cy + r * 0.38f), p)
        cv.restore()
        postInvalidateOnAnimation()
    }
}
