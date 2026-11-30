package com.zendastudio.animalsimulator

import kotlin.math.*

/** Ground footprints in the original 1672 × 941 illustration. */
internal object FarmMap {
    const val WIDTH = 1672f
    const val HEIGHT = 941f
    const val KITCHEN_X = 1170f
    const val KITCHEN_Y = 464f
    const val RADIUS = 31f
    private const val FOOT = 9f
    private val fences = listOf(
        intArrayOf(970,749,755,853,80,529,613,351,1225,574,1106,650),
        intArrayOf(1106,650,1106,702,1237,735),
        intArrayOf(281,279,455,220,544,218,792,307,852,287)
    )
    private val solids = listOf(
        intArrayOf(0,0,0,270,175,265,265,218,388,128,584,120,660,171,
            672,218,716,239,900,247,904,361,
            1060,405,1262,444,1276,457,1350,476,1383,449,1440,455,1548,402,
            1672,375,1672,0),
        intArrayOf(425,234,474,205,548,216,578,260,563,299,514,310,432,292),
        intArrayOf(0,586,110,593,212,695,191,747,124,777,0,742),
        intArrayOf(0,344,105,344,188,375,201,410,128,438,0,451),
        intArrayOf(1290,831,1328,745,1404,695,1510,667,1550,683,1556,531,1590,519,
            1608,548,1600,722,1672,717,1672,941,1441,941,1392,865),
        intArrayOf(0,859,130,883,270,834,433,809,552,836,715,941,0,941)
    )
    private fun nearEdge(x: Float,y: Float, points: IntArray, closed: Boolean): Boolean {
        val end = if (closed) points.size else points.size - 2
        for (i in 0 until end step 2) {
            val j = (i+2) % points.size
            val dx = (points[j]-points[i]).toFloat()
            val dy = (points[j+1]-points[i+1]).toFloat()
            val length = dx*dx + dy*dy
            if (length == 0f) continue
            val t = (((x-points[i])*dx + (y-points[i+1])*dy)/length).coerceIn(0f,1f)
            if (hypot(x-points[i]-t*dx,y-points[i+1]-t*dy) <= FOOT) return true
        }
        return false
    }
    private fun inside(x: Float,y: Float,polygon: IntArray): Boolean {
        var hit = false
        var j = polygon.size - 2
        for (i in polygon.indices step 2) {
            val a = polygon[i+1]; val b = polygon[j+1]
            if ((a > y) != (b > y) && x < polygon[i] + (polygon[j]-polygon[i])*(y-a)/(b-a)) hit = !hit
            j=i
        }
        return hit
    }
    fun clear(x: Float,y: Float): Boolean =
        x in FOOT..(WIDTH-FOOT) && y in 260f..(HEIGHT-FOOT) &&
            fences.none { nearEdge(x,y,it,false) } &&
            solids.none { inside(x,y,it) || nearEdge(x,y,it,true) }

    /** Advance only up to first contact, independent of frame duration. */
    fun allowedFraction(x: Float,y: Float,toX: Float,toY: Float): Float {
        if (canMove(x,y,toX,toY)) return 1f
        var low = 0f
        var high = 1f
        repeat(14) {
            val mid = (low + high) * .5f
            if (canMove(x,y,x+(toX-x)*mid,y+(toY-y)*mid)) low = mid else high = mid
        }
        return low
    }

    data class Position(val x: Float, val y: Float)

    /** Keep the joystick component parallel to the contacted surface. */
    fun move(x: Float, y: Float, dx: Float, dy: Float, slide: Boolean): Position {
        val length = hypot(dx, dy)
        if (length == 0f) return Position(x, y)
        val fraction = allowedFraction(x, y, x + dx, y + dy)
        if (fraction == 1f) return Position(x + dx, y + dy)

        // Leave a subpixel gap for rounding between map and screen coordinates.
        val safe = (fraction - .035f / length).coerceAtLeast(0f)
        val cx = x + dx * safe
        val cy = y + dy * safe
        if (!slide) return Position(cx, cy)

        var nx = 0f
        var ny = 0f
        var nearest = Float.POSITIVE_INFINITY
        fun consider(distance: Float, normalX: Float, normalY: Float) {
            if (distance < nearest && dx * normalX + dy * normalY < 0f) {
                nearest = distance
                nx = normalX
                ny = normalY
            }
        }
        consider(cx - FOOT, 1f, 0f)
        consider(WIDTH - FOOT - cx, -1f, 0f)
        consider(cy - 260f, 0f, 1f)
        consider(HEIGHT - FOOT - cy, 0f, -1f)
        fun inspect(points: IntArray, closed: Boolean) {
            val end = if (closed) points.size else points.size - 2
            for (i in 0 until end step 2) {
                val j = (i + 2) % points.size
                val ex = (points[j] - points[i]).toFloat()
                val ey = (points[j+1] - points[i+1]).toFloat()
                val squared = ex*ex + ey*ey
                if (squared == 0f) continue
                val t = (((cx-points[i])*ex + (cy-points[i+1])*ey)/squared).coerceIn(0f,1f)
                val rx = cx - (points[i] + ex*t)
                val ry = cy - (points[i+1] + ey*t)
                val radius = hypot(rx, ry)
                if (radius > 0f) consider(radius - FOOT, rx/radius, ry/radius)
            }
        }
        fences.forEach { inspect(it, false) }
        solids.forEach { inspect(it, true) }
        val inward = dx*nx + dy*ny
        val alongX = (dx - inward*nx) * (1f-safe)
        val alongY = (dy - inward*ny) * (1f-safe)
        val along = allowedFraction(cx, cy, cx+alongX, cy+alongY)
        return Position(cx + alongX*along, cy + alongY*along)
    }

    fun canMove(x: Float,y: Float,toX: Float,toY: Float): Boolean {
        val steps = ceil(hypot(toX-x,toY-y)/FOOT).toInt().coerceAtLeast(1)
        return (1..steps).all { i -> clear(x+(toX-x)*i/steps,y+(toY-y)*i/steps) }
    }
}
