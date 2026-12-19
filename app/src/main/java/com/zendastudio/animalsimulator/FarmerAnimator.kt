package com.zendastudio.animalsimulator

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.floor
import kotlin.math.roundToInt

/** Feet stay anchored; only distance actually travelled advances the gait. Supports 6 outfit styles. */
internal class FarmerAnimator(
    private val resources: Resources,
    avatar: Int,
    private val rawIdle: Bitmap,
    initialStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY
) {
    companion object {
        /** Unified player movement speed in fractions of min(screenWidth, screenHeight) per second. */
        const val UNIFIED_SCREEN_SPEED = 0.28f

        /** Unified joystick placement (~2.8–3cm from bottom-left corner, clear of side menus). */
        const val JOYSTICK_SIZE_DP = 128
        const val JOYSTICK_MARGIN_LEFT_LAND_DP = 78
        const val JOYSTICK_MARGIN_BOTTOM_LAND_DP = 38
        const val JOYSTICK_MARGIN_LEFT_PORT_DP = 42
        const val JOYSTICK_MARGIN_BOTTOM_PORT_DP = 46

        /**
         * Guarantees pixel-identical joystick size and (left, bottom) coordinates across Home
         * (ConstraintLayout), Farm (FrameLayout), and Park (FrameLayout) in every orientation.
         */
        fun applyUnifiedJoystickLayout(stick: View, containerW: Int, containerH: Int) {
            val res = stick.resources
            val d = res.displayMetrics.density
            val isLandscape = if (containerW > 0 && containerH > 0) {
                containerW >= containerH
            } else {
                res.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            }
            val side = (JOYSTICK_SIZE_DP * d).roundToInt()
            val leftPx = ((if (isLandscape) JOYSTICK_MARGIN_LEFT_LAND_DP else JOYSTICK_MARGIN_LEFT_PORT_DP) * d).roundToInt()
            val bottomPx = ((if (isLandscape) JOYSTICK_MARGIN_BOTTOM_LAND_DP else JOYSTICK_MARGIN_BOTTOM_PORT_DP) * d).roundToInt()

            val lp = stick.layoutParams as? ViewGroup.MarginLayoutParams ?: return
            var changed = false
            if (lp.width != side || lp.height != side) {
                lp.width = side
                lp.height = side
                changed = true
            }
            if (lp.leftMargin != leftPx || lp.marginStart != leftPx || lp.bottomMargin != bottomPx) {
                lp.setMargins(leftPx, 0, 0, bottomPx)
                lp.marginStart = leftPx
                changed = true
            }
            if (lp is FrameLayout.LayoutParams && lp.gravity != (Gravity.BOTTOM or Gravity.START)) {
                lp.gravity = Gravity.BOTTOM or Gravity.START
                changed = true
            }
            if (changed) {
                stick.layoutParams = lp
            }
        }
    }

    private val female = avatar == R.drawable.farmer_female
    private val rawSheet = BitmapFactory.decodeResource(
        resources,
        if (female) R.drawable.farmer_female_motion else R.drawable.farmer_male_motion,
        BitmapFactory.Options().apply { inSampleSize = 2 }
    )
    private val rawFishing = BitmapFactory.decodeResource(
        resources,
        if (female) R.drawable.farmer_female_fishing else R.drawable.farmer_male_fishing,
        BitmapFactory.Options().apply { inScaled = false }
    )
    private val rawPetting = BitmapFactory.decodeResource(
        resources,
        if (female) R.drawable.farmer_female_petting else R.drawable.farmer_male_petting,
        BitmapFactory.Options().apply { inScaled = false }
    )
    private var currentStyle: PlayerStyle = initialStyle
    private var customCoatBmp: Bitmap? = decodeCustomCoat(initialStyle)
    private var idle: Bitmap = OutfitBitmapRecolorer.recolor(rawIdle, initialStyle, female, "idle")
    private var sheet: Bitmap = OutfitBitmapRecolorer.recolor(rawSheet, initialStyle, female, "sheet")
    private var fishingBmp: Bitmap = OutfitBitmapRecolorer.recolor(rawFishing, initialStyle, female, "fishing")
    private var pettingBmp: Bitmap = OutfitBitmapRecolorer.recolor(rawPetting, initialStyle, female, "petting")

    private fun decodeCustomCoat(style: PlayerStyle): Bitmap? {
        val resId = OutfitBitmapRecolorer.customFullBodyDrawable(style, female) ?: return null
        return BitmapFactory.decodeResource(
            resources,
            resId,
            BitmapFactory.Options().apply { inScaled = false }
        )
    }

    private val frames = Array(8) { i ->
        Rect(
            (i % 4) * rawSheet.width / 4,
            (i / 4) * rawSheet.height / 2,
            (i % 4 + 1) * rawSheet.width / 4,
            (i / 4 + 1) * rawSheet.height / 2
        )
    }

    // Per-pose foot baselines and horizontal centers in the original atlas cells.
    private val feet = if (female) intArrayOf(467, 462, 462, 459, 471, 471, 473, 477)
    else intArrayOf(409, 413, 406, 414, 421, 421, 419, 423)
    private val centers = if (female) intArrayOf(201, 201, 194, 198, 200, 190, 184, 196)
    else intArrayOf(233, 243, 242, 242, 238, 225, 218, 235)
    private val dest = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var phase = 0f
    private var walking = false

    fun setStyle(style: PlayerStyle) {
        currentStyle = style
        customCoatBmp = decodeCustomCoat(style)
        idle = OutfitBitmapRecolorer.recolor(rawIdle, style, female, "idle")
        sheet = OutfitBitmapRecolorer.recolor(rawSheet, style, female, "sheet")
        fishingBmp = OutfitBitmapRecolorer.recolor(rawFishing, style, female, "fishing")
        pettingBmp = OutfitBitmapRecolorer.recolor(rawPetting, style, female, "petting")
    }

    fun advance(bodyLengths: Float) {
        walking = bodyLengths > .00005f
        if (walking) phase = (phase + bodyLengths * 9f) % 4f else phase = 0f
    }

    /** Draws the original outfit-matched crouching/tending frames (poses 4 & 5) from the character's motion sheet. */
    fun drawInteracting(canvas: Canvas, x: Float, y: Float, height: Float, right: Boolean, bobPx: Float = 0f) {
        val coat = customCoatBmp
        if (coat != null) {
            drawStandaloneAnimated(canvas, coat, x, y + height * 0.04f, height * 0.94f, right, tiltDeg = if (right) 5f else -5f, bobPx = bobPx * 0.5f)
            return
        }
        val pose = if (bobPx >= 0f) 4 else 5
        drawAtlasPose(canvas, x, y, height, right, pose)
    }

    /**
     * Draws the dedicated standing-with-bamboo-rod fishing sprite (recolored to match player's outfit)
     * and returns the exact screen coordinates `(tipX, tipY)` of the bamboo rod tip for the dynamic line!
     */
    fun drawFishing(
        canvas: Canvas,
        x: Float,
        y: Float,
        height: Float,
        right: Boolean,
        rodPullDeg: Float = 0f
    ): Pair<Float, Float> {
        val bmp = fishingBmp
        val drawH = height * 1.03f
        val drawW = drawH * bmp.width / bmp.height.coerceAtLeast(1)
        // Feet stand at x ≈ 0.67 of sprite width (facing LEFT) because the bamboo rod extends left!
        val footPivotRatio = 0.67f
        val left = x - drawW * footPivotRatio
        val top = y - drawH

        canvas.save()
        if (right) canvas.scale(-1f, 1f, x, y)
        if (rodPullDeg != 0f) canvas.rotate(rodPullDeg, x, y)
        dest.set(left, top, left + drawW, y)
        canvas.drawBitmap(bmp, null, dest, paint)
        canvas.restore()

        // Bamboo rod tip lies at normalized (0.045, 0.055) in the left-facing sprite
        val localTipX = -drawW * (footPivotRatio - 0.045f)
        val localTipY = -drawH * (1f - 0.055f)
        val rad = Math.toRadians(rodPullDeg.toDouble())
        val cosA = kotlin.math.cos(rad).toFloat()
        val sinA = kotlin.math.sin(rad).toFloat()
        val rotX = localTipX * cosA - localTipY * sinA
        val rotY = localTipX * sinA + localTipY * cosA
        val finalTipX = x + (if (right) -rotX else rotX)
        val finalTipY = y + rotY
        return finalTipX to finalTipY
    }

    /**
     * Draws the dedicated kneeling-on-one-knee affectionate cat petting sprite with gentle stroking sway.
     */
    fun drawPetting(
        canvas: Canvas,
        x: Float,
        y: Float,
        height: Float,
        right: Boolean,
        strokePhase: Float = 0f
    ) {
        val bmp = pettingBmp
        val drawH = height * 0.80f
        val drawW = drawH * bmp.width / bmp.height.coerceAtLeast(1)
        val sway = kotlin.math.sin(strokePhase) * 2.2f
        canvas.save()
        if (right) canvas.scale(-1f, 1f, x, y)
        canvas.rotate(sway, x, y)
        dest.set(x - drawW * 0.56f, y - drawH, x + drawW * 0.44f, y)
        canvas.drawBitmap(bmp, null, dest, paint)
        canvas.restore()
    }

    /** Draws an explicit 4-frame walk step (0..3) or idle (-1) — ideal for animated strolling NPCs! */
    fun drawWalkStep(canvas: Canvas, x: Float, y: Float, height: Float, right: Boolean, stepIndex: Int) {
        val coat = customCoatBmp
        if (coat != null) {
            if (stepIndex < 0) {
                drawStandaloneAnimated(canvas, coat, x, y, height, right, tiltDeg = 0f, bobPx = 0f)
            } else {
                val stride = stepIndex % 4
                val bob = if (stride == 1 || stride == 3) -height * 0.032f else 0f
                val tilt = when (stride) {
                    1 -> -3.2f
                    3 -> 3.2f
                    else -> 0f
                }
                drawStandaloneAnimated(canvas, coat, x, y, height, right, tiltDeg = tilt, bobPx = bob)
            }
            return
        }
        if (stepIndex < 0) {
            drawIdle(canvas, x, y, height, right)
        } else {
            drawAtlasPose(canvas, x, y, height, right, stepIndex % 4)
        }
    }

    private fun drawStandaloneAnimated(
        canvas: Canvas,
        bmp: Bitmap,
        x: Float,
        y: Float,
        height: Float,
        right: Boolean,
        tiltDeg: Float,
        bobPx: Float
    ) {
        canvas.save()
        canvas.translate(0f, bobPx)
        if (tiltDeg != 0f) canvas.rotate(tiltDeg, x, y)
        if (right) canvas.scale(-1f, 1f, x, y)
        val width = height * bmp.width / bmp.height.coerceAtLeast(1)
        dest.set(x - width / 2f, y - height, x + width / 2f, y)
        canvas.drawBitmap(bmp, null, dest, paint)
        canvas.restore()
    }

    private fun drawIdle(canvas: Canvas, x: Float, y: Float, height: Float, right: Boolean) {
        val coat = customCoatBmp
        if (coat != null) {
            drawStandaloneAnimated(canvas, coat, x, y, height, right, tiltDeg = 0f, bobPx = 0f)
            return
        }
        canvas.save()
        if (right) canvas.scale(-1f, 1f, x, y)
        val width = height * idle.width / idle.height.coerceAtLeast(1)
        dest.set(x - width / 2, y - height, x + width / 2, y)
        canvas.drawBitmap(idle, null, dest, paint)
        canvas.restore()
    }

    private fun drawAtlasPose(canvas: Canvas, x: Float, y: Float, height: Float, right: Boolean, pose: Int) {
        val coat = customCoatBmp
        if (coat != null) {
            val isWalk = pose in 0..3
            val bob = if (isWalk && (pose == 1 || pose == 3)) -height * 0.032f else 0f
            val tilt = when {
                pose == 1 -> -3.2f
                pose == 3 -> 3.2f
                pose == 4 || pose == 5 -> if (right) 5f else -5f
                else -> 0f
            }
            val crouchScale = if (pose == 4 || pose == 5) 0.94f else 1f
            drawStandaloneAnimated(canvas, coat, x, y, height * crouchScale, right, tiltDeg = tilt, bobPx = bob)
            return
        }
        canvas.save()
        if (right) canvas.scale(-1f, 1f, x, y)
        val scale = height / (if (female) 454f else 407f)
        val w = if (female) 384f else 443.5f
        val h = if (female) 512f else 443.5f
        val left = x - centers[pose] * scale
        val top = y - feet[pose] * scale
        dest.set(left, top, left + w * scale, top + h * scale)
        canvas.drawBitmap(sheet, frames[pose], dest, paint)
        canvas.restore()
    }

    fun draw(
        canvas: Canvas,
        x: Float,
        y: Float,
        height: Float,
        right: Boolean,
        lift: Float = 0f,
        handling: Boolean = false
    ) {
        val step = floor(phase).toInt()
        val pose = when {
            handling && lift < .38f -> 4
            handling && lift < .82f -> 5
            lift > 0f -> if (walking && step >= 2) 7 else 6
            walking -> step
            else -> -1
        }
        if (pose < 0) {
            drawIdle(canvas, x, y, height, right)
        } else {
            drawAtlasPose(canvas, x, y, height, right, pose)
        }
    }
}
