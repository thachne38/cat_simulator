package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class RoomType(
    val id: String,
    val icon: String,
    val title: String,
    val unlockGoldCost: Int = 0,
    val unlockChapterHint: Int = 0
) {
    LIVING_ROOM("living_room", "🏠", "Phòng Khách", 0, 0),
    BED_ROOM("bed_room", "🛏️", "Phòng Ngủ", 0, 0),
    BATH_ROOM("bath_room", "🛁", "Phòng Tắm", 0, 0),
    DINING_ROOM("dining_room", "🍽️", "Phòng Ăn", 260, 1),
    SUN_ROOM("sun_room", "🌿", "Phòng Sân Nắng", 480, 3);

    companion object {
        fun fromId(id: String): RoomType = entries.find { it.id == id } ?: LIVING_ROOM
    }
}

enum class CatState(val icon: String) {
    IDLE("🐱"),
    MOVING("🐾"),
    EATING("🍲"),
    PLAYING("🧶"),
    RELAXING("😺"),
    SLEEPING("💤"),
    BATH_TUB("🛁"),
    BATH_SOAP("🧼"),
    BATH_RINSE("🚿"),
    BATH_DRY("💨")
}

enum class ShopCategory(val icon: String) {
    CAT_TOYS("🐾"),
    PLANTS("🪴"),
    ELECTRONICS("📺"),
    HOUSEHOLD("🛋️")
}

enum class GameItemType(
    val id: String,
    val category: ShopCategory,
    val price: Int,
    val icon: String,
    val triggerState: CatState?,
    val isFloorFlat: Boolean = false,
    val autoAlignWall: Boolean = false,
    val rewardedAdsRequired: Int = 0
) {
    // 1. Đồ chơi cho mèo (CAT_TOYS)
    FOOD_BOWL("food_bowl", ShopCategory.CAT_TOYS, 50, "🍲", CatState.EATING),
    YARN_BALL("yarn_ball", ShopCategory.CAT_TOYS, 60, "🧶", CatState.PLAYING),
    CAT_BED("cat_bed", ShopCategory.CAT_TOYS, 100, "🛏️", CatState.SLEEPING),
    CAT_TREE("cat_tree", ShopCategory.CAT_TOYS, 150, "🏰", CatState.PLAYING),
    TOY_MOUSE("toy_mouse", ShopCategory.CAT_TOYS, 75, "🐭", CatState.PLAYING),
    CAT_BOX("cat_box", ShopCategory.CAT_TOYS, 45, "📦", CatState.RELAXING),

    // 2. Cây cảnh (PLANTS)
    POTTED_PLANT("potted_plant", ShopCategory.PLANTS, 90, "🪴", null),
    CACTUS_POT("cactus_pot", ShopCategory.PLANTS, 70, "🌵", null),
    SUNFLOWER_VASE("sunflower_vase", ShopCategory.PLANTS, 110, "🌻", null),
    BONSAI_TREE("bonsai_tree", ShopCategory.PLANTS, 180, "🌳", CatState.RELAXING, rewardedAdsRequired = 1),

    // 3. Đồ điện tử (ELECTRONICS)
    SMART_TV("smart_tv", ShopCategory.ELECTRONICS, 250, "📺", CatState.RELAXING, autoAlignWall = true),
    ROBOT_VACUUM("robot_vacuum", ShopCategory.ELECTRONICS, 200, "🤖", CatState.PLAYING),
    RETRO_SPEAKER("retro_speaker", ShopCategory.ELECTRONICS, 140, "🔊", CatState.RELAXING, autoAlignWall = true),
    FLOOR_FAN("floor_fan", ShopCategory.ELECTRONICS, 120, "🌀", CatState.RELAXING),
    HAIR_DRYER("hair_dryer", ShopCategory.ELECTRONICS, 110, "💨", CatState.BATH_DRY),

    // 4. Đồ gia dụng - Các bộ Sofa, Bàn ghế Isometric theo góc tường & Phòng tắm (HOUSEHOLD)
    COZY_RUG("cozy_rug", ShopCategory.HOUSEHOLD, 80, "🧶", CatState.RELAXING, isFloorFlat = true),

    // Các bộ Sofa thiết kế khác nhau (Isometric theo góc tường)
    SOFA_CHAIR("sofa_chair", ShopCategory.HOUSEHOLD, 220, "🛋️", CatState.SLEEPING, autoAlignWall = true),
    SOFA_CORNER_L("sofa_corner_l", ShopCategory.HOUSEHOLD, 320, "🛋️", CatState.SLEEPING),
    SOFA_ROYAL_VELVET("sofa_royal_velvet", ShopCategory.HOUSEHOLD, 280, "🛋️", CatState.SLEEPING, autoAlignWall = true, rewardedAdsRequired = 2),
    SOFA_PINK_CUTE("sofa_pink_cute", ShopCategory.HOUSEHOLD, 240, "🛋️", CatState.RELAXING, autoAlignWall = true, rewardedAdsRequired = 1),

    // Các bộ Bàn Ghế thiết kế khác nhau (Isometric theo góc gạch & cạnh tường)
    WOOD_TABLE("wood_table", ShopCategory.HOUSEHOLD, 160, "🪑", CatState.RELAXING, autoAlignWall = true),
    DINING_SET_WOOD("dining_set_wood", ShopCategory.HOUSEHOLD, 260, "🪑", CatState.RELAXING, autoAlignWall = true),
    CAFE_TABLE_SET("cafe_table_set", ShopCategory.HOUSEHOLD, 210, "☕", CatState.RELAXING, autoAlignWall = true),
    STUDY_DESK_SET("study_desk_set", ShopCategory.HOUSEHOLD, 250, "💻", CatState.RELAXING, autoAlignWall = true),

    DOUBLE_BED("double_bed", ShopCategory.HOUSEHOLD, 340, "🛏️", CatState.SLEEPING, autoAlignWall = true),
    SINGLE_BED("single_bed", ShopCategory.HOUSEHOLD, 210, "🛌", CatState.SLEEPING, autoAlignWall = true),
    BUNK_BED("bunk_bed", ShopCategory.HOUSEHOLD, 430, "🛏️", CatState.SLEEPING, autoAlignWall = true, rewardedAdsRequired = 3),
    NIGHTSTAND("nightstand", ShopCategory.HOUSEHOLD, 85, "🗄️", null, autoAlignWall = true),
    WARDROBE("wardrobe", ShopCategory.HOUSEHOLD, 290, "🚪", null, autoAlignWall = true),
    DRESSER("dresser", ShopCategory.HOUSEHOLD, 195, "🗄️", null, autoAlignWall = true),
    BOOKCASE("bookcase", ShopCategory.HOUSEHOLD, 235, "📚", null, autoAlignWall = true),
    BENCH("bench", ShopCategory.HOUSEHOLD, 135, "🪑", CatState.RELAXING, autoAlignWall = true),
    DINING_CHAIR("dining_chair", ShopCategory.HOUSEHOLD, 95, "🪑", CatState.RELAXING, autoAlignWall = true),
    COFFEE_TABLE("coffee_table", ShopCategory.HOUSEHOLD, 120, "☕", null, autoAlignWall = true),
    VANITY("vanity", ShopCategory.HOUSEHOLD, 260, "🪞", null, autoAlignWall = true),
    RETRO_TV("retro_tv", ShopCategory.ELECTRONICS, 185, "📺", CatState.RELAXING, autoAlignWall = true),
    TV_CONSOLE("tv_console", ShopCategory.ELECTRONICS, 365, "📺", CatState.RELAXING, autoAlignWall = true, rewardedAdsRequired = 2),
    RAIN_SHOWER("rain_shower", ShopCategory.HOUSEHOLD, 185, "🚿", CatState.BATH_RINSE),
    CEDAR_TUB("cedar_tub", ShopCategory.HOUSEHOLD, 290, "🛁", CatState.BATH_TUB, rewardedAdsRequired = 2),
    PALM("parlor_palm", ShopCategory.PLANTS, 145, "🌴", null),
    LAVENDER("lavender", ShopCategory.PLANTS, 105, "🪻", null),
    SNAKE_PLANT("snake_plant", ShopCategory.PLANTS, 115, "🌱", null),
    FLOOR_LAMP("floor_lamp", ShopCategory.HOUSEHOLD, 130, "💡", null),
    BATHTUB("bathtub", ShopCategory.HOUSEHOLD, 240, "🛁", CatState.BATH_TUB, autoAlignWall = true),
    WATER_FAUCET("water_faucet", ShopCategory.HOUSEHOLD, 120, "🚿", CatState.BATH_RINSE),
    SOAP_BAR("soap_bar", ShopCategory.HOUSEHOLD, 40, "🧼", CatState.BATH_SOAP),

    // 5. Nội thất mới cho Phòng Ăn & Sân Nắng
    FRIDGE_CREAM("fridge_cream", ShopCategory.HOUSEHOLD, 260, "🧊", null, autoAlignWall = true),
    KITCHEN_COUNTER("kitchen_counter", ShopCategory.HOUSEHOLD, 280, "🍳", null, autoAlignWall = true),
    TREAT_PLATTER("treat_platter", ShopCategory.CAT_TOYS, 110, "🍰", CatState.RELAXING),
    FISH_AQUARIUM("fish_aquarium", ShopCategory.ELECTRONICS, 310, "🐠", CatState.PLAYING, autoAlignWall = true, rewardedAdsRequired = 2),
    CAT_WHEEL("cat_wheel", ShopCategory.CAT_TOYS, 240, "🎡", CatState.PLAYING, autoAlignWall = true, rewardedAdsRequired = 2),
    SUN_LOUNGER("sun_lounger", ShopCategory.HOUSEHOLD, 195, "🏖️", CatState.SLEEPING, autoAlignWall = true),
    LITTER_BOX("litter_box", ShopCategory.CAT_TOYS, 75, "🪣", null, autoAlignWall = true),
    SCRATCHING_POST("scratching_post", ShopCategory.CAT_TOYS, 95, "🪵", CatState.PLAYING);

    val isRewardedAdItem: Boolean get() = rewardedAdsRequired > 0

    companion object {
        fun fromId(id: String): GameItemType? = entries.find { it.id == id }
    }
}

data class PlacedItem(
    var uid: Long,
    val room: RoomType,
    val type: GameItemType,
    var u: Float,
    var v: Float,
    var flipped: Boolean = false,
    var sizePercent: Int = 100
) {
    companion object {
        const val MIN_SIZE = 50
        const val MAX_SIZE = 200
        const val SIZE_STEP = 10
    }
}

internal fun PlacedItem.roomScale(): Float {
    val depth = ((v - .41f) / (.85f - .41f)).coerceIn(0f, 1f)
    return (.85f + .25f * depth) * (sizePercent / 100f) / 900f
}

internal fun PlacedItem.floorFootprint(): RoomNavigation.Footprint? {
    if (type.isFloorFlat) return null
    val (halfWidth, halfDepth) = when (type) {
        GameItemType.SOFA_CORNER_L -> 92f to 44f
        GameItemType.DOUBLE_BED, GameItemType.BUNK_BED, GameItemType.DINING_SET_WOOD,
        GameItemType.STUDY_DESK_SET -> 74f to 36f
        GameItemType.SOFA_CHAIR, GameItemType.SOFA_ROYAL_VELVET, GameItemType.SOFA_PINK_CUTE,
        GameItemType.SINGLE_BED, GameItemType.WOOD_TABLE, GameItemType.CAFE_TABLE_SET,
        GameItemType.BATHTUB, GameItemType.CEDAR_TUB, GameItemType.SUN_LOUNGER -> 60f to 30f
        GameItemType.WARDROBE, GameItemType.DRESSER, GameItemType.BOOKCASE, GameItemType.BENCH,
        GameItemType.VANITY, GameItemType.TV_CONSOLE, GameItemType.KITCHEN_COUNTER,
        GameItemType.FISH_AQUARIUM, GameItemType.CAT_WHEEL -> 44f to 22f
        GameItemType.CAT_BED, GameItemType.CAT_TREE, GameItemType.CAT_BOX, GameItemType.DINING_CHAIR,
        GameItemType.COFFEE_TABLE, GameItemType.FRIDGE_CREAM, GameItemType.RAIN_SHOWER,
        GameItemType.LITTER_BOX -> 34f to 22f
        GameItemType.ROBOT_VACUUM, GameItemType.FOOD_BOWL, GameItemType.SMART_TV,
        GameItemType.RETRO_SPEAKER, GameItemType.RETRO_TV, GameItemType.TREAT_PLATTER,
        GameItemType.SCRATCHING_POST -> 26f to 14f
        GameItemType.TOY_MOUSE, GameItemType.YARN_BALL, GameItemType.SOAP_BAR,
        GameItemType.HAIR_DRYER -> 14f to 9f
        else -> 21f to 14f
    }
    val scale = roomScale()
    return RoomNavigation.Footprint(RoomNavigation.Point(u, v), halfWidth * scale + .009f, halfDepth * scale + .007f)
}

object ItemRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    // Dedicated opaque gradient paint (alpha ALWAYS stays 255 — never tainted by translucent shadows!)
    private val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.FILL
    }
    // Ultra-subtle architectural seam line (replaces thick cartoon brown outlines!)
    private val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x263B271A
        style = Paint.Style.STROKE
        strokeWidth = 1.0f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val accentStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x5AFFFFFF
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x4622160D, 0x1E22160D, 0x0022160D),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val warmGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x64FFE599, 0x24FFF5BE, 0x00FFF5BE),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val shaderMatrix = Matrix()
    private val tempRect = RectF()
    private val tempPath = Path()

    private fun drawSoftShadow(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
        // Directional warm sunlight from top-left windows casts soft floor shadow slightly down-right
        canvas.save()
        canvas.translate(cx + rx * 0.08f, cy + ry * 0.10f)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, softShadowPaint)
        canvas.restore()
    }

    // Exact isometric wall slope of living_room.png & bed_room.png (dy / dx = 0.415)
    private const val ISO_SLOPE = 0.415f

    private fun isoX(ox: Float, a: Float, b: Float): Float = ox - a + b
    private fun isoY(oy: Float, a: Float, b: Float, z: Float): Float = oy + (a + b) * ISO_SLOPE - z

    private fun shade(color: Int, factor: Float): Int = RealisticMaterialEngine.shadeWarm(color, factor)
    private fun lighten(color: Int, amount: Float): Int = RealisticMaterialEngine.blend(color, Color.WHITE, amount)

    private fun drawMaterialOverlay(
        canvas: Canvas,
        path: Path,
        material: RealisticMaterialEngine.MaterialKind?,
        alpha: Int,
        scale: Float,
        ox: Float,
        oy: Float
    ) {
        if (material == null || alpha <= 0) return
        val cappedAlpha = when (material) {
            RealisticMaterialEngine.MaterialKind.WOVEN_LINEN,
            RealisticMaterialEngine.MaterialKind.PLUSH_VELVET,
            RealisticMaterialEngine.MaterialKind.WOVEN_RUG -> (alpha * 0.45f).toInt()
            else -> alpha
        }.coerceIn(0, 255)
        val shader = RealisticMaterialEngine.shaderFor(material)
        shaderMatrix.reset()
        val s = (scale * 0.52f).coerceIn(0.18f, 1.4f)
        shaderMatrix.setScale(s, s)
        shaderMatrix.postTranslate(ox, oy)
        shader.setLocalMatrix(shaderMatrix)
        texturePaint.shader = shader
        texturePaint.alpha = cappedAlpha
        canvas.drawPath(path, texturePaint)
        texturePaint.shader = null
        texturePaint.alpha = 255
    }

    /**
     * Draws a soft directional isometric floor contact shadow with double-layer ambient occlusion.
     */
    private fun drawIsoFloorShadow(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        a0: Float,
        b0: Float,
        a1: Float,
        b1: Float,
        scale: Float
    ) {
        // Soft directional cast shadow toward bottom-right (matching sunlit window light!)
        val shift = 6f * scale
        drawIsoFloorQuad(canvas, ox + shift, oy + shift * 0.55f, a0 - 3f * scale, b0 - 3f * scale, a1 + 5f * scale, b1 + 5f * scale, 0x1D25180E)
        // Tighter core contact ambient occlusion right underneath furniture footprint
        drawIsoFloorQuad(canvas, ox + shift * 0.35f, oy + shift * 0.25f, a0, b0, a1 + 2f * scale, b1 + 2f * scale, 0x2B25180E)
    }

    /**
     * Architectural 3D isometric prism with directional sunlit gradients, procedural material shaders,
     * floor-contact ambient occlusion, and razor-thin sunlit bevel edges (ZERO heavy cartoon outlines!).
     */
    private fun drawIsoBox(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        a0: Float,
        b0: Float,
        z0: Float,
        a1: Float,
        b1: Float,
        z1: Float,
        topColor: Int,
        leftFaceColor: Int = shade(topColor, 0.85f),
        rightFaceColor: Int = shade(topColor, 0.70f),
        material: RealisticMaterialEngine.MaterialKind? = null,
        textureAlpha: Int = 82,
        scale: Float = 1f,
        plushBevel: Boolean = false
    ) {
        val xA1B0 = isoX(ox, a1, b0)
        val xA1B1 = isoX(ox, a1, b1)
        val xA0B1 = isoX(ox, a0, b1)
        val xA0B0 = isoX(ox, a0, b0)

        val yA1B0Top = isoY(oy, a1, b0, z1)
        val yA1B1Top = isoY(oy, a1, b1, z1)
        val yA0B1Top = isoY(oy, a0, b1, z1)
        val yA0B0Top = isoY(oy, a0, b0, z1)

        val yA1B0Bot = isoY(oy, a1, b0, z0)
        val yA1B1Bot = isoY(oy, a1, b1, z0)
        val yA0B1Bot = isoY(oy, a0, b1, z0)

        // 1. Front-Left Face (catches warm diffused window bounce light, vertical AO near bottom)
        tempPath.reset()
        tempPath.moveTo(xA1B0, yA1B0Top)
        tempPath.lineTo(xA1B1, yA1B1Top)
        tempPath.lineTo(xA1B1, yA1B1Bot)
        tempPath.lineTo(xA1B0, yA1B0Bot)
        tempPath.close()
        gradientPaint.shader = LinearGradient(
            xA1B0, yA1B0Top, xA1B0, yA1B0Bot,
            lighten(leftFaceColor, if (plushBevel) 0.08f else 0.03f),
            shade(leftFaceColor, 0.86f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tempPath, gradientPaint)
        gradientPaint.shader = null
        drawMaterialOverlay(canvas, tempPath, material, textureAlpha, scale, ox, oy)
        canvas.drawPath(tempPath, seamPaint)

        // 2. Front-Right Face (deeper architectural shade facing away from top-left windows)
        tempPath.reset()
        tempPath.moveTo(xA1B1, yA1B1Top)
        tempPath.lineTo(xA0B1, yA0B1Top)
        tempPath.lineTo(xA0B1, yA0B1Bot)
        tempPath.lineTo(xA1B1, yA1B1Bot)
        tempPath.close()
        gradientPaint.shader = LinearGradient(
            xA0B1, yA0B1Top, xA1B1, yA1B1Bot,
            lighten(rightFaceColor, 0.04f),
            shade(rightFaceColor, 0.84f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tempPath, gradientPaint)
        gradientPaint.shader = null
        drawMaterialOverlay(canvas, tempPath, material, (textureAlpha * 0.85f).toInt(), scale, ox, oy)
        canvas.drawPath(tempPath, seamPaint)

        // 3. Top Face (brightest sunlit horizontal plane with diagonal sunlight gradient!)
        tempPath.reset()
        tempPath.moveTo(xA0B0, yA0B0Top)
        tempPath.lineTo(xA0B1, yA0B1Top)
        tempPath.lineTo(xA1B1, yA1B1Top)
        tempPath.lineTo(xA1B0, yA1B0Top)
        tempPath.close()
        gradientPaint.shader = LinearGradient(
            xA0B0, yA0B0Top, xA1B1, yA1B1Top,
            lighten(topColor, if (plushBevel) 0.16f else 0.10f),
            shade(topColor, 0.92f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tempPath, gradientPaint)
        gradientPaint.shader = null
        drawMaterialOverlay(canvas, tempPath, material, textureAlpha, scale, ox, oy)

        // Plush soft dome pillowing sheen for upholstered cushions & mattresses
        if (plushBevel) {
            val cx = (xA0B0 + xA1B1) * 0.5f
            val cy = (yA0B0Top + yA1B1Top) * 0.5f
            val r = ((abs(xA1B0 - xA0B1) + abs(yA0B0Top - yA1B1Top)) * 0.28f).coerceAtLeast(2f)
            gradientPaint.shader = RadialGradient(cx - r * 0.2f, cy - r * 0.2f, r, 0x36FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawPath(tempPath, gradientPaint)
            gradientPaint.shader = null
        }

        // Crisp architectural sunlit bevel ridges along the front-top edges
        highlightPaint.strokeWidth = (1.25f * scale).coerceIn(0.65f, 1.9f)
        canvas.drawLine(xA1B0, yA1B0Top, xA1B1, yA1B1Top, highlightPaint)
        canvas.drawLine(xA1B1, yA1B1Top, xA0B1, yA0B1Top, highlightPaint)
        canvas.drawPath(tempPath, seamPaint)
    }

    private fun drawIsoFloorQuad(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        a0: Float,
        b0: Float,
        a1: Float,
        b1: Float,
        color: Int,
        material: RealisticMaterialEngine.MaterialKind? = null,
        textureAlpha: Int = 0,
        scale: Float = 1f
    ) {
        tempPath.reset()
        tempPath.moveTo(isoX(ox, a0, b0), isoY(oy, a0, b0, 0f))
        tempPath.lineTo(isoX(ox, a0, b1), isoY(oy, a0, b1, 0f))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, 0f))
        tempPath.lineTo(isoX(ox, a1, b0), isoY(oy, a1, b0, 0f))
        tempPath.close()
        fillPaint.color = color
        canvas.drawPath(tempPath, fillPaint)
        drawMaterialOverlay(canvas, tempPath, material, textureAlpha, scale, ox, oy)
    }

    private fun drawCylinderPot(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        topHalfW: Float,
        botHalfW: Float,
        height: Float,
        lightCol: Int,
        midCol: Int,
        darkCol: Int,
        material: RealisticMaterialEngine.MaterialKind? = null,
        scale: Float = 1f,
        soilColor: Int = 0xFF472C19.toInt()
    ) {
        drawSoftShadow(canvas, sx, sy + 2f * scale, botHalfW * 1.45f, botHalfW * 0.56f)
        val topY = sy - height
        val rimRy = topHalfW * 0.30f
        val botRy = botHalfW * 0.30f

        // Tapered pot body with realistic cylindrical horizontal lighting!
        tempPath.reset()
        tempPath.moveTo(sx - topHalfW, topY)
        tempPath.lineTo(sx - botHalfW, sy)
        tempPath.quadTo(sx, sy + botRy * 1.45f, sx + botHalfW, sy)
        tempPath.lineTo(sx + topHalfW, topY)
        tempPath.close()
        gradientPaint.shader = LinearGradient(
            sx - topHalfW, topY, sx + topHalfW, topY,
            intArrayOf(midCol, lightCol, midCol, darkCol),
            floatArrayOf(0f, 0.28f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tempPath, gradientPaint)
        gradientPaint.shader = null
        drawMaterialOverlay(canvas, tempPath, material, 72, scale, sx, sy)
        canvas.drawPath(tempPath, seamPaint)

        // Rolled ceramic/terracotta upper rim
        val rimW = topHalfW * 1.08f
        gradientPaint.shader = LinearGradient(sx - rimW, topY, sx + rimW, topY, lightCol, darkCol, Shader.TileMode.CLAMP)
        canvas.drawOval(sx - rimW, topY - rimRy, sx + rimW, topY + rimRy, gradientPaint)
        gradientPaint.shader = null
        canvas.drawOval(sx - rimW, topY - rimRy, sx + rimW, topY + rimRy, seamPaint)

        // Rich dark potting soil inside rim
        gradientPaint.shader = RadialGradient(sx - topHalfW * 0.2f, topY, topHalfW, lighten(soilColor, 0.14f), shade(soilColor, 0.72f), Shader.TileMode.CLAMP)
        canvas.drawOval(sx - topHalfW * 0.86f, topY - rimRy * 0.68f, sx + topHalfW * 0.86f, topY + rimRy * 0.68f, gradientPaint)
        gradientPaint.shader = null
    }

    private fun drawBotanicalLeaf(
        canvas: Canvas,
        bx: Float,
        by: Float,
        angleDeg: Float,
        len: Float,
        halfW: Float,
        darkCol: Int,
        lightCol: Int
    ) {
        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(angleDeg)
        tempPath.reset()
        tempPath.moveTo(0f, 0f)
        tempPath.cubicTo(-halfW * 1.15f, -len * 0.28f, -halfW * 0.94f, -len * 0.76f, 0f, -len)
        tempPath.cubicTo(halfW * 0.94f, -len * 0.76f, halfW * 1.15f, -len * 0.28f, 0f, 0f)
        tempPath.close()
        gradientPaint.shader = LinearGradient(-halfW, -len, halfW, 0f, lightCol, darkCol, Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, gradientPaint)
        gradientPaint.shader = null
        // Delicate translucent sunlit leaf midrib vein
        accentStroke.color = 0x58E5F8B2
        accentStroke.strokeWidth = (halfW * 0.14f).coerceAtLeast(0.75f)
        canvas.drawLine(0f, -len * 0.08f, 0f, -len * 0.86f, accentStroke)
        canvas.restore()
    }

    private fun drawFurniture(canvas: Canvas, type: GameItemType, sx: Float, sy: Float, scale: Float, animTimeSec: Float) {
        val oak = 0xFFD4AC7E.toInt()
        val walnut = 0xFF8C6245.toInt()
        val linen = 0xFFF5ECE0.toInt()
        val sage = 0xFF8BB8A3.toInt()
        val slateBlue = 0xFF688FA6.toInt()
        val terracotta = 0xFFCF8074.toInt()
        val brass = 0xFFDAB96D.toInt()

        fun box(
            a: Float, b: Float, z: Float, w: Float, d: Float, h: Float,
            color: Int,
            mat: RealisticMaterialEngine.MaterialKind? = null,
            texAlpha: Int = 86,
            plush: Boolean = false
        ) {
            drawIsoBox(
                canvas, sx, sy,
                a * scale, b * scale, z * scale,
                (a + w) * scale, (b + d) * scale, (z + h) * scale,
                color, shade(color, 0.85f), shade(color, 0.69f),
                mat, texAlpha, scale, plush
            )
        }

        fun legs(w: Float, d: Float, h: Float, col: Int = walnut) {
            val mat = if (col == walnut) RealisticMaterialEngine.MaterialKind.WALNUT_WOOD else RealisticMaterialEngine.MaterialKind.OAK_WOOD
            for (a in listOf(-w, w - 4.5f)) for (b in listOf(-d, d - 4.5f)) {
                box(a, b, 0f, 4.5f, 4.5f, h, col, mat, 70)
            }
        }

        fun mattress(w: Float, z: Float, blanket: Int) {
            // Solid oak bed rail frame
            box(-33f, -w, z, 66f, 2f * w, 5.5f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95)
            // Plush white linen mattress
            box(-31f, -w + 1.5f, z + 5.5f, 62f, 2f * w - 3f, 6.5f, linen, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 68, plush = true)
            // Crisp turned-down sheet cuff
            box(-12f, -w + 0.8f, z + 11.2f, 9f, 2f * w - 1.6f, 3.2f, 0xFFFFFDF9.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 55, plush = true)
            // Quilted plush duvet draped over lower 2/3 of bed
            box(-5f, -w + 0.5f, z + 11.5f, 36.5f, 2f * w - 1f, 4.2f, blanket, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, plush = true)
            // Paired plump sleeping pillows
            if (w >= 22f) {
                box(-29f, -w + 3f, z + 12f, 13f, w - 4.5f, 5.2f, 0xFFFFFBF4.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 58, plush = true)
                box(-29f, 1.5f, z + 12f, 13f, w - 4.5f, 5.2f, 0xFFFFFBF4.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 58, plush = true)
            } else {
                box(-29f, -w + 3.5f, z + 12f, 13f, 2f * w - 7f, 5.2f, 0xFFFFFBF4.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 58, plush = true)
            }
        }

        fun drawers(w: Float, d: Float, count: Int) {
            drawIsoFloorShadow(canvas, sx, sy, -w * scale, -d * scale, w * scale, d * scale, scale)
            // Tapered walnut feet
            legs(w - 2f, d - 2f, 4f, walnut)
            // Main oak cabinet carcass
            box(-w, -d, 4f, w * 2f, d * 2f, count * 12.5f + 4f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 96)
            // Beveled light oak top slab
            box(-w - 1f, -d - 1f, count * 12.5f + 8f, w * 2f + 2f, d * 2f + 2f, 2.5f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 100)
            // Recessed drawer fronts with brushed brass pulls
            for (i in 0 until count) {
                box(-w + 2f, d, 6.5f + i * 12.5f, w * 2f - 4f, 1.6f, 10f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 90)
                box(-4.5f, d + 1.6f, 10.5f + i * 12.5f, 9f, 1.4f, 2f, brass)
            }
        }

        when (type) {
            GameItemType.DOUBLE_BED, GameItemType.SINGLE_BED, GameItemType.BUNK_BED -> {
                val w = if (type == GameItemType.DOUBLE_BED) 26f else 16f
                drawIsoFloorShadow(canvas, sx, sy, -35f * scale, -w * scale, 35f * scale, w * scale, scale)
                legs(32f, w, 7f, walnut)
                // Slatted oak headboard with top cap rail
                box(-35f, -w, 4f, 4.5f, w * 2f, 30f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 105)
                box(-35.5f, -w - 0.5f, 34f, 5.5f, w * 2f + 1f, 3f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 90)
                mattress(w, 7f, if (type == GameItemType.DOUBLE_BED) sage else slateBlue)
                if (type == GameItemType.BUNK_BED) {
                    for (a in listOf(-33f, 29.5f)) for (b in listOf(-w, w - 3.5f)) {
                        box(a, b, 0f, 3.5f, 3.5f, 54f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 90)
                    }
                    mattress(w, 38f, terracotta)
                    // Upper safety guardrail + wooden climb ladder
                    box(-30f, w - 2.5f, 50f, 38f, 2.5f, 3.5f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95)
                    for (a in listOf(10f, 23f)) box(a, w, 0f, 3f, 2.5f, 47f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95)
                    for (z in 9..37 step 8) box(10f, w, z.toFloat(), 16f, 2.5f, 2.2f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 90)
                }
            }

            GameItemType.WARDROBE -> {
                drawIsoFloorShadow(canvas, sx, sy, -26f * scale, -14f * scale, 26f * scale, 14f * scale, scale)
                legs(23f, 12f, 4f, walnut)
                box(-25f, -13f, 4f, 50f, 26f, 64f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 100)
                // Crown molding cornice
                box(-26.5f, -14.5f, 68f, 53f, 29f, 3.5f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 96)
                // Twin shaker paneled doors + slim brushed brass handles
                for (a in listOf(-23.5f, 1f)) {
                    box(a, 13f, 7f, 22.5f, 1.8f, 58f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95)
                    box(a + 3f, 14.8f, 12f, 16.5f, 0.8f, 48f, shade(oak, 0.94f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 82)
                    box(if (a < 0f) -4.5f else 3.5f, 15.6f, 31f, 1.8f, 1.6f, 11f, brass)
                }
            }

            GameItemType.NIGHTSTAND -> drawers(13f, 12f, 2)
            GameItemType.DRESSER -> drawers(26f, 14f, 3)

            GameItemType.BOOKCASE -> {
                drawIsoFloorShadow(canvas, sx, sy, -25f * scale, -10f * scale, 25f * scale, 10f * scale, scale)
                box(-24f, -10f, 0f, 48f, 3f, 62f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 92)
                for (a in listOf(-24f, 21f)) box(a, -10f, 0f, 3f, 20f, 62f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 100)
                for (z in 0..60 step 20) box(-24f, -10f, z.toFloat(), 48f, 20f, 2.8f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 100)
                // Natural hardcover books in harmonious Nordic palette + tiny ceramic accent
                val bookPalette = intArrayOf(0xFF6B8E78.toInt(), 0xFFB8705C.toInt(), 0xFF56748B.toInt(), 0xFFD6B27A.toInt(), 0xFF8B6F8A.toInt())
                for (z in listOf(3f, 23f, 43f)) {
                    for (i in 0..5) {
                        val h = 10f + ((i * 5 + z.toInt()) % 6)
                        box(-18f + i * 5.8f, -5f, z, 4.6f, 11f, h, bookPalette[(i + z.toInt()) % bookPalette.size], RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 48)
                    }
                }
            }

            GameItemType.BENCH, GameItemType.DINING_CHAIR -> {
                val w = if (type == GameItemType.BENCH) 31f else 13.5f
                drawIsoFloorShadow(canvas, sx, sy, -w * scale, -14f * scale, w * scale, 14f * scale, scale)
                legs(w - 1f, 12f, 17f, walnut)
                box(-w, -13f, 17f, w * 2f, 26f, 3.8f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 98)
                box(-w + 1.5f, -11.5f, 20.8f, w * 2f - 3f, 23f, 3.6f, sage, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, plush = true)
                box(-w, -14f, 20.5f, w * 2f, 3.5f, 18f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 98)
            }

            GameItemType.COFFEE_TABLE -> {
                drawIsoFloorShadow(canvas, sx, sy, -30f * scale, -19f * scale, 30f * scale, 19f * scale, scale)
                legs(26f, 16f, 13f, walnut)
                // Lower slatted oak shelf
                box(-25f, -15f, 5f, 50f, 30f, 2f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 90)
                // Beveled Carrara marble tabletop
                box(-30f, -19f, 13f, 60f, 38f, 4.5f, 0xFFF4F4F2.toInt(), RealisticMaterialEngine.MaterialKind.CARRARA_MARBLE, 110)
                // Art books & ceramic espresso cup on tabletop
                box(-15f, -7f, 17.5f, 16f, 12f, 2.2f, terracotta, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 55)
                box(-13f, -5.5f, 19.7f, 14f, 10f, 2.0f, linen, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 50)
                box(10f, -4f, 17.5f, 6f, 6f, 5.5f, 0xFFFFFDF9.toInt())
            }

            GameItemType.VANITY -> {
                drawers(22f, 11f, 2)
                // Oak mirror frame + realistic reflective glass surface with diagonal sheen
                box(-16f, -11f, 31f, 32f, 3.5f, 28f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95)
                box(-13.5f, -7.5f, 33.5f, 27f, 1.2f, 23f, 0xFFCBE5EE.toInt())
                // Diagonal mirror glass specular shimmer
                highlightPaint.strokeWidth = 2.6f * scale
                canvas.drawLine(
                    isoX(sx, -8f * scale, -6.2f * scale), isoY(sy, -8f * scale, -6.2f * scale, 53f * scale),
                    isoX(sx, 6f * scale, -6.2f * scale), isoY(sy, 6f * scale, -6.2f * scale, 38f * scale),
                    highlightPaint
                )
                // Tiny glass perfume bottles on vanity top
                box(-16f, 0f, 31f, 4f, 4f, 7f, 0xFFF4B6C2.toInt())
                box(12f, 1f, 31f, 4f, 4f, 6f, brass)
            }

            GameItemType.RETRO_TV -> {
                drawIsoFloorShadow(canvas, sx, sy, -20f * scale, -13f * scale, 20f * scale, 13f * scale, scale)
                legs(17f, 10f, 5f, walnut)
                box(-19f, -12f, 5f, 38f, 24f, 28f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 105)
                box(-16.5f, 12f, 9f, 25f, 1.6f, 19f, 0xFF395062.toInt())
                for (z in listOf(13f, 21f)) box(11.5f, 12f, z, 4f, 2.2f, 4f, brass)
            }

            GameItemType.TV_CONSOLE -> {
                drawers(32f, 12f, 1)
                // Sleek brushed-metal TV stand + ultra-thin OLED panel with sunlit reflection
                box(-8f, -4f, 20f, 16f, 8f, 2.2f, 0xFF45525C.toInt())
                box(-2.5f, -2f, 22.2f, 5f, 4f, 5.5f, 0xFF45525C.toInt())
                box(-28f, -2.5f, 27.5f, 56f, 3.8f, 32f, 0xFF263038.toInt())
                box(-26f, 1.3f, 29.5f, 52f, 1f, 28f, 0xFF3A5C75.toInt())
                highlightPaint.strokeWidth = 2.8f * scale
                canvas.drawLine(
                    isoX(sx, -16f * scale, 2.5f * scale), isoY(sy, -16f * scale, 2.5f * scale, 54f * scale),
                    isoX(sx, 6f * scale, 2.5f * scale), isoY(sy, 6f * scale, 2.5f * scale, 34f * scale),
                    highlightPaint
                )
            }

            GameItemType.FRIDGE_CREAM -> {
                drawIsoFloorShadow(canvas, sx, sy, -20f * scale, -16f * scale, 20f * scale, 16f * scale, scale)
                // Creamy matte-gloss retro Smeg-inspired refrigerator with brushed chrome pulls!
                box(-18f, -15f, 2f, 36f, 30f, 68f, 0xFFF7EFE1.toInt(), null, 0, plush = true)
                box(-17.2f, 15f, 5f, 34.4f, 2.2f, 34f, 0xFFFCF6EB.toInt(), null, 0, plush = true)
                box(-17.2f, 15f, 41.5f, 34.4f, 2.2f, 26f, 0xFFFCF6EB.toInt(), null, 0, plush = true)
                box(10.5f, 17.2f, 18f, 2.4f, 2f, 15f, 0xFFC9D2D8.toInt())
                box(10.5f, 17.2f, 46f, 2.4f, 2f, 13f, 0xFFC9D2D8.toInt())
            }

            GameItemType.KITCHEN_COUNTER -> {
                drawIsoFloorShadow(canvas, sx, sy, -36f * scale, -15f * scale, 36f * scale, 15f * scale, scale)
                // Natural oak shaker kitchen base + recessed cabinet doors + brass pulls
                box(-35f, -14f, 0f, 70f, 28f, 30f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 102)
                for (a in listOf(-32f, -10f, 12f)) {
                    box(a, 14f, 3f, 20f, 1.5f, 24f, shade(oak, 0.94f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 88)
                    box(a + 8f, 15.5f, 21f, 4f, 1.2f, 1.8f, brass)
                }
                // Carrara marble stone countertop
                box(-36f, -15.5f, 30f, 72f, 31f, 4.2f, 0xFFF5F4F0.toInt(), RealisticMaterialEngine.MaterialKind.CARRARA_MARBLE, 115)
                // Recessed brushed stainless steel sink + arched chrome gooseneck faucet
                box(-26f, -9f, 34.2f, 22f, 17f, 1.5f, 0xFFB0BEC5.toInt())
                box(-16f, -11f, 35.5f, 2.6f, 2.6f, 11f, 0xFFDCE4E8.toInt())
                box(-16f, -11f, 45f, 2.6f, 8f, 2.4f, 0xFFDCE4E8.toInt())
                // Dark glass ceramic induction cooktop with subtle burner rings
                box(6f, -9f, 34.2f, 22f, 17f, 1.6f, 0xFF283238.toInt())
            }

            GameItemType.FISH_AQUARIUM -> {
                drawIsoFloorShadow(canvas, sx, sy, -30f * scale, -15f * scale, 30f * scale, 15f * scale, scale)
                // Solid walnut cabinet stand
                box(-29f, -14f, 0f, 58f, 28f, 22f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 105)
                // Natural sandy-gravel aquascape floor
                box(-26.5f, -11.5f, 22f, 53f, 23f, 3.5f, 0xFFCDB99B.toInt())
                // Translucent sunlit aquamarine glass tank water!
                box(-26.5f, -11.5f, 25.5f, 53f, 23f, 24f, 0xAA4BBCE0.toInt())

                // Swaying aquatic kelp fronds
                val kelpSway = sin(animTimeSec * 1.9f) * 3.5f * scale
                val kx1 = isoX(sx, -14f * scale, -2f * scale)
                val ky1 = isoY(sy, -14f * scale, -2f * scale, 26f * scale)
                drawBotanicalLeaf(canvas, kx1, ky1, -8f + kelpSway, 18f * scale, 3.2f * scale, 0xFF256F3E.toInt(), 0xFF56B368.toInt())
                drawBotanicalLeaf(canvas, kx1 + 4f * scale, ky1 + 1f * scale, 14f + kelpSway, 15f * scale, 2.8f * scale, 0xFF2D8047.toInt(), 0xFF69C77A.toInt())
                val kx2 = isoX(sx, 14f * scale, -4f * scale)
                val ky2 = isoY(sy, 14f * scale, -4f * scale, 26f * scale)
                drawBotanicalLeaf(canvas, kx2, ky2, -12f - kelpSway, 19f * scale, 3.2f * scale, 0xFF1F6337.toInt(), 0xFF4CA860.toInt())

                // Smooth organic curved tropical goldfish & golden koi swimming naturally (zero square blocks!)
                val swimA = sin(animTimeSec * 1.25f) * 14f
                val swimB = cos(animTimeSec * 1.05f) * 12f
                val f1x = isoX(sx, swimA * scale, 2f * scale)
                val f1y = isoY(sy, swimA * scale, 2f * scale, (35f + sin(animTimeSec * 2.8f) * 2.2f) * scale)
                val f1Dir = if (cos(animTimeSec * 1.25f) >= 0f) -1f else 1f
                drawAquaticFish(canvas, f1x, f1y, 5.2f * scale, f1Dir, 0xFFFF6D3B.toInt(), 0xFFFFAB76.toInt())

                val f2x = isoX(sx, -swimB * scale, -2f * scale)
                val f2y = isoY(sy, -swimB * scale, -2f * scale, (41f + cos(animTimeSec * 2.3f) * 2.0f) * scale)
                val f2Dir = if (sin(animTimeSec * 1.05f) >= 0f) -1f else 1f
                drawAquaticFish(canvas, f2x, f2y, 4.4f * scale, f2Dir, 0xFFFFC13B.toInt(), 0xFFFFEE9C.toInt())

                // Rising pearlescent air bubbles + glass reflection line
                fillPaint.color = 0xB8FFFFFF.toInt()
                for (b in 0..3) {
                    val p = ((animTimeSec * 0.65f + b * 0.25f) % 1f)
                    val bx = isoX(sx, (-11f + b * 8f) * scale, 5f * scale)
                    val by = isoY(sy, (-11f + b * 8f) * scale, 5f * scale, (26f + p * 21f) * scale)
                    canvas.drawCircle(bx, by, (1.8f + (b % 2) * 0.9f) * scale, fillPaint)
                }
                highlightPaint.strokeWidth = 2.2f * scale
                canvas.drawLine(
                    isoX(sx, -16f * scale, 11.5f * scale), isoY(sy, -16f * scale, 11.5f * scale, 47f * scale),
                    isoX(sx, -6f * scale, 11.5f * scale), isoY(sy, -6f * scale, 11.5f * scale, 31f * scale),
                    highlightPaint
                )
                // Sleek walnut LED aquarium hood
                box(-28f, -12.5f, 49.5f, 56f, 25f, 3.8f, walnut, RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 98)
            }

            GameItemType.SUN_LOUNGER -> {
                drawIsoFloorShadow(canvas, sx, sy, -35f * scale, -16f * scale, 35f * scale, 16f * scale, scale)
                legs(34f, 15f, 8f, walnut)
                box(-35f, -15f, 8f, 70f, 30f, 4.5f, oak, RealisticMaterialEngine.MaterialKind.OAK_WOOD, 102)
                // Plush cream resort linen cushion + inclined terracotta headrest + rolled bolster pillow
                box(-33f, -13.5f, 12.5f, 48f, 27f, 4.8f, linen, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, plush = true)
                box(12f, -13.5f, 12.5f, 21f, 27f, 13.5f, terracotta, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, plush = true)
                box(15f, -11f, 26f, 8f, 22f, 4.8f, 0xFFFFFBF4.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 60, plush = true)
            }
            else -> error("Unexpected furniture: $type")
        }
    }

    private fun drawAquaticFish(canvas: Canvas, cx: Float, cy: Float, r: Float, dir: Float, bodyCol: Int, hiCol: Int) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(dir, 1f)
        fillPaint.color = bodyCol
        tempPath.reset()
        tempPath.moveTo(r * 0.9f, 0f)
        tempPath.lineTo(r * 1.9f, -r * 0.72f)
        tempPath.lineTo(r * 1.75f, r * 0.72f)
        tempPath.close()
        canvas.drawPath(tempPath, fillPaint)
        gradientPaint.shader = LinearGradient(-r, -r * 0.6f, r, r * 0.6f, hiCol, bodyCol, Shader.TileMode.CLAMP)
        canvas.drawOval(-r * 1.1f, -r * 0.62f, r * 1.05f, r * 0.62f, gradientPaint)
        gradientPaint.shader = null
        fillPaint.color = 0xFF1A1A1A.toInt()
        canvas.drawCircle(-r * 0.55f, -r * 0.12f, r * 0.16f, fillPaint)
        canvas.restore()
    }

    fun drawItem(
        canvas: Canvas,
        type: GameItemType,
        sx: Float,
        sy: Float,
        scale: Float,
        flipped: Boolean = false,
        bowlFull: Boolean = false,
        animTimeSec: Float = 0f
    ) {
        seamPaint.strokeWidth = (0.95f * scale).coerceIn(0.6f, 1.4f)

        canvas.save()
        if (flipped) {
            canvas.scale(-1f, 1f, sx, sy)
        }

        when (type) {
            GameItemType.DOUBLE_BED,
            GameItemType.SINGLE_BED,
            GameItemType.BUNK_BED,
            GameItemType.NIGHTSTAND,
            GameItemType.WARDROBE,
            GameItemType.DRESSER,
            GameItemType.BOOKCASE,
            GameItemType.BENCH,
            GameItemType.DINING_CHAIR,
            GameItemType.COFFEE_TABLE,
            GameItemType.VANITY,
            GameItemType.RETRO_TV,
            GameItemType.TV_CONSOLE,
            GameItemType.FRIDGE_CREAM,
            GameItemType.KITCHEN_COUNTER,
            GameItemType.FISH_AQUARIUM,
            GameItemType.SUN_LOUNGER -> drawFurniture(canvas, type, sx, sy, scale, animTimeSec)

            GameItemType.COZY_RUG -> {
                // Woven Scandinavian/Persian wool rug with hand-knotted fringe tassels & authentic weave shader!
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -55f * u, -39f * u, 55f * u, 39f * u, u)
                // Hand-knotted cream wool fringe tassels along both ends
                accentStroke.color = 0xFFEFE4D4.toInt()
                accentStroke.strokeWidth = 1.6f * u
                for (bStep in -34..34 step 6) {
                    val b = bStep * u
                    canvas.drawLine(isoX(sx, -54f * u, b), isoY(sy, -54f * u, b, 0f), isoX(sx, -61f * u, b), isoY(sy, -61f * u, b, 0f), accentStroke)
                    canvas.drawLine(isoX(sx, 54f * u, b), isoY(sy, 54f * u, b, 0f), isoX(sx, 61f * u, b), isoY(sy, 61f * u, b, 0f), accentStroke)
                }
                drawIsoFloorQuad(canvas, sx, sy, -54f * u, -38f * u, 54f * u, 38f * u, 0xFFC56B5E.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_RUG, 95, u)
                drawIsoFloorQuad(canvas, sx, sy, -47f * u, -32f * u, 47f * u, 32f * u, 0xFFF2E2CD.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_RUG, 85, u)
                drawIsoFloorQuad(canvas, sx, sy, -42f * u, -28f * u, 42f * u, 28f * u, 0xFFD99482.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_RUG, 85, u)
                drawIsoFloorQuad(canvas, sx, sy, -23f * u, -16f * u, 23f * u, 16f * u, 0xFFB85C50.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_RUG, 90, u)
                drawIsoFloorQuad(canvas, sx, sy, -11f * u, -7.5f * u, 11f * u, 7.5f * u, 0xFFF6EBDC.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_RUG, 75, u)
            }

            // ---- 1. SOFA VẢI LANH CAM ĐẤT HIỆN ĐẠI ----
            GameItemType.SOFA_CHAIR -> {
                val u = scale
                val baseTerr = 0xFFD67E5C.toInt()
                val seatTerr = 0xFFE29374.toInt()
                val wal = 0xFF7B543A.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -48f * u, -24f * u, 48f * u, 26f * u, u)
                // Tapered oak/walnut Nordic legs
                for (ax in listOf(-43f, 38f)) for (bx in listOf(-19f, 17f)) {
                    drawIsoBox(canvas, sx, sy, ax * u, bx * u, 0f, (ax + 5f) * u, (bx + 5f) * u, 7f * u, wal, shade(wal, 0.84f), shade(wal, 0.68f), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 70, u)
                }
                // Hardwood base plinth
                drawIsoBox(canvas, sx, sy, -45f * u, -21f * u, 6.5f * u, 45f * u, 23f * u, 10.5f * u, 0xFFC89D72.toInt(), shade(0xFFC89D72.toInt(), 0.84f), shade(0xFFC89D72.toInt(), 0.68f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95, u)
                // Far sculpted linen armrest
                drawIsoBox(canvas, sx, sy, -46f * u, -22f * u, 10f * u, -34f * u, 24f * u, 33f * u, baseTerr, shade(baseTerr, 0.84f), shade(baseTerr, 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
                // Twin plush woven seat cushions
                drawIsoBox(canvas, sx, sy, -34.5f * u, -17f * u, 10f * u, -0.8f * u, 24f * u, 22.5f * u, seatTerr, shade(seatTerr, 0.86f), shade(seatTerr, 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 0.8f * u, -17f * u, 10f * u, 34.5f * u, 24f * u, 22.5f * u, seatTerr, shade(seatTerr, 0.86f), shade(seatTerr, 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
                // Twin plush backrest cushions
                drawIsoBox(canvas, sx, sy, -34.5f * u, -22f * u, 21f * u, -0.8f * u, -8f * u, 48f * u, baseTerr, shade(baseTerr, 0.84f), shade(baseTerr, 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 90, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 0.8f * u, -22f * u, 21f * u, 34.5f * u, -8f * u, 48f * u, baseTerr, shade(baseTerr, 0.84f), shade(baseTerr, 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 90, u, plushBevel = true)
                // Warm cream bouclé accent pillow
                drawIsoBox(canvas, sx, sy, -26f * u, -7.5f * u, 22.5f * u, -10f * u, 4f * u, 36.5f * u, 0xFFF7EBD5.toInt(), shade(0xFFF7EBD5.toInt(), 0.88f), shade(0xFFF7EBD5.toInt(), 0.76f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 76, u, plushBevel = true)
                // Near sculpted linen armrest
                drawIsoBox(canvas, sx, sy, 34f * u, -22f * u, 10f * u, 46f * u, 24f * u, 33f * u, baseTerr, shade(baseTerr, 0.84f), shade(baseTerr, 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
            }

            // ---- 2. SOFA GÓC CHỮ L PHONG CÁCH BẮC ÂU ----
            GameItemType.SOFA_CORNER_L -> {
                val u = scale * 0.95f
                val lightLinen = 0xFFE5E4DF.toInt()
                val midLinen = 0xFFD2D3CE.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -50f * u, -50f * u, 48f * u, 48f * u, u)
                // Right-wall wing
                drawIsoBox(canvas, sx, sy, -45f * u, -8f * u, 6f * u, -8f * u, 45f * u, 21f * u, lightLinen, shade(lightLinen, 0.85f), shade(lightLinen, 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 90, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -46f * u, -45f * u, 18f * u, -32f * u, 45f * u, 45f * u, midLinen, shade(midLinen, 0.84f), shade(midLinen, 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 92, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -46f * u, 35f * u, 6f * u, -7f * u, 46f * u, 31f * u, midLinen, shade(midLinen, 0.84f), shade(midLinen, 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
                // Left-wall wing
                drawIsoBox(canvas, sx, sy, -33f * u, -45f * u, 6f * u, 45f * u, -8f * u, 21f * u, 0xFFECEBE6.toInt(), shade(0xFFECEBE6.toInt(), 0.86f), shade(0xFFECEBE6.toInt(), 0.74f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 90, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -33f * u, -46f * u, 18f * u, 45f * u, -32f * u, 45f * u, lightLinen, shade(lightLinen, 0.85f), shade(lightLinen, 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 92, u, plushBevel = true)
                // Sage & Ochre plush throw pillows
                drawIsoBox(canvas, sx, sy, -30f * u, -30f * u, 21f * u, -14f * u, -16f * u, 36f * u, 0xFF669E92.toInt(), shade(0xFF669E92.toInt(), 0.84f), shade(0xFF669E92.toInt(), 0.68f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 75, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 8f * u, -31f * u, 21f * u, 24f * u, -18f * u, 35f * u, 0xFFE3B85C.toInt(), shade(0xFFE3B85C.toInt(), 0.85f), shade(0xFFE3B85C.toInt(), 0.70f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 75, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 35f * u, -46f * u, 6f * u, 46f * u, -7f * u, 31f * u, lightLinen, shade(lightLinen, 0.84f), shade(lightLinen, 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 88, u, plushBevel = true)
            }

            // ---- 3. SOFA NHUNG XANH NGỌC HOÀNG GIA ----
            GameItemType.SOFA_ROYAL_VELVET -> {
                val u = scale
                val deepVelvet = 0xFF287D72.toInt()
                val seatVelvet = 0xFF3A9689.toInt()
                val brass = 0xFFE0C06E.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -50f * u, -24f * u, 50f * u, 26f * u, u)
                for (ax in listOf(-45f, 40f)) for (bx in listOf(-19f, 17f)) {
                    drawIsoBox(canvas, sx, sy, ax * u, bx * u, 0f, (ax + 4.5f) * u, (bx + 4.5f) * u, 8f * u, brass, shade(brass, 0.82f), shade(brass, 0.65f), null, 0, u)
                }
                drawIsoBox(canvas, sx, sy, -48f * u, -22f * u, 7.5f * u, -36f * u, 24f * u, 36f * u, deepVelvet, shade(deepVelvet, 0.82f), shade(deepVelvet, 0.64f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 92, u, plushBevel = true)
                for (seg in listOf(-36f to -12.5f, -11.5f to 11.5f, 12.5f to 36f)) {
                    drawIsoBox(canvas, sx, sy, seg.first * u, -17.5f * u, 7.5f * u, seg.second * u, 23.5f * u, 22.5f * u, seatVelvet, shade(seatVelvet, 0.84f), shade(seatVelvet, 0.68f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 90, u, plushBevel = true)
                    drawIsoBox(canvas, sx, sy, seg.first * u, -22f * u, 21f * u, seg.second * u, -8.5f * u, 51f * u, deepVelvet, shade(deepVelvet, 0.82f), shade(deepVelvet, 0.64f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 94, u, plushBevel = true)
                }
                // Gold velvet bolster pillow
                drawIsoBox(canvas, sx, sy, 14f * u, -7.5f * u, 22.5f * u, 30f * u, 5f * u, 36.5f * u, 0xFFEDD080.toInt(), shade(0xFFEDD080.toInt(), 0.85f), shade(0xFFEDD080.toInt(), 0.70f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 80, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 36f * u, -22f * u, 7.5f * u, 48f * u, 24f * u, 36f * u, deepVelvet, shade(deepVelvet, 0.82f), shade(deepVelvet, 0.64f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 92, u, plushBevel = true)
            }

            // ---- 4. SOFA NHUNG HỒNG PHẤN PASTEL ----
            GameItemType.SOFA_PINK_CUTE -> {
                val u = scale * 0.95f
                val blush = 0xFFE6A5B8.toInt()
                val creamPink = 0xFFF2C8D4.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -42f * u, -22f * u, 42f * u, 24f * u, u)
                drawIsoBox(canvas, sx, sy, -40f * u, -20f * u, 5f * u, -28f * u, 22f * u, 32f * u, blush, shade(blush, 0.85f), shade(blush, 0.72f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 88, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -28f * u, -16f * u, 5f * u, -0.6f * u, 22.5f * u, 20.5f * u, creamPink, shade(creamPink, 0.86f), shade(creamPink, 0.74f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 85, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 0.6f * u, -16f * u, 5f * u, 28f * u, 22.5f * u, 20.5f * u, creamPink, shade(creamPink, 0.86f), shade(creamPink, 0.74f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 85, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -28f * u, -20f * u, 19f * u, 28f * u, -7f * u, 46.5f * u, blush, shade(blush, 0.84f), shade(blush, 0.70f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 90, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -10f * u, -6f * u, 20.5f * u, 10f * u, 6f * u, 34f * u, 0xFFFFFBF8.toInt(), shade(0xFFFFFBF8.toInt(), 0.90f), shade(0xFFFFFBF8.toInt(), 0.80f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 65, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 28f * u, -20f * u, 5f * u, 40f * u, 22f * u, 32f * u, blush, shade(blush, 0.85f), shade(blush, 0.72f), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 88, u, plushBevel = true)
            }

            // ---- 5. BÀN TRÀ GỖ SỒI NHẬT & ĐỆM ZABUTON ----
            GameItemType.WOOD_TABLE -> {
                val u = scale
                val oak = 0xFFD5AF82.toInt()
                val wal = 0xFF8A6144.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -42f * u, -28f * u, 42f * u, 34f * u, u)
                // Linen zabuton floor cushion
                drawIsoBox(canvas, sx, sy, -18f * u, 24f * u, 0f, 14f * u, 44f * u, 6.2f * u, 0xFFE5B47C.toInt(), shade(0xFFE5B47C.toInt(), 0.85f), shade(0xFFE5B47C.toInt(), 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 90, u, plushBevel = true)
                for (ax in listOf(-34f, 28f)) for (bx in listOf(-20f, 14f)) {
                    drawIsoBox(canvas, sx, sy, ax * u, bx * u, 0f, (ax + 6f) * u, (bx + 6f) * u, 20f * u, wal, shade(wal, 0.84f), shade(wal, 0.68f), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 88, u)
                }
                drawIsoBox(canvas, sx, sy, -38f * u, -24f * u, 20f * u, 38f * u, 24f * u, 26.5f * u, oak, shade(oak, 0.85f), shade(oak, 0.70f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 108, u)
                // Bamboo tea tray & ceramic matcha teapot + cup
                drawIsoBox(canvas, sx, sy, -13f * u, -8f * u, 26.5f * u, 13f * u, 8f * u, 29f * u, 0xFF9E7B54.toInt(), shade(0xFF9E7B54.toInt(), 0.84f), shade(0xFF9E7B54.toInt(), 0.68f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 80, u)
                drawIsoBox(canvas, sx, sy, -8f * u, -4f * u, 29f * u, 0f, 4f * u, 35f * u, 0xFF5D8A6B.toInt(), shade(0xFF5D8A6B.toInt(), 0.84f), shade(0xFF5D8A6B.toInt(), 0.68f), null, 0, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 4f * u, -2f * u, 29f * u, 9f * u, 3f * u, 33f * u, 0xFFF4EFE4.toInt(), shade(0xFFF4EFE4.toInt(), 0.88f), shade(0xFFF4EFE4.toInt(), 0.76f), null, 0, u)
            }

            // ---- 6. BỘ BÀN ĂN GỖ SỒI & 2 GHẾ TỰA ----
            GameItemType.DINING_SET_WOOD -> {
                val u = scale * 0.95f
                val oak = 0xFFD6B083.toInt()
                val wal = 0xFF8A6144.toInt()
                val seatCol = 0xFFEFE4D3.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -50f * u, -26f * u, 50f * u, 26f * u, u)
                // Far Chair
                drawIsoBox(canvas, sx, sy, -48f * u, -12f * u, 0f, -44f * u, 12f * u, 37f * u, oak, shade(oak, 0.84f), shade(oak, 0.68f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95, u)
                drawIsoBox(canvas, sx, sy, -44f * u, -12f * u, 0f, -26f * u, 12f * u, 17f * u, seatCol, shade(seatCol, 0.86f), shade(seatCol, 0.74f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 80, u, plushBevel = true)
                // Table legs + oak plank tabletop
                for (ax in listOf(-24f, 18.5f)) for (bx in listOf(-18f, 12.5f)) {
                    drawIsoBox(canvas, sx, sy, ax * u, bx * u, 0f, (ax + 5.5f) * u, (bx + 5.5f) * u, 26f * u, wal, shade(wal, 0.84f), shade(wal, 0.68f), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 88, u)
                }
                drawIsoBox(canvas, sx, sy, -29f * u, -22f * u, 26f * u, 29f * u, 22f * u, 32.5f * u, oak, shade(oak, 0.85f), shade(oak, 0.70f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 108, u)
                // Woven terracotta table runner + white ceramic plates
                drawIsoBox(canvas, sx, sy, -9f * u, -21f * u, 32.5f * u, 9f * u, 21f * u, 33.8f * u, 0xFFC76E5F.toInt(), shade(0xFFC76E5F.toInt(), 0.84f), shade(0xFFC76E5F.toInt(), 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, u)
                // Near Chair
                drawIsoBox(canvas, sx, sy, 26f * u, -12f * u, 0f, 44f * u, 12f * u, 17f * u, seatCol, shade(seatCol, 0.86f), shade(seatCol, 0.74f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 80, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, 44f * u, -12f * u, 0f, 48f * u, 12f * u, 37f * u, oak, shade(oak, 0.84f), shade(oak, 0.68f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95, u)
            }

            // ---- 7. BÀN TRÀ MẶT ĐÁ CẨM THẠCH CARRARA & 2 GHẾ ĐÔN NHUNG ----
            GameItemType.CAFE_TABLE_SET -> {
                val u = scale
                drawSoftShadow(canvas, sx, sy + 2f * u, 50f * u, 22f * u)
                // Far pleated blush velvet pouf stool
                val fSx = isoX(sx, -34f * u, 0f); val fSy = isoY(sy, -34f * u, 0f, 0f)
                drawCylinderPot(canvas, fSx, fSy, 15.5f * u, 15.5f * u, 19f * u, 0xFFF3C6D4.toInt(), 0xFFD995A8.toInt(), 0xFFB06E81.toInt(), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, u, soilColor = 0xFFE9B5C4.toInt())
                // Brushed brass pedestal base + stem
                gradientPaint.shader = LinearGradient(sx - 15f * u, sy, sx + 15f * u, sy, 0xFFF5DF9A.toInt(), 0xFFB38B3A.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(sx - 15f * u, sy - 5.5f * u, sx + 15f * u, sy + 5.5f * u, gradientPaint)
                canvas.drawRect(sx - 3f * u, sy - 28f * u, sx + 3f * u, sy, gradientPaint)
                gradientPaint.shader = null
                // Sculpted bevel-edge Carrara marble round tabletop!
                fillPaint.color = 0xFFDAD9D4.toInt()
                canvas.drawOval(sx - 28.5f * u, sy - 36f * u, sx + 28.5f * u, sy - 14.5f * u, fillPaint)
                tempPath.reset()
                tempPath.addOval(sx - 28.5f * u, sy - 39f * u, sx + 28.5f * u, sy - 17.5f * u, Path.Direction.CW)
                fillPaint.color = 0xFFF8F8F6.toInt()
                canvas.drawPath(tempPath, fillPaint)
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.CARRARA_MARBLE, 128, u, sx, sy)
                canvas.drawPath(tempPath, seamPaint)
                // Tiny ceramic cappuccino cup on marble table
                drawCylinderPot(canvas, sx + 4f * u, sy - 27f * u, 4.8f * u, 3.8f * u, 5.5f * u, 0xFFFFFFFF.toInt(), 0xFFECEAE4.toInt(), 0xFFC5C1B8.toInt(), null, u, soilColor = 0xFF7B4E2E.toInt())
                // Near sage velvet pouf stool
                val nSx = isoX(sx, 34f * u, 0f); val nSy = isoY(sy, 34f * u, 0f, 0f)
                drawCylinderPot(canvas, nSx, nSy, 15.5f * u, 15.5f * u, 19f * u, 0xFFAED7CD.toInt(), 0xFF77AEA1.toInt(), 0xFF4E8276.toInt(), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, u, soilColor = 0xFF9AC9BE.toInt())
            }

            // ---- 8. BÀN LÀM VIỆC GỖ SỒI & LAPTOP HIỆN ĐẠI ----
            GameItemType.STUDY_DESK_SET -> {
                val u = scale * 0.95f
                val oak = 0xFFD4AD80.toInt()
                val wal = 0xFF885F42.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -42f * u, -22f * u, 42f * u, 30f * u, u)
                drawIsoBox(canvas, sx, sy, -38f * u, -20f * u, 0f, -16f * u, 12f * u, 28f * u, wal, shade(wal, 0.84f), shade(wal, 0.68f), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 98, u)
                drawIsoBox(canvas, sx, sy, 32f * u, -20f * u, 0f, 38f * u, 12f * u, 28f * u, wal, shade(wal, 0.84f), shade(wal, 0.68f), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 92, u)
                drawIsoBox(canvas, sx, sy, -41f * u, -22f * u, 28f * u, 41f * u, 14f * u, 33.5f * u, oak, shade(oak, 0.86f), shade(oak, 0.72f), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 108, u)
                // Brushed aluminum laptop base & glowing display
                drawIsoBox(canvas, sx, sy, -14f * u, -6f * u, 33.5f * u, 14f * u, 6f * u, 35.2f * u, 0xFFD6DDE2.toInt(), 0xFFB0BAC2.toInt(), 0xFF909CA6.toInt(), null, 0, u)
                drawIsoBox(canvas, sx, sy, -14f * u, -10f * u, 35.2f * u, 14f * u, -6f * u, 50.5f * u, 0xFF2D3A44.toInt(), 0xFF1F2A32.toInt(), 0xFF64B5F6.toInt(), null, 0, u)
                // Upholstered warm caramel study chair
                drawIsoBox(canvas, sx, sy, -10f * u, 8f * u, 0f, 14f * u, 28f * u, 18f * u, 0xFFDCA66B.toInt(), shade(0xFFDCA66B.toInt(), 0.84f), shade(0xFFDCA66B.toInt(), 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, u, plushBevel = true)
                drawIsoBox(canvas, sx, sy, -10f * u, 22f * u, 18f * u, 14f * u, 28f * u, 36.5f * u, 0xFFD1975A.toInt(), shade(0xFFD1975A.toInt(), 0.84f), shade(0xFFD1975A.toInt(), 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, u, plushBevel = true)
            }

            // ---- 9. SMART TV & KỆ GỖ ÓC CHÓ ----
            GameItemType.SMART_TV -> {
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -44f * u, -17f * u, 44f * u, 17f * u, u)
                drawIsoBox(canvas, sx, sy, -42f * u, -14f * u, 0f, 42f * u, 14f * u, 19f * u, 0xFFCFA87C.toInt(), 0xFF8A6144.toInt(), 0xFF6B4A32.toInt(), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 100, u)
                drawIsoBox(canvas, sx, sy, -35f * u, -3f * u, 19.5f * u, 35f * u, 3f * u, 60f * u, 0xFF242D35.toInt(), 0xFF1A2229.toInt(), 0xFF477294.toInt(), null, 0, u)
                highlightPaint.strokeWidth = 2.6f * u
                canvas.drawLine(
                    isoX(sx, -22f * u, 3.2f * u), isoY(sy, -22f * u, 3.2f * u, 56f * u),
                    isoX(sx, 8f * u, 3.2f * u), isoY(sy, 8f * u, 3.2f * u, 28f * u),
                    highlightPaint
                )
            }

            // ---- 10. BÁT GỐM SỨ CAO CẤP CHO MÈO ----
            GameItemType.FOOD_BOWL -> {
                val bw = 34f * scale
                val bh = 18f * scale
                drawCylinderPot(canvas, sx, sy + 2f * scale, bw * 0.92f, bw, bh * 1.12f, 0xFFB8DCF0.toInt(), 0xFF6DAAD0.toInt(), 0xFF437CA2.toInt(), null, scale, soilColor = if (bowlFull) 0xFF6B4121.toInt() else 0xFFE3F2F8.toInt())
                // Glossy glazed specular arc on bowl rim
                highlightPaint.strokeWidth = 2.0f * scale
                canvas.drawArc(sx - bw * 0.85f, sy - bh * 1.15f, sx + bw * 0.85f, sy - bh * 0.45f, 200f, 95f, false, highlightPaint)
                if (bowlFull) {
                    val kibbles = arrayOf(-14f to -19f, -6f to -22f, 4f to -20f, 13f to -19f, -9f to -15f, 0f to -16f, 9f to -15f, -2f to -24f)
                    for ((idxK, kpt) in kibbles.withIndex()) {
                        val kx = sx + kpt.first * scale
                        val ky = sy + kpt.second * scale
                        val kr = (3.4f + (idxK % 2) * 0.8f) * scale
                        gradientPaint.shader = RadialGradient(kx - kr * 0.3f, ky - kr * 0.3f, kr * 1.4f, 0xFFC98B4B.toInt(), 0xFF6B3C1B.toInt(), Shader.TileMode.CLAMP)
                        canvas.drawCircle(kx, ky, kr, gradientPaint)
                        gradientPaint.shader = null
                    }
                }
            }

            // ---- 11. CUỘN LEN MỀM TẢ THỰC ----
            GameItemType.YARN_BALL -> {
                val r = 24f * scale
                val cy = sy - r * 0.75f
                drawSoftShadow(canvas, sx, sy + 2f * scale, r * 1.15f, r * 0.46f)
                // Loose wavy wool thread trailing onto the porcelain floor
                accentStroke.color = 0xFFC04848.toInt()
                accentStroke.strokeWidth = 2.6f * scale
                tempPath.reset()
                tempPath.moveTo(sx + r * 0.6f, sy - r * 0.1f)
                tempPath.cubicTo(sx + r * 1.4f, sy + r * 0.35f, sx + r * 0.9f, sy + r * 0.65f, sx + r * 1.85f, sy + r * 0.38f)
                canvas.drawPath(tempPath, accentStroke)

                // Softly shaded wool sphere + textured yarn wrap ridges
                gradientPaint.shader = RadialGradient(sx - r * 0.32f, cy - r * 0.35f, r * 1.35f, 0xFFE86F66.toInt(), 0xFF8E2424.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx, cy, r, gradientPaint)
                gradientPaint.shader = null
                accentStroke.color = 0x665C1414
                accentStroke.strokeWidth = 1.7f * scale
                canvas.drawArc(sx - r * 0.82f, cy - r * 0.78f, sx + r * 0.82f, cy + r * 0.78f, 18f, 148f, false, accentStroke)
                canvas.drawArc(sx - r * 0.72f, cy - r * 0.88f, sx + r * 0.72f, cy + r * 0.68f, 200f, 140f, false, accentStroke)
                accentStroke.color = 0x48FFD2CE
                canvas.drawArc(sx - r * 0.65f, cy - r * 0.65f, sx + r * 0.65f, cy + r * 0.65f, 220f, 95f, false, accentStroke)
            }

            // ---- 12. Ổ ĐỆM LÔNG CỪU BOUCLÉ ÊM ÁI ----
            GameItemType.CAT_BED -> {
                val bw = 56f * scale
                val bh = 32f * scale
                drawSoftShadow(canvas, sx, sy + 4f * scale, bw * 1.08f, bh * 0.72f)
                // Outer plush bolster ring with soft 3D radial shading & woven linen texture
                tempPath.reset()
                tempPath.addOval(sx - bw, sy - bh * 1.12f, sx + bw, sy + bh * 0.68f, Path.Direction.CW)
                gradientPaint.shader = RadialGradient(sx - bw * 0.22f, sy - bh * 0.55f, bw * 1.25f, 0xFFF3D1A0.toInt(), 0xFFBE8A52.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(tempPath, gradientPaint)
                gradientPaint.shader = null
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 78, scale, sx, sy)
                canvas.drawPath(tempPath, seamPaint)

                // Deep recessed plush sherpa interior pillow
                tempPath.reset()
                tempPath.addOval(sx - bw * 0.68f, sy - bh * 0.78f, sx + bw * 0.68f, sy + bh * 0.36f, Path.Direction.CW)
                gradientPaint.shader = RadialGradient(sx, sy - bh * 0.15f, bw * 0.72f, 0xFFFFFBF2.toInt(), 0xFFD9C3A8.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(tempPath, gradientPaint)
                gradientPaint.shader = null
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, 65, scale, sx, sy)
                // Soft rim top highlight
                highlightPaint.strokeWidth = 2.4f * scale
                canvas.drawArc(sx - bw * 0.88f, sy - bh * 1.02f, sx + bw * 0.88f, sy + bh * 0.52f, 200f, 115f, false, highlightPaint)
            }

            // ---- 13. CÂY MÈO GỖ SỒI & DÂY THỪNG SISAL ĐA TẦNG ----
            GameItemType.CAT_TREE -> {
                val tw = 44f * scale
                val th = 84f * scale
                drawSoftShadow(canvas, sx, sy + 4f * scale, tw * 1.12f, tw * 0.44f)
                // Solid natural oak base disk
                drawCylinderPot(canvas, sx, sy + 2f * scale, tw, tw, 11f * scale, 0xFFE6C59C.toInt(), 0xFFC59B6D.toInt(), 0xFF966F48.toInt(), RealisticMaterialEngine.MaterialKind.OAK_WOOD, scale, soilColor = 0xFFDAB486.toInt())
                // Braided natural sisal rope scratching trunk!
                tempPath.reset()
                tempPath.addRoundRect(sx - tw * 0.24f, sy - th, sx + tw * 0.24f, sy - 4f * scale, 6f * scale, 6f * scale, Path.Direction.CW)
                gradientPaint.shader = LinearGradient(sx - tw * 0.24f, sy, sx + tw * 0.24f, sy, 0xFFDCC09A.toInt(), 0xFF9A7952.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(tempPath, gradientPaint)
                gradientPaint.shader = null
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.SISAL_ROPE, 130, scale, sx, sy)
                canvas.drawPath(tempPath, seamPaint)
                // Side mid-level oak stepping perch
                drawCylinderPot(canvas, sx - tw * 0.52f, sy - th * 0.45f, tw * 0.44f, tw * 0.44f, 8f * scale, 0xFFF7EFE2.toInt(), 0xFFD9C7B2.toInt(), 0xFFB09B84.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, scale, soilColor = 0xFFFBF5EB.toInt())
                // Plush top observation nest
                drawCylinderPot(canvas, sx, sy - th + 6f * scale, tw * 0.72f, tw * 0.68f, 14f * scale, 0xFFFBF3E4.toInt(), 0xFFE0CCB4.toInt(), 0xFFB59E85.toInt(), RealisticMaterialEngine.MaterialKind.PLUSH_VELVET, scale, soilColor = 0xFFEDE0CE.toInt())
                // Gently swaying hanging pom-pom toy
                val swing = sin(animTimeSec * 2.8f) * 5f * scale
                accentStroke.color = 0xFFA68B6B.toInt()
                accentStroke.strokeWidth = 1.4f * scale
                canvas.drawLine(sx + tw * 0.48f, sy - th + 6f * scale, sx + tw * 0.52f + swing, sy - th + 28f * scale, accentStroke)
                gradientPaint.shader = RadialGradient(sx + tw * 0.50f + swing, sy - th + 29f * scale, 7f * scale, 0xFFF9D5DF.toInt(), 0xFFD4889E.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx + tw * 0.52f + swing, sy - th + 31f * scale, 6.2f * scale, gradientPaint)
                gradientPaint.shader = null
            }

            // ---- 14. CHUỘT NHỒI BÔNG VẢI NỈ ----
            GameItemType.TOY_MOUSE -> {
                val mw = 28f * scale
                val mh = 17f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, mw * 1.05f, mh * 0.55f)
                // Curly twine tail
                accentStroke.color = 0xFFD18E9E.toInt()
                accentStroke.strokeWidth = 2.0f * scale
                tempPath.reset()
                tempPath.moveTo(sx + mw * 0.65f, sy - mh * 0.4f)
                tempPath.quadTo(sx + mw * 1.25f, sy - mh * 0.9f, sx + mw * 1.15f, sy - mh * 0.1f)
                canvas.drawPath(tempPath, accentStroke)
                // Soft felt body
                gradientPaint.shader = RadialGradient(sx - mw * 0.2f, sy - mh * 0.9f, mw * 1.1f, 0xFFB8C4CC.toInt(), 0xFF6B7982.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(sx - mw * 0.85f, sy - mh * 1.25f, sx + mw * 0.78f, sy + mh * 0.25f, gradientPaint)
                gradientPaint.shader = null
                // Felt pink ear + nose + tiny shiny bead eye
                fillPaint.color = 0xFFEAA4B6.toInt()
                canvas.drawCircle(sx - mw * 0.30f, sy - mh * 1.25f, 7.2f * scale, fillPaint)
                canvas.drawCircle(sx - mw * 0.84f, sy - mh * 0.48f, 3.6f * scale, fillPaint)
                fillPaint.color = 0xFF263238.toInt()
                canvas.drawCircle(sx - mw * 0.56f, sy - mh * 0.72f, 2.2f * scale, fillPaint)
            }

            // ---- 15. THÙNG CARTON KRAFT CÓ NẮP MỞ ----
            GameItemType.CAT_BOX -> {
                val u = scale
                val kraft = 0xFFCFA575.toInt()
                drawIsoFloorShadow(canvas, sx, sy, -29f * u, -25f * u, 29f * u, 25f * u, u)
                // Open back folded flaps
                drawIsoBox(canvas, sx, sy, -28f * u, -34f * u, 31f * u, 28f * u, -24f * u, 33f * u, lighten(kraft, 0.08f), shade(kraft, 0.86f), shade(kraft, 0.72f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 60, u)
                // Main kraft box with recessed dark shadowed interior
                drawIsoBox(canvas, sx, sy, -28f * u, -24f * u, 0f, 28f * u, 24f * u, 32f * u, 0xFF7D5836.toInt(), shade(kraft, 0.85f), shade(kraft, 0.70f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 75, u)
                // Front open folded flap
                drawIsoBox(canvas, sx, sy, -28f * u, 24f * u, 26f * u, 28f * u, 34f * u, 28.5f * u, kraft, shade(kraft, 0.84f), shade(kraft, 0.68f), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 65, u)
            }

            // ---- 16. CÂY CẢNH LÁ RỘNG CHẬU GỐM NUNG (MONSTERA / FICUS) ----
            GameItemType.POTTED_PLANT -> {
                val sway = sin(animTimeSec * 1.9f + sx * 0.01f) * 2.8f
                drawCylinderPot(canvas, sx, sy + 2f * scale, 22f * scale, 16f * scale, 34f * scale, 0xFFD98762.toInt(), 0xFFB86342.toInt(), 0xFF854128.toInt(), RealisticMaterialEngine.MaterialKind.TERRACOTTA_CLAY, scale)
                val baseY = sy - 32f * scale
                // Woody stems + 9 layered botanical veined tropical leaves (back shade -> front sunlit!)
                val leaves = arrayOf(
                    Triple(-14f, -38f, -46f), Triple(14f, -36f, 44f),
                    Triple(-22f, -22f, -66f), Triple(22f, -22f, 64f),
                    Triple(-6f, -46f, -18f), Triple(8f, -44f, 22f),
                    Triple(0f, -52f, 2f)
                )
                for ((idxL, lf) in leaves.withIndex()) {
                    accentStroke.color = 0xFF3E6330.toInt()
                    accentStroke.strokeWidth = 2.1f * scale
                    val tx = sx + lf.first * scale * 0.45f
                    val ty = baseY + lf.second * scale * 0.45f
                    canvas.drawLine(sx, baseY, tx, ty, accentStroke)
                    val dark = if (idxL < 3) 0xFF1F5726.toInt() else 0xFF2D6F31.toInt()
                    val light = if (idxL < 3) 0xFF478C43.toInt() else 0xFF66B357.toInt()
                    drawBotanicalLeaf(canvas, tx, ty, lf.third + sway, (24f + (idxL % 3) * 4f) * scale, (9.5f + (idxL % 2) * 2f) * scale, dark, light)
                }
            }

            // ---- 17. CHẬU XƯƠNG RỒNG GÂN NỔI & HOA SA MẠC ----
            GameItemType.CACTUS_POT -> {
                drawCylinderPot(canvas, sx, sy + 2f * scale, 20f * scale, 15f * scale, 26f * scale, 0xFFE5B893.toInt(), 0xFFC58D65.toInt(), 0xFF8F5E3D.toInt(), RealisticMaterialEngine.MaterialKind.TERRACOTTA_CLAY, scale, soilColor = 0xFFB39B7D.toInt())
                val baseY = sy - 24f * scale
                // Side cactus arm
                gradientPaint.shader = LinearGradient(sx + 6f * scale, baseY - 26f * scale, sx + 22f * scale, baseY - 26f * scale, 0xFF5FA354.toInt(), 0xFF2A5E2B.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx + 6f * scale, baseY - 30f * scale, sx + 20f * scale, baseY - 12f * scale, 7f * scale, 7f * scale, gradientPaint)
                // Main ribbed columnar cactus body
                gradientPaint.shader = LinearGradient(sx - 13f * scale, baseY, sx + 13f * scale, baseY, intArrayOf(0xFF3E783B.toInt(), 0xFF6CB360.toInt(), 0xFF3A7538.toInt(), 0xFF214D24.toInt()), floatArrayOf(0f, 0.30f, 0.68f, 1f), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx - 13f * scale, baseY - 46f * scale, sx + 13f * scale, baseY + 3f * scale, 13f * scale, 13f * scale, gradientPaint)
                gradientPaint.shader = null
                // Vertical cactus rib grooves & pale spine dots
                accentStroke.color = 0x441B401D
                accentStroke.strokeWidth = 1.2f * scale
                canvas.drawLine(sx - 4.5f * scale, baseY - 43f * scale, sx - 4.5f * scale, baseY, accentStroke)
                canvas.drawLine(sx + 4.5f * scale, baseY - 43f * scale, sx + 4.5f * scale, baseY, accentStroke)
                // Multi-petal coral desert blossom on crown
                for (p in 0..5) {
                    canvas.save()
                    canvas.translate(sx, baseY - 46f * scale)
                    canvas.rotate(p * 60f)
                    fillPaint.color = if (p % 2 == 0) 0xFFEF6C8C.toInt() else 0xFFF89BB3.toInt()
                    canvas.drawOval(-2.6f * scale, -8.5f * scale, 2.6f * scale, -1f * scale, fillPaint)
                    canvas.restore()
                }
                fillPaint.color = 0xFFFFD54F.toInt()
                canvas.drawCircle(sx, baseY - 46f * scale, 2.5f * scale, fillPaint)
            }

            // ---- 18. BÌNH GỐM HOA HƯỚNG DƯƠNG TƯƠI ----
            GameItemType.SUNFLOWER_VASE -> {
                val sway = sin(animTimeSec * 2.0f + sx * 0.01f) * 2.4f
                drawCylinderPot(canvas, sx, sy + 2f * scale, 17f * scale, 21f * scale, 36f * scale, 0xFFD9EEF5.toInt(), 0xFF8AC0D4.toInt(), 0xFF568CA3.toInt(), null, scale, soilColor = 0xFF477285.toInt())
                // Glossy ceramic highlight band
                highlightPaint.strokeWidth = 2.6f * scale
                canvas.drawLine(sx - 8f * scale, sy - 30f * scale, sx - 10f * scale, sy - 8f * scale, highlightPaint)
                val topY = sy - 34f * scale
                drawBotanicalLeaf(canvas, sx - 4f * scale, topY, -54f + sway, 22f * scale, 7.5f * scale, 0xFF2B6926.toInt(), 0xFF5CA342.toInt())
                drawBotanicalLeaf(canvas, sx + 4f * scale, topY, 52f + sway, 22f * scale, 7.5f * scale, 0xFF32752C.toInt(), 0xFF69B04D.toInt())
                // 2 Sunlit detailed sunflowers
                for ((ox, oy, rad) in listOf(Triple(-10f, -24f, 13f), Triple(7f, -32f, 16f))) {
                    val fx = sx + ox * scale + sway * 0.7f
                    val fy = topY + oy * scale
                    accentStroke.color = 0xFF3E782B.toInt()
                    accentStroke.strokeWidth = 2.4f * scale
                    canvas.drawLine(sx, topY, fx, fy, accentStroke)
                    for (p in 0 until 12) {
                        canvas.save()
                        canvas.translate(fx, fy)
                        canvas.rotate(p * 30f)
                        fillPaint.color = if (p % 2 == 0) 0xFFFFCA28.toInt() else 0xFFF2A416.toInt()
                        canvas.drawOval(-2.6f * scale, -rad * scale, 2.6f * scale, -rad * 0.32f * scale, fillPaint)
                        canvas.restore()
                    }
                    gradientPaint.shader = RadialGradient(fx - 2f * scale, fy - 2f * scale, rad * 0.52f * scale, 0xFF6B3E22.toInt(), 0xFF361C0D.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawCircle(fx, fy, rad * 0.44f * scale, gradientPaint)
                    gradientPaint.shader = null
                }
            }

            // ---- 19. CÂY BONSAI GỐM SỨ NGHỆ THUẬT ----
            GameItemType.BONSAI_TREE -> {
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -30f * u, -18f * u, 30f * u, 18f * u, u)
                // Glazed slate stoneware rectangular bonsai tray + mossy earth
                drawIsoBox(canvas, sx, sy, -28f * u, -16f * u, 0f, 28f * u, 16f * u, 14f * u, 0xFF566B46.toInt(), 0xFF4D606B.toInt(), 0xFF35454E.toInt(), RealisticMaterialEngine.MaterialKind.TERRACOTTA_CLAY, 55, u)
                // Gnarled curved sculptural woody trunk + branches
                accentStroke.color = 0xFF63442F.toInt()
                accentStroke.strokeWidth = 8.5f * u
                tempPath.reset()
                tempPath.moveTo(sx - 4f * u, sy - 14f * u)
                tempPath.cubicTo(sx + 10f * u, sy - 28f * u, sx - 12f * u, sy - 44f * u, sx + 2f * u, sy - 62f * u)
                canvas.drawPath(tempPath, accentStroke)
                accentStroke.strokeWidth = 4.6f * u
                canvas.drawLine(sx - 3f * u, sy - 38f * u, sx - 24f * u, sy - 50f * u, accentStroke)
                canvas.drawLine(sx + 2f * u, sy - 42f * u, sx + 25f * u, sy - 48f * u, accentStroke)
                // Layered sunlit bonsai cloud foliage pads!
                val pads = arrayOf(Triple(-24f, -54f, 18f), Triple(24f, -50f, 17f), Triple(2f, -68f, 22f))
                for ((px, py, pr) in pads) {
                    val cx = sx + px * u; val cy = sy + py * u; val r = pr * u
                    gradientPaint.shader = RadialGradient(cx - r * 0.25f, cy - r * 0.35f, r * 1.25f, 0xFF6DB357.toInt(), 0xFF215226.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawOval(cx - r, cy - r * 0.56f, cx + r, cy + r * 0.44f, gradientPaint)
                    gradientPaint.shader = null
                    fillPaint.color = 0x55B2E67C
                    canvas.drawOval(cx - r * 0.65f, cy - r * 0.48f, cx + r * 0.35f, cy - r * 0.04f, fillPaint)
                }
            }

            // ---- 20. ROBOT HÚT BỤI HIỆN ĐẠI ----
            GameItemType.ROBOT_VACUUM -> {
                val rw = 35f * scale
                val rh = 20f * scale
                drawSoftShadow(canvas, sx, sy + 3f * scale, rw * 1.06f, rh * 0.72f)
                drawCylinderPot(canvas, sx, sy + 2f * scale, rw, rw, 10f * scale, 0xFFFFFFFF.toInt(), 0xFFE3E7EA.toInt(), 0xFFB0B9BF.toInt(), null, scale, soilColor = 0xFFF5F7F8.toInt())
                // Raised LiDAR laser turret + subtle glowing emerald status ring
                drawCylinderPot(canvas, sx, sy - 8f * scale, rw * 0.32f, rw * 0.34f, 6f * scale, 0xFF54626B.toInt(), 0xFF323C42.toInt(), 0xFF1F262B.toInt(), null, scale, soilColor = 0xFF3E4A52.toInt())
                accentStroke.color = 0xCC26E28A.toInt()
                accentStroke.strokeWidth = 2.0f * scale
                canvas.drawOval(sx - rw * 0.24f, sy - 16f * scale, sx + rw * 0.24f, sy - 11.5f * scale, accentStroke)
            }

            // ---- 21. LOA GỖ VINTAGE HI-FI ----
            GameItemType.RETRO_SPEAKER -> {
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -26f * u, -14f * u, 26f * u, 14f * u, u)
                drawIsoBox(canvas, sx, sy, -26f * u, -14f * u, 0f, 26f * u, 14f * u, 36f * u, 0xFF9C7252.toInt(), 0xFF7D583C.toInt(), 0xFF5E3F29.toInt(), RealisticMaterialEngine.MaterialKind.WALNUT_WOOD, 108, u)
                // Woven acoustic speaker grille cloth + brass trim
                drawIsoBox(canvas, sx, sy, -22f * u, 14f * u, 4f * u, 22f * u, 15.2f * u, 31f * u, 0xFF453B34.toInt(), 0xFF362E28.toInt(), 0xFF28221D.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, u)
                drawIsoBox(canvas, sx, sy, -8f * u, 15.2f * u, 32f * u, 8f * u, 16f * u, 33.8f * u, 0xFFDAB96D.toInt(), 0xFFC29E4F.toInt(), 0xFFA6833B.toInt(), null, 0, u)
            }

            // ---- 22. QUẠT ĐỨNG KIM LOẠI CHẢI XƯỚC ----
            GameItemType.FLOOR_FAN -> {
                val fw = 34f * scale
                val fh = 84f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, fw * 0.85f, fw * 0.34f)
                drawCylinderPot(canvas, sx, sy + 2f * scale, fw * 0.62f, fw * 0.66f, 7f * scale, 0xFFEDF1F4.toInt(), 0xFFC6CFD5.toInt(), 0xFF8C979E.toInt(), null, scale, soilColor = 0xFFDDE3E7.toInt())
                // Brushed chrome vertical pole
                gradientPaint.shader = LinearGradient(sx - 3.5f * scale, sy, sx + 3.5f * scale, sy, 0xFFFFFFFF.toInt(), 0xFF88969F.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRect(sx - 3.2f * scale, sy - fh * 0.78f, sx + 3.2f * scale, sy - 4f * scale, gradientPaint)
                gradientPaint.shader = null
                val hubY = sy - fh * 0.90f
                val r = fw * 0.76f
                // Soft translucent spinning fan air halo + curved translucent blades + metallic wire cage
                gradientPaint.shader = RadialGradient(sx, hubY, r, 0x44E1F5FE, 0x18B3E5FC, Shader.TileMode.CLAMP)
                canvas.drawCircle(sx, hubY, r, gradientPaint)
                gradientPaint.shader = null
                canvas.save()
                canvas.rotate((animTimeSec * 420f) % 360f, sx, hubY)
                fillPaint.color = 0xAA6BA5C4.toInt()
                for (k in 0..2) {
                    canvas.save()
                    canvas.rotate(k * 120f, sx, hubY)
                    canvas.drawOval(sx - r * 0.22f, hubY - r * 0.84f, sx + r * 0.22f, hubY - r * 0.12f, fillPaint)
                    canvas.restore()
                }
                canvas.restore()
                // Fine metallic safety cage rings
                accentStroke.color = 0xAA788790.toInt()
                accentStroke.strokeWidth = 1.6f * scale
                canvas.drawCircle(sx, hubY, r, accentStroke)
                accentStroke.strokeWidth = 0.9f * scale
                canvas.drawCircle(sx, hubY, r * 0.58f, accentStroke)
                gradientPaint.shader = RadialGradient(sx - 2f * scale, hubY - 2f * scale, r * 0.28f, 0xFFFFFFFF.toInt(), 0xFF88969F.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx, hubY, r * 0.24f, gradientPaint)
                gradientPaint.shader = null
            }

            // ---- 23. ĐÈN CÂY CHÂN ĐỒNG & CHỤP VẢI LANH ẤM ÁP ----
            GameItemType.FLOOR_LAMP -> {
                val lw = 32f * scale
                val lh = 94f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, lw * 0.80f, lw * 0.32f)
                val glowPulse = 1f + sin(animTimeSec * 2.1f) * 0.05f
                canvas.save()
                canvas.translate(sx, sy - lh * 0.85f)
                canvas.scale(lw * 2.9f * glowPulse, lw * 2.9f * glowPulse)
                canvas.drawCircle(0f, 0f, 1f, warmGlowPaint)
                canvas.restore()
                // Brushed brass base & slender stem
                drawCylinderPot(canvas, sx, sy + 2f * scale, lw * 0.55f, lw * 0.58f, 6f * scale, 0xFFF7E2A0.toInt(), 0xFFD4AD55.toInt(), 0xFF99742A.toInt(), null, scale, soilColor = 0xFFE6C573.toInt())
                gradientPaint.shader = LinearGradient(sx - 2.6f * scale, sy, sx + 2.6f * scale, sy, 0xFFFFF0B8.toInt(), 0xFF9C7628.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRect(sx - 2.5f * scale, sy - lh * 0.82f, sx + 2.5f * scale, sy - 3f * scale, gradientPaint)
                gradientPaint.shader = null
                // Warm backlit woven linen tapered drum lampshade!
                tempPath.reset()
                tempPath.moveTo(sx - lw * 0.50f, sy - lh * 1.08f)
                tempPath.lineTo(sx + lw * 0.50f, sy - lh * 1.08f)
                tempPath.lineTo(sx + lw * 0.82f, sy - lh * 0.68f)
                tempPath.lineTo(sx - lw * 0.82f, sy - lh * 0.68f)
                tempPath.close()
                gradientPaint.shader = LinearGradient(sx, sy - lh * 1.08f, sx, sy - lh * 0.68f, 0xFFFBF3DF.toInt(), 0xFFFFDF96.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(tempPath, gradientPaint)
                gradientPaint.shader = null
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 62, scale, sx, sy)
                canvas.drawPath(tempPath, seamPaint)
            }

            // ---- 24. VÒI SEN TẮM MƯA, BỒN GỖ HINOKI & CÂY CẢNH CHẬU ----
            GameItemType.RAIN_SHOWER -> {
                drawSoftShadow(canvas, sx, sy + 2f * scale, 32f * scale, 12f * scale)
                drawCylinderPot(canvas, sx, sy + 2f * scale, 30f * scale, 30f * scale, 6f * scale, 0xFFE9EEF0.toInt(), 0xFFC5D0D4.toInt(), 0xFF95A4AA.toInt(), RealisticMaterialEngine.MaterialKind.CARRARA_MARBLE, scale, soilColor = 0xFFD9E3E6.toInt())
                // Brushed chrome overhead rain-shower pipe & wide disc head
                accentStroke.color = 0xFF8A9DA6.toInt()
                accentStroke.strokeWidth = 4.6f * scale
                canvas.drawLine(sx - 18f * scale, sy - 2f * scale, sx - 18f * scale, sy - 70f * scale, accentStroke)
                canvas.drawLine(sx - 18f * scale, sy - 70f * scale, sx + 8f * scale, sy - 70f * scale, accentStroke)
                highlightPaint.strokeWidth = 1.4f * scale
                canvas.drawLine(sx - 19f * scale, sy - 4f * scale, sx - 19f * scale, sy - 69f * scale, highlightPaint)
                gradientPaint.shader = LinearGradient(sx - 5f * scale, sy - 68f * scale, sx + 21f * scale, sy - 68f * scale, 0xFFE8F0F2.toInt(), 0xFF5D737D.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(sx - 5f * scale, sy - 72f * scale, sx + 21f * scale, sy - 62f * scale, gradientPaint)
                gradientPaint.shader = null
                // Animated glistening rainfall droplets
                accentStroke.color = 0x8899E0F2.toInt()
                accentStroke.strokeWidth = 1.4f * scale
                val dropShift = ((animTimeSec * 28f) % 14f) * scale
                for (dx in -1..3) {
                    val rx = sx + dx * 4.5f * scale
                    canvas.drawLine(rx, sy - 60f * scale + dropShift, rx - 1f * scale, sy - 50f * scale + dropShift, accentStroke)
                }
            }

            GameItemType.CEDAR_TUB -> {
                // Authentic Japanese Hinoki cedar wood onsen soaking tub with copper hoops & rising steam!
                drawCylinderPot(canvas, sx, sy + 5f * scale, 50f * scale, 45f * scale, 34f * scale, 0xFFDCA874.toInt(), 0xFFB8804E.toInt(), 0xFF82522B.toInt(), RealisticMaterialEngine.MaterialKind.CEDAR_WOOD, scale, soilColor = 0xFF6BC2D4.toInt())
                // Vertical wood stave seams & patinated bronze hoop bands
                accentStroke.color = 0x444A2B14
                accentStroke.strokeWidth = 1.1f * scale
                for (xOff in -36..36 step 12) {
                    canvas.drawLine(sx + xOff * scale, sy - 20f * scale, sx + xOff * 0.92f * scale, sy + 3f * scale, accentStroke)
                }
                accentStroke.color = 0xFF6D5844.toInt()
                accentStroke.strokeWidth = 2.6f * scale
                canvas.drawArc(sx - 48f * scale, sy - 14f * scale, sx + 48f * scale, sy + 8f * scale, 12f, 156f, false, accentStroke)
                // Soft rising warm onsen steam wisps
                for (k in 0..2) {
                    val p = ((animTimeSec * 0.45f + k * 0.33f) % 1f)
                    val wx = sx + (-18f + k * 18f + sin(animTimeSec * 2f + k) * 4f) * scale
                    val wy = sy - (36f + p * 26f) * scale
                    fillPaint.color = Color.argb((sin(p * PI.toFloat()) * 70f).toInt(), 255, 255, 255)
                    canvas.drawCircle(wx, wy, (6f + p * 6f) * scale, fillPaint)
                }
            }

            GameItemType.PALM, GameItemType.LAVENDER, GameItemType.SNAKE_PLANT -> {
                val sway = sin(animTimeSec * 2.0f + sx * 0.01f) * 2.8f
                val potCols = when (type) {
                    GameItemType.LAVENDER -> Triple(0xFFF5EBDC.toInt(), 0xFFD9C8B2.toInt(), 0xFFA8947C.toInt())
                    GameItemType.SNAKE_PLANT -> Triple(0xFFE3E7E8.toInt(), 0xFFBFC8CA.toInt(), 0xFF8E9A9E.toInt())
                    else -> Triple(0xFFDF936D.toInt(), 0xFFBA6A47.toInt(), 0xFF864429.toInt())
                }
                drawCylinderPot(canvas, sx, sy + 2f * scale, 18f * scale, 14f * scale, 24f * scale, potCols.first, potCols.second, potCols.third, RealisticMaterialEngine.MaterialKind.TERRACOTTA_CLAY, scale)
                val baseY = sy - 22f * scale
                when (type) {
                    GameItemType.PALM -> {
                        for (n in -3..3) {
                            drawBotanicalLeaf(canvas, sx + n * 2f * scale, baseY, n * 19f + sway, (56f - abs(n) * 5f) * scale, 6.2f * scale, 0xFF28632C.toInt(), 0xFF5FA64A.toInt())
                        }
                    }
                    GameItemType.SNAKE_PLANT -> {
                        for (n in -2..2) {
                            val h = (52f - abs(n) * 6f) * scale
                            drawBotanicalLeaf(canvas, sx + n * 5f * scale, baseY, n * 7f + sway * 0.4f, h, 5.2f * scale, 0xFF24572C.toInt(), 0xFF8DC25E.toInt())
                        }
                    }
                    else -> {
                        // Fragrant Lavender bush with silver-sage foliage & tiered violet flower spikes
                        for (n in -3..3) {
                            val sxTip = sx + n * 6.5f * scale + sway * 0.8f
                            val syTip = baseY - (42f - abs(n) * 4f) * scale
                            accentStroke.color = 0xFF568265.toInt()
                            accentStroke.strokeWidth = 1.8f * scale
                            canvas.drawLine(sx + n * 2f * scale, baseY, sxTip, syTip, accentStroke)
                            for (tier in 0..3) {
                                fillPaint.color = if (tier % 2 == 0) 0xFF8D6AC9.toInt() else 0xFFB89AE8.toInt()
                                canvas.drawOval(sxTip - 3.6f * scale, syTip + tier * 3.8f * scale - 2.4f * scale, sxTip + 3.6f * scale, syTip + tier * 3.8f * scale + 2.4f * scale, fillPaint)
                            }
                        }
                    }
                }
            }

            // ---- 25. BỒN TẮM SỨ CHÂN ĐỒNG CAO CẤP ----
            GameItemType.BATHTUB -> {
                val bw = 68f * scale
                val bh = 44f * scale
                drawSoftShadow(canvas, sx, sy + 5f * scale, bw * 1.12f, bh * 0.56f)
                // Brushed brass claw feet
                fillPaint.color = 0xFFD4AD55.toInt()
                canvas.drawCircle(sx - bw * 0.66f, sy + bh * 0.36f, 6.5f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.66f, sy + bh * 0.36f, 6.5f * scale, fillPaint)
                // Sculpted glossy porcelain soaking tub exterior
                tempRect.set(sx - bw, sy - bh * 1.25f, sx + bw, sy + bh * 0.38f)
                gradientPaint.shader = LinearGradient(sx - bw, sy - bh, sx + bw, sy + bh * 0.3f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF3F6F8.toInt(), 0xFFD3DCE2.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(tempRect, 28f * scale, 28f * scale, gradientPaint)
                gradientPaint.shader = null
                canvas.drawRoundRect(tempRect, 28f * scale, 28f * scale, seamPaint)
                // Shimmering aqua bath water interior
                gradientPaint.shader = RadialGradient(sx - bw * 0.2f, sy - bh * 0.95f, bw * 0.95f, 0xFF9DE3F5.toInt(), 0xFF4CA8CC.toInt(), Shader.TileMode.CLAMP)
                canvas.drawOval(sx - bw * 0.84f, sy - bh * 1.30f, sx + bw * 0.84f, sy - bh * 0.44f, gradientPaint)
                gradientPaint.shader = null
                // Iridescent softly bobbing bath foam clouds
                val bBob = sin(animTimeSec * 2.4f) * 2.2f * scale
                for ((fx, fy, fr) in listOf(Triple(-0.44f, -0.94f, 10f), Triple(-0.18f, -1.04f, 12f), Triple(0.12f, -0.98f, 9f), Triple(0.38f, -0.90f, 11f))) {
                    val cx = sx + bw * fx; val cy = sy + bh * fy + bBob * (if (fx < 0f) 1f else -0.8f)
                    gradientPaint.shader = RadialGradient(cx - fr * 0.3f * scale, cy - fr * 0.3f * scale, fr * 1.2f * scale, 0xFAFFFFFF.toInt(), 0xD2D8EFFA.toInt(), Shader.TileMode.CLAMP)
                    canvas.drawCircle(cx, cy, fr * scale, gradientPaint)
                    gradientPaint.shader = null
                }
            }

            // ---- 26. VÒI NƯỚC ĐỨNG CHROME SÁNG BÓNG ----
            GameItemType.WATER_FAUCET -> {
                val fw = 32f * scale
                val fh = 86f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, fw * 0.78f, fw * 0.34f)
                drawCylinderPot(canvas, sx, sy + 2f * scale, fw * 0.50f, fw * 0.54f, 6f * scale, 0xFFF2F5F7.toInt(), 0xFFB8C4CC.toInt(), 0xFF7D8B94.toInt(), null, scale, soilColor = 0xFFDCE3E7.toInt())
                gradientPaint.shader = LinearGradient(sx - 4.5f * scale, sy, sx + 4.5f * scale, sy, 0xFFFFFFFF.toInt(), 0xFF7B8C96.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx - 4.5f * scale, sy - fh, sx + 4.5f * scale, sy - 2f * scale, 4f * scale, 4f * scale, gradientPaint)
                canvas.drawRoundRect(sx - 4.5f * scale, sy - fh, sx + fw * 0.85f, sy - fh + 9f * scale, 4f * scale, 4f * scale, gradientPaint)
                gradientPaint.shader = null
                // Translucent sparkling water flow
                gradientPaint.shader = LinearGradient(sx + fw * 0.7f, sy - fh + 8f * scale, sx + fw * 0.7f, sy - fh + 42f * scale, 0xCC7AD8F7.toInt(), 0x337AD8F7, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx + fw * 0.56f, sy - fh + 8f * scale, sx + fw * 0.84f, sy - fh + 42f * scale, 5f * scale, 5f * scale, gradientPaint)
                gradientPaint.shader = null
            }

            // ---- 27. XÀ PHÒNG THẢO MỘC TRÊN ĐĨA GỐM ----
            GameItemType.SOAP_BAR -> {
                val sw = 30f * scale
                val sh = 18f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, sw * 1.1f, sh * 0.62f)
                drawCylinderPot(canvas, sx, sy + 2f * scale, sw, sw * 0.92f, 7f * scale, 0xFFFFFFFF.toInt(), 0xFFE3EEF2.toInt(), 0xFFB8CAD1.toInt(), null, scale, soilColor = 0xFFD5E6EC.toInt())
                // Beveled artisanal blush botanical soap bar
                tempRect.set(sx - sw * 0.68f, sy - sh * 1.25f, sx + sw * 0.68f, sy - sh * 0.15f)
                gradientPaint.shader = LinearGradient(tempRect.left, tempRect.top, tempRect.right, tempRect.bottom, 0xFFF9C6D6.toInt(), 0xFFDC829E.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(tempRect, 9f * scale, 9f * scale, gradientPaint)
                gradientPaint.shader = null
                fillPaint.color = 0xBBFFFFFF.toInt()
                canvas.drawCircle(sx - sw * 0.25f, sy - sh * 1.32f, 5.5f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.14f, sy - sh * 1.44f, 7.2f * scale, fillPaint)
            }

            // ---- 28. MÁY SẤY LÔNG MÈO THIẾT KẾ HIỆN ĐẠI ----
            GameItemType.HAIR_DRYER -> {
                val dw = 34f * scale
                val dh = 34f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, dw * 0.92f, dw * 0.34f)
                gradientPaint.shader = LinearGradient(sx - 6f * scale, sy, sx + 6f * scale, sy, 0xFF7D8C96.toInt(), 0xFF3E4A52.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx - 6.5f * scale, sy - dh * 0.85f, sx + 6.5f * scale, sy + 2f * scale, 5f * scale, 5f * scale, gradientPaint)
                gradientPaint.shader = LinearGradient(sx, sy - dh * 1.45f, sx, sy - dh * 0.68f, 0xFFFF9B7A.toInt(), 0xFFD45A38.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(sx - dw * 0.74f, sy - dh * 1.44f, sx + dw * 0.56f, sy - dh * 0.70f, 13f * scale, 13f * scale, gradientPaint)
                gradientPaint.shader = null
                fillPaint.color = 0xFF2D3840.toInt()
                canvas.drawRoundRect(sx + dw * 0.50f, sy - dh * 1.34f, sx + dw * 0.84f, sy - dh * 0.80f, 4f * scale, 4f * scale, fillPaint)
            }

            // ---- 29. ĐĨA SỨ BÁNH NGỌT TIỆC TRÀ ----
            GameItemType.TREAT_PLATTER -> {
                val pw = 34f * scale
                val ph = 18f * scale
                drawCylinderPot(canvas, sx, sy + 2f * scale, pw, pw * 0.82f, 8f * scale, 0xFFFFFFFF.toInt(), 0xFFF3ECE2.toInt(), 0xFFC8BEB0.toInt(), null, scale, soilColor = 0xFFFFFBF4.toInt())
                // Artisanal strawberry mousse cake + golden custard tart
                gradientPaint.shader = RadialGradient(sx - 13f * scale, sy - ph * 0.8f, 10f * scale, 0xFFFAC2D1.toInt(), 0xFFD67892.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx - 10f * scale, sy - ph * 0.65f, 8.2f * scale, gradientPaint)
                gradientPaint.shader = RadialGradient(sx + 8f * scale, sy - ph * 0.75f, 10f * scale, 0xFFFFDC96.toInt(), 0xFFD68D3E.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx + 10f * scale, sy - ph * 0.60f, 8.5f * scale, gradientPaint)
                gradientPaint.shader = null
                fillPaint.color = 0xFFD92B3A.toInt()
                canvas.drawCircle(sx - 10f * scale, sy - ph * 1.05f, 3.0f * scale, fillPaint)
                fillPaint.color = 0xFF4CAF50.toInt()
                canvas.drawCircle(sx - 7.5f * scale, sy - ph * 1.10f, 1.8f * scale, fillPaint)
            }

            // ---- 30. BÁNH XE CHẠY BỘ GỖ UỐN CHO MÈO ----
            GameItemType.CAT_WHEEL -> {
                val r = 38f * scale
                val cy = sy - r * 1.04f
                drawSoftShadow(canvas, sx, sy + 2f * scale, r * 0.96f, 11f * scale)
                drawIsoBox(canvas, sx, sy, -26f * scale, -12f * scale, 0f, 26f * scale, 12f * scale, 9f * scale, 0xFFC59B6D.toInt(), 0xFF8C6245.toInt(), 0xFF6B4830.toInt(), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 95, scale)
                // Bentwood birch outer ring
                gradientPaint.shader = RadialGradient(sx - r * 0.2f, cy - r * 0.25f, r * 1.25f, 0xFFEED3AB.toInt(), 0xFFB88D5C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx, cy, r, gradientPaint)
                gradientPaint.shader = null
                canvas.drawCircle(sx, cy, r, seamPaint)
                // Natural carpeted running track ring with subtle rotation marks
                fillPaint.color = 0xFF6B9E94.toInt()
                canvas.drawCircle(sx, cy, r * 0.80f, fillPaint)
                canvas.save()
                canvas.rotate((animTimeSec * 40f) % 360f, sx, cy)
                accentStroke.color = 0x44FFFFFF
                accentStroke.strokeWidth = 2.0f * scale
                for (k in 0..7) {
                    val a = k * 45.0 * PI / 180.0
                    canvas.drawLine(sx + (cos(a) * r * 0.62f).toFloat(), cy + (sin(a) * r * 0.62f).toFloat(), sx + (cos(a) * r * 0.78f).toFloat(), cy + (sin(a) * r * 0.78f).toFloat(), accentStroke)
                }
                canvas.restore()
                // Clean open center cutout showing subtle warm cream backdrop
                fillPaint.color = 0xFFF5EEE2.toInt()
                canvas.drawCircle(sx, cy, r * 0.56f, fillPaint)
            }

            // ---- 31. KHAY CÁT VỆ SINH GỐM NHÁM & XẺNG GỖ ----
            GameItemType.LITTER_BOX -> {
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -28f * u, -20f * u, 28f * u, 20f * u, u)
                drawIsoBox(canvas, sx, sy, -27f * u, -19f * u, 0f, 27f * u, 19f * u, 14f * u, 0xFF9AC9BE.toInt(), 0xFF6AA196.toInt(), 0xFF528379.toInt(), null, 0, u)
                drawIsoBox(canvas, sx, sy, -23f * u, -15f * u, 12f * u, 23f * u, 15f * u, 14.5f * u, 0xFFEAE3D8.toInt(), 0xFFD4C9B8.toInt(), 0xFFC5B9A6.toInt(), RealisticMaterialEngine.MaterialKind.WOVEN_LINEN, 85, u)
                drawIsoBox(canvas, sx, sy, 23f * u, -5f * u, 4f * u, 29f * u, 5f * u, 18f * u, 0xFFD9AE7E.toInt(), 0xFFA67B52.toInt(), 0xFF825D3A.toInt(), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 85, u)
                if (bowlFull) {
                    fillPaint.color = 0xFF8C6B4F.toInt()
                    canvas.drawCircle(sx - 6f * u, sy - 14f * u, 4.2f * u, fillPaint)
                    canvas.drawCircle(sx + 5f * u, sy - 12f * u, 3.6f * u, fillPaint)
                }
            }

            // ---- 32. TRỤ CÀO MÓNG GỖ SỒI & DÂY SISAL ----
            GameItemType.SCRATCHING_POST -> {
                val u = scale
                drawIsoFloorShadow(canvas, sx, sy, -24f * u, -24f * u, 24f * u, 24f * u, u)
                drawIsoBox(canvas, sx, sy, -22f * u, -22f * u, 0f, 22f * u, 22f * u, 7f * u, 0xFFF3EAE0.toInt(), 0xFFD6C5B2.toInt(), 0xFFB8A38E.toInt(), RealisticMaterialEngine.MaterialKind.OAK_WOOD, 82, u)
                // Cylindrical braided sisal rope scratching column!
                tempPath.reset()
                tempPath.addRoundRect(sx - 9f * u, sy - 64f * u, sx + 9f * u, sy - 4f * u, 6f * u, 6f * u, Path.Direction.CW)
                gradientPaint.shader = LinearGradient(sx - 9f * u, sy, sx + 9f * u, sy, 0xFFE3C8A4.toInt(), 0xFF9E7E58.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(tempPath, gradientPaint)
                gradientPaint.shader = null
                drawMaterialOverlay(canvas, tempPath, RealisticMaterialEngine.MaterialKind.SISAL_ROPE, 138, u, sx, sy)
                canvas.drawPath(tempPath, seamPaint)
                // Oak top cap + swaying wool pom-pom
                drawCylinderPot(canvas, sx, sy - 62f * u, 11f * u, 10.5f * u, 5f * u, 0xFFE7C79E.toInt(), 0xFFC59B6D.toInt(), 0xFF966F48.toInt(), RealisticMaterialEngine.MaterialKind.OAK_WOOD, u, soilColor = 0xFFDAB486.toInt())
                val swing = sin(animTimeSec * 3.0f) * 4.5f * u
                accentStroke.color = 0xFFA68B6B.toInt()
                accentStroke.strokeWidth = 1.5f * u
                canvas.drawLine(sx + 8f * u, sy - 62f * u, sx + 17f * u + swing, sy - 43f * u, accentStroke)
                gradientPaint.shader = RadialGradient(sx + 16f * u + swing, sy - 42f * u, 7.5f * u, 0xFFF9D5DF.toInt(), 0xFFD4889E.toInt(), Shader.TileMode.CLAMP)
                canvas.drawCircle(sx + 17f * u + swing, sy - 40f * u, 6.2f * u, gradientPaint)
                gradientPaint.shader = null
            }
        }

        canvas.restore()
    }
}

class ItemPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var itemType: GameItemType = GameItemType.FOOD_BOWL
        set(value) {
            field = value
            invalidate()
        }

    private val bgCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66C8EFE4")
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.44f
        canvas.drawCircle(cx, cy, radius, bgCirclePaint)

        val baseScale = min(width, height) / 145f
        val scale = when (itemType) {
            GameItemType.WARDROBE, GameItemType.FRIDGE_CREAM, GameItemType.BUNK_BED,
            GameItemType.SOFA_CORNER_L, GameItemType.BATHTUB -> baseScale * 0.88f
            else -> baseScale
        }
        val footY = when (itemType) {
            GameItemType.COZY_RUG -> cy + 2f * scale
            GameItemType.SOFA_CORNER_L -> cy + 12f * scale
            GameItemType.SOFA_CHAIR, GameItemType.SOFA_ROYAL_VELVET, GameItemType.SOFA_PINK_CUTE,
            GameItemType.DINING_SET_WOOD, GameItemType.STUDY_DESK_SET, GameItemType.WOOD_TABLE -> cy + 16f * scale
            GameItemType.CAT_TREE, GameItemType.FLOOR_LAMP, GameItemType.FLOOR_FAN, GameItemType.WATER_FAUCET,
            GameItemType.WARDROBE, GameItemType.FRIDGE_CREAM, GameItemType.BOOKCASE, GameItemType.BUNK_BED,
            GameItemType.RAIN_SHOWER, GameItemType.CAT_WHEEL, GameItemType.PALM, GameItemType.POTTED_PLANT,
            GameItemType.BONSAI_TREE, GameItemType.SCRATCHING_POST -> cy + 34f * scale
            else -> cy + 22f * scale
        }
        ItemRenderer.drawItem(
            canvas = canvas,
            type = itemType,
            sx = cx,
            sy = footY,
            scale = scale,
            flipped = false,
            bowlFull = (itemType == GameItemType.FOOD_BOWL)
        )
    }
}
