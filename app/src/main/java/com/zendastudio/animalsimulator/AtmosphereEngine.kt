package com.zendastudio.animalsimulator

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

enum class CozyWeather(val id: String, val icon: String, val title: String) {
    AUTO("auto", "🌤️", "Tự động theo giờ"),
    SUNNY("sunny", "☀️", "Nắng ấm"),
    BLOSSOM_BREEZE("blossom", "🌸", "Gió hoa anh đào"),
    AUTUMN_LEAVES("autumn", "🍁", "Lá thu rơi nhẹ"),
    GENTLE_RAIN("rain", "🌧️", "Mưa phùn chill");

    companion object {
        fun fromId(id: String?): CozyWeather = entries.find { it.id == id } ?: AUTO
    }
}

enum class TimeAtmosphere(val label: String, val overlayColor: Int, val warmLanterns: Boolean) {
    MORNING("🌅 Sáng sớm", 0x16FFE8C8, false),
    DAY("☀️ Ban ngày", 0x00000000, false),
    GOLDEN_HOUR("🌇 Hoàng hôn", 0x24FF9E44, true),
    TWILIGHT("🌙 Đêm ấm áp", 0x3614223D, true)
}

/**
 * Dynamic Time-of-Day lighting & cozy weather particle system (blossom petals, autumn leaves,
 * soft rain streaks, and warm glowing lantern halos during Golden Hour & Evening).
 * Zero per-frame allocations!
 */
object AtmosphereEngine {
    var weatherPreference: CozyWeather = CozyWeather.AUTO

    private val overlayPaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val particlePaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    private val rainPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val lanternPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, 1f,
                intArrayOf(0x88FFE082.toInt(), 0x36FFB74D, 0x00FFB74D),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    fun timeAtmosphereForHour(hour24: Int): TimeAtmosphere = when (hour24.coerceIn(0, 23)) {
        in 5..8 -> TimeAtmosphere.MORNING
        in 9..15 -> TimeAtmosphere.DAY
        in 16..18 -> TimeAtmosphere.GOLDEN_HOUR
        else -> TimeAtmosphere.TWILIGHT
    }

    fun currentTimeAtmosphere(): TimeAtmosphere =
        timeAtmosphereForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun resolveActiveWeather(nowMs: Long = System.currentTimeMillis()): CozyWeather {
        if (weatherPreference != CozyWeather.AUTO) return weatherPreference
        // Gentle automatic weather rotation every 4 minutes
        val slot = ((nowMs / 240_000L) % 4L).toInt()
        return when (slot) {
            0 -> CozyWeather.SUNNY
            1 -> CozyWeather.BLOSSOM_BREEZE
            2 -> CozyWeather.AUTUMN_LEAVES
            else -> CozyWeather.GENTLE_RAIN
        }
    }

    fun drawWarmLanternHalo(canvas: Canvas, sx: Float, sy: Float, radiusPx: Float, nowMs: Long) {
        val pulse = 1f + sin(nowMs / 480.0).toFloat() * 0.06f
        canvas.save()
        canvas.translate(sx, sy)
        canvas.scale(radiusPx * pulse, radiusPx * pulse)
        canvas.drawCircle(0f, 0f, 1f, lanternPaint)
        canvas.restore()
    }

    /**
     * Renders outdoor weather particles + subtle fullscreen time-of-day color grading (never boxed!).
     */
    fun drawOutdoorAtmosphere(
        canvas: Canvas,
        width: Int,
        height: Int,
        scale: Float,
        nowMs: Long
    ) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val timeAtm = currentTimeAtmosphere()
        val weather = resolveActiveWeather(nowMs)

        // 1. Weather particles
        when (weather) {
            CozyWeather.BLOSSOM_BREEZE -> {
                val t = nowMs / 1000f
                for (i in 0..13) {
                    val x = ((i * 193f + t * (28f + (i % 4) * 9f) + sin((t * 1.4f + i).toDouble()).toFloat() * 24f) % (w + 40f)) - 20f
                    val y = ((i * 127f + t * (22f + (i % 3) * 8f)) % (h + 40f)) - 20f
                    particlePaint.color = if (i % 2 == 0) 0xCCFFB7CE.toInt() else 0xCCFCE4EC.toInt()
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(t * 45f + i * 33f)
                    canvas.drawOval(-4.8f * scale, -2.6f * scale, 4.8f * scale, 2.6f * scale, particlePaint)
                    canvas.restore()
                }
            }
            CozyWeather.AUTUMN_LEAVES -> {
                val t = nowMs / 1000f
                for (i in 0..11) {
                    val x = ((i * 211f + t * (24f + (i % 3) * 10f) + cos((t * 1.3f + i).toDouble()).toFloat() * 30f) % (w + 40f)) - 20f
                    val y = ((i * 139f + t * (26f + (i % 4) * 7f)) % (h + 40f)) - 20f
                    particlePaint.color = when (i % 3) {
                        0 -> 0xCCEF6C00.toInt()
                        1 -> 0xCCD84315.toInt()
                        else -> 0xCCFFB300.toInt()
                    }
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(t * 55f + i * 47f)
                    canvas.drawOval(-5.5f * scale, -3.2f * scale, 5.5f * scale, 3.2f * scale, particlePaint)
                    canvas.restore()
                }
            }
            CozyWeather.GENTLE_RAIN -> {
                val t = nowMs / 1000f
                rainPaint.color = 0x58CFE8FF
                rainPaint.strokeWidth = (1.6f * scale).coerceAtLeast(1f)
                for (i in 0..24) {
                    val rx = ((i * 97f + t * 85f) % (w + 80f)) - 40f
                    val ry = ((i * 83f + t * 340f) % (h + 60f)) - 30f
                    canvas.drawLine(rx, ry, rx - 7f * scale, ry + 18f * scale, rainPaint)
                }
                // Cool misty rain wash
                overlayPaint.color = 0x16264653
                canvas.drawRect(0f, 0f, w, h, overlayPaint)
            }
            else -> {}
        }

        // 2. Subtle fullscreen Time-of-Day atmosphere wash
        if (timeAtm.overlayColor != 0) {
            overlayPaint.color = timeAtm.overlayColor
            canvas.drawRect(0f, 0f, w, h, overlayPaint)
        }
    }
}
