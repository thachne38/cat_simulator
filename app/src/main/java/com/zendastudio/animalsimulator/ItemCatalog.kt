package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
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
    val autoAlignWall: Boolean = false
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
    BONSAI_TREE("bonsai_tree", ShopCategory.PLANTS, 180, "🌳", CatState.RELAXING),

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
    SOFA_ROYAL_VELVET("sofa_royal_velvet", ShopCategory.HOUSEHOLD, 280, "🛋️", CatState.SLEEPING, autoAlignWall = true),
    SOFA_PINK_CUTE("sofa_pink_cute", ShopCategory.HOUSEHOLD, 240, "🛋️", CatState.RELAXING, autoAlignWall = true),

    // Các bộ Bàn Ghế thiết kế khác nhau (Isometric theo góc gạch & cạnh tường)
    WOOD_TABLE("wood_table", ShopCategory.HOUSEHOLD, 160, "🪑", CatState.RELAXING, autoAlignWall = true),
    DINING_SET_WOOD("dining_set_wood", ShopCategory.HOUSEHOLD, 260, "🪑", CatState.RELAXING, autoAlignWall = true),
    CAFE_TABLE_SET("cafe_table_set", ShopCategory.HOUSEHOLD, 210, "☕", CatState.RELAXING, autoAlignWall = true),
    STUDY_DESK_SET("study_desk_set", ShopCategory.HOUSEHOLD, 250, "💻", CatState.RELAXING, autoAlignWall = true),

    DOUBLE_BED("double_bed", ShopCategory.HOUSEHOLD, 340, "🛏️", CatState.SLEEPING, autoAlignWall = true),
    SINGLE_BED("single_bed", ShopCategory.HOUSEHOLD, 210, "🛌", CatState.SLEEPING, autoAlignWall = true),
    BUNK_BED("bunk_bed", ShopCategory.HOUSEHOLD, 430, "🛏️", CatState.SLEEPING, autoAlignWall = true),
    NIGHTSTAND("nightstand", ShopCategory.HOUSEHOLD, 85, "🗄️", null, autoAlignWall = true),
    WARDROBE("wardrobe", ShopCategory.HOUSEHOLD, 290, "🚪", null, autoAlignWall = true),
    DRESSER("dresser", ShopCategory.HOUSEHOLD, 195, "🗄️", null, autoAlignWall = true),
    BOOKCASE("bookcase", ShopCategory.HOUSEHOLD, 235, "📚", null, autoAlignWall = true),
    BENCH("bench", ShopCategory.HOUSEHOLD, 135, "🪑", CatState.RELAXING, autoAlignWall = true),
    DINING_CHAIR("dining_chair", ShopCategory.HOUSEHOLD, 95, "🪑", CatState.RELAXING, autoAlignWall = true),
    COFFEE_TABLE("coffee_table", ShopCategory.HOUSEHOLD, 120, "☕", null, autoAlignWall = true),
    VANITY("vanity", ShopCategory.HOUSEHOLD, 260, "🪞", null, autoAlignWall = true),
    RETRO_TV("retro_tv", ShopCategory.ELECTRONICS, 185, "📺", CatState.RELAXING, autoAlignWall = true),
    TV_CONSOLE("tv_console", ShopCategory.ELECTRONICS, 365, "📺", CatState.RELAXING, autoAlignWall = true),
    RAIN_SHOWER("rain_shower", ShopCategory.HOUSEHOLD, 185, "🚿", CatState.BATH_RINSE),
    CEDAR_TUB("cedar_tub", ShopCategory.HOUSEHOLD, 290, "🛁", CatState.BATH_TUB),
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
    FISH_AQUARIUM("fish_aquarium", ShopCategory.ELECTRONICS, 310, "🐠", CatState.PLAYING, autoAlignWall = true),
    CAT_WHEEL("cat_wheel", ShopCategory.CAT_TOYS, 240, "🎡", CatState.PLAYING, autoAlignWall = true),
    SUN_LOUNGER("sun_lounger", ShopCategory.HOUSEHOLD, 195, "🏖️", CatState.SLEEPING, autoAlignWall = true),
    LITTER_BOX("litter_box", ShopCategory.CAT_TOYS, 75, "🪣", null, autoAlignWall = true),
    SCRATCHING_POST("scratching_post", ShopCategory.CAT_TOYS, 95, "🪵", CatState.PLAYING);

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
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#543A2F")
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44FFFFFF
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A3E2723")
        style = Paint.Style.FILL
    }
    private val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x46281910, 0x1E281910, 0x00281910),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val warmGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x68FFE082, 0x26FFF59D, 0x00FFF59D),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val tempRect = RectF()
    private val tempPath = Path()

    private fun drawSoftShadow(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, softShadowPaint)
        canvas.restore()
    }

    // Exact isometric wall slope of living_room.png & bed_room.png (dy / dx = 0.415)
    private const val ISO_SLOPE = 0.415f

    /**
     * Converts 3D isometric local coordinates (a along Left-Wall axis, b along Right-Wall axis, z vertical height)
     * into 2D canvas coordinates centered at (ox, oy).
     * - Increasing `a` goes Down-Left parallel to the Left Wall.
     * - Increasing `b` goes Down-Right parallel to the Right Wall.
     * - Increasing `z` goes Upward vertically.
     */
    private fun isoX(ox: Float, a: Float, b: Float): Float = ox - a + b
    private fun isoY(oy: Float, a: Float, b: Float, z: Float): Float = oy + (a + b) * ISO_SLOPE - z

    /**
     * Draws a true 3D isometric rectangular prism (box) extending from (a0, b0, z0) to (a1, b1, z1)
     * whose edges are 100% parallel to the room's Left Wall and Right Wall!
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
        leftFaceColor: Int,
        rightFaceColor: Int,
        drawOutline: Boolean = true
    ) {
        // 1. Front-Left Face (a = a1, b from b0 to b1, z from z0 to z1)
        tempPath.reset()
        tempPath.moveTo(isoX(ox, a1, b0), isoY(oy, a1, b0, z1))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, z1))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, z0))
        tempPath.lineTo(isoX(ox, a1, b0), isoY(oy, a1, b0, z0))
        tempPath.close()
        fillPaint.color = leftFaceColor
        canvas.drawPath(tempPath, fillPaint)
        if (drawOutline) canvas.drawPath(tempPath, strokePaint)

        // 2. Front-Right Face (b = b1, a from a0 to a1, z from z0 to z1)
        tempPath.reset()
        tempPath.moveTo(isoX(ox, a1, b1), isoY(oy, a1, b1, z1))
        tempPath.lineTo(isoX(ox, a0, b1), isoY(oy, a0, b1, z1))
        tempPath.lineTo(isoX(ox, a0, b1), isoY(oy, a0, b1, z0))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, z0))
        tempPath.close()
        fillPaint.color = rightFaceColor
        canvas.drawPath(tempPath, fillPaint)
        if (drawOutline) canvas.drawPath(tempPath, strokePaint)

        // 3. Top Face (z = z1, a from a0 to a1, b from b0 to b1)
        tempPath.reset()
        tempPath.moveTo(isoX(ox, a0, b0), isoY(oy, a0, b0, z1))
        tempPath.lineTo(isoX(ox, a0, b1), isoY(oy, a0, b1, z1))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, z1))
        tempPath.lineTo(isoX(ox, a1, b0), isoY(oy, a1, b0, z1))
        tempPath.close()
        fillPaint.color = topColor
        canvas.drawPath(tempPath, fillPaint)
        // Subtle sunlit specular highlight ridge along the front-top edges for studio 2.5D depth
        highlightPaint.strokeWidth = (strokePaint.strokeWidth * 0.72f).coerceAtLeast(1f)
        canvas.drawLine(isoX(ox, a1, b0), isoY(oy, a1, b0, z1), isoX(ox, a1, b1), isoY(oy, a1, b1, z1), highlightPaint)
        canvas.drawLine(isoX(ox, a1, b1), isoY(oy, a1, b1, z1), isoX(ox, a0, b1), isoY(oy, a0, b1, z1), highlightPaint)
        if (drawOutline) canvas.drawPath(tempPath, strokePaint)
    }

    /**
     * Draws an isometric diamond rug/shadow on the floor plane (z = 0).
     */
    private fun drawIsoFloorQuad(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        a0: Float,
        b0: Float,
        a1: Float,
        b1: Float,
        color: Int,
        drawStroke: Boolean = false
    ) {
        tempPath.reset()
        tempPath.moveTo(isoX(ox, a0, b0), isoY(oy, a0, b0, 0f))
        tempPath.lineTo(isoX(ox, a0, b1), isoY(oy, a0, b1, 0f))
        tempPath.lineTo(isoX(ox, a1, b1), isoY(oy, a1, b1, 0f))
        tempPath.lineTo(isoX(ox, a1, b0), isoY(oy, a1, b0, 0f))
        tempPath.close()
        fillPaint.color = color
        canvas.drawPath(tempPath, fillPaint)
        if (drawStroke) canvas.drawPath(tempPath, strokePaint)
    }

    private fun drawFurniture(canvas: Canvas, type: GameItemType, sx: Float, sy: Float, scale: Float, animTimeSec: Float) {
        val oak = 0xffbf905f.toInt()
        val walnut = 0xff815b45.toInt()
        val linen = 0xffffe7c5.toInt()
        val sage = 0xff86bfa8.toInt()
        val blue = 0xff628ba0.toInt()
        val coral = 0xffcf7873.toInt()
        fun shade(color: Int, factor: Float) = Color.rgb((Color.red(color)*factor).toInt(),
            (Color.green(color)*factor).toInt(),(Color.blue(color)*factor).toInt())
        fun box(a:Int,b:Int,z:Int,w:Int,d:Int,h:Int,color:Int) {
            drawIsoBox(canvas,sx,sy,a*scale,b*scale,z*scale,(a+w)*scale,(b+d)*scale,(z+h)*scale,
                color,shade(color,.83f),shade(color,.68f),true)
        }
        fun legs(w:Int,d:Int,h:Int) {
            for (a in listOf(-w,w-5)) for (b in listOf(-d,d-5)) box(a,b,0,5,5,h,walnut)
        }
        fun mattress(w:Int,z:Int,blanket:Int) {
            box(-32,-w,z,64,2*w,5,oak)
            box(-30,-w+1,z+5,60,2*w-2,5,linen)
            box(-9,-w,z+10,38,2*w,3,blanket)
            box(-27,-w+4,z+10,12,2*w-8,4,linen)
        }
        fun drawers(w:Int,d:Int,count:Int) {
            box(-w,-d,0,w*2,d*2,count*12+4,walnut)
            for (i in 0 until count) {
                box(-w+1,d,3+i*12,w*2-2,2,10,oak)
                box(-4,d+2,7+i*12,8,2,2,linen)
            }
        }
        when (type) {
            GameItemType.DOUBLE_BED, GameItemType.SINGLE_BED, GameItemType.BUNK_BED -> {
                val w = if (type == GameItemType.DOUBLE_BED) 26 else 16
                legs(32,w,7)
                box(-34,-w,0,4,w*2,32,oak)
                mattress(w,7,if (type == GameItemType.DOUBLE_BED) sage else blue)
                if (type == GameItemType.BUNK_BED) {
                    for (a in listOf(-32,29)) for (b in listOf(-w,w-3)) box(a,b,0,3,3,51,walnut)
                    mattress(w,38,coral)
                    for (a in listOf(9,22)) box(a,w,0,3,3,45,oak)
                    for (z in 8..36 step 8) box(9,w,z,16,3,2,oak)
                }
            }
            GameItemType.WARDROBE -> {
                box(-24,-13,0,48,26,66,walnut)
                for (a in listOf(-23,1)) {
                    box(a,13,3,22,2,60,oak)
                    box(if (a<0) -5 else 4,15,26,2,2,9,linen)
                }
            }
            GameItemType.NIGHTSTAND -> drawers(13,12,2)
            GameItemType.DRESSER -> drawers(26,14,3)
            GameItemType.BOOKCASE -> {
                box(-24,-9,0,48,3,60,walnut)
                for (a in listOf(-24,21)) box(a,-9,0,3,19,60,oak)
                for (z in 0..57 step 19) box(-24,-9,z,48,19,3,oak)
                for (z in listOf(3,22,41)) for (i in 0..4)
                    box(-17+i*6,-4,z,5,10,9+(i*7+z)%7,listOf(sage,blue,coral)[i%3])
            }
            GameItemType.BENCH, GameItemType.DINING_CHAIR -> {
                val w = if (type == GameItemType.BENCH) 31 else 13
                legs(w,13,17); box(-w,-13,17,w*2,26,4,oak)
                box(-w+1,-12,21,w*2-2,24,3,sage)
                box(-w,-14,21,w*2,4,17,oak)
            }
            GameItemType.COFFEE_TABLE -> {
                legs(26,16,13); box(-29,-18,13,58,36,5,walnut)
                box(-12,-5,18,14,10,2,coral); box(-10,-4,20,14,9,2,linen)
            }
            GameItemType.VANITY -> {
                drawers(22,11,2); box(-16,-11,28,32,4,28,oak)
                box(-13,-7,31,26,1,22,0xffabd5df.toInt())
            }
            GameItemType.RETRO_TV -> {
                box(-19,-12,0,38,24,28,walnut)
                box(-17,12,5,26,2,18,blue)
                for (z in listOf(8,17)) box(12,12,z,4,3,4,linen)
            }
            GameItemType.TV_CONSOLE -> {
                drawers(30,12,1); box(-7,-4,16,14,8,3,walnut)
                box(-2,-2,19,4,4,6,walnut); box(-25,-3,25,50,5,30,0xff364250.toInt())
                box(-23,2,27,46,1,26,blue)
            }
            GameItemType.FRIDGE_CREAM -> {
                box(-18,-15,0,36,30,68,linen)
                box(-17,15,4,34,2,34,0xfffff3dd.toInt())
                box(-17,15,40,34,2,25,0xfffff3dd.toInt())
                box(11,17,16,3,2,14,oak)
                box(11,17,44,3,2,12,oak)
            }
            GameItemType.KITCHEN_COUNTER -> {
                box(-34,-14,0,68,28,30,oak)
                box(-35,-15,30,70,30,4,linen)
                box(-24,-8,34,22,16,2,0xff90a4ae.toInt())
                box(6,-8,34,20,16,2,0xff37474f.toInt())
                box(-14,-10,36,3,3,9,0xffcfd8dc.toInt())
            }
            GameItemType.FISH_AQUARIUM -> {
                drawSoftShadow(canvas, sx, sy + 4f * scale, 48f * scale, 22f * scale)
                box(-28,-13,0,56,26,22,walnut)
                box(-26,-11,22,52,22,26,0xff4fc3f7.toInt())
                // Living swimming tropical fish + swaying kelp + rising air bubbles!
                val swimA = (sin(animTimeSec * 1.4f) * 14f).toInt()
                val swimB = (cos(animTimeSec * 1.1f) * 12f).toInt()
                box(-16 + swimA / 4, -4, 24, 3, 3, 12, 0xff43a047.toInt())
                box(14, -6, 24, 3, 3, 14, 0xff2e7d32.toInt())
                box(swimA - 6, 2, 31 + (sin(animTimeSec * 3.1f) * 2f).toInt(), 9, 4, 5, 0xffff7043.toInt())
                box(-swimB - 3, -3, 38 + (cos(animTimeSec * 2.5f) * 2f).toInt(), 8, 4, 5, 0xffffd54f.toInt())
                // Rising sparkling bubbles
                fillPaint.color = 0xAAFFFFFF.toInt()
                for (b in 0..2) {
                    val p = ((animTimeSec * 0.7f + b * 0.33f) % 1f)
                    val bx = isoX(sx, (-10f + b * 11f) * scale, 6f * scale)
                    val by = isoY(sy, (-10f + b * 11f) * scale, 6f * scale, (26f + p * 20f) * scale)
                    canvas.drawCircle(bx, by, (2.2f + b % 2) * scale, fillPaint)
                }
                box(-27,-12,48,54,24,4,walnut)
            }
            GameItemType.SUN_LOUNGER -> {
                legs(34,15,8)
                box(-34,-15,8,68,30,5,oak)
                box(-32,-13,13,46,26,4,linen)
                box(12,-13,13,20,26,14,coral)
            }
            else -> error("Unexpected furniture: $type")
        }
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
        strokePaint.strokeWidth = (2.2f * scale).coerceAtLeast(1.3f)

        canvas.save()
        if (flipped) {
            // Mirror horizontally around sx so Left-Wall items align with Right-Wall and vice versa!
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
                // Detailed Isometric Woven Persian/Cozy Rug with golden embroidery & fringe tassels!
                drawSoftShadow(canvas, sx, sy + 2f * scale, 72f * scale, 34f * scale)
                drawIsoFloorQuad(canvas, sx, sy, -54f * scale, -38f * scale, 54f * scale, 38f * scale, Color.parseColor("#D86363"), true)
                drawIsoFloorQuad(canvas, sx, sy, -47f * scale, -32f * scale, 47f * scale, 32f * scale, Color.parseColor("#FFE0B2"), false)
                drawIsoFloorQuad(canvas, sx, sy, -42f * scale, -28f * scale, 42f * scale, 28f * scale, Color.parseColor("#FFCDD2"), false)
                drawIsoFloorQuad(canvas, sx, sy, -24f * scale, -16f * scale, 24f * scale, 16f * scale, Color.parseColor("#E57373"), true)
                drawIsoFloorQuad(canvas, sx, sy, -12f * scale, -8f * scale, 12f * scale, 8f * scale, Color.parseColor("#FFF8E1"), false)
            }

            // ---- 1. BỘ SOFA CAM HIỆN ĐẠI (Kê dọc cạnh tường Trái hoặc xoay sang tường Phải) ----
            GameItemType.SOFA_CHAIR -> {
                val u = scale
                // Floor shadow
                drawIsoFloorQuad(canvas, sx, sy + 4f * u, -48f * u, -24f * u, 48f * u, 28f * u, Color.parseColor("#303E2723"))
                // Wooden feet
                drawIsoBox(canvas, sx, sy, -44f * u, -20f * u, 0f, -38f * u, -14f * u, 7f * u, Color.parseColor("#8D6E63"), Color.parseColor("#5D4037"), Color.parseColor("#6D4C41"))
                drawIsoBox(canvas, sx, sy, 38f * u, 16f * u, 0f, 44f * u, 22f * u, 7f * u, Color.parseColor("#8D6E63"), Color.parseColor("#5D4037"), Color.parseColor("#6D4C41"))
                // Far armrest (at a0 = -45..-35)
                drawIsoBox(canvas, sx, sy, -45f * u, -22f * u, 6f * u, -34f * u, 24f * u, 34f * u, Color.parseColor("#FF8A65"), Color.parseColor("#E64A19"), Color.parseColor("#F4511E"))
                // Seat base & 2 plush seat cushions
                drawIsoBox(canvas, sx, sy, -35f * u, -18f * u, 6f * u, 0f, 23f * u, 21f * u, Color.parseColor("#FFAB91"), Color.parseColor("#F4511E"), Color.parseColor("#FF7043"))
                drawIsoBox(canvas, sx, sy, 0f, -18f * u, 6f * u, 35f * u, 23f * u, 21f * u, Color.parseColor("#FFAB91"), Color.parseColor("#F4511E"), Color.parseColor("#FF7043"))
                // Backrest parallel to Left Wall (at b = -22..-10, running along a = -35..+35)
                drawIsoBox(canvas, sx, sy, -35f * u, -22f * u, 18f * u, 0f, -9f * u, 48f * u, Color.parseColor("#FF8A65"), Color.parseColor("#D84315"), Color.parseColor("#F4511E"))
                drawIsoBox(canvas, sx, sy, 0f, -22f * u, 18f * u, 35f * u, -9f * u, 48f * u, Color.parseColor("#FF8A65"), Color.parseColor("#D84315"), Color.parseColor("#F4511E"))
                // Accent throw pillow
                drawIsoBox(canvas, sx, sy, -26f * u, -8f * u, 21f * u, -10f * u, 4f * u, 35f * u, Color.parseColor("#FFF59D"), Color.parseColor("#FBC02D"), Color.parseColor("#FDD835"))
                // Near armrest (at a1 = +34..+45)
                drawIsoBox(canvas, sx, sy, 34f * u, -22f * u, 6f * u, 45f * u, 24f * u, 34f * u, Color.parseColor("#FF8A65"), Color.parseColor("#E64A19"), Color.parseColor("#F4511E"))
            }

            // ---- 2. BỘ SOFA GÓC CHỮ L SANG TRỌNG (Ôm khít góc tường phòng) ----
            GameItemType.SOFA_CORNER_L -> {
                val u = scale * 0.95f
                drawIsoFloorQuad(canvas, sx, sy + 4f * u, -52f * u, -52f * u, 48f * u, 48f * u, Color.parseColor("#283E2723"))
                // Corner section at back (-45..-5, -45..-5)
                // Right-wall wing seat (a in -45..-8, b in -8..+45)
                drawIsoBox(canvas, sx, sy, -45f * u, -8f * u, 5f * u, -8f * u, 45f * u, 20f * u, Color.parseColor("#CFD8DC"), Color.parseColor("#78909C"), Color.parseColor("#90A4AE"))
                // Right-wall backrest (a in -45..-33, b in -45..+45)
                drawIsoBox(canvas, sx, sy, -45f * u, -45f * u, 16f * u, -33f * u, 45f * u, 44f * u, Color.parseColor("#B0BEC5"), Color.parseColor("#546E7A"), Color.parseColor("#78909C"))
                // Right-wall end armrest
                drawIsoBox(canvas, sx, sy, -45f * u, 35f * u, 5f * u, -6f * u, 46f * u, 30f * u, Color.parseColor("#B0BEC5"), Color.parseColor("#546E7A"), Color.parseColor("#78909C"))

                // Left-wall wing seat (a in -45..+45, b in -45..-8)
                drawIsoBox(canvas, sx, sy, -33f * u, -45f * u, 5f * u, 45f * u, -8f * u, 20f * u, Color.parseColor("#ECEFF1"), Color.parseColor("#78909C"), Color.parseColor("#B0BEC5"))
                // Left-wall backrest (a in -33..+45, b in -45..-33)
                drawIsoBox(canvas, sx, sy, -33f * u, -45f * u, 16f * u, 45f * u, -33f * u, 44f * u, Color.parseColor("#CFD8DC"), Color.parseColor("#607D8B"), Color.parseColor("#90A4AE"))
                // Teal & Mustard throw pillows in the corner
                drawIsoBox(canvas, sx, sy, -30f * u, -30f * u, 20f * u, -14f * u, -16f * u, 35f * u, Color.parseColor("#4DB6AC"), Color.parseColor("#00796B"), Color.parseColor("#009688"))
                drawIsoBox(canvas, sx, sy, 8f * u, -31f * u, 20f * u, 24f * u, -18f * u, 34f * u, Color.parseColor("#FFD54F"), Color.parseColor("#FFA000"), Color.parseColor("#FFC107"))
                // Left-wall near armrest
                drawIsoBox(canvas, sx, sy, 35f * u, -45f * u, 5f * u, 46f * u, -6f * u, 30f * u, Color.parseColor("#CFD8DC"), Color.parseColor("#546E7A"), Color.parseColor("#78909C"))
            }

            // ---- 3. SOFA NHUNG XANH HOÀNG GIA (Kê cạnh tường) ----
            GameItemType.SOFA_ROYAL_VELVET -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 4f * u, -52f * u, -24f * u, 52f * u, 28f * u, Color.parseColor("#303E2723"))
                // Golden luxury legs
                drawIsoBox(canvas, sx, sy, -46f * u, -20f * u, 0f, -40f * u, -14f * u, 8f * u, Color.parseColor("#FFE082"), Color.parseColor("#FFA000"), Color.parseColor("#FFC107"))
                drawIsoBox(canvas, sx, sy, 40f * u, 16f * u, 0f, 46f * u, 22f * u, 8f * u, Color.parseColor("#FFE082"), Color.parseColor("#FFA000"), Color.parseColor("#FFC107"))
                // Far velvet armrest
                drawIsoBox(canvas, sx, sy, -48f * u, -22f * u, 7f * u, -36f * u, 24f * u, 36f * u, Color.parseColor("#26A69A"), Color.parseColor("#004D40"), Color.parseColor("#00695C"))
                // 3 Emerald velvet seat cushions
                drawIsoBox(canvas, sx, sy, -36f * u, -18f * u, 7f * u, -12f * u, 23f * u, 22f * u, Color.parseColor("#4DB6AC"), Color.parseColor("#00695C"), Color.parseColor("#00897B"))
                drawIsoBox(canvas, sx, sy, -12f * u, -18f * u, 7f * u, 12f * u, 23f * u, 22f * u, Color.parseColor("#4DB6AC"), Color.parseColor("#00695C"), Color.parseColor("#00897B"))
                drawIsoBox(canvas, sx, sy, 12f * u, -18f * u, 7f * u, 36f * u, 23f * u, 22f * u, Color.parseColor("#4DB6AC"), Color.parseColor("#00695C"), Color.parseColor("#00897B"))
                // High tufted backrest along wall
                drawIsoBox(canvas, sx, sy, -36f * u, -22f * u, 20f * u, -12f * u, -9f * u, 50f * u, Color.parseColor("#26A69A"), Color.parseColor("#004D40"), Color.parseColor("#00796B"))
                drawIsoBox(canvas, sx, sy, -12f * u, -22f * u, 20f * u, 12f * u, -9f * u, 50f * u, Color.parseColor("#26A69A"), Color.parseColor("#004D40"), Color.parseColor("#00796B"))
                drawIsoBox(canvas, sx, sy, 12f * u, -22f * u, 20f * u, 36f * u, -9f * u, 50f * u, Color.parseColor("#26A69A"), Color.parseColor("#004D40"), Color.parseColor("#00796B"))
                // Golden pillow
                drawIsoBox(canvas, sx, sy, 14f * u, -8f * u, 22f * u, 30f * u, 5f * u, 36f * u, Color.parseColor("#FFE082"), Color.parseColor("#FFA000"), Color.parseColor("#FFC107"))
                // Near velvet armrest
                drawIsoBox(canvas, sx, sy, 36f * u, -22f * u, 7f * u, 48f * u, 24f * u, 36f * u, Color.parseColor("#26A69A"), Color.parseColor("#004D40"), Color.parseColor("#00695C"))
            }

            // ---- 4. SOFA ĐỆM HỒNG PASTEL DỄ THƯƠNG (Kê cạnh tường) ----
            GameItemType.SOFA_PINK_CUTE -> {
                val u = scale * 0.95f
                drawIsoFloorQuad(canvas, sx, sy + 4f * u, -42f * u, -22f * u, 42f * u, 26f * u, Color.parseColor("#303E2723"))
                // Far pink armrest
                drawIsoBox(canvas, sx, sy, -40f * u, -20f * u, 4f * u, -28f * u, 22f * u, 32f * u, Color.parseColor("#F8BBD0"), Color.parseColor("#C2185B"), Color.parseColor("#E91E63"))
                // Creamy pink seat cushions
                drawIsoBox(canvas, sx, sy, -28f * u, -16f * u, 4f * u, 0f, 22f * u, 20f * u, Color.parseColor("#FCE4EC"), Color.parseColor("#EC407A"), Color.parseColor("#F48FB1"))
                drawIsoBox(canvas, sx, sy, 0f, -16f * u, 4f * u, 28f * u, 22f * u, 20f * u, Color.parseColor("#FCE4EC"), Color.parseColor("#EC407A"), Color.parseColor("#F48FB1"))
                // Backrest along wall
                drawIsoBox(canvas, sx, sy, -28f * u, -20f * u, 18f * u, 28f * u, -7f * u, 46f * u, Color.parseColor("#F48FB1"), Color.parseColor("#AD1457"), Color.parseColor("#EC407A"))
                // White heart/cloud pillow
                drawIsoBox(canvas, sx, sy, -10f * u, -6f * u, 20f * u, 10f * u, 6f * u, 34f * u, Color.parseColor("#FFFFFF"), Color.parseColor("#F8BBD0"), Color.parseColor("#FCE4EC"))
                // Near pink armrest
                drawIsoBox(canvas, sx, sy, 28f * u, -20f * u, 4f * u, 40f * u, 22f * u, 32f * u, Color.parseColor("#F8BBD0"), Color.parseColor("#C2185B"), Color.parseColor("#E91E63"))
            }

            // ---- 5. BỘ BÀN TRÀ GỖ SỒI ISOMETRIC & ĐỆM NGỒI NHẬT ----
            GameItemType.WOOD_TABLE -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 3f * u, -42f * u, -30f * u, 42f * u, 30f * u, Color.parseColor("#2A3E2723"))
                // 2 Floor zabuton cushions on front & back sides of the table
                drawIsoBox(canvas, sx, sy, -18f * u, 24f * u, 0f, 14f * u, 44f * u, 6f * u, Color.parseColor("#FFCC80"), Color.parseColor("#EF6C00"), Color.parseColor("#FB8C00"))
                // 4 Isometric wooden legs
                drawIsoBox(canvas, sx, sy, -34f * u, -20f * u, 0f, -27f * u, -13f * u, 20f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, 27f * u, -20f * u, 0f, 34f * u, -13f * u, 20f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, -34f * u, 13f * u, 0f, -27f * u, 20f * u, 20f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, 27f * u, 13f * u, 0f, 34f * u, 20f * u, 20f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                // Isometric oak table top parallel to floor tiles
                drawIsoBox(canvas, sx, sy, -38f * u, -24f * u, 20f * u, 38f * u, 24f * u, 27f * u, Color.parseColor("#D7CCC8"), Color.parseColor("#8D6E63"), Color.parseColor("#A1887F"))
                // Cute tea tray & matcha cup on table top
                drawIsoBox(canvas, sx, sy, -12f * u, -8f * u, 27f * u, 12f * u, 8f * u, 30f * u, Color.parseColor("#81C784"), Color.parseColor("#388E3C"), Color.parseColor("#4CAF50"))
            }

            // ---- 6. BỘ BÀN ĂN GỖ & 2 GHẾ TỰA ISOMETRIC (Kê theo góc gạch/tường) ----
            GameItemType.DINING_SET_WOOD -> {
                val u = scale * 0.95f
                drawIsoFloorQuad(canvas, sx, sy + 3f * u, -52f * u, -28f * u, 52f * u, 28f * u, Color.parseColor("#2A3E2723"))

                // Far Chair (at a = -48..-26)
                drawIsoBox(canvas, sx, sy, -48f * u, -12f * u, 0f, -44f * u, 12f * u, 36f * u, Color.parseColor("#A1887F"), Color.parseColor("#5D4037"), Color.parseColor("#6D4C41")) // Chair back
                drawIsoBox(canvas, sx, sy, -44f * u, -12f * u, 0f, -26f * u, 12f * u, 17f * u, Color.parseColor("#FFE0B2"), Color.parseColor("#8D6E63"), Color.parseColor("#A1887F")) // Chair seat

                // Dining Table in center (a = -28..+28, b = -22..+22)
                drawIsoBox(canvas, sx, sy, -24f * u, -18f * u, 0f, -18f * u, -12f * u, 26f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, 18f * u, -18f * u, 0f, 24f * u, -12f * u, 26f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, -24f * u, 12f * u, 0f, -18f * u, 18f * u, 26f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, 18f * u, 12f * u, 0f, 24f * u, 18f * u, 26f * u, Color.parseColor("#8D6E63"), Color.parseColor("#4E342E"), Color.parseColor("#5D4037"))
                drawIsoBox(canvas, sx, sy, -28f * u, -22f * u, 26f * u, 28f * u, 22f * u, 33f * u, Color.parseColor("#FFCC80"), Color.parseColor("#A1887F"), Color.parseColor("#BCAAA4"))
                // Table runner & plate
                drawIsoBox(canvas, sx, sy, -10f * u, -20f * u, 33f * u, 10f * u, 20f * u, 34.5f * u, Color.parseColor("#EF5350"), Color.parseColor("#C62828"), Color.parseColor("#E53935"))

                // Near Chair (at a = +26..+48)
                drawIsoBox(canvas, sx, sy, 26f * u, -12f * u, 0f, 44f * u, 12f * u, 17f * u, Color.parseColor("#FFE0B2"), Color.parseColor("#8D6E63"), Color.parseColor("#A1887F")) // Chair seat
                drawIsoBox(canvas, sx, sy, 44f * u, -12f * u, 0f, 48f * u, 12f * u, 36f * u, Color.parseColor("#A1887F"), Color.parseColor("#5D4037"), Color.parseColor("#6D4C41")) // Chair back
            }

            // ---- 7. BỘ BÀN TRÀ TRÒN MẶT ĐÁ & 2 GHẾ ĐÔN (CAFE SET) ----
            GameItemType.CAFE_TABLE_SET -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 3f * u, -46f * u, -24f * u, 46f * u, 24f * u, Color.parseColor("#243E2723"))
                // Far Pouf Stool (along isometric axis)
                val fSx = isoX(sx, -34f * u, 0f)
                val fSy = isoY(sy, -34f * u, 0f, 0f)
                fillPaint.color = Color.parseColor("#F48FB1")
                tempRect.set(fSx - 16f * u, fSy - 20f * u, fSx + 16f * u, fSy + 4f * u)
                canvas.drawRoundRect(tempRect, 12f * u, 12f * u, fillPaint)
                canvas.drawRoundRect(tempRect, 12f * u, 12f * u, strokePaint)

                // Center Marble Round Table
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawOval(sx - 16f * u, sy - 6f * u, sx + 16f * u, sy + 6f * u, fillPaint)
                canvas.drawOval(sx - 16f * u, sy - 6f * u, sx + 16f * u, sy + 6f * u, strokePaint)
                canvas.drawRect(sx - 3.5f * u, sy - 28f * u, sx + 3.5f * u, sy, fillPaint)
                canvas.drawRect(sx - 3.5f * u, sy - 28f * u, sx + 3.5f * u, sy, strokePaint)
                // White marble table top
                fillPaint.color = Color.parseColor("#FAFAFA")
                canvas.drawOval(sx - 28f * u, sy - 38f * u, sx + 28f * u, sy - 16f * u, fillPaint)
                canvas.drawOval(sx - 28f * u, sy - 38f * u, sx + 28f * u, sy - 16f * u, strokePaint)

                // Near Pouf Stool
                val nSx = isoX(sx, 34f * u, 0f)
                val nSy = isoY(sy, 34f * u, 0f, 0f)
                fillPaint.color = Color.parseColor("#80CBC4")
                tempRect.set(nSx - 16f * u, nSy - 20f * u, nSx + 16f * u, nSy + 4f * u)
                canvas.drawRoundRect(tempRect, 12f * u, 12f * u, fillPaint)
                canvas.drawRoundRect(tempRect, 12f * u, 12f * u, strokePaint)
            }

            // ---- 8. BỘ BÀN LÀM VIỆC & GHẾ KÊ CẠNH TƯỜNG (STUDY DESK SET) ----
            GameItemType.STUDY_DESK_SET -> {
                val u = scale * 0.95f
                drawIsoFloorQuad(canvas, sx, sy + 3f * u, -42f * u, -24f * u, 42f * u, 30f * u, Color.parseColor("#2A3E2723"))
                // Desk side cabinet & legs parallel to wall
                drawIsoBox(canvas, sx, sy, -38f * u, -20f * u, 0f, -16f * u, 12f * u, 28f * u, Color.parseColor("#A1887F"), Color.parseColor("#5D4037"), Color.parseColor("#795548"))
                drawIsoBox(canvas, sx, sy, 30f * u, -20f * u, 0f, 38f * u, 12f * u, 28f * u, Color.parseColor("#A1887F"), Color.parseColor("#5D4037"), Color.parseColor("#795548"))
                // Desk top surface
                drawIsoBox(canvas, sx, sy, -40f * u, -22f * u, 28f * u, 40f * u, 14f * u, 34f * u, Color.parseColor("#EFEBE9"), Color.parseColor("#8D6E63"), Color.parseColor("#BCAAA4"))
                // Laptop / Monitor on desk
                drawIsoBox(canvas, sx, sy, -14f * u, -14f * u, 34f * u, 14f * u, -6f * u, 50f * u, Color.parseColor("#37474F"), Color.parseColor("#263238"), Color.parseColor("#4FC3F7"))
                // Tucked Study Chair in front of desk
                drawIsoBox(canvas, sx, sy, -10f * u, 8f * u, 0f, 14f * u, 28f * u, 18f * u, Color.parseColor("#FFCC80"), Color.parseColor("#E65100"), Color.parseColor("#FB8C00"))
                drawIsoBox(canvas, sx, sy, -10f * u, 22f * u, 18f * u, 14f * u, 28f * u, 36f * u, Color.parseColor("#FFB74D"), Color.parseColor("#E65100"), Color.parseColor("#F57C00"))
            }

            // ---- TIVI MÀN PHẲNG & KỆ TỦ ISOMETRIC KÊ CẠNH TƯỜNG ----
            GameItemType.SMART_TV -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 3f * u, -44f * u, -18f * u, 44f * u, 18f * u, Color.parseColor("#2A3E2723"))
                // Isometric wooden TV console cabinet parallel to wall
                drawIsoBox(canvas, sx, sy, -40f * u, -14f * u, 0f, 40f * u, 14f * u, 20f * u, Color.parseColor("#D7CCC8"), Color.parseColor("#5D4037"), Color.parseColor("#795548"))
                // Isometric flat-screen TV panel angled parallel to wall
                drawIsoBox(canvas, sx, sy, -34f * u, -4f * u, 20f * u, 34f * u, 4f * u, 60f * u, Color.parseColor("#37474F"), Color.parseColor("#263238"), Color.parseColor("#4FC3F7"))
            }

            GameItemType.FOOD_BOWL -> {
                val bw = 36f * scale
                val bh = 19f * scale
                canvas.drawOval(sx - bw * 1.1f, sy - bh * 0.5f, sx + bw * 1.1f, sy + bh * 0.8f, shadowPaint)
                fillPaint.color = Color.parseColor("#42A5F5")
                tempRect.set(sx - bw, sy - bh * 1.2f, sx + bw, sy + bh * 0.6f)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, strokePaint)
                fillPaint.color = if (bowlFull) 0xff875635.toInt() else 0xffa1d8e9.toInt()
                canvas.drawOval(sx - bw * 0.75f, sy - bh * 1.4f, sx + bw * 0.75f, sy - bh * 0.3f, fillPaint)
                canvas.drawOval(sx - bw * 0.75f, sy - bh * 1.4f, sx + bw * 0.75f, sy - bh * 0.3f, strokePaint)
                if (bowlFull) {
                    for ((x,y) in listOf(-15 to -17,-7 to -20,3 to -18,14 to -17,-3 to -13,8 to -12)) {
                        fillPaint.color = if (x % 2 == 0) 0xffd89946.toInt() else 0xffae713b.toInt()
                        canvas.drawCircle(sx+x*scale,sy+y*scale,4f*scale,fillPaint)
                    }
                }
            }

            GameItemType.YARN_BALL -> {
                val r = 26f * scale
                canvas.drawOval(sx - r, sy - r * 0.3f, sx + r, sy + r * 0.5f, shadowPaint)
                fillPaint.color = Color.parseColor("#E53935")
                canvas.drawCircle(sx, sy - r * 0.7f, r, fillPaint)
                canvas.drawCircle(sx, sy - r * 0.7f, r, strokePaint)
                canvas.drawArc(sx - r * 0.7f, sy - r * 1.4f, sx + r * 0.7f, sy, 20f, 140f, false, strokePaint)
                canvas.drawArc(sx - r * 0.6f, sy - r * 1.1f, sx + r * 0.6f, sy - r * 0.1f, 200f, 130f, false, strokePaint)
            }

            GameItemType.CAT_BED -> {
                val bw = 58f * scale
                val bh = 34f * scale
                canvas.drawOval(sx - bw * 1.05f, sy - bh * 0.8f, sx + bw * 1.05f, sy + bh * 0.9f, shadowPaint)
                fillPaint.color = Color.parseColor("#FFB74D")
                canvas.drawOval(sx - bw, sy - bh * 1.2f, sx + bw, sy + bh * 0.7f, fillPaint)
                canvas.drawOval(sx - bw, sy - bh * 1.2f, sx + bw, sy + bh * 0.7f, strokePaint)
                fillPaint.color = Color.parseColor("#FFF3E0")
                canvas.drawOval(sx - bw * 0.7f, sy - bh * 0.85f, sx + bw * 0.7f, sy + bh * 0.4f, fillPaint)
                canvas.drawOval(sx - bw * 0.7f, sy - bh * 0.85f, sx + bw * 0.7f, sy + bh * 0.4f, strokePaint)
            }

            GameItemType.CAT_TREE -> {
                val tw = 46f * scale
                val th = 86f * scale
                canvas.drawOval(sx - tw * 1.1f, sy - tw * 0.45f, sx + tw * 1.1f, sy + tw * 0.55f, shadowPaint)
                fillPaint.color = Color.parseColor("#BCAAA4")
                canvas.drawOval(sx - tw, sy - tw * 0.4f, sx + tw, sy + tw * 0.45f, fillPaint)
                canvas.drawOval(sx - tw, sy - tw * 0.4f, sx + tw, sy + tw * 0.45f, strokePaint)
                fillPaint.color = Color.parseColor("#D7CCC8")
                tempRect.set(sx - tw * 0.28f, sy - th, sx + tw * 0.28f, sy)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FFCC80")
                tempRect.set(sx - tw * 0.75f, sy - th - tw * 0.35f, sx + tw * 0.75f, sy - th + tw * 0.25f)
                canvas.drawOval(tempRect, fillPaint)
                canvas.drawOval(tempRect, strokePaint)
            }

            GameItemType.TOY_MOUSE -> {
                val mw = 30f * scale
                val mh = 18f * scale
                canvas.drawOval(sx - mw, sy - mh * 0.4f, sx + mw, sy + mh * 0.6f, shadowPaint)
                fillPaint.color = Color.parseColor("#90A4AE")
                canvas.drawOval(sx - mw * 0.85f, sy - mh * 1.3f, sx + mw * 0.75f, sy + mh * 0.3f, fillPaint)
                canvas.drawOval(sx - mw * 0.85f, sy - mh * 1.3f, sx + mw * 0.75f, sy + mh * 0.3f, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                canvas.drawCircle(sx - mw * 0.35f, sy - mh * 1.3f, 8f * scale, fillPaint)
                canvas.drawCircle(sx - mw * 0.35f, sy - mh * 1.3f, 8f * scale, strokePaint)
                canvas.drawCircle(sx - mw * 0.85f, sy - mh * 0.5f, 4.5f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(sx + mw * 0.2f, sy - mh * 1.55f, 7f * scale, fillPaint)
                canvas.drawCircle(sx + mw * 0.2f, sy - mh * 1.55f, 7f * scale, strokePaint)
            }

            GameItemType.CAT_BOX -> {
                val u = scale
                drawIsoBox(canvas, sx, sy, -28f * u, -24f * u, 0f, 28f * u, 24f * u, 32f * u, Color.parseColor("#8D6E63"), Color.parseColor("#C69C6D"), Color.parseColor("#D7A86E"))
            }

            GameItemType.POTTED_PLANT -> {
                val pw = 28f * scale
                val ph = 38f * scale
                canvas.drawOval(sx - pw * 1.1f, sy - pw * 0.4f, sx + pw * 1.1f, sy + pw * 0.5f, shadowPaint)
                fillPaint.color = Color.parseColor("#D84315")
                tempRect.set(sx - pw * 0.8f, sy - ph, sx + pw * 0.8f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#43A047")
                canvas.drawCircle(sx, sy - ph * 1.45f, pw * 0.85f, fillPaint)
                canvas.drawCircle(sx - pw * 0.6f, sy - ph * 1.15f, pw * 0.65f, fillPaint)
                canvas.drawCircle(sx + pw * 0.6f, sy - ph * 1.15f, pw * 0.65f, fillPaint)
                canvas.drawCircle(sx, sy - ph * 1.45f, pw * 0.85f, strokePaint)
            }

            GameItemType.CACTUS_POT -> {
                val pw = 26f * scale
                val ph = 30f * scale
                canvas.drawOval(sx - pw, sy - pw * 0.35f, sx + pw, sy + pw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#EF6C00")
                tempRect.set(sx - pw * 0.75f, sy - ph * 0.85f, sx + pw * 0.75f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 7f * scale, 7f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 7f * scale, 7f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#2E7D32")
                tempRect.set(sx - pw * 0.48f, sy - ph * 2.0f, sx + pw * 0.48f, sy - ph * 0.7f)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#EC407A")
                canvas.drawCircle(sx, sy - ph * 2.1f, 7.5f * scale, fillPaint)
                canvas.drawCircle(sx, sy - ph * 2.1f, 7.5f * scale, strokePaint)
            }

            GameItemType.SUNFLOWER_VASE -> {
                val vw = 25f * scale
                val vh = 40f * scale
                canvas.drawOval(sx - vw, sy - vw * 0.35f, sx + vw, sy + vw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#29B6F6")
                tempRect.set(sx - vw * 0.75f, sy - vh, sx + vw * 0.75f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FDD835")
                canvas.drawCircle(sx, sy - vh * 1.45f, vw * 0.92f, fillPaint)
                canvas.drawCircle(sx, sy - vh * 1.45f, vw * 0.92f, strokePaint)
                fillPaint.color = Color.parseColor("#5D4037")
                canvas.drawCircle(sx, sy - vh * 1.45f, vw * 0.45f, fillPaint)
            }

            GameItemType.BONSAI_TREE -> {
                val bw = 42f * scale
                val bh = 55f * scale
                canvas.drawOval(sx - bw, sy - bw * 0.3f, sx + bw, sy + bw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#546E7A")
                tempRect.set(sx - bw * 0.8f, sy - bh * 0.35f, sx + bw * 0.8f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#6D4C41")
                tempRect.set(sx - bw * 0.18f, sy - bh * 1.15f, sx + bw * 0.18f, sy - bh * 0.3f)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#388E3C")
                canvas.drawOval(sx - bw * 0.9f, sy - bh * 1.35f, sx - bw * 0.05f, sy - bh * 0.85f, fillPaint)
                canvas.drawOval(sx - bw * 0.9f, sy - bh * 1.35f, sx - bw * 0.05f, sy - bh * 0.85f, strokePaint)
                canvas.drawOval(sx + bw * 0.05f, sy - bh * 1.25f, sx + bw * 0.9f, sy - bh * 0.75f, fillPaint)
                canvas.drawOval(sx + bw * 0.05f, sy - bh * 1.25f, sx + bw * 0.9f, sy - bh * 0.75f, strokePaint)
                canvas.drawOval(sx - bw * 0.55f, sy - bh * 1.65f, sx + bw * 0.55f, sy - bh * 1.05f, fillPaint)
                canvas.drawOval(sx - bw * 0.55f, sy - bh * 1.65f, sx + bw * 0.55f, sy - bh * 1.05f, strokePaint)
            }

            GameItemType.ROBOT_VACUUM -> {
                val rw = 38f * scale
                val rh = 22f * scale
                canvas.drawOval(sx - rw * 1.05f, sy - rh * 0.7f, sx + rw * 1.05f, sy + rh * 0.9f, shadowPaint)
                fillPaint.color = Color.parseColor("#ECEFF1")
                canvas.drawOval(sx - rw, sy - rh * 1.1f, sx + rw, sy + rh * 0.7f, fillPaint)
                canvas.drawOval(sx - rw, sy - rh * 1.1f, sx + rw, sy + rh * 0.7f, strokePaint)
                fillPaint.color = Color.parseColor("#00E676")
                canvas.drawCircle(sx, sy - rh * 0.25f, 8f * scale, fillPaint)
                canvas.drawCircle(sx, sy - rh * 0.25f, 8f * scale, strokePaint)
            }

            GameItemType.RETRO_SPEAKER -> {
                val u = scale
                drawIsoBox(canvas, sx, sy, -26f * u, -14f * u, 0f, 26f * u, 14f * u, 36f * u, Color.parseColor("#A1887F"), Color.parseColor("#5D4037"), Color.parseColor("#8D6E63"))
            }

            GameItemType.FLOOR_FAN -> {
                val fw = 36f * scale
                val fh = 84f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, fw * 0.85f, fw * 0.36f)
                fillPaint.color = Color.parseColor("#CFD8DC")
                canvas.drawOval(sx - fw * 0.65f, sy - 10f * scale, sx + fw * 0.65f, sy + 6f * scale, fillPaint)
                canvas.drawOval(sx - fw * 0.65f, sy - 10f * scale, sx + fw * 0.65f, sy + 6f * scale, strokePaint)
                tempRect.set(sx - 4f * scale, sy - fh * 0.75f, sx + 4f * scale, sy)
                canvas.drawRect(tempRect, fillPaint)
                canvas.drawRect(tempRect, strokePaint)
                val hubY = sy - fh * 0.9f
                fillPaint.color = Color.parseColor("#E1F5FE")
                canvas.drawCircle(sx, hubY, fw * 0.75f, fillPaint)
                // Smoothly rotating fan blades!
                canvas.save()
                canvas.rotate((animTimeSec * 360f) % 360f, sx, hubY)
                fillPaint.color = Color.parseColor("#4FC3F7")
                for (k in 0..2) {
                    canvas.save()
                    canvas.rotate(k * 120f, sx, hubY)
                    canvas.drawOval(sx - fw * 0.16f, hubY - fw * 0.62f, sx + fw * 0.16f, hubY - fw * 0.08f, fillPaint)
                    canvas.restore()
                }
                canvas.restore()
                canvas.drawCircle(sx, hubY, fw * 0.75f, strokePaint)
                fillPaint.color = Color.parseColor("#0288D1")
                canvas.drawCircle(sx, hubY, fw * 0.22f, fillPaint)
            }

            GameItemType.FLOOR_LAMP -> {
                val lw = 34f * scale
                val lh = 92f * scale
                drawSoftShadow(canvas, sx, sy + 2f * scale, lw * 0.82f, lw * 0.34f)
                // Warm pulsing ambient light pool illuminating the cozy room!
                val glowPulse = 1f + sin(animTimeSec * 2.2f) * 0.06f
                canvas.save()
                canvas.translate(sx, sy - lh * 0.85f)
                canvas.scale(lw * 2.6f * glowPulse, lw * 2.6f * glowPulse)
                canvas.drawCircle(0f, 0f, 1f, warmGlowPaint)
                canvas.restore()
                fillPaint.color = Color.parseColor("#D49B2A")
                canvas.drawOval(sx - lw * 0.6f, sy - 8f * scale, sx + lw * 0.6f, sy + 6f * scale, fillPaint)
                canvas.drawOval(sx - lw * 0.6f, sy - 8f * scale, sx + lw * 0.6f, sy + 6f * scale, strokePaint)
                tempRect.set(sx - 3.5f * scale, sy - lh * 0.8f, sx + 3.5f * scale, sy)
                canvas.drawRect(tempRect, fillPaint)
                canvas.drawRect(tempRect, strokePaint)
                fillPaint.color = Color.parseColor("#FFF59D")
                tempPath.reset()
                tempPath.moveTo(sx - lw * 0.5f, sy - lh * 1.1f)
                tempPath.lineTo(sx + lw * 0.5f, sy - lh * 1.1f)
                tempPath.lineTo(sx + lw * 0.85f, sy - lh * 0.7f)
                tempPath.lineTo(sx - lw * 0.85f, sy - lh * 0.7f)
                tempPath.close()
                canvas.drawPath(tempPath, fillPaint)
                canvas.drawPath(tempPath, strokePaint)
                // Pleated lampshade highlight lines
                highlightPaint.strokeWidth = 1.6f * scale
                canvas.drawLine(sx - lw * 0.22f, sy - lh * 1.08f, sx - lw * 0.36f, sy - lh * 0.72f, highlightPaint)
                canvas.drawLine(sx + lw * 0.22f, sy - lh * 1.08f, sx + lw * 0.36f, sy - lh * 0.72f, highlightPaint)
            }

            // ---- Bathroom Items ----
            GameItemType.RAIN_SHOWER, GameItemType.CEDAR_TUB,
            GameItemType.PALM, GameItemType.LAVENDER, GameItemType.SNAKE_PLANT -> {
                canvas.save()
                canvas.translate(sx,sy)
                canvas.scale(scale,scale)
                fun oval(x:Int,y:Int,w:Int,h:Int,color:Int) {
                    fillPaint.color = color
                    canvas.drawOval((x-w).toFloat(),(y-h).toFloat(),(x+w).toFloat(),(y+h).toFloat(),fillPaint)
                }
                fun bar(x:Int,y:Int,x2:Int,y2:Int,width:Float,color:Int) {
                    fillPaint.color = color
                    fillPaint.strokeWidth = width
                    canvas.drawLine(x.toFloat(),y.toFloat(),x2.toFloat(),y2.toFloat(),fillPaint)
                }
                when (type) {
                    GameItemType.RAIN_SHOWER -> {
                        oval(0,0,32,10,0xffa2cece.toInt())
                        bar(-18,0,-18,-68,5f,0xff648a94.toInt())
                        bar(-18,-68,6,-68,5f,0xff648a94.toInt())
                        oval(8,-66,13,5,0xff456875.toInt())
                        for (x in 0..16 step 4) bar(x,-58,x-2,-48,2f,0xff99ddea.toInt())
                        oval(-17,-24,5,3,0xffe7bf80.toInt())
                    }
                    GameItemType.CEDAR_TUB -> {
                        fillPaint.color = 0xffa06a46.toInt()
                        canvas.drawRoundRect(-51f,-25f,51f,8f,16f,16f,fillPaint)
                        for (x in -40..40 step 10) bar(x,-17,x,5,2f,0xff70482e.toInt())
                        bar(-47,0,47,0,3f,0xff62686a.toInt())
                        oval(0,-24,51,15,0xffdcac78.toInt())
                        oval(0,-24,44,10,0xff98d5d9.toInt())
                    }
                    else -> {
                        val palm = type == GameItemType.PALM
                        val lavender = type == GameItemType.LAVENDER
                        val green = 0xff418553.toInt()
                        val swayDeg = sin(animTimeSec * 2.1f + sx * 0.01f) * 3.2f
                        for (n in -3..3) {
                            val x = n * (if (palm) 9 else 5)
                            val y = (if (palm) -67 else -56) + kotlin.math.abs(n)*3
                            bar(0,-16,if (palm) 0 else x,if (palm) -54 else y,3f,green)
                            canvas.save()
                            canvas.rotate(n*(if (palm) 24f else 9f) + swayDeg,if (palm) 0f else x.toFloat(),if (palm) -54f else y.toFloat())
                            oval(if (palm) 0 else x,if (palm) -65 else y,
                                if (lavender) 4 else 6,if (lavender) 7 else 16,
                                if (lavender) 0xffa487ce.toInt() else if (n%2==0) green else 0xff75ab58.toInt())
                            canvas.restore()
                        }
                        fillPaint.color = if (lavender) 0xffeed4ae.toInt() else 0xffc9815c.toInt()
                        canvas.drawRoundRect(-15f,-21f,15f,3f,6f,6f,fillPaint)
                        oval(0,-20,17,5,0xff945e43.toInt())
                    }
                }
                canvas.restore()
            }
            GameItemType.BATHTUB -> {
                val bw = 72f * scale
                val bh = 46f * scale
                drawSoftShadow(canvas, sx, sy + 4f * scale, bw * 1.12f, bh * 0.62f)
                fillPaint.color = Color.parseColor("#FFFFFF")
                tempRect.set(sx - bw, sy - bh * 1.3f, sx + bw, sy + bh * 0.4f)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#81D4FA")
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, fillPaint)
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, strokePaint)
                // Gently bobbing iridescent bath foam bubbles
                val bBob = sin(animTimeSec * 2.6f) * 2.5f * scale
                fillPaint.color = Color.parseColor("#E1F5FE")
                canvas.drawCircle(sx - bw * 0.45f, sy - bh * 0.95f + bBob, 11f * scale, fillPaint)
                canvas.drawCircle(sx - bw * 0.2f, sy - bh * 1.05f - bBob, 13f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.35f, sy - bh * 0.9f + bBob * 0.8f, 12f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(sx - bw * 0.7f, sy + bh * 0.4f, 7f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.7f, sy + bh * 0.4f, 7f * scale, fillPaint)
            }

            GameItemType.WATER_FAUCET -> {
                val fw = 34f * scale
                val fh = 88f * scale
                canvas.drawOval(sx - fw * 0.8f, sy - fw * 0.35f, sx + fw * 0.8f, sy + fw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#B0BEC5")
                canvas.drawOval(sx - fw * 0.55f, sy - 8f * scale, sx + fw * 0.55f, sy + 6f * scale, fillPaint)
                canvas.drawOval(sx - fw * 0.55f, sy - 8f * scale, sx + fw * 0.55f, sy + 6f * scale, strokePaint)
                tempRect.set(sx - 5f * scale, sy - fh, sx + 5f * scale, sy)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
                tempRect.set(sx - 5f * scale, sy - fh, sx + fw * 0.85f, sy - fh + 10f * scale)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#29B6F6")
                canvas.drawOval(sx + fw * 0.45f, sy - fh + 6f * scale, sx + fw * 1.05f, sy - fh + 22f * scale, fillPaint)
                canvas.drawOval(sx + fw * 0.45f, sy - fh + 6f * scale, sx + fw * 1.05f, sy - fh + 22f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#4FC3F7")
                canvas.drawCircle(sx + fw * 0.6f, sy - fh + 34f * scale, 4f * scale, fillPaint)
                canvas.drawCircle(sx + fw * 0.85f, sy - fh + 42f * scale, 4f * scale, fillPaint)
            }

            GameItemType.SOAP_BAR -> {
                val sw = 32f * scale
                val sh = 20f * scale
                canvas.drawOval(sx - sw * 1.1f, sy - sh * 0.5f, sx + sw * 1.1f, sy + sh * 0.7f, shadowPaint)
                fillPaint.color = Color.parseColor("#B3E5FC")
                canvas.drawOval(sx - sw, sy - sh * 0.8f, sx + sw, sy + sh * 0.6f, fillPaint)
                canvas.drawOval(sx - sw, sy - sh * 0.8f, sx + sw, sy + sh * 0.6f, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                tempRect.set(sx - sw * 0.72f, sy - sh * 1.35f, sx + sw * 0.72f, sy - sh * 0.05f)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FFFFFF")
                canvas.drawCircle(sx - sw * 0.3f, sy - sh * 1.45f, 7f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.15f, sy - sh * 1.55f, 9f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.15f, sy - sh * 1.55f, 9f * scale, strokePaint)
            }

            GameItemType.HAIR_DRYER -> {
                val dw = 36f * scale
                val dh = 36f * scale
                canvas.drawOval(sx - dw, sy - dw * 0.35f, sx + dw, sy + dw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#546E7A")
                tempRect.set(sx - 7f * scale, sy - dh * 0.85f, sx + 7f * scale, sy + 2f * scale)
                canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FF7043")
                tempRect.set(sx - dw * 0.75f, sy - dh * 1.45f, sx + dw * 0.55f, sy - dh * 0.7f)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#263238")
                tempRect.set(sx + dw * 0.5f, sy - dh * 1.35f, sx + dw * 0.85f, sy - dh * 0.8f)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
            }

            GameItemType.TREAT_PLATTER -> {
                val pw = 36f * scale
                val ph = 18f * scale
                canvas.drawOval(sx - pw * 1.05f, sy - ph * 0.5f, sx + pw * 1.05f, sy + ph * 0.7f, shadowPaint)
                fillPaint.color = Color.parseColor("#FFF8E1")
                canvas.drawOval(sx - pw, sy - ph * 1.1f, sx + pw, sy + ph * 0.5f, fillPaint)
                canvas.drawOval(sx - pw, sy - ph * 1.1f, sx + pw, sy + ph * 0.5f, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                canvas.drawCircle(sx - 11f * scale, sy - ph * 0.55f, 8f * scale, fillPaint)
                canvas.drawCircle(sx - 11f * scale, sy - ph * 0.55f, 8f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FFB74D")
                canvas.drawCircle(sx + 10f * scale, sy - ph * 0.5f, 8.5f * scale, fillPaint)
                canvas.drawCircle(sx + 10f * scale, sy - ph * 0.5f, 8.5f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#E53935")
                canvas.drawCircle(sx - 11f * scale, sy - ph * 0.95f, 3.2f * scale, fillPaint)
            }

            GameItemType.CAT_WHEEL -> {
                val r = 38f * scale
                canvas.drawOval(sx - r * 0.95f, sy - 10f * scale, sx + r * 0.95f, sy + 12f * scale, shadowPaint)
                fillPaint.color = Color.parseColor("#8D6E63")
                tempRect.set(sx - r * 0.75f, sy - 10f * scale, sx + r * 0.75f, sy + 6f * scale)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FFE0B2")
                canvas.drawCircle(sx, sy - r * 1.05f, r, fillPaint)
                canvas.drawCircle(sx, sy - r * 1.05f, r, strokePaint)
                fillPaint.color = Color.parseColor("#4DB6AC")
                canvas.drawCircle(sx, sy - r * 1.05f, r * 0.74f, fillPaint)
                canvas.drawCircle(sx, sy - r * 1.05f, r * 0.74f, strokePaint)
                fillPaint.color = Color.parseColor("#FFF8E1")
                canvas.drawCircle(sx, sy - r * 1.05f, r * 0.52f, fillPaint)
            }

            GameItemType.LITTER_BOX -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 2f * u, -28f * u, -20f * u, 28f * u, 20f * u, Color.parseColor("#2A3E2723"))
                // Mint tray rim
                drawIsoBox(canvas, sx, sy, -26f * u, -18f * u, 0f, 26f * u, 18f * u, 14f * u, Color.parseColor("#80CBC4"), Color.parseColor("#26A69A"), Color.parseColor("#4DB6AC"))
                // Clean mineral sand surface inside tray
                drawIsoBox(canvas, sx, sy, -22f * u, -14f * u, 12f * u, 22f * u, 14f * u, 15f * u, Color.parseColor("#EFEBE9"), Color.parseColor("#D7CCC8"), Color.parseColor("#E0E0E0"))
                // Little scoop resting on side
                drawIsoBox(canvas, sx, sy, 22f * u, -6f * u, 4f * u, 29f * u, 6f * u, 18f * u, Color.parseColor("#FFB74D"), Color.parseColor("#F57C00"), Color.parseColor("#FB8C00"))
                if (bowlFull) {
                    // Needs scooping indicator clumps
                    fillPaint.color = Color.parseColor("#8D6E63")
                    canvas.drawCircle(sx - 6f * u, sy - 14f * u, 4.5f * u, fillPaint)
                    canvas.drawCircle(sx + 5f * u, sy - 12f * u, 3.8f * u, fillPaint)
                }
            }

            GameItemType.SCRATCHING_POST -> {
                val u = scale
                drawIsoFloorQuad(canvas, sx, sy + 2f * u, -24f * u, -24f * u, 24f * u, 24f * u, Color.parseColor("#2A3E2723"))
                // Plush mint-cream base pad
                drawIsoBox(canvas, sx, sy, -22f * u, -22f * u, 0f, 22f * u, 22f * u, 7f * u, Color.parseColor("#FFF8E1"), Color.parseColor("#BCAAA4"), Color.parseColor("#D7CCC8"))
                // Sisal rope column with textured rings
                tempRect.set(sx - 9f * u, sy - 64f * u, sx + 9f * u, sy - 4f * u)
                fillPaint.color = Color.parseColor("#D7B899")
                canvas.drawRoundRect(tempRect, 6f * u, 6f * u, fillPaint)
                canvas.drawRoundRect(tempRect, 6f * u, 6f * u, strokePaint)
                for (ry in 12..58 step 8) {
                    canvas.drawLine(sx - 8f * u, sy - ry * u, sx + 8f * u, sy - (ry - 2) * u, strokePaint)
                }
                // Cute dangling pom-pom toy
                canvas.drawLine(sx + 8f * u, sy - 62f * u, sx + 18f * u, sy - 44f * u, strokePaint)
                fillPaint.color = Color.parseColor("#F48FB1")
                canvas.drawCircle(sx + 18f * u, sy - 40f * u, 6.5f * u, fillPaint)
                canvas.drawCircle(sx + 18f * u, sy - 40f * u, 6.5f * u, strokePaint)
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

        val scale = min(width, height) / 145f
        val footY = when (itemType) {
            GameItemType.COZY_RUG -> cy + 2f * scale
            GameItemType.SOFA_CORNER_L -> cy + 12f * scale
            GameItemType.SOFA_CHAIR, GameItemType.SOFA_ROYAL_VELVET, GameItemType.SOFA_PINK_CUTE,
            GameItemType.DINING_SET_WOOD, GameItemType.STUDY_DESK_SET, GameItemType.WOOD_TABLE -> cy + 14f * scale
            GameItemType.CAT_TREE, GameItemType.FLOOR_LAMP, GameItemType.FLOOR_FAN, GameItemType.WATER_FAUCET ->
                cy + 36f * scale
            else -> cy + 22f * scale
        }
        ItemRenderer.drawItem(canvas, itemType, cx, footY, scale, flipped = false)
    }
}
