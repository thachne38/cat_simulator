package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class Joystick360View @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface OnJoystickMoveListener {
        fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float)
    }

    var listener: OnJoystickMoveListener? = null

    private var centerX = 0f
    private var centerY = 0f
    private var baseRadius = 0f
    private var hatRadius = 0f
    private var touchX = 0f
    private var touchY = 0f
    private var isPressedState = false

    private val baseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#662B1E16")
        style = Paint.Style.FILL
    }

    private val baseStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFE0B2")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FFE0B2")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAFFE0B2")
        style = Paint.Style.FILL
    }

    private val activeLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAFFB74D")
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
    }

    private val hatShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55000000")
        style = Paint.Style.FILL
    }

    private val hatFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFF9800")
        style = Paint.Style.FILL
    }

    private val hatHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFE0B2")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val pawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DD5D4037")
        style = Paint.Style.FILL
    }

    private val arrowPath = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        val minDim = min(w, h).toFloat()
        baseRadius = minDim * 0.38f
        hatRadius = minDim * 0.16f
        resetKnob()
    }

    private fun resetKnob() {
        touchX = centerX
        touchY = centerY
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Outer 360 pad
        canvas.drawCircle(centerX, centerY, baseRadius, baseFillPaint)
        canvas.drawCircle(centerX, centerY, baseRadius, baseStrokePaint)
        canvas.drawCircle(centerX, centerY, baseRadius * 0.62f, innerRingPaint)

        // 8 directional ticks around the 360 ring
        for (i in 0 until 8) {
            val angleRad = Math.toRadians((i * 45).toDouble())
            val tipDist = baseRadius * 0.88f
            val baseDist = baseRadius * 0.75f
            val spread = Math.toRadians(7.0)

            val tipX = (centerX + cos(angleRad) * tipDist).toFloat()
            val tipY = (centerY + sin(angleRad) * tipDist).toFloat()
            val leftX = (centerX + cos(angleRad - spread) * baseDist).toFloat()
            val leftY = (centerY + sin(angleRad - spread) * baseDist).toFloat()
            val rightX = (centerX + cos(angleRad + spread) * baseDist).toFloat()
            val rightY = (centerY + sin(angleRad + spread) * baseDist).toFloat()

            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(leftX, leftY)
            arrowPath.lineTo(rightX, rightY)
            arrowPath.close()
            canvas.drawPath(arrowPath, arrowPaint)
        }

        if (isPressedState) {
            canvas.drawLine(centerX, centerY, touchX, touchY, activeLinePaint)
        }

        // Thumb stick shadow & body
        canvas.drawCircle(touchX, touchY + 4f, hatRadius, hatShadowPaint)
        canvas.drawCircle(touchX, touchY, hatRadius, hatFillPaint)
        canvas.drawCircle(touchX, touchY, hatRadius, hatHighlightPaint)

        // Cute cat paw icon on the thumb stick
        val pawMainR = hatRadius * 0.30f
        canvas.drawCircle(touchX, touchY + pawMainR * 0.35f, pawMainR, pawPaint)
        val toeR = hatRadius * 0.13f
        val toeDist = hatRadius * 0.42f
        for (angleDeg in listOf(-135.0, -90.0, -45.0)) {
            val rad = Math.toRadians(angleDeg)
            val tx = (touchX + cos(rad) * toeDist).toFloat()
            val ty = (touchY + pawMainR * 0.2f + sin(rad) * toeDist).toFloat()
            canvas.drawCircle(tx, ty, toeR, pawPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isPressedState = true
                val dx = event.x - centerX
                val dy = event.y - centerY
                val dist = hypot(dx, dy)
                val maxDist = baseRadius

                if (dist <= maxDist) {
                    touchX = event.x
                    touchY = event.y
                } else {
                    val ratio = maxDist / dist
                    touchX = centerX + dx * ratio
                    touchY = centerY + dy * ratio
                }

                val normX = (touchX - centerX) / maxDist
                val normY = (touchY - centerY) / maxDist
                val strength = hypot(normX, normY).coerceIn(0f, 1f)
                var angleDeg = Math.toDegrees(atan2(normY.toDouble(), normX.toDouble())).toFloat()
                if (angleDeg < 0f) angleDeg += 360f

                listener?.onMove(normX, normY, strength, angleDeg)
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isPressedState = false
                resetKnob()
                listener?.onMove(0f, 0f, 0f, 0f)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
