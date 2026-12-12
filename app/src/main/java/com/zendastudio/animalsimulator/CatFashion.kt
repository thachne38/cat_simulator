package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import java.util.concurrent.ConcurrentHashMap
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
    private const val INK_OUTLINE = 0xFF4A2B18.toInt()
    private const val CONTACT_SHADOW = 0x3E2A160A

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    // Dedicated opaque gradient paint so contact shadows NEVER make outfits semi-transparent!
    private val gradFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = INK_OUTLINE
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val portraitCache = ConcurrentHashMap<String, Bitmap>()

    /**
     * Backward-compatible normalized anchor accessor backed by the calibrated 2.5D pose registry.
     */
    fun getAnchorsForPose(
        state: CatState,
        facingLeft: Boolean,
        visualPose: CatVisualPose? = null
    ): CatPoseAnchors {
        val pose = CatPoseAnchorRegistry.resolveVisualPose(state, facingLeft, visualPose)
        val rig = CatPoseAnchorRegistry.getRig(pose)
        return CatPoseAnchors(
            headTop = PointF(rig.headTop.x, rig.headTop.y),
            eyesCenter = PointF(rig.eyes.x, rig.eyes.y),
            neckCenter = PointF(rig.neck.x, rig.neck.y),
            backCenter = PointF(rig.back.x, rig.back.y),
            isSideProfileLeft = rig.headTop.viewMode == AnchorViewMode.SIDE_LEFT,
            isSideProfileRight = rig.headTop.viewMode == AnchorViewMode.SIDE_RIGHT
        )
    }

    /**
     * Renders a cached portrait combining the real hand-painted cat breed sprite with all equipped
     * 2.5D multi-angle outfits for Cat Info Card & Household Journal UI.
     */
    fun renderEquippedPortrait(
        baseBmp: Bitmap,
        breed: CatBreed,
        furColor: CatFurColor,
        backOutfit: CatOutfit? = null,
        neckOutfit: CatOutfit? = null,
        glassesOutfit: CatOutfit? = null,
        hatOutfit: CatOutfit? = null,
        sizePx: Int = 256
    ): Bitmap {
        val key = "${breed.id}_${furColor.id}_${backOutfit?.id}_${neckOutfit?.id}_${glassesOutfit?.id}_${hatOutfit?.id}_$sizePx"
        portraitCache[key]?.let { if (!it.isRecycled) return it }
        if (portraitCache.size > 48) portraitCache.clear()

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pad = sizePx * 0.06f
        val bounds = RectF(pad, pad * 1.1f, sizePx - pad, sizePx - pad * 0.4f)

        drawBackOutfit(
            canvas = c,
            catBounds = bounds,
            state = CatState.IDLE,
            facingLeft = true,
            backOutfit = backOutfit,
            visualPose = CatVisualPose.SIT
        )
        bmpPaint.colorFilter = CatBreedRenderer.resolveColorFilter(breed, furColor, isDedicatedBreedSprite = true)
        c.drawBitmap(baseBmp, null, bounds, bmpPaint)
        bmpPaint.colorFilter = null
        drawFrontOutfits(
            canvas = c,
            catBounds = bounds,
            state = CatState.IDLE,
            facingLeft = true,
            neckOutfit = neckOutfit,
            glassesOutfit = glassesOutfit,
            hatOutfit = hatOutfit,
            backOutfit = backOutfit,
            visualPose = CatVisualPose.SIT
        )
        portraitCache[key] = out
        return out
    }

    /**
     * LAYER 1 (BEHIND CAT SPRITE):
     * - Front poses: draws full flowing cape or twin angel wings cleanly behind shoulders.
     * - Side / 3/4 poses: draws the far angel wing (depth-split behind body!) or far cape edge.
     */
    fun drawBackOutfit(
        canvas: Canvas,
        catBounds: RectF,
        state: CatState,
        facingLeft: Boolean,
        backOutfit: CatOutfit?,
        visualPose: CatVisualPose? = null,
        timeSec: Float = 0f,
        walkPhase: Float = 0f,
        happy: Boolean = false
    ) {
        if (backOutfit == null) return
        val pose = CatPoseAnchorRegistry.resolveVisualPose(state, facingLeft, visualPose)
        val rig = CatPoseAnchorRegistry.getRig(pose)
        if (rig.hideClothes || !rig.back.visible) return

        val physics = CatPoseAnchorRegistry.evaluatePhysics(pose, timeSec, walkPhase, happy)
        val scale = catBounds.width() / 205f
        val bx = catBounds.left + rig.back.x * catBounds.width()
        val by = catBounds.top + rig.back.y * catBounds.height()
        val inkW = (2.7f * scale).coerceAtLeast(0.95f)

        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(rig.back.angleDeg)
        canvas.scale(rig.back.scaleX, rig.back.scaleY)

        if (!rig.backDrawsOverTorso) {
            when (backOutfit) {
                CatOutfit.HERO_CAPE -> drawFrontHeroCape(canvas, scale, inkW, physics)
                CatOutfit.ANGEL_WINGS -> drawFrontAngelWings(canvas, scale, inkW, physics)
                else -> {}
            }
        } else {
            val isRight = rig.back.viewMode == AnchorViewMode.SIDE_RIGHT
            when (backOutfit) {
                CatOutfit.ANGEL_WINGS -> {
                    // Far wing peeks realistically behind the far shoulder!
                    val dir = if (isRight) -1f else 1f
                    drawFeatheredWing(
                        canvas = canvas,
                        x = -dir * 8f * scale,
                        y = -10f * scale,
                        s = scale * 0.88f,
                        inkW = inkW,
                        flipX = isRight,
                        flapDeg = -22f - physics.wingFlapDeg * 0.7f,
                        farTint = true
                    )
                }
                CatOutfit.HERO_CAPE -> {
                    // Subtle dark crimson rear edge peeking gently above the far shoulder line
                    val dir = if (isRight) -1f else 1f
                    fillPaint.color = 0xFF9A1B1B.toInt()
                    path.reset()
                    path.moveTo(-dir * 26f * scale, -10f * scale)
                    path.quadTo(dir * 6f * scale, -22f * scale - physics.capeFlutter * 4f * scale, dir * 32f * scale, -6f * scale - physics.capeFlutter * 5f * scale)
                    path.lineTo(dir * 18f * scale, 2f * scale)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                    strokePaint.color = INK_OUTLINE
                    strokePaint.strokeWidth = inkW * 0.85f
                    canvas.drawPath(path, strokePaint)
                }
                else -> {}
            }
        }
        canvas.restore()
    }

    /**
     * LAYER 2 (IN FRONT OF CAT SPRITE):
     * 1. Side/3/4 Back Over-Layer (horizontal spine-draping Hero Cape & Near Angel Wing with contact shadow!)
     * 2. Neck Accessory (curved contour + contact shadow + trailing wind/pendulum physics; overlaps cape tie!)
     * 3. Glasses (side temple arm in profile; auto-hidden when sleeping/petted!)
     * 4. Hat (rotated to head tilt + curved forehead contact shadow!)
     */
    fun drawFrontOutfits(
        canvas: Canvas,
        catBounds: RectF,
        state: CatState,
        facingLeft: Boolean,
        neckOutfit: CatOutfit?,
        glassesOutfit: CatOutfit?,
        hatOutfit: CatOutfit?,
        backOutfit: CatOutfit? = null,
        visualPose: CatVisualPose? = null,
        timeSec: Float = 0f,
        walkPhase: Float = 0f,
        happy: Boolean = false
    ) {
        val pose = CatPoseAnchorRegistry.resolveVisualPose(state, facingLeft, visualPose)
        val rig = CatPoseAnchorRegistry.getRig(pose)
        if (rig.hideClothes) return

        val physics = CatPoseAnchorRegistry.evaluatePhysics(pose, timeSec, walkPhase, happy)
        val scale = catBounds.width() / 205f
        val inkW = (2.7f * scale).coerceAtLeast(0.95f)

        // 1. Over-torso Back Layer (Side/3/4 horizontal spine cape & near wing)
        if (backOutfit != null && rig.backDrawsOverTorso && rig.back.visible) {
            drawSideBackOutfitOverTorso(canvas, catBounds, rig, backOutfit, scale, inkW, physics)
        }

        // 2. Neck Accessory (draws cleanly over cape neck tie!)
        if (neckOutfit != null && rig.neck.visible) {
            val nx = catBounds.left + rig.neck.x * catBounds.width()
            val ny = catBounds.top + rig.neck.y * catBounds.height()
            drawNeckOutfit25D(canvas, neckOutfit, nx, ny, scale, inkW, rig.neck, physics)
        }

        // 3. Glasses (auto-hidden when sleeping or blissfully petted!)
        if (glassesOutfit != null && rig.eyes.visible) {
            val gx = catBounds.left + rig.eyes.x * catBounds.width()
            val gy = catBounds.top + rig.eyes.y * catBounds.height()
            drawGlassesOutfit25D(canvas, glassesOutfit, gx, gy, scale, inkW, rig.eyes)
        }

        // 4. Hat (tilts naturally with head + curved forehead contact shadow!)
        if (hatOutfit != null && rig.headTop.visible) {
            val hx = catBounds.left + rig.headTop.x * catBounds.width()
            val hy = catBounds.top + rig.headTop.y * catBounds.height()
            drawHatOutfit25D(canvas, hatOutfit, hx, hy, scale, inkW, rig.headTop, physics)
        }
    }

    /**
     * Standalone single-item renderer (kept for fallback previews & icon usage).
     */
    fun drawOutfitAt(
        canvas: Canvas,
        outfit: CatOutfit,
        cx: Float,
        cy: Float,
        scale: Float,
        anchors: CatPoseAnchors? = null
    ) {
        val inkW = (2.7f * scale).coerceAtLeast(0.9f)
        val viewMode = when {
            anchors?.isSideProfileLeft == true -> AnchorViewMode.SIDE_LEFT
            anchors?.isSideProfileRight == true -> AnchorViewMode.SIDE_RIGHT
            else -> AnchorViewMode.FRONT
        }
        val slot = SlotAnchor25D(0.5f, 0.5f, viewMode = viewMode)
        val idlePhysics = OutfitPhysics25D()
        when (outfit.slot) {
            OutfitSlot.HAT -> drawHatOutfit25D(canvas, outfit, cx, cy, scale, inkW, slot, idlePhysics)
            OutfitSlot.GLASSES -> drawGlassesOutfit25D(canvas, outfit, cx, cy, scale, inkW, slot)
            OutfitSlot.NECK -> drawNeckOutfit25D(canvas, outfit, cx, cy, scale, inkW, slot, idlePhysics)
            OutfitSlot.BACK -> {
                canvas.save()
                canvas.translate(cx, cy)
                if (outfit == CatOutfit.HERO_CAPE) drawFrontHeroCape(canvas, scale, inkW, idlePhysics)
                else drawFrontAngelWings(canvas, scale, inkW, idlePhysics)
                canvas.restore()
            }
        }
    }

    // =========================================================================
    //  BACK SLOT: FRONT FLOWING + SIDE/3/4 HORIZONTAL DRAPE & SPLIT 3D WINGS
    // =========================================================================

    private fun drawFrontHeroCape(
        canvas: Canvas,
        s: Float,
        inkW: Float,
        physics: OutfitPhysics25D
    ) {
        val w = 44f * s
        val h = 52f * s
        val sway = (physics.capeFlutter - 0.16f) * 10f * s
        path.reset()
        path.moveTo(-w * 0.48f, -h * 0.34f)
        path.lineTo(w * 0.48f, -h * 0.34f)
        path.quadTo(w * 0.94f + sway, h * 0.18f, w * 1.06f + sway, h * 0.68f)
        path.quadTo(sway * 0.3f, h * 0.80f, -w * 1.06f + sway * 0.5f, h * 0.68f)
        path.quadTo(-w * 0.94f + sway * 0.3f, h * 0.18f, -w * 0.48f, -h * 0.34f)
        path.close()

        gradFillPaint.shader = LinearGradient(0f, -h * 0.35f, 0f, h * 0.75f, 0xFFEF5350.toInt(), 0xFFB71C1C.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPath(path, gradFillPaint)
        gradFillPaint.shader = null
        // Golden royal hem trim
        strokePaint.color = 0xFFFFD54F.toInt()
        strokePaint.strokeWidth = inkW * 1.1f
        canvas.drawLine(-w * 0.96f + sway * 0.5f, h * 0.63f, w * 0.96f + sway, h * 0.63f, strokePaint)
        strokePaint.color = INK_OUTLINE
        strokePaint.strokeWidth = inkW
        canvas.drawPath(path, strokePaint)
    }

    private fun drawFrontAngelWings(
        canvas: Canvas,
        s: Float,
        inkW: Float,
        physics: OutfitPhysics25D
    ) {
        drawFeatheredWing(canvas, -30f * s, -6f * s, s * 1.06f, inkW, flipX = true, flapDeg = -6f - physics.wingFlapDeg, farTint = false)
        drawFeatheredWing(canvas, 30f * s, -6f * s, s * 1.06f, inkW, flipX = false, flapDeg = 6f + physics.wingFlapDeg, farTint = false)
    }

    private fun drawSideBackOutfitOverTorso(
        canvas: Canvas,
        catBounds: RectF,
        rig: CatPoseRig25D,
        outfit: CatOutfit,
        s: Float,
        inkW: Float,
        physics: OutfitPhysics25D
    ) {
        val bx = catBounds.left + rig.back.x * catBounds.width()
        val by = catBounds.top + rig.back.y * catBounds.height()
        val isRight = rig.back.viewMode == AnchorViewMode.SIDE_RIGHT
        val isCozyRest = rig.pose == CatVisualPose.SLEEP || rig.pose == CatVisualPose.RELAX

        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(rig.back.angleDeg)
        if (isRight) canvas.scale(-rig.back.scaleX, rig.back.scaleY)
        else canvas.scale(rig.back.scaleX, rig.back.scaleY)

        when (outfit) {
            CatOutfit.HERO_CAPE -> {
                // Authored for facing LEFT (collar at -X, trailing cape hem billowing toward +X!)
                val flutter = physics.capeFlutter * 11f * s
                val len = if (isCozyRest) 34f * s else 44f * s
                val drop = if (isCozyRest) 20f * s else 14f * s
                path.reset()
                path.moveTo(-34f * s, -4f * s) // fastened right at neck collar!
                if (isCozyRest) {
                    // Cozy tucked blanket drape hugging the sleeping/relaxing rounded back!
                    path.quadTo(0f, -18f * s, len, -2f * s)
                    path.quadTo(len * 0.92f, drop * 1.05f, 8f * s, drop * 0.95f)
                    path.quadTo(-18f * s, drop * 0.65f, -34f * s, -4f * s)
                } else {
                    // Dynamic horizontal spine cape billowing smoothly backward in the breeze!
                    path.quadTo(0f, -15f * s - flutter * 0.28f, len, -8f * s - flutter * 0.52f)
                    path.quadTo(len * 0.88f, drop * 0.72f - flutter * 0.20f, 16f * s, drop * 0.88f)
                    path.quadTo(-12f * s, drop * 0.72f, -34f * s, -4f * s)
                }
                path.close()

                // Soft curved contact shadow resting directly on the cat's fur
                canvas.save()
                canvas.translate(0f, 3.2f * s)
                fillPaint.color = CONTACT_SHADOW
                canvas.drawPath(path, fillPaint)
                canvas.restore()

                gradFillPaint.shader = LinearGradient(-32f * s, -14f * s, len, drop, 0xFFEF5350.toInt(), 0xFFB71C1C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(path, gradFillPaint)
                gradFillPaint.shader = null

                // Subtle fabric fold highlight along upper spine
                strokePaint.color = 0x55FFCDD2
                strokePaint.strokeWidth = inkW * 0.8f
                canvas.drawLine(-20f * s, -5f * s, len * 0.72f, -7f * s - flutter * 0.35f, strokePaint)

                // Golden cape hem trim
                strokePaint.color = 0xFFFFD54F.toInt()
                strokePaint.strokeWidth = inkW * 1.05f
                if (isCozyRest) {
                    canvas.drawLine(10f * s, drop * 0.82f, len * 0.90f, drop * 0.25f, strokePaint)
                } else {
                    canvas.drawLine(18f * s, drop * 0.76f, len * 0.95f, -6f * s - flutter * 0.48f, strokePaint)
                }

                // Crisp outline matching sprite art style
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = inkW
                canvas.drawPath(path, strokePaint)
            }

            CatOutfit.ANGEL_WINGS -> {
                // Soft contact shadow directly on the near shoulder fur
                fillPaint.color = CONTACT_SHADOW
                canvas.drawOval(-16f * s, -2f * s, 2f * s, 9f * s, fillPaint)
                // Near sculpted feathered wing mounted on shoulder socket!
                val baseAngle = if (isCozyRest) 6f else -10f
                drawFeatheredWing(
                    canvas = canvas,
                    x = -8f * s,
                    y = -1f * s,
                    s = s * 0.98f,
                    inkW = inkW,
                    flipX = false,
                    flapDeg = baseAngle + physics.wingFlapDeg,
                    farTint = false
                )
            }
            else -> {}
        }
        canvas.restore()
    }

    private fun drawFeatheredWing(
        canvas: Canvas,
        x: Float,
        y: Float,
        s: Float,
        inkW: Float,
        flipX: Boolean,
        flapDeg: Float,
        farTint: Boolean
    ) {
        canvas.save()
        canvas.translate(x, y)
        if (flipX) canvas.scale(-1f, 1f)
        canvas.rotate(flapDeg)

        val w = 44f * s
        val h = 26f * s
        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(w * 0.42f, -h * 1.15f, w * 1.12f, -h * 0.88f, w * 1.04f, -h * 0.08f)
        path.quadTo(w * 0.96f, h * 0.26f, w * 0.72f, h * 0.18f)
        path.quadTo(w * 0.62f, h * 0.46f, w * 0.36f, h * 0.34f)
        path.quadTo(w * 0.18f, h * 0.48f, 0f, h * 0.20f)
        path.close()

        gradFillPaint.shader = LinearGradient(
            0f, -h, w, h * 0.45f,
            if (farTint) 0xFFE3ECF5.toInt() else Color.WHITE,
            if (farTint) 0xFFBDD0E4.toInt() else 0xFFD9E8F6.toInt(),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, gradFillPaint)
        gradFillPaint.shader = null

        strokePaint.color = INK_OUTLINE
        strokePaint.strokeWidth = inkW * 0.92f
        canvas.drawPath(path, strokePaint)

        // Delicate feather vane ink accents
        strokePaint.color = 0xAA6A4A3A.toInt()
        strokePaint.strokeWidth = inkW * 0.55f
        canvas.drawLine(w * 0.26f, -h * 0.14f, w * 0.76f, -h * 0.36f, strokePaint)
        canvas.drawLine(w * 0.24f, h * 0.08f, w * 0.65f, 0f, strokePaint)
        strokePaint.color = INK_OUTLINE
        strokePaint.strokeWidth = inkW
        canvas.restore()
    }

    // =========================================================================
    //  NECK SLOT: CURVED NECK CONTOUR + CONTACT SHADOW + WIND/PENDULUM PHYSICS
    // =========================================================================

    private fun drawNeckOutfit25D(
        canvas: Canvas,
        outfit: CatOutfit,
        nx: Float,
        ny: Float,
        s: Float,
        inkW: Float,
        anchor: SlotAnchor25D,
        physics: OutfitPhysics25D
    ) {
        val isSideLeft = anchor.viewMode == AnchorViewMode.SIDE_LEFT
        val isSideRight = anchor.viewMode == AnchorViewMode.SIDE_RIGHT
        val isSide = isSideLeft || isSideRight
        val collarHalfW = (if (isSide) 21f else 28.5f) * s
        val curveDip = 8.5f * s

        canvas.save()
        canvas.translate(nx, ny)
        canvas.rotate(anchor.angleDeg)
        canvas.scale(anchor.scaleX, anchor.scaleY)

        // Curved contact shadow grounding the collar/scarf directly onto chest fur
        strokePaint.color = CONTACT_SHADOW
        strokePaint.strokeWidth = 9.5f * s
        path.reset()
        path.moveTo(-collarHalfW * 0.96f, 2.5f * s)
        path.quadTo(0f, curveDip + 3.5f * s, collarHalfW * 0.96f, 2.5f * s)
        canvas.drawPath(path, strokePaint)
        strokePaint.color = INK_OUTLINE

        when (outfit) {
            CatOutfit.WINTER_SCARF -> {
                // Trailing knitted scarf tail with wind/stride physics sway!
                val tailSide = if (isSideRight) -1f else 1f
                canvas.save()
                canvas.translate(tailSide * collarHalfW * 0.42f, curveDip * 0.45f)
                canvas.rotate(physics.scarfSwayDeg)
                val tw = 7.4f * s
                val th = 27f * s
                rect.set(-tw, 0f, tw, th)
                gradFillPaint.shader = LinearGradient(0f, 0f, 0f, th, 0xFFD93636.toInt(), 0xFFA21C1C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, 5f * s, 5f * s, gradFillPaint)
                gradFillPaint.shader = null
                // Warm cream knitted stripe
                fillPaint.color = 0xFFFFF2D6.toInt()
                canvas.drawRect(-tw * 0.88f, th * 0.62f, tw * 0.88f, th * 0.76f, fillPaint)
                strokePaint.strokeWidth = inkW * 0.9f
                canvas.drawRoundRect(rect, 5f * s, 5f * s, strokePaint)
                // Tiny scarf fringe strokes
                strokePaint.strokeWidth = inkW * 0.7f
                for (f in -1..1) {
                    canvas.drawLine(f * 3.8f * s, th, f * 4.2f * s, th + 3.2f * s, strokePaint)
                }
                canvas.restore()

                // Curved plush knitted scarf hugging the cat's neck contour!
                path.reset()
                path.moveTo(-collarHalfW * 1.06f, -4.5f * s)
                path.quadTo(0f, curveDip * 0.42f, collarHalfW * 1.06f, -4.5f * s)
                path.quadTo(collarHalfW * 1.14f, curveDip * 0.58f, collarHalfW * 0.98f, curveDip * 0.96f)
                path.quadTo(0f, curveDip * 1.78f, -collarHalfW * 0.98f, curveDip * 0.96f)
                path.quadTo(-collarHalfW * 1.14f, curveDip * 0.58f, -collarHalfW * 1.06f, -4.5f * s)
                path.close()
                gradFillPaint.shader = LinearGradient(0f, -5f * s, 0f, curveDip * 1.8f, 0xFFEF5350.toInt(), 0xFFC62828.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(path, gradFillPaint)
                gradFillPaint.shader = null
                // Soft inner knit fold line
                strokePaint.color = 0x55FFCDD2
                strokePaint.strokeWidth = inkW * 0.7f
                canvas.drawLine(-collarHalfW * 0.55f, curveDip * 0.65f, collarHalfW * 0.55f, curveDip * 0.65f, strokePaint)
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = inkW * 0.95f
                canvas.drawPath(path, strokePaint)
            }

            CatOutfit.GOLD_BELL -> {
                // Curved crimson leather collar hugging throat contour
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = 9.2f * s + inkW * 1.7f
                path.reset()
                path.moveTo(-collarHalfW, -2.5f * s)
                path.quadTo(0f, curveDip, collarHalfW, -2.5f * s)
                canvas.drawPath(path, strokePaint)
                strokePaint.color = 0xFFE53935.toInt()
                strokePaint.strokeWidth = 8.0f * s
                canvas.drawPath(path, strokePaint)
                strokePaint.color = INK_OUTLINE

                // Pendulum metallic golden bell hanging at front throat!
                val bellX = when {
                    isSideLeft -> -collarHalfW * 0.42f
                    isSideRight -> collarHalfW * 0.42f
                    else -> 0f
                }
                canvas.save()
                canvas.translate(bellX, curveDip * 0.62f)
                canvas.rotate(physics.bellSwingDeg)
                val br = 9.2f * s
                gradFillPaint.shader = RadialGradient(-br * 0.30f, br * 0.50f, br * 1.55f, 0xFFFFF59D.toInt(), 0xFFF9A825.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, br * 0.95f, br, gradFillPaint)
                gradFillPaint.shader = null
                strokePaint.strokeWidth = inkW * 0.9f
                canvas.drawCircle(0f, br * 0.95f, br, strokePaint)
                // Bell slot & specular glint
                fillPaint.color = INK_OUTLINE
                canvas.drawCircle(0f, br * 1.24f, 2.2f * s, fillPaint)
                canvas.drawLine(-br * 0.42f, br * 1.24f, br * 0.42f, br * 1.24f, strokePaint)
                fillPaint.color = 0xBBFFFFFF.toInt()
                canvas.drawCircle(-br * 0.32f, br * 0.62f, 2.1f * s, fillPaint)
                canvas.restore()
            }

            CatOutfit.RED_BOW -> {
                // Subtle curved neck ribbon
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = 5.8f * s + inkW * 1.2f
                path.reset()
                path.moveTo(-collarHalfW * 0.94f, -2f * s)
                path.quadTo(0f, curveDip * 0.85f, collarHalfW * 0.94f, -2f * s)
                canvas.drawPath(path, strokePaint)
                strokePaint.color = 0xFFD32F2F.toInt()
                strokePaint.strokeWidth = 5.0f * s
                canvas.drawPath(path, strokePaint)
                strokePaint.color = INK_OUTLINE

                // Sculpted satin bow positioned naturally at the throat
                val bx = when {
                    isSideLeft -> -collarHalfW * 0.36f
                    isSideRight -> collarHalfW * 0.36f
                    else -> 0f
                }
                val by = curveDip * 0.65f
                val bw = (if (isSide) 14.5f else 19.5f) * s
                val bh = 11.5f * s

                // Cute short ribbon tails hanging under the bow
                canvas.save()
                canvas.translate(bx, by)
                canvas.rotate(physics.bellSwingDeg * 0.45f)
                fillPaint.color = 0xFFC62828.toInt()
                for (side in listOf(-1f, 1f)) {
                    path.reset()
                    path.moveTo(0f, 0f)
                    path.lineTo(side * 9.5f * s, 14f * s)
                    path.lineTo(side * 3.5f * s, 13f * s)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                    strokePaint.strokeWidth = inkW * 0.75f
                    canvas.drawPath(path, strokePaint)
                }
                canvas.restore()

                // Satin bow loops
                gradFillPaint.shader = LinearGradient(bx - bw, by - bh, bx + bw, by + bh, 0xFFEF5350.toInt(), 0xFFC62828.toInt(), Shader.TileMode.CLAMP)
                for (side in listOf(-1f, 1f)) {
                    path.reset()
                    path.moveTo(bx, by)
                    path.cubicTo(bx + side * bw * 0.55f, by - bh * 1.18f, bx + side * bw * 1.18f, by - bh * 0.65f, bx + side * bw, by)
                    path.cubicTo(bx + side * bw * 1.18f, by + bh * 0.65f, bx + side * bw * 0.55f, by + bh * 1.18f, bx, by)
                    path.close()
                    canvas.drawPath(path, gradFillPaint)
                    strokePaint.strokeWidth = inkW * 0.9f
                    canvas.drawPath(path, strokePaint)
                }
                gradFillPaint.shader = null
                gradFillPaint.shader = RadialGradient(bx - 2f * s, by - 2f * s, 7f * s, 0xFFFFF59D.toInt(), 0xFFFFB300.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(bx, by, 5.8f * s, gradFillPaint)
                gradFillPaint.shader = null
                canvas.drawCircle(bx, by, 5.8f * s, strokePaint)
            }
            else -> {}
        }
        strokePaint.strokeWidth = inkW
        canvas.restore()
    }

    // =========================================================================
    //  GLASSES SLOT: TRUE SIDE PROFILE TEMPLE ARM + EXACT CAT EYE SPACING
    // =========================================================================

    private fun drawGlassesOutfit25D(
        canvas: Canvas,
        outfit: CatOutfit,
        gx: Float,
        gy: Float,
        s: Float,
        inkW: Float,
        anchor: SlotAnchor25D
    ) {
        val isSideLeft = anchor.viewMode == AnchorViewMode.SIDE_LEFT
        val isSideRight = anchor.viewMode == AnchorViewMode.SIDE_RIGHT
        val isSide = isSideLeft || isSideRight
        val templeDir = if (isSideRight) -1f else 1f

        canvas.save()
        canvas.translate(gx, gy)
        canvas.rotate(anchor.angleDeg)
        canvas.scale(anchor.scaleX, anchor.scaleY)

        when (outfit) {
            CatOutfit.COOL_SUNGLASSES -> {
                if (isSide) {
                    val lw = 12.5f * s
                    val lh = 9.5f * s
                    // Temple arm hooking cleanly back toward the cat's ear!
                    strokePaint.color = 0xFF1D222B.toInt()
                    strokePaint.strokeWidth = inkW * 1.15f
                    canvas.drawLine(templeDir * lw * 0.78f, -2.5f * s, templeDir * 30f * s, -6.5f * s, strokePaint)
                    // Subtle cheek contact shadow
                    fillPaint.color = CONTACT_SHADOW
                    canvas.drawOval(-lw * 0.85f, lh * 0.65f, lw * 0.85f, lh * 1.25f, fillPaint)
                    // Glossy foreshortened dark lens
                    rect.set(-lw, -lh, lw, lh)
                    gradFillPaint.shader = LinearGradient(0f, -lh, 0f, lh, 0xFF455A64.toInt(), 0xFF12171D.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(rect, 4.5f * s, 4.5f * s, gradFillPaint)
                    gradFillPaint.shader = null
                    strokePaint.color = INK_OUTLINE
                    strokePaint.strokeWidth = inkW * 0.90f
                    canvas.drawRoundRect(rect, 4.5f * s, 4.5f * s, strokePaint)
                    // Crisp diagonal white specular streak
                    strokePaint.color = 0x88FFFFFF.toInt()
                    strokePaint.strokeWidth = inkW * 0.85f
                    canvas.drawLine(-lw * 0.35f, -lh * 0.55f, lw * 0.08f, lh * 0.45f, strokePaint)
                    strokePaint.color = INK_OUTLINE
                } else {
                    val eyeOffset = 19.5f * s
                    val lw = 15.2f * s
                    val lh = 10.6f * s
                    // Soft nose bridge
                    strokePaint.color = 0xFF1D222B.toInt()
                    strokePaint.strokeWidth = inkW * 1.15f
                    canvas.drawArc(-eyeOffset + lw * 0.75f, -5f * s, eyeOffset - lw * 0.75f, 3f * s, 195f, 150f, false, strokePaint)

                    for (ex in listOf(-eyeOffset, eyeOffset)) {
                        fillPaint.color = CONTACT_SHADOW
                        canvas.drawOval(ex - lw * 0.82f, lh * 0.65f, ex + lw * 0.82f, lh * 1.25f, fillPaint)

                        rect.set(ex - lw, -lh, ex + lw, lh)
                        gradFillPaint.shader = LinearGradient(ex, -lh, ex, lh, 0xFF455A64.toInt(), 0xFF12171D.toInt(), Shader.TileMode.CLAMP)
                        canvas.drawRoundRect(rect, 5.2f * s, 5.2f * s, gradFillPaint)
                        gradFillPaint.shader = null
                        strokePaint.color = INK_OUTLINE
                        strokePaint.strokeWidth = inkW * 0.90f
                        canvas.drawRoundRect(rect, 5.2f * s, 5.2f * s, strokePaint)
                        // Diagonal lens highlight
                        strokePaint.color = 0x88FFFFFF.toInt()
                        strokePaint.strokeWidth = inkW * 0.85f
                        canvas.drawLine(ex - lw * 0.42f, -lh * 0.52f, ex - lw * 0.05f, lh * 0.42f, strokePaint)
                        strokePaint.color = INK_OUTLINE
                    }
                }
            }

            CatOutfit.ROUND_GLASSES -> {
                val r = 13.0f * s
                val frameColor = 0xFF6D4C41.toInt()
                if (isSide) {
                    strokePaint.color = frameColor
                    strokePaint.strokeWidth = inkW * 0.95f
                    canvas.drawLine(templeDir * r * 0.85f, -2f * s, templeDir * 30f * s, -6f * s, strokePaint)
                    fillPaint.color = 0x4281D4FA
                    canvas.drawOval(-r * 0.82f, -r, r * 0.82f, r, fillPaint)
                    canvas.drawOval(-r * 0.82f, -r, r * 0.82f, r, strokePaint)
                    fillPaint.color = 0xAAFFFFFF.toInt()
                    canvas.drawCircle(-r * 0.25f, -r * 0.35f, 2.4f * s, fillPaint)
                } else {
                    val eyeOffset = 19.5f * s
                    strokePaint.color = frameColor
                    strokePaint.strokeWidth = inkW * 0.95f
                    canvas.drawArc(-eyeOffset + r * 0.92f, -4f * s, eyeOffset - r * 0.92f, 4f * s, 200f, 140f, false, strokePaint)
                    for (ex in listOf(-eyeOffset, eyeOffset)) {
                        fillPaint.color = 0x4281D4FA
                        canvas.drawCircle(ex, 0f, r, fillPaint)
                        canvas.drawCircle(ex, 0f, r, strokePaint)
                        fillPaint.color = 0xAAFFFFFF.toInt()
                        canvas.drawCircle(ex - r * 0.32f, -r * 0.34f, 2.5f * s, fillPaint)
                    }
                }
                strokePaint.color = INK_OUTLINE
            }
            else -> {}
        }
        strokePaint.strokeWidth = inkW
        canvas.restore()
    }

    // =========================================================================
    //  HAT SLOT: ROTATED TO HEAD TILT + CURVED FOREHEAD CONTACT SHADOW
    // =========================================================================

    private fun drawHatOutfit25D(
        canvas: Canvas,
        outfit: CatOutfit,
        hx: Float,
        hy: Float,
        s: Float,
        inkW: Float,
        anchor: SlotAnchor25D,
        physics: OutfitPhysics25D
    ) {
        val isSideLeft = anchor.viewMode == AnchorViewMode.SIDE_LEFT
        val isSideRight = anchor.viewMode == AnchorViewMode.SIDE_RIGHT
        val leanDir = if (isSideRight) -1f else 1f

        canvas.save()
        canvas.translate(hx, hy)
        canvas.rotate(anchor.angleDeg + physics.hatTiltExtraDeg)
        canvas.scale(anchor.scaleX, anchor.scaleY)

        // Curved forehead contact shadow anchoring the hat physically onto the skull!
        fillPaint.color = CONTACT_SHADOW
        canvas.drawOval(-24f * s, -2.5f * s, 24f * s, 8.5f * s, fillPaint)

        when (outfit) {
            CatOutfit.CROWN -> {
                val w = 23f * s
                val h = 21f * s
                path.reset()
                path.moveTo(-w * 0.90f, 3.8f * s)
                path.lineTo(-w * 1.06f, -h * 0.72f)
                path.lineTo(-w * 0.42f, -h * 0.22f)
                path.lineTo(0f, -h)
                path.lineTo(w * 0.42f, -h * 0.22f)
                path.lineTo(w * 1.06f, -h * 0.72f)
                path.lineTo(w * 0.90f, 3.8f * s)
                path.quadTo(0f, 7.6f * s, -w * 0.90f, 3.8f * s)
                path.close()

                gradFillPaint.shader = LinearGradient(-w, -h, w, 6f * s, 0xFFFFF176.toInt(), 0xFFF9A825.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(path, gradFillPaint)
                gradFillPaint.shader = null
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = inkW * 0.95f
                canvas.drawPath(path, strokePaint)

                // Ruby center gem + emerald side gems with tiny sparkles
                fillPaint.color = 0xFFE53935.toInt()
                canvas.drawCircle(0f, -h * 0.14f, 4.2f * s, fillPaint)
                fillPaint.color = 0xCCFFFFFF.toInt()
                canvas.drawCircle(-1.2f * s, -h * 0.22f, 1.3f * s, fillPaint)

                fillPaint.color = 0xFF26A69A.toInt()
                canvas.drawCircle(-w * 0.48f, -h * 0.04f, 2.8f * s, fillPaint)
                canvas.drawCircle(w * 0.48f, -h * 0.04f, 2.8f * s, fillPaint)
            }

            CatOutfit.WITCH_HAT -> {
                val w = 36f * s
                val h = 39f * s
                // Curved velvet brim hugging crown
                gradFillPaint.shader = LinearGradient(-w, -4f * s, w, 9f * s, 0xFF7E57C2.toInt(), 0xFF4527A0.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(-w, -4.5f * s, w, 9.5f * s, gradFillPaint)
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = inkW * 0.95f
                canvas.drawOval(-w, -4.5f * s, w, 9.5f * s, strokePaint)

                // Bent magical witch cone leaning naturally away from the nose!
                path.reset()
                path.moveTo(-w * 0.56f, 1.5f * s)
                path.quadTo(-leanDir * w * 0.22f, -h * 0.72f, leanDir * w * 0.36f, -h)
                path.quadTo(leanDir * w * 0.18f, -h * 0.42f, w * 0.56f, 1.5f * s)
                path.quadTo(0f, 5.8f * s, -w * 0.56f, 1.5f * s)
                path.close()
                canvas.drawPath(path, gradFillPaint)
                gradFillPaint.shader = null
                canvas.drawPath(path, strokePaint)

                // Golden ribbon band & buckle
                fillPaint.color = 0xFFFFCA28.toInt()
                rect.set(-w * 0.52f, -5.8f * s, w * 0.52f, 0.8f * s)
                canvas.drawRoundRect(rect, 3f * s, 3f * s, fillPaint)
                canvas.drawRoundRect(rect, 3f * s, 3f * s, strokePaint)
                fillPaint.color = 0xFFFFF59D.toInt()
                rect.set(-5.5f * s, -7.2f * s, 5.5f * s, 2.2f * s)
                canvas.drawRoundRect(rect, 2f * s, 2f * s, fillPaint)
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint)
            }

            CatOutfit.BUNNY_EARS -> {
                // Soft pastel sakura headband hugging crown contour
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = 6.4f * s + inkW * 1.1f
                canvas.drawArc(-24f * s, -4f * s, 24f * s, 16f * s, 200f, 140f, false, strokePaint)
                strokePaint.color = 0xFFF48FB1.toInt()
                strokePaint.strokeWidth = 5.4f * s
                canvas.drawArc(-24f * s, -4f * s, 24f * s, 16f * s, 200f, 140f, false, strokePaint)
                strokePaint.color = INK_OUTLINE

                val isSide = isSideLeft || isSideRight
                val earPairs = if (isSide) {
                    // Draw far ear first (shaded softly) then near ear!
                    listOf(Triple(-leanDir * 4.5f * s, -leanDir * 14f, true), Triple(leanDir * 7.5f * s, leanDir * 12f, false))
                } else {
                    listOf(Triple(-12.5f * s, -12f, false), Triple(12.5f * s, 12f, false))
                }
                for ((ex, baseTilt, isFar) in earPairs) {
                    canvas.save()
                    canvas.translate(ex, 0f)
                    val bounce = if (ex < 0f) -physics.bunnyEarBounceDeg else physics.bunnyEarBounceDeg
                    canvas.rotate(baseTilt + bounce * 0.55f)
                    val ew = 8.4f * s
                    val eh = 31f * s
                    fillPaint.color = if (isFar) 0xFFEAEFF5.toInt() else Color.WHITE
                    canvas.drawOval(-ew, -eh, ew, 3.5f * s, fillPaint)
                    fillPaint.color = if (isFar) 0xFFE5A4BC.toInt() else 0xFFF8BBD0.toInt()
                    canvas.drawOval(-ew * 0.56f, -eh * 0.80f, ew * 0.56f, 0f, fillPaint)
                    strokePaint.strokeWidth = inkW * 0.90f
                    canvas.drawOval(-ew, -eh, ew, 3.5f * s, strokePaint)
                    canvas.restore()
                }
            }

            CatOutfit.STRAW_HAT -> {
                val w = 38f * s
                val h = 20f * s
                gradFillPaint.shader = LinearGradient(-w, -h, w, 7f * s, 0xFFFFF0B8.toInt(), 0xFFDCA248.toInt(), Shader.TileMode.CLAMP)
                // Gently curved sun brim
                canvas.drawOval(-w, -4.5f * s, w, 8.8f * s, gradFillPaint)
                strokePaint.color = INK_OUTLINE
                strokePaint.strokeWidth = inkW * 0.92f
                canvas.drawOval(-w, -4.5f * s, w, 8.8f * s, strokePaint)
                // Rounded woven dome
                canvas.drawArc(-w * 0.58f, -h * 1.12f, w * 0.58f, h * 0.56f, 180f, 180f, true, gradFillPaint)
                gradFillPaint.shader = null
                canvas.drawArc(-w * 0.58f, -h * 1.12f, w * 0.58f, h * 0.56f, 180f, 180f, false, strokePaint)
                // Crimson summer ribbon band + cute trailing bow knot on rear side
                fillPaint.color = 0xFFE53935.toInt()
                rect.set(-w * 0.56f, -5.5f * s, w * 0.56f, 1.0f * s)
                canvas.drawRoundRect(rect, 3f * s, 3f * s, fillPaint)
                canvas.drawRoundRect(rect, 3f * s, 3f * s, strokePaint)
                canvas.drawCircle(leanDir * w * 0.42f, -2.2f * s, 3.6f * s, fillPaint)
                canvas.drawCircle(leanDir * w * 0.42f, -2.2f * s, 3.6f * s, strokePaint)
            }
            else -> {}
        }

        strokePaint.strokeWidth = inkW
        canvas.restore()
    }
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

    var previewCatBreed: CatBreed = CatBreed.VIETNAMESE_TABBY
        set(value) {
            field = value
            invalidate()
        }

    var previewCatFur: CatFurColor = CatFurColor.ORANGE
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
        // Show live 2.5D try-on right on the player's actual high-res cat breed sprite!
        val isBackSlot = currentOutfit.slot == OutfitSlot.BACK
        val pack = CatBreedSprites.getPack(context.assets, previewCatBreed)
        val previewBmp = if (isBackSlot) pack.walkLeft[0] else pack.sit[0]
        val size = radius * 1.78f
        val box = RectF(cx - size * 0.5f, cy - size * 0.46f, cx + size * 0.5f, cy + size * 0.54f)
        CatAnimationEngine.drawAnimatedCat(
            canvas = canvas,
            bmp = previewBmp,
            bounds = box,
            state = if (isBackSlot) CatState.MOVING else CatState.IDLE,
            facingLeft = true,
            breed = previewCatBreed,
            furColor = previewCatFur,
            timeSec = 0f,
            backOutfit = currentOutfit.takeIf { it.slot == OutfitSlot.BACK },
            neckOutfit = currentOutfit.takeIf { it.slot == OutfitSlot.NECK },
            glassesOutfit = currentOutfit.takeIf { it.slot == OutfitSlot.GLASSES },
            hatOutfit = currentOutfit.takeIf { it.slot == OutfitSlot.HAT },
            drawAmbientFx = false,
            isDedicatedBreedSprite = true,
            visualPose = if (isBackSlot) CatVisualPose.WALK_LEFT else CatVisualPose.SIT
        )
    }
}
