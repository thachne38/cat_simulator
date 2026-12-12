package com.zendastudio.animalsimulator

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Natural organic wildflower / ornamental flower bed cluster anchored in world space.
 * palette: 0=sunlit daisies & marigolds, 1=rose & sakura tulips, 2=lavender & sky forget-me-nots, 3=mixed meadow blooms.
 */
internal data class FlowerCluster(
    val wx: Float,
    val wy: Float,
    val radiusWorld: Float,
    val palette: Int,
    val seed: Int
)

/**
 * World-space butterfly anchored to actual flower clusters:
 * Smoothly flutters between 2 flower spots in figure-8 loops, briefly perches on petals,
 * and casts a soft tiny shadow below — never pinned to screen coordinates!
 */
internal data class WorldButterfly(
    val flowerAx: Float,
    val flowerAy: Float,
    val flowerBx: Float,
    val flowerBy: Float,
    val wingPrimary: Int,
    val wingAccent: Int,
    val speed: Float,
    val phase: Float
)

internal object WorldNatureRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val palettes = arrayOf(
        intArrayOf(0xFFFFF59D.toInt(), 0xFFFFB74D.toInt(), 0xFFFFFFFF.toInt()), // Daisies & Marigolds
        intArrayOf(0xFFF48FB1.toInt(), 0xFFEF5350.toInt(), 0xFFFFCDD2.toInt()), // Roses & Pink Tulips
        intArrayOf(0xFFB39DDB.toInt(), 0xFF81D4FA.toInt(), 0xFFE1BEE7.toInt()), // Lavender & Forget-me-nots
        intArrayOf(0xFFFFD54F.toInt(), 0xFFF48FB1.toInt(), 0xFF80DEEA.toInt())  // Mixed Meadow Blooms
    )

    fun drawFlowerCluster(
        canvas: Canvas,
        cluster: FlowerCluster,
        sx: Float,
        sy: Float,
        scale: Float,
        nowMs: Long
    ) {
        val r = cluster.radiusWorld * scale
        // Soft natural grass/foliage cushion beneath blooms
        fill.color = 0x52356B2A
        canvas.drawOval(sx - r * 1.08f, sy - r * 0.48f, sx + r * 1.08f, sy + r * 0.56f, fill)
        fill.color = 0x994A8A37.toInt()
        canvas.drawOval(sx - r * 0.85f, sy - r * 0.36f, sx + r * 0.85f, sy + r * 0.42f, fill)

        val colors = palettes[cluster.palette % palettes.size]
        val wind = sin(nowMs / 680.0 + cluster.seed * 0.9).toFloat()
        val count = 7
        for (i in 0 until count) {
            val ang = (i * 2.39996f) + cluster.seed * 0.7f // golden-angle phyllotaxis spiral (100% organic, zero grid!)
            val dist = (0.22f + (i.toFloat() / count) * 0.72f) * r
            val fx = sx + cos(ang.toDouble()).toFloat() * dist
            val fy = sy + sin(ang.toDouble()).toFloat() * dist * 0.52f
            val stemH = (7f + (i % 3) * 3.2f) * scale
            val swayX = wind * (1.8f + (i % 2) * 1.1f) * scale

            // Tender green stem & tiny leaf
            stroke.color = 0xFF3D7A32.toInt()
            stroke.strokeWidth = (1.8f * scale).coerceAtLeast(1f)
            canvas.drawLine(fx, fy + 2f * scale, fx + swayX, fy - stemH, stroke)

            fill.color = 0xFF559B3E.toInt()
            canvas.drawOval(fx - 4f * scale, fy - stemH * 0.4f, fx + 2f * scale, fy - stemH * 0.1f, fill)

            // Layered 4-petal flower head + warm golden center
            val headX = fx + swayX
            val headY = fy - stemH
            val petalR = (3.4f + (i % 3) * 0.7f) * scale
            fill.color = colors[i % colors.size]
            canvas.drawCircle(headX - petalR * 0.55f, headY, petalR * 0.72f, fill)
            canvas.drawCircle(headX + petalR * 0.55f, headY, petalR * 0.72f, fill)
            canvas.drawCircle(headX, headY - petalR * 0.50f, petalR * 0.72f, fill)
            canvas.drawCircle(headX, headY + petalR * 0.48f, petalR * 0.72f, fill)

            fill.color = 0xFFFFD54F.toInt()
            canvas.drawCircle(headX, headY, petalR * 0.42f, fill)
        }
    }

    fun drawWorldButterfly(
        canvas: Canvas,
        butterfly: WorldButterfly,
        w2sx: (Float) -> Float,
        w2sy: (Float) -> Float,
        viewWidth: Int,
        viewHeight: Int,
        scale: Float,
        nowMs: Long
    ) {
        val t = (nowMs / 1000f) * butterfly.speed + butterfly.phase
        // Smooth travel between flower A and flower B with brief gentle perching near endpoints!
        val rawWave = sin(t * 0.55f)
        val perchFactor = (abs(rawWave) - 0.86f).coerceAtLeast(0f) / 0.14f // >0 when perched on flower
        val blend = (rawWave * 0.5f + 0.5f).coerceIn(0f, 1f)

        val baseWx = butterfly.flowerAx + (butterfly.flowerBx - butterfly.flowerAx) * blend
        val baseWy = butterfly.flowerAy + (butterfly.flowerBy - butterfly.flowerAy) * blend
        // Figure-8 flutter orbit around the flowers (shrinks gently when perching on a petal)
        val orbitScale = 1f - perchFactor * 0.82f
        val orbitX = sin(t * 2.1f) * 26f * orbitScale
        val orbitY = sin(t * 4.2f) * 12f * orbitScale
        val bWx = baseWx + orbitX
        val bWy = baseWy + orbitY
        val altitude = (22f - perchFactor * 14f + sin(t * 5.2f) * 4.5f * orbitScale) * scale

        val sx = w2sx(bWx)
        val sy = w2sy(bWy)
        if (sx < -60f || sx > viewWidth + 60f || sy < -60f || sy > viewHeight + 60f) return

        // Flight heading for natural rotation
        val vx = (butterfly.flowerBx - butterfly.flowerAx) * cos((t * 0.55f).toDouble()).toFloat() * 0.28f +
            cos((t * 2.1f).toDouble()).toFloat() * 24f * orbitScale
        val vy = (butterfly.flowerBy - butterfly.flowerAy) * cos((t * 0.55f).toDouble()).toFloat() * 0.28f +
            cos((t * 4.2f).toDouble()).toFloat() * 16f * orbitScale
        val headingDeg = Math.toDegrees(atan2(vy.toDouble(), vx.toDouble())).toFloat() * 0.35f

        // Soft tiny shadow directly on the flowers below
        fill.color = 0x2C1B2B14
        canvas.drawOval(sx - 5f * scale, sy + 2f * scale, sx + 5f * scale, sy + 5.5f * scale, fill)

        val flyY = sy - altitude
        val flapSpeed = if (perchFactor > 0.3f) 3.5f else 17f
        val wingOpen = (0.30f + abs(sin(t * flapSpeed)) * 0.70f)
        val wingW = 7.2f * scale * wingOpen
        val wingH = 5.4f * scale

        canvas.save()
        canvas.translate(sx, flyY)
        canvas.rotate(headingDeg)

        // Upper & lower left/right wings
        fill.color = butterfly.wingPrimary
        canvas.drawOval(-wingW * 1.15f, -wingH * 1.15f, -0.5f * scale, wingH * 0.1f, fill)
        canvas.drawOval(0.5f * scale, -wingH * 1.15f, wingW * 1.15f, wingH * 0.1f, fill)

        fill.color = butterfly.wingAccent
        canvas.drawOval(-wingW * 0.85f, -wingH * 0.05f, -0.4f * scale, wingH * 0.92f, fill)
        canvas.drawOval(0.4f * scale, -wingH * 0.05f, wingW * 0.85f, wingH * 0.92f, fill)

        // Wing shimmer dot & delicate dark body
        fill.color = 0xCCFFFFFF.toInt()
        canvas.drawCircle(-wingW * 0.60f, -wingH * 0.50f, 1.3f * scale, fill)
        canvas.drawCircle(wingW * 0.60f, -wingH * 0.50f, 1.3f * scale, fill)

        fill.color = 0xFF3E2723.toInt()
        canvas.drawOval(-1.3f * scale, -4.2f * scale, 1.3f * scale, 4.2f * scale, fill)

        canvas.restore()
    }
}
