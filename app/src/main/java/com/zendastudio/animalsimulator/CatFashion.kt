package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * Row-normalized RGB color matrices transform the orange fur (high R, medium G, low B)
 * while keeping white (R=G=B=255) pure white and dark outlines (low R,G,B) dark!
 */
enum class CatFurColor(
    val id: String,
    val title: String,
    val icon: String,
    val price: Int,
    val previewHex: String,
    val matrixArray: FloatArray?
) {
    ORANGE(
        "orange",
        "Cam Ấm Áp",
        "🧡",
        0,
        "#FF9800",
        null
    ),
    BRITISH_GRAY(
        "british_gray",
        "Xám Anh Quốc",
        "🩶",
        80,
        "#90A4AE",
        floatArrayOf(
            0.35f, 0.45f, 0.20f, 0f, 0f,
            0.35f, 0.45f, 0.20f, 0f, 0f,
            0.38f, 0.45f, 0.17f, 0f, 5f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SAKURA_PINK(
        "sakura_pink",
        "Hồng Anh Đào",
        "🩷",
        100,
        "#F48FB1",
        floatArrayOf(
            0.85f, 0.15f, 0.00f, 0f, 0f,
            0.15f, 0.55f, 0.30f, 0f, 0f,
            0.55f, 0.25f, 0.20f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    GOLDEN_SUN(
        "golden_sun",
        "Vàng Nắng Mai",
        "💛",
        90,
        "#FFD54F",
        floatArrayOf(
            0.90f, 0.10f, 0.00f, 0f, 0f,
            0.45f, 0.55f, 0.00f, 0f, 0f,
            0.00f, 0.20f, 0.80f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SKY_BLUE(
        "sky_blue",
        "Xanh Da Trời",
        "🩵",
        120,
        "#4FC3F7",
        floatArrayOf(
            0.10f, 0.35f, 0.55f, 0f, 0f,
            0.25f, 0.55f, 0.20f, 0f, 0f,
            0.70f, 0.20f, 0.10f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CREAM_WHITE(
        "cream_white",
        "Trắng Kem Sữa",
        "🤍",
        110,
        "#FFF8E1",
        floatArrayOf(
            0.65f, 0.25f, 0.10f, 0f, 15f,
            0.55f, 0.35f, 0.10f, 0f, 15f,
            0.45f, 0.35f, 0.20f, 0f, 15f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    LAVENDER_PURPLE(
        "lavender_purple",
        "Tím Oải Hương",
        "💜",
        130,
        "#B39DDB",
        floatArrayOf(
            0.55f, 0.25f, 0.20f, 0f, 0f,
            0.15f, 0.45f, 0.40f, 0f, 0f,
            0.65f, 0.20f, 0.15f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    );

    val colorFilter: ColorMatrixColorFilter? by lazy {
        matrixArray?.let { ColorMatrixColorFilter(ColorMatrix(it)) }
    }

    companion object {
        fun fromId(id: String?): CatFurColor = entries.find { it.id == id } ?: ORANGE
    }
}

enum class OutfitSlot {
    HAT,
    GLASSES,
    NECK,
    BACK
}

enum class CatOutfit(
    val id: String,
    val slot: OutfitSlot,
    val icon: String,
    val price: Int
) {
    // Hats (Trên đầu)
    CROWN("crown", OutfitSlot.HAT, "👑", 120),
    WITCH_HAT("witch_hat", OutfitSlot.HAT, "🧙", 110),
    BUNNY_EARS("bunny_ears", OutfitSlot.HAT, "🐰", 95),
    STRAW_HAT("straw_hat", OutfitSlot.HAT, "👒", 85),

    // Glasses (Trên mắt)
    COOL_SUNGLASSES("cool_sunglasses", OutfitSlot.GLASSES, "🕶️", 90),
    ROUND_GLASSES("round_glasses", OutfitSlot.GLASSES, "👓", 80),

    // Neck (Ở cổ)
    RED_BOW("red_bow", OutfitSlot.NECK, "🎀", 70),
    WINTER_SCARF("winter_scarf", OutfitSlot.NECK, "🧣", 95),
    GOLD_BELL("gold_bell", OutfitSlot.NECK, "🔔", 100),

    // Back (Ở lưng)
    ANGEL_WINGS("angel_wings", OutfitSlot.BACK, "🪽", 180),
    HERO_CAPE("hero_cape", OutfitSlot.BACK, "🦸", 150);

    companion object {
        fun fromId(id: String?): CatOutfit? = entries.find { it.id == id }
    }
}

data class CatPoseAnchors(
    val headTop: PointF,
    val eyesCenter: PointF,
    val neckCenter: PointF,
    val backCenter: PointF,
    val isSideProfileLeft: Boolean = false,
    val isSideProfileRight: Boolean = false
)

object CatFashionRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3E2723")
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    /**
     * Returns normalized anchor coordinates [0..1] inside the cat sprite bounds for each CatState & facing direction.
     */
    fun getAnchorsForPose(state: CatState, facingLeft: Boolean): CatPoseAnchors {
        return when (state) {
            CatState.IDLE, CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE -> CatPoseAnchors(
                headTop = PointF(0.495f, 0.172f),
                eyesCenter = PointF(0.495f, 0.325f),
                neckCenter = PointF(0.495f, 0.492f),
                backCenter = PointF(0.495f, 0.560f)
            )
            CatState.MOVING -> if (facingLeft) {
                CatPoseAnchors(
                    headTop = PointF(0.280f, 0.255f),
                    eyesCenter = PointF(0.220f, 0.345f),
                    neckCenter = PointF(0.300f, 0.485f),
                    backCenter = PointF(0.545f, 0.455f),
                    isSideProfileLeft = true
                )
            } else {
                CatPoseAnchors(
                    headTop = PointF(0.720f, 0.255f),
                    eyesCenter = PointF(0.780f, 0.345f),
                    neckCenter = PointF(0.700f, 0.485f),
                    backCenter = PointF(0.455f, 0.455f),
                    isSideProfileRight = true
                )
            }
            CatState.EATING -> CatPoseAnchors(
                headTop = PointF(0.285f, 0.370f),
                eyesCenter = PointF(0.278f, 0.555f),
                neckCenter = PointF(0.435f, 0.520f),
                backCenter = PointF(0.615f, 0.395f)
            )
            CatState.PLAYING -> CatPoseAnchors(
                headTop = PointF(0.435f, 0.290f),
                eyesCenter = PointF(0.388f, 0.485f),
                neckCenter = PointF(0.425f, 0.635f),
                backCenter = PointF(0.715f, 0.450f)
            )
            CatState.RELAXING, CatState.BATH_DRY -> CatPoseAnchors(
                headTop = PointF(0.370f, 0.280f),
                eyesCenter = PointF(0.370f, 0.445f),
                neckCenter = PointF(0.370f, 0.600f),
                backCenter = PointF(0.675f, 0.460f)
            )
            CatState.SLEEPING -> CatPoseAnchors(
                headTop = PointF(0.355f, 0.300f),
                eyesCenter = PointF(0.370f, 0.475f),
                neckCenter = PointF(0.415f, 0.585f),
                backCenter = PointF(0.645f, 0.435f)
            )
        }
    }

    private fun isWetBathState(state: CatState): Boolean =
        state == CatState.BATH_TUB || state == CatState.BATH_SOAP || state == CatState.BATH_RINSE

    /**
     * Draws back-slot accessories (Wings, Cape) behind or on the cat's back.
     */
    fun drawBackOutfit(
        canvas: Canvas,
        catBounds: RectF,
        state: CatState,
        facingLeft: Boolean,
        backOutfit: CatOutfit?
    ) {
        if (backOutfit == null || isWetBathState(state)) return
        val anchors = getAnchorsForPose(state, facingLeft)
        val bx = catBounds.left + anchors.backCenter.x * catBounds.width()
        val by = catBounds.top + anchors.backCenter.y * catBounds.height()
        val scale = catBounds.width() / 205f
        drawOutfitAt(canvas, backOutfit, bx, by, scale, anchors)
    }

    /**
     * Draws front/top accessories (Neck, Glasses, Hat) on top of the cat sprite.
     */
    fun drawFrontOutfits(
        canvas: Canvas,
        catBounds: RectF,
        state: CatState,
        facingLeft: Boolean,
        neckOutfit: CatOutfit?,
        glassesOutfit: CatOutfit?,
        hatOutfit: CatOutfit?
    ) {
        if (isWetBathState(state)) return
        val anchors = getAnchorsForPose(state, facingLeft)
        val scale = catBounds.width() / 205f

        neckOutfit?.let {
            val nx = catBounds.left + anchors.neckCenter.x * catBounds.width()
            val ny = catBounds.top + anchors.neckCenter.y * catBounds.height()
            drawOutfitAt(canvas, it, nx, ny, scale, anchors)
        }

        glassesOutfit?.let {
            val gx = catBounds.left + anchors.eyesCenter.x * catBounds.width()
            val gy = catBounds.top + anchors.eyesCenter.y * catBounds.height()
            drawOutfitAt(canvas, it, gx, gy, scale, anchors)
        }

        hatOutfit?.let {
            val hx = catBounds.left + anchors.headTop.x * catBounds.width()
            val hy = catBounds.top + anchors.headTop.y * catBounds.height()
            drawOutfitAt(canvas, it, hx, hy, scale, anchors)
        }
    }

    fun drawOutfitAt(
        canvas: Canvas,
        outfit: CatOutfit,
        cx: Float,
        cy: Float,
        scale: Float,
        anchors: CatPoseAnchors? = null
    ) {
        strokePaint.strokeWidth = (2.8f * scale).coerceAtLeast(0.85f)

        when (outfit) {
            CatOutfit.CROWN -> {
                val w = 24f * scale
                val h = 20f * scale
                path.reset()
                path.moveTo(cx - w, cy + h * 0.2f)
                path.lineTo(cx - w * 1.1f, cy - h * 0.7f)
                path.lineTo(cx - w * 0.45f, cy - h * 0.2f)
                path.lineTo(cx, cy - h)
                path.lineTo(cx + w * 0.45f, cy - h * 0.2f)
                path.lineTo(cx + w * 1.1f, cy - h * 0.7f)
                path.lineTo(cx + w, cy + h * 0.2f)
                path.close()
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                // Ruby gem in center
                fillPaint.color = Color.parseColor("#E53935")
                canvas.drawCircle(cx, cy - h * 0.25f, 4f * scale, fillPaint)
            }

            CatOutfit.WITCH_HAT -> {
                val w = 32f * scale
                val h = 34f * scale
                // Brim
                fillPaint.color = Color.parseColor("#5E35B1")
                canvas.drawOval(cx - w, cy - h * 0.15f, sx(cx, w), cy + h * 0.25f, fillPaint)
                canvas.drawOval(cx - w, cy - h * 0.15f, sx(cx, w), cy + h * 0.25f, strokePaint)
                // Cone
                path.reset()
                path.moveTo(cx - w * 0.58f, cy)
                path.lineTo(cx + w * 0.15f, cy - h)
                path.lineTo(cx + w * 0.58f, cy)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                // Gold ribbon
                fillPaint.color = Color.parseColor("#FFD54F")
                rect.set(cx - w * 0.52f, cy - h * 0.22f, cx + w * 0.52f, cy - h * 0.05f)
                canvas.drawRoundRect(rect, 3f * scale, 3f * scale, fillPaint)
            }

            CatOutfit.BUNNY_EARS -> {
                val ew = 10f * scale
                val eh = 28f * scale
                // Left ear
                fillPaint.color = Color.parseColor("#FFFFFF")
                canvas.drawOval(cx - ew * 2.1f, cy - eh, cx - ew * 0.4f, cy + 4f * scale, fillPaint)
                canvas.drawOval(cx - ew * 2.1f, cy - eh, cx - ew * 0.4f, cy + 4f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                canvas.drawOval(cx - ew * 1.75f, cy - eh * 0.82f, cx - ew * 0.75f, cy - 2f * scale, fillPaint)
                // Right ear
                fillPaint.color = Color.parseColor("#FFFFFF")
                canvas.drawOval(cx + ew * 0.4f, cy - eh, cx + ew * 2.1f, cy + 4f * scale, fillPaint)
                canvas.drawOval(cx + ew * 0.4f, cy - eh, cx + ew * 2.1f, cy + 4f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                canvas.drawOval(cx + ew * 0.75f, cy - eh * 0.82f, cx + ew * 1.75f, cy - 2f * scale, fillPaint)
            }

            CatOutfit.STRAW_HAT -> {
                val w = 34f * scale
                val h = 18f * scale
                fillPaint.color = Color.parseColor("#FFE082")
                // Brim
                canvas.drawOval(cx - w, cy - h * 0.25f, cx + w, cy + h * 0.4f, fillPaint)
                canvas.drawOval(cx - w, cy - h * 0.25f, cx + w, cy + h * 0.4f, strokePaint)
                // Dome
                rect.set(cx - w * 0.6f, cy - h * 0.95f, cx + w * 0.6f, cy + h * 0.1f)
                canvas.drawOval(rect, fillPaint)
                canvas.drawOval(rect, strokePaint)
                // Red ribbon band
                fillPaint.color = Color.parseColor("#E53935")
                rect.set(cx - w * 0.58f, cy - h * 0.25f, cx + w * 0.58f, cy - h * 0.02f)
                canvas.drawRoundRect(rect, 4f * scale, 4f * scale, fillPaint)
            }

            CatOutfit.COOL_SUNGLASSES -> {
                val isSide = anchors?.isSideProfileLeft == true || anchors?.isSideProfileRight == true
                fillPaint.color = Color.parseColor("#212121")
                if (isSide) {
                    val lw = 14f * scale
                    val lh = 10f * scale
                    rect.set(cx - lw, cy - lh, cx + lw, cy + lh)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, fillPaint)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, strokePaint)
                } else {
                    val lw = 16f * scale
                    val lh = 11f * scale
                    val gap = 4f * scale
                    rect.set(cx - gap - lw * 2f, cy - lh, cx - gap, cy + lh)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, fillPaint)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, strokePaint)

                    rect.set(cx + gap, cy - lh, cx + gap + lw * 2f, cy + lh)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, fillPaint)
                    canvas.drawRoundRect(rect, 4f * scale, 4f * scale, strokePaint)
                    // Bridge
                    canvas.drawLine(cx - gap, cy - 2f * scale, cx + gap, cy - 2f * scale, strokePaint)
                    // White lens shine
                    fillPaint.color = Color.parseColor("#88FFFFFF")
                    canvas.drawCircle(cx - gap - lw * 1.4f, cy - lh * 0.3f, 2.5f * scale, fillPaint)
                    canvas.drawCircle(cx + gap + lw * 0.6f, cy - lh * 0.3f, 2.5f * scale, fillPaint)
                }
            }

            CatOutfit.ROUND_GLASSES -> {
                val isSide = anchors?.isSideProfileLeft == true || anchors?.isSideProfileRight == true
                fillPaint.color = Color.parseColor("#4481D4FA")
                if (isSide) {
                    val r = 12f * scale
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, strokePaint)
                } else {
                    val r = 14f * scale
                    val offset = 17f * scale
                    canvas.drawCircle(cx - offset, cy, r, fillPaint)
                    canvas.drawCircle(cx - offset, cy, r, strokePaint)
                    canvas.drawCircle(cx + offset, cy, r, fillPaint)
                    canvas.drawCircle(cx + offset, cy, r, strokePaint)
                    canvas.drawLine(cx - offset + r, cy, cx + offset - r, cy, strokePaint)
                }
            }

            CatOutfit.RED_BOW -> {
                val w = 18f * scale
                val h = 12f * scale
                fillPaint.color = Color.parseColor("#E53935")
                // Left wing of bow
                path.reset()
                path.moveTo(cx, cy)
                path.lineTo(cx - w, cy - h)
                path.lineTo(cx - w, cy + h)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                // Right wing of bow
                path.reset()
                path.moveTo(cx, cy)
                path.lineTo(cx + w, cy - h)
                path.lineTo(cx + w, cy + h)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                // Center knot
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(cx, cy, 6f * scale, fillPaint)
                canvas.drawCircle(cx, cy, 6f * scale, strokePaint)
            }

            CatOutfit.WINTER_SCARF -> {
                val w = 26f * scale
                val h = 11f * scale
                fillPaint.color = Color.parseColor("#D32F2F")
                rect.set(cx - w, cy - h * 0.7f, cx + w, cy + h * 0.7f)
                canvas.drawRoundRect(rect, 8f * scale, 8f * scale, fillPaint)
                canvas.drawRoundRect(rect, 8f * scale, 8f * scale, strokePaint)
                // Hanging scarf tail
                rect.set(cx + w * 0.15f, cy + h * 0.2f, cx + w * 0.65f, cy + h * 2.3f)
                canvas.drawRoundRect(rect, 5f * scale, 5f * scale, fillPaint)
                canvas.drawRoundRect(rect, 5f * scale, 5f * scale, strokePaint)
            }

            CatOutfit.GOLD_BELL -> {
                val w = 22f * scale
                // Red collar strap
                fillPaint.color = Color.parseColor("#E53935")
                rect.set(cx - w, cy - 5f * scale, cx + w, cy + 4f * scale)
                canvas.drawRoundRect(rect, 5f * scale, 5f * scale, fillPaint)
                canvas.drawRoundRect(rect, 5f * scale, 5f * scale, strokePaint)
                // Golden bell
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(cx, cy + 7f * scale, 9f * scale, fillPaint)
                canvas.drawCircle(cx, cy + 7f * scale, 9f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#5D4037")
                canvas.drawCircle(cx, cy + 9f * scale, 2.5f * scale, fillPaint)
            }

            CatOutfit.ANGEL_WINGS -> {
                val w = 44f * scale
                val h = 28f * scale
                fillPaint.color = Color.parseColor("#F5F5F5")
                // Left wing
                canvas.drawOval(cx - w * 1.15f, cy - h, cx - w * 0.15f, cy + h * 0.4f, fillPaint)
                canvas.drawOval(cx - w * 1.15f, cy - h, cx - w * 0.15f, cy + h * 0.4f, strokePaint)
                // Right wing
                canvas.drawOval(cx + w * 0.15f, cy - h, cx + w * 1.15f, cy + h * 0.4f, fillPaint)
                canvas.drawOval(cx + w * 0.15f, cy - h, cx + w * 1.15f, cy + h * 0.4f, strokePaint)
            }

            CatOutfit.HERO_CAPE -> {
                val w = 36f * scale
                val h = 38f * scale
                fillPaint.color = Color.parseColor("#E53935")
                path.reset()
                path.moveTo(cx - w * 0.45f, cy - h * 0.4f)
                path.lineTo(cx + w * 0.45f, cy - h * 0.4f)
                path.lineTo(cx + w, cy + h * 0.8f)
                path.lineTo(cx - w, cy + h * 0.8f)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    private fun sx(cx: Float, w: Float): Float = cx + w
}

/**
 * Custom View that renders either a CatOutfit or a CatFurColor swatch inside the Wardrobe/Shop grid.
 */
class FashionPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var outfit: CatOutfit? = null
        set(value) {
            field = value
            invalidate()
        }

    var furColor: CatFurColor? = null
        set(value) {
            field = value
            invalidate()
        }

    var breed: CatBreed? = null
        set(value) {
            field = value
            invalidate()
        }

    var playerStyle: PlayerStyle? = null
        set(value) {
            field = value
            invalidate()
        }

    var previewFemale: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val previewMaleBmp: android.graphics.Bitmap by lazy {
        android.graphics.BitmapFactory.decodeResource(
            resources,
            R.drawable.farm_farmer,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
        )
    }

    private val previewFemaleBmp: android.graphics.Bitmap by lazy {
        android.graphics.BitmapFactory.decodeResource(
            resources,
            R.drawable.farmer_female,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
        )
    }

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val bgCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66C8EFE4")
        style = Paint.Style.FILL
    }
    private val swatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4E342E")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.42f
        canvas.drawCircle(cx, cy, radius, bgCirclePaint)

        val currentStyle = playerStyle
        if (currentStyle != null) {
            val customRes = OutfitBitmapRecolorer.customFullBodyDrawable(currentStyle, previewFemale)
            val styled = if (customRes != null) {
                android.graphics.BitmapFactory.decodeResource(
                    resources,
                    customRes,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = 2; inScaled = false }
                )
            } else {
                val baseBmp = if (previewFemale) previewFemaleBmp else previewMaleBmp
                OutfitBitmapRecolorer.recolor(baseBmp, currentStyle, previewFemale, "preview")
            }
            val charH = radius * 1.72f
            val charW = charH * styled.width / styled.height.coerceAtLeast(1)
            val footY = cy + charH * 0.50f
            val box = RectF(cx - charW * 0.5f, footY - charH, cx + charW * 0.5f, footY)
            canvas.drawBitmap(styled, null, box, bmpPaint)
            return
        }

        val currentBreed = breed
        if (currentBreed != null) {
            val size = radius * 1.72f
            val box = RectF(cx - size * 0.5f, cy - size * 0.48f, cx + size * 0.5f, cy + size * 0.52f)
            val breedBmp = CatBreedSprites.getPortraitBitmap(context.assets, currentBreed)
            CatAnimationEngine.drawAnimatedCat(
                canvas = canvas,
                bmp = breedBmp,
                bounds = box,
                state = CatState.IDLE,
                facingLeft = false,
                breed = currentBreed,
                furColor = currentBreed.defaultFur,
                timeSec = 0f,
                drawAmbientFx = false,
                isDedicatedBreedSprite = true
            )
            return
        }

        val currentFur = furColor
        if (currentFur != null) {
            swatchPaint.color = Color.parseColor(currentFur.previewHex)
            val r = radius * 0.68f
            // Cute cat head silhouette swatch
            val earPath = Path().apply {
                moveTo(cx - r * 0.75f, cy - r * 0.2f)
                lineTo(cx - r * 0.85f, cy - r * 1.05f)
                lineTo(cx - r * 0.2f, cy - r * 0.65f)
                close()
                moveTo(cx + r * 0.75f, cy - r * 0.2f)
                lineTo(cx + r * 0.85f, cy - r * 1.05f)
                lineTo(cx + r * 0.2f, cy - r * 0.65f)
                close()
            }
            canvas.drawPath(earPath, swatchPaint)
            canvas.drawPath(earPath, strokePaint)
            canvas.drawCircle(cx, cy + r * 0.08f, r * 0.82f, swatchPaint)
            canvas.drawCircle(cx, cy + r * 0.08f, r * 0.82f, strokePaint)
            return
        }

        val currentOutfit = outfit ?: return
        val scale = min(width, height) / 95f
        CatFashionRenderer.drawOutfitAt(canvas, currentOutfit, cx, cy + 4f * scale, scale, null)
    }
}
