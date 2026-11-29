package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

enum class RoomType(val id: String, val icon: String) {
    LIVING_ROOM("living_room", "🏠"),
    BED_ROOM("bed_room", "🛏️"),
    BATH_ROOM("bath_room", "🛁");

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

    FLOOR_LAMP("floor_lamp", ShopCategory.HOUSEHOLD, 130, "💡", null),
    BATHTUB("bathtub", ShopCategory.HOUSEHOLD, 240, "🛁", CatState.BATH_TUB, autoAlignWall = true),
    WATER_FAUCET("water_faucet", ShopCategory.HOUSEHOLD, 120, "🚿", CatState.BATH_RINSE),
    SOAP_BAR("soap_bar", ShopCategory.HOUSEHOLD, 40, "🧼", CatState.BATH_SOAP);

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
    var flipped: Boolean = false // false = aligned to Left Wall, true = aligned to Right Wall
)

object ItemRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4E342E")
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#333E2723")
        style = Paint.Style.FILL
    }
    private val tempRect = RectF()
    private val tempPath = Path()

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

    fun drawItem(
        canvas: Canvas,
        type: GameItemType,
        sx: Float,
        sy: Float,
        scale: Float,
        flipped: Boolean = false
    ) {
        strokePaint.strokeWidth = (3.0f * scale).coerceAtLeast(1.8f)

        canvas.save()
        if (flipped) {
            // Mirror horizontally around sx so Left-Wall items align with Right-Wall and vice versa!
            canvas.scale(-1f, 1f, sx, sy)
        }

        when (type) {
            GameItemType.COZY_RUG -> {
                // Isometric Persian/Cozy Rug aligned parallel to the room tiles!
                drawIsoFloorQuad(canvas, sx, sy, -54f * scale, -38f * scale, 54f * scale, 38f * scale, Color.parseColor("#E57373"), true)
                drawIsoFloorQuad(canvas, sx, sy, -42f * scale, -28f * scale, 42f * scale, 28f * scale, Color.parseColor("#FFCDD2"), false)
                drawIsoFloorQuad(canvas, sx, sy, -24f * scale, -16f * scale, 24f * scale, 16f * scale, Color.parseColor("#EF5350"), true)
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
                fillPaint.color = Color.parseColor("#8D6E63")
                canvas.drawOval(sx - bw * 0.75f, sy - bh * 1.4f, sx + bw * 0.75f, sy - bh * 0.3f, fillPaint)
                canvas.drawOval(sx - bw * 0.75f, sy - bh * 1.4f, sx + bw * 0.75f, sy - bh * 0.3f, strokePaint)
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
                canvas.drawOval(sx - fw * 0.8f, sy - fw * 0.3f, sx + fw * 0.8f, sy + fw * 0.4f, shadowPaint)
                fillPaint.color = Color.parseColor("#CFD8DC")
                canvas.drawOval(sx - fw * 0.65f, sy - 10f * scale, sx + fw * 0.65f, sy + 6f * scale, fillPaint)
                canvas.drawOval(sx - fw * 0.65f, sy - 10f * scale, sx + fw * 0.65f, sy + 6f * scale, strokePaint)
                tempRect.set(sx - 4f * scale, sy - fh * 0.75f, sx + 4f * scale, sy)
                canvas.drawRect(tempRect, fillPaint)
                canvas.drawRect(tempRect, strokePaint)
                fillPaint.color = Color.parseColor("#E1F5FE")
                canvas.drawCircle(sx, sy - fh * 0.9f, fw * 0.75f, fillPaint)
                canvas.drawCircle(sx, sy - fh * 0.9f, fw * 0.75f, strokePaint)
                fillPaint.color = Color.parseColor("#29B6F6")
                canvas.drawCircle(sx, sy - fh * 0.9f, fw * 0.35f, fillPaint)
            }

            GameItemType.FLOOR_LAMP -> {
                val lw = 34f * scale
                val lh = 92f * scale
                canvas.drawOval(sx - lw * 0.75f, sy - lw * 0.3f, sx + lw * 0.75f, sy + lw * 0.35f, shadowPaint)
                fillPaint.color = Color.parseColor("#FFB300")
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
            }

            // ---- Bathroom Items ----
            GameItemType.BATHTUB -> {
                val bw = 72f * scale
                val bh = 46f * scale
                canvas.drawOval(sx - bw * 1.05f, sy - bh * 0.5f, sx + bw * 1.05f, sy + bh * 0.7f, shadowPaint)
                fillPaint.color = Color.parseColor("#FFFFFF")
                tempRect.set(sx - bw, sy - bh * 1.3f, sx + bw, sy + bh * 0.4f)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#81D4FA")
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, fillPaint)
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, strokePaint)
                fillPaint.color = Color.parseColor("#E1F5FE")
                canvas.drawCircle(sx - bw * 0.45f, sy - bh * 0.95f, 11f * scale, fillPaint)
                canvas.drawCircle(sx - bw * 0.2f, sy - bh * 1.05f, 13f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.35f, sy - bh * 0.9f, 12f * scale, fillPaint)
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
        color = Color.parseColor("#26FFE0B2")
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
