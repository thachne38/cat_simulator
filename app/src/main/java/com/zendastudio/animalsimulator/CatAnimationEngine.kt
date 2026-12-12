package com.zendastudio.animalsimulator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.sin

/**
 * Unified silky-smooth Cat Animation & Rendering Pipeline used across LivingRoom, Park & Previews:
 * - Foot-anchored organic breathing, stride bounce, munching squash, pounce arcs & purr sway.
 * - Periodic natural eye blinks & happy rosy blush.
 * - Synchronized Back Outfits -> Breed/Fur Cat Sprite -> World Breed Markings -> Front Outfits -> Ambient FX (Zzz / bubbles / purr notes).
 */
object CatAnimationEngine {
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bubbleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xCCFFFFFF.toInt()
    }

    fun drawAnimatedCat(
        canvas: Canvas,
        bmp: Bitmap,
        bounds: RectF,
        state: CatState,
        facingLeft: Boolean,
        breed: CatBreed,
        furColor: CatFurColor,
        timeSec: Float,
        seedOffset: Float = 0f,
        walkPhase: Float = 0f,
        happy: Boolean = false,
        backOutfit: CatOutfit? = null,
        neckOutfit: CatOutfit? = null,
        glassesOutfit: CatOutfit? = null,
        hatOutfit: CatOutfit? = null,
        drawAmbientFx: Boolean = true,
        isDedicatedBreedSprite: Boolean = false,
        visualPose: CatVisualPose? = null
    ) {
        val t = timeSec + seedOffset
        val footX = bounds.centerX()
        val footY = bounds.bottom
        val s = bounds.width() / 205f
        val resolvedPose = CatPoseAnchorRegistry.resolveVisualPose(state, facingLeft, visualPose)

        var scaleX = 1f
        var scaleY = 1f
        var offsetY = 0f
        var tiltDeg = 0f

        when (state) {
            CatState.IDLE -> {
                val breath = sin(t * 2.6f)
                scaleX = 1f + breath * 0.018f
                scaleY = 1f - breath * 0.018f
                tiltDeg = sin(t * 1.15f) * 1.0f
            }
            CatState.MOVING -> {
                val stride = abs(sin(walkPhase * 1.57f))
                offsetY = -stride * 5.2f * s
                scaleX = 1f + (0.5f - stride) * 0.032f
                scaleY = 1f + (stride - 0.5f) * 0.036f
                tiltDeg = (if (facingLeft) -1f else 1f) * (1.8f + stride * 1.4f)
            }
            CatState.EATING -> {
                val munch = sin(t * 9.5f)
                scaleX = 1f + munch * 0.032f
                scaleY = 1f - munch * 0.036f
                tiltDeg = munch * 1.8f
            }
            CatState.PLAYING -> {
                val hop = abs(sin(t * 6.4f))
                offsetY = -hop * 12f * s
                scaleX = 1f + (0.5f - hop) * 0.05f
                scaleY = 1f + (hop - 0.5f) * 0.06f
                tiltDeg = sin(t * 6.4f) * 4.2f
            }
            CatState.RELAXING -> {
                val purr = sin(t * 3.1f)
                scaleX = 1f + purr * 0.022f
                scaleY = 1f - purr * 0.020f
                tiltDeg = sin(t * 1.5f) * 1.2f
            }
            CatState.SLEEPING -> {
                val slumber = sin(t * 1.65f)
                scaleX = 1f + slumber * 0.030f
                scaleY = 1f - slumber * 0.026f
            }
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE, CatState.BATH_DRY -> {
                val wiggle = sin(t * 11f)
                scaleX = 1f + wiggle * 0.024f
                scaleY = 1f - wiggle * 0.024f
                tiltDeg = wiggle * 2.2f
            }
        }

        if (happy) {
            val joy = abs(sin(t * 7.5f))
            offsetY -= joy * 4.5f * s
            scaleX += 0.02f * joy
            scaleY += 0.02f * (1f - joy)
        }

        // Natural periodic blink (~0.14s every 3.6s) only on open-eyed poses
        val blinkCycle = (t % 3.6f)
        val openEyedPose = resolvedPose == CatVisualPose.SIT ||
            resolvedPose == CatVisualPose.WALK_LEFT ||
            resolvedPose == CatVisualPose.WALK_RIGHT
        val blinking = openEyedPose && blinkCycle > 3.44f

        canvas.save()
        canvas.translate(0f, offsetY)
        canvas.rotate(tiltDeg, footX, footY)
        canvas.scale(scaleX, scaleY, footX, footY)

        CatFashionRenderer.drawBackOutfit(
            canvas = canvas,
            catBounds = bounds,
            state = state,
            facingLeft = facingLeft,
            backOutfit = backOutfit,
            visualPose = resolvedPose,
            timeSec = t,
            walkPhase = walkPhase,
            happy = happy
        )

        spritePaint.colorFilter = CatBreedRenderer.resolveColorFilter(breed, furColor, isDedicatedBreedSprite)
        canvas.drawBitmap(bmp, null, bounds, spritePaint)
        spritePaint.colorFilter = null

        CatBreedRenderer.drawBreedOverlay(
            canvas = canvas,
            bounds = bounds,
            breed = breed,
            state = state,
            facingLeft = facingLeft,
            blinking = blinking,
            happyBlush = happy || resolvedPose == CatVisualPose.RELAX || resolvedPose == CatVisualPose.PET,
            visualPose = resolvedPose
        )

        CatFashionRenderer.drawFrontOutfits(
            canvas = canvas,
            catBounds = bounds,
            state = state,
            facingLeft = facingLeft,
            neckOutfit = neckOutfit,
            glassesOutfit = glassesOutfit,
            hatOutfit = hatOutfit,
            backOutfit = backOutfit,
            visualPose = resolvedPose,
            timeSec = t,
            walkPhase = walkPhase,
            happy = happy
        )

        canvas.restore()

        if (!drawAmbientFx) return

        // Organic Ambient Micro-FX (Sleeping Zzz, Bath Bubbles, Happy Purr Notes)
        when (state) {
            CatState.SLEEPING -> {
                for (i in 0..1) {
                    val p = ((t * 0.42f + i * 0.5f) % 1f)
                    val zx = bounds.centerX() + (18f + p * 22f) * s
                    val zy = bounds.top + (24f - p * 44f) * s
                    fxPaint.color = Color.argb(((1f - p) * 210).toInt(), 92, 134, 196)
                    fxPaint.textSize = (13f + p * 8f) * s
                    canvas.drawText(if (i == 0) "z" else "Z", zx, zy, fxPaint)
                }
            }
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE -> {
                bubbleStroke.strokeWidth = (1.5f * s).coerceAtLeast(1f)
                for (i in 0..3) {
                    val p = ((t * 0.65f + i * 0.25f) % 1f)
                    val bx = bounds.centerX() + sin((t * 2f + i * 1.7f).toDouble()).toFloat() * 34f * s
                    val by = bounds.bottom - (20f + p * 85f) * s
                    val r = (4.5f + (i % 3) * 2.2f) * s
                    bubbleFill.color = Color.argb(((1f - p) * 145).toInt(), 210, 245, 255)
                    canvas.drawCircle(bx, by, r, bubbleFill)
                    canvas.drawCircle(bx, by, r, bubbleStroke)
                }
            }
            CatState.RELAXING -> {
                val p = (t * 0.48f) % 1f
                val nx = bounds.centerX() + sin((t * 2.5f).toDouble()).toFloat() * 14f * s
                val ny = bounds.top + (10f - p * 30f) * s
                fxPaint.color = Color.argb(((1f - p) * 200).toInt(), 236, 108, 148)
                fxPaint.textSize = 15f * s
                canvas.drawText("♪", nx, ny, fxPaint)
            }
            else -> {}
        }
    }
}
