package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * Studio-quality 2.5D Hand-Painted Botanical Farm Renderer:
 * 1. Authentic wooden-framed soil plot sprites across 3 distinct soil moisture/fertility states:
 *    - DRY_UNTILLED: sun-parched cracked drought earth (`farm_soil_dry`)
 *    - TILLED_DRY / PLANTED_DRY: freshly plowed warm chestnut 3-furrow fertile loam (`farm_soil_tilled`)
 *    - PLANTED_WET: deep moist dark-espresso watered fertile loam (`farm_soil_wet`)
 * 2. Hand-painted 2.5D crop & flower sprites (`assets/farm_crops/<crop>.png`) across all growth stages
 *    with soft furrow root shadows, organic breeze sway, morning-dew droplets, and harvest sparkles.
 */
object FarmBotanicalRenderer {

    enum class SoilVisualState {
        DRY_UNTILLED,
        TILLED_DRY,
        PLANTED_DRY,
        PLANTED_WET
    }

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val destRect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x4E1D1208, 0x221D1208, 0x001D1208),
            floatArrayOf(0f, 0.60f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private var soilDryBmp: Bitmap? = null
    private var soilTilledBmp: Bitmap? = null
    private var soilWetBmp: Bitmap? = null
    private var sproutStageBmp: Bitmap? = null
    private var growingStageBmp: Bitmap? = null
    private val ripeCropBitmaps = HashMap<FarmCrop, Bitmap>(16)

    fun ensureLoaded(context: Context) {
        if (soilDryBmp != null && soilDryBmp?.isRecycled == false && ripeCropBitmaps.size == FarmCrop.entries.size) {
            return
        }
        val res = context.resources
        val noScaleOpts = BitmapFactory.Options().apply { inScaled = false }
        soilDryBmp = BitmapFactory.decodeResource(res, R.drawable.farm_soil_dry, noScaleOpts)
        soilTilledBmp = BitmapFactory.decodeResource(res, R.drawable.farm_soil_tilled, noScaleOpts)
        soilWetBmp = BitmapFactory.decodeResource(res, R.drawable.farm_soil_wet, noScaleOpts)

        sproutStageBmp = decodeAssetCrop(context, "stage_sprout.png")
        growingStageBmp = decodeAssetCrop(context, "stage_growing.png")
        for (crop in FarmCrop.entries) {
            val fileName = "${crop.name.lowercase(Locale.US)}.png"
            decodeAssetCrop(context, fileName)?.let { ripeCropBitmaps[crop] = it }
        }
    }

    private fun decodeAssetCrop(context: Context, fileName: String): Bitmap? =
        runCatching {
            context.assets.open("farm_crops/$fileName").use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()

    /**
     * Draws a soft sunlit ground cushion beneath an unlocked 3×2 garden plot zone so all 6
     * wooden-framed soil beds sit grounded naturally on the meadow lawn.
     */
    fun drawUnlockedZoneGroundCushion(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        scale: Float
    ) {
        val pad = 6f * scale
        fill.color = 0x2E243414
        canvas.drawRoundRect(
            left - pad * 0.5f,
            top + pad * 0.4f,
            right + pad * 0.9f,
            bottom + pad * 1.25f,
            14f * scale,
            14f * scale,
            fill
        )
        fill.color = 0x335B4124
        canvas.drawRoundRect(
            left - 2f * scale,
            top - 2f * scale,
            right + 2f * scale,
            bottom + 3f * scale,
            12f * scale,
            12f * scale,
            fill
        )
    }

    /**
     * Draws one hand-painted 2.5D wooden-framed soil plot sprite:
     * - DRY_UNTILLED: parched cracked dry ochre earth
     * - TILLED_DRY / PLANTED_DRY: rich plowed chestnut-brown 3-furrow fertile loam
     * - PLANTED_WET: deep moist dark-espresso watered fertile loam
     */
    fun drawSoilTile(
        context: Context,
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        state: SoilVisualState,
        scale: Float
    ) {
        ensureLoaded(context)
        val bmp = when (state) {
            SoilVisualState.DRY_UNTILLED -> soilDryBmp
            SoilVisualState.TILLED_DRY,
            SoilVisualState.PLANTED_DRY -> soilTilledBmp
            SoilVisualState.PLANTED_WET -> soilWetBmp
        } ?: return

        // Soft contact shadow under the raised wooden timber frame
        fill.color = 0x341E150A
        canvas.drawRoundRect(
            left + 1.5f * scale,
            top + 3.5f * scale,
            right + 2.8f * scale,
            bottom + 4.2f * scale,
            7f * scale,
            7f * scale,
            fill
        )

        destRect.set(left, top, right, bottom)
        canvas.drawBitmap(bmp, null, destRect, bmpPaint)
    }

    /**
     * Draws 3 depth-ordered, gently swaying hand-painted 2.5D botanical crop clusters nestled
     * right into the 3 soil furrows of a planted wooden bed.
     */
    fun drawPlantedCrops(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plotIndex: Int,
        crop: FarmCrop,
        stage: Int, // 0 = sprout, 1 = growing leafy bush, 2 = ripe harvest-ready!
        watered: Boolean,
        ready: Boolean,
        scale: Float,
        nowMs: Long
    ) {
        ensureLoaded(context)
        val sprite = when (stage) {
            0 -> sproutStageBmp
            1 -> growingStageBmp
            else -> ripeCropBitmaps[crop] ?: growingStageBmp
        } ?: return

        val baseHeightWorld = when (stage) {
            0 -> 27f
            1 -> 42f
            else -> when (crop) {
                FarmCrop.CORN, FarmCrop.SUNFLOWER, FarmCrop.OATS -> 60f
                FarmCrop.TOMATO, FarmCrop.TULIP, FarmCrop.GARDEN_ROSE, FarmCrop.ROYAL_CATNIP -> 52f
                FarmCrop.CARROT, FarmCrop.CAT_GRASS -> 49f
                FarmCrop.PUMPKIN, FarmCrop.STRAWBERRY, FarmCrop.SWEET_POTATO -> 46f
            }
        }
        val footRatio = when (stage) {
            0 -> 0.92f
            1 -> 0.88f
            else -> when (crop) {
                FarmCrop.CARROT, FarmCrop.SWEET_POTATO -> 0.94f
                FarmCrop.PUMPKIN, FarmCrop.STRAWBERRY -> 0.86f
                else -> 0.91f
            }
        }

        val tSec = nowMs / 1000f
        // 3 natural staggered furrow spots (back-left, back-right, front-center) sorted back-to-front!
        val spots = arrayOf(
            Triple(-25f, -6.5f, 0.90f),
            Triple(25f, -5.5f, 0.93f),
            Triple(1.5f, 12.5f, 1.00f)
        )

        val aspect = sprite.width.toFloat() / sprite.height.coerceAtLeast(1).toFloat()
        for ((idx, spot) in spots.withIndex()) {
            val seed = plotIndex * 19 + idx * 37
            val jitterX = (ProceduralNoise.hash2D(seed, 3) - 0.5f) * 4.5f
            val jitterY = (ProceduralNoise.hash2D(seed, 7) - 0.5f) * 2.5f
            val px = cx + (spot.first + jitterX) * scale
            val py = cy + (spot.second + jitterY) * scale
            val hPx = baseHeightWorld * spot.third * scale
            val wPx = hPx * aspect
            val swayDeg = sin(tSec * 2.05f + seed * 0.65f) * (if (stage == 0) 1.4f else 2.2f)
            val flip = ((plotIndex + idx) and 1) == 1 && crop != FarmCrop.PUMPKIN

            // Soft root contact shadow in the soil furrow
            drawRootShadow(canvas, px, py + 1.5f * scale, wPx * 0.36f, hPx * 0.13f)

            destRect.set(
                px - wPx * 0.5f,
                py - hPx * footRatio,
                px + wPx * 0.5f,
                py + hPx * (1f - footRatio)
            )
            canvas.save()
            canvas.rotate(swayDeg, px, py)
            if (flip) canvas.scale(-1f, 1f, px, py)
            canvas.drawBitmap(sprite, null, destRect, bmpPaint)
            canvas.restore()
        }

        // Glistening morning-dew droplets on freshly watered growing crops
        if (watered && !ready) {
            for (d in 0..3) {
                val dx = cx + (-26f + d * 17f) * scale
                val dy = cy + (if (d % 2 == 0) -14f else 4f) * scale
                val shimmer = 0.65f + 0.35f * sin(tSec * 3.8f + d * 1.4f)
                fill.color = Color.argb((185 * shimmer).toInt(), 168, 232, 255)
                canvas.drawCircle(dx, dy, 2.4f * scale, fill)
                fill.color = Color.argb((235 * shimmer).toInt(), 255, 255, 255)
                canvas.drawCircle(dx - 0.7f * scale, dy - 0.7f * scale, 0.95f * scale, fill)
            }
        }

        // Soft golden harvest sparkles rising from ripe produce
        if (ready) {
            for (m in 0..3) {
                val phase = ((tSec * 0.52f + plotIndex * 0.21f + m * 0.25f) % 1f)
                val mx = cx + (-27f + m * 18f + sin(tSec * 2.4f + m).toFloat() * 4f) * scale
                val my = cy - (14f + phase * 28f) * scale
                val a = (sin(phase * PI.toFloat()) * 225f).toInt().coerceIn(0, 255)
                fill.color = Color.argb(a, 255, 244, 165)
                canvas.drawCircle(mx, my, (2.0f + (1f - phase) * 1.4f) * scale, fill)
            }
        }
    }

    private fun drawRootShadow(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx.coerceAtLeast(1f), ry.coerceAtLeast(1f))
        canvas.drawCircle(0f, 0f, 1f, shadowPaint)
        canvas.restore()
    }
}
