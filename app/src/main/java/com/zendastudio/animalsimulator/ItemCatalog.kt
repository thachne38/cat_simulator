package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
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
    val isFloorFlat: Boolean = false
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
    SMART_TV("smart_tv", ShopCategory.ELECTRONICS, 250, "📺", CatState.RELAXING),
    ROBOT_VACUUM("robot_vacuum", ShopCategory.ELECTRONICS, 200, "🤖", CatState.PLAYING),
    RETRO_SPEAKER("retro_speaker", ShopCategory.ELECTRONICS, 140, "🔊", CatState.RELAXING),
    FLOOR_FAN("floor_fan", ShopCategory.ELECTRONICS, 120, "🌀", CatState.RELAXING),
    HAIR_DRYER("hair_dryer", ShopCategory.ELECTRONICS, 110, "💨", CatState.BATH_DRY),

    // 4. Đồ gia dụng & Phòng tắm (HOUSEHOLD)
    COZY_RUG("cozy_rug", ShopCategory.HOUSEHOLD, 80, "🧶", CatState.RELAXING, isFloorFlat = true),
    SOFA_CHAIR("sofa_chair", ShopCategory.HOUSEHOLD, 220, "🛋️", CatState.SLEEPING),
    FLOOR_LAMP("floor_lamp", ShopCategory.HOUSEHOLD, 130, "💡", null),
    WOOD_TABLE("wood_table", ShopCategory.HOUSEHOLD, 160, "🪑", null),
    BATHTUB("bathtub", ShopCategory.HOUSEHOLD, 240, "🛁", CatState.BATH_TUB),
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
    var v: Float
)

object ItemRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4E342E")
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#333E2723")
        style = Paint.Style.FILL
    }
    private val tempRect = RectF()
    private val tempPath = Path()

    fun drawItem(canvas: Canvas, type: GameItemType, sx: Float, sy: Float, scale: Float) {
        strokePaint.strokeWidth = (3.5f * scale).coerceAtLeast(2f)

        when (type) {
            GameItemType.COZY_RUG -> {
                val rw = 74f * scale
                val rh = 40f * scale
                fillPaint.color = Color.parseColor("#E57373")
                canvas.drawOval(sx - rw, sy - rh, sx + rw, sy + rh, fillPaint)
                fillPaint.color = Color.parseColor("#FFCDD2")
                canvas.drawOval(sx - rw * 0.78f, sy - rh * 0.78f, sx + rw * 0.78f, sy + rh * 0.78f, fillPaint)
                fillPaint.color = Color.parseColor("#EF5350")
                canvas.drawOval(sx - rw * 0.48f, sy - rh * 0.48f, sx + rw * 0.48f, sy + rh * 0.48f, fillPaint)
                canvas.drawOval(sx - rw, sy - rh, sx + rw, sy + rh, strokePaint)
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
                val bw = 48f * scale
                val bh = 36f * scale
                canvas.drawOval(sx - bw * 1.1f, sy - bh * 0.4f, sx + bw * 1.1f, sy + bh * 0.5f, shadowPaint)
                fillPaint.color = Color.parseColor("#D7A86E")
                tempRect.set(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy + bh * 0.2f)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#8D6E63")
                tempRect.set(sx - bw * 0.7f, sy - bh * 1.25f, sx + bw * 0.7f, sy - bh * 0.75f)
                canvas.drawRect(tempRect, fillPaint)
                canvas.drawRect(tempRect, strokePaint)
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

            GameItemType.SMART_TV -> {
                val tw = 56f * scale
                val th = 62f * scale
                canvas.drawOval(sx - tw, sy - tw * 0.25f, sx + tw, sy + tw * 0.35f, shadowPaint)
                fillPaint.color = Color.parseColor("#455A64")
                tempRect.set(sx - tw * 0.45f, sy - 8f * scale, sx + tw * 0.45f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#263238")
                tempRect.set(sx - tw * 0.95f, sy - th * 1.2f, sx + tw * 0.95f, sy - 6f * scale)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#4FC3F7")
                tempRect.set(sx - tw * 0.84f, sy - th * 1.1f, sx + tw * 0.84f, sy - 14f * scale)
                canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, fillPaint)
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
                val sw = 38f * scale
                val sh = 46f * scale
                canvas.drawOval(sx - sw, sy - sw * 0.3f, sx + sw, sy + sw * 0.4f, shadowPaint)
                fillPaint.color = Color.parseColor("#8D6E63")
                tempRect.set(sx - sw * 0.85f, sy - sh, sx + sw * 0.85f, sy + 4f * scale)
                canvas.drawRoundRect(tempRect, 10f * scale, 10f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 10f * scale, 10f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#3E2723")
                canvas.drawCircle(sx - sw * 0.35f, sy - sh * 0.48f, 11f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.35f, sy - sh * 0.48f, 11f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(sx - sw * 0.35f, sy - sh * 0.48f, 4f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.35f, sy - sh * 0.48f, 4f * scale, fillPaint)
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

            GameItemType.SOFA_CHAIR -> {
                val sw = 58f * scale
                val sh = 54f * scale
                canvas.drawOval(sx - sw * 1.05f, sy - sw * 0.35f, sx + sw * 1.05f, sy + sw * 0.45f, shadowPaint)
                fillPaint.color = Color.parseColor("#FF7043")
                tempRect.set(sx - sw * 0.85f, sy - sh * 1.15f, sx + sw * 0.85f, sy - sh * 0.2f)
                canvas.drawRoundRect(tempRect, 16f * scale, 16f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 16f * scale, 16f * scale, strokePaint)
                fillPaint.color = Color.parseColor("#FFAB91")
                tempRect.set(sx - sw * 0.92f, sy - sh * 0.55f, sx + sw * 0.92f, sy + 6f * scale)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, strokePaint)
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

            GameItemType.WOOD_TABLE -> {
                val tw = 58f * scale
                val th = 38f * scale
                canvas.drawOval(sx - tw, sy - tw * 0.3f, sx + tw, sy + tw * 0.4f, shadowPaint)
                fillPaint.color = Color.parseColor("#6D4C41")
                canvas.drawRect(sx - tw * 0.65f, sy - th * 0.8f, sx - tw * 0.5f, sy + 4f * scale, fillPaint)
                canvas.drawRect(sx + tw * 0.5f, sy - th * 0.8f, sx + tw * 0.65f, sy + 4f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#A1887F")
                canvas.drawOval(sx - tw * 0.95f, sy - th * 1.2f, sx + tw * 0.95f, sy - th * 0.35f, fillPaint)
                canvas.drawOval(sx - tw * 0.95f, sy - th * 1.2f, sx + tw * 0.95f, sy - th * 0.35f, strokePaint)
            }

            // ---- Bathroom Items: Bồn tắm, Vòi nước, Xà bông, Máy sấy ----
            GameItemType.BATHTUB -> {
                val bw = 72f * scale
                val bh = 46f * scale
                canvas.drawOval(sx - bw * 1.05f, sy - bh * 0.5f, sx + bw * 1.05f, sy + bh * 0.7f, shadowPaint)
                // White ceramic tub body
                fillPaint.color = Color.parseColor("#FFFFFF")
                tempRect.set(sx - bw, sy - bh * 1.3f, sx + bw, sy + bh * 0.4f)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 26f * scale, 26f * scale, strokePaint)
                // Blue warm bath water & foam bubbles inside
                fillPaint.color = Color.parseColor("#81D4FA")
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, fillPaint)
                canvas.drawOval(sx - bw * 0.85f, sy - bh * 1.35f, sx + bw * 0.85f, sy - bh * 0.45f, strokePaint)
                // White foam bubbles
                fillPaint.color = Color.parseColor("#E1F5FE")
                canvas.drawCircle(sx - bw * 0.45f, sy - bh * 0.95f, 11f * scale, fillPaint)
                canvas.drawCircle(sx - bw * 0.2f, sy - bh * 1.05f, 13f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.35f, sy - bh * 0.9f, 12f * scale, fillPaint)
                // Golden tub feet
                fillPaint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(sx - bw * 0.7f, sy + bh * 0.4f, 7f * scale, fillPaint)
                canvas.drawCircle(sx + bw * 0.7f, sy + bh * 0.4f, 7f * scale, fillPaint)
            }

            GameItemType.WATER_FAUCET -> {
                val fw = 34f * scale
                val fh = 88f * scale
                canvas.drawOval(sx - fw * 0.8f, sy - fw * 0.35f, sx + fw * 0.8f, sy + fw * 0.45f, shadowPaint)
                // Chrome stand pipe
                fillPaint.color = Color.parseColor("#B0BEC5")
                canvas.drawOval(sx - fw * 0.55f, sy - 8f * scale, sx + fw * 0.55f, sy + 6f * scale, fillPaint)
                canvas.drawOval(sx - fw * 0.55f, sy - 8f * scale, sx + fw * 0.55f, sy + 6f * scale, strokePaint)
                tempRect.set(sx - 5f * scale, sy - fh, sx + 5f * scale, sy)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
                // Curved shower head arm
                tempRect.set(sx - 5f * scale, sy - fh, sx + fw * 0.85f, sy - fh + 10f * scale)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
                // Shower nozzle & water drops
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
                // Soap dish
                fillPaint.color = Color.parseColor("#B3E5FC")
                canvas.drawOval(sx - sw, sy - sh * 0.8f, sx + sw, sy + sh * 0.6f, fillPaint)
                canvas.drawOval(sx - sw, sy - sh * 0.8f, sx + sw, sy + sh * 0.6f, strokePaint)
                // Pink fragrant soap bar
                fillPaint.color = Color.parseColor("#F48FB1")
                tempRect.set(sx - sw * 0.72f, sy - sh * 1.35f, sx + sw * 0.72f, sy - sh * 0.05f)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 12f * scale, 12f * scale, strokePaint)
                // Soap bubbles on top
                fillPaint.color = Color.parseColor("#FFFFFF")
                canvas.drawCircle(sx - sw * 0.3f, sy - sh * 1.45f, 7f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.15f, sy - sh * 1.55f, 9f * scale, fillPaint)
                canvas.drawCircle(sx + sw * 0.15f, sy - sh * 1.55f, 9f * scale, strokePaint)
            }

            GameItemType.HAIR_DRYER -> {
                val dw = 36f * scale
                val dh = 36f * scale
                canvas.drawOval(sx - dw, sy - dw * 0.35f, sx + dw, sy + dw * 0.45f, shadowPaint)
                // Handle
                fillPaint.color = Color.parseColor("#546E7A")
                tempRect.set(sx - 7f * scale, sy - dh * 0.85f, sx + 7f * scale, sy + 2f * scale)
                canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, strokePaint)
                // Dryer barrel
                fillPaint.color = Color.parseColor("#FF7043")
                tempRect.set(sx - dw * 0.75f, sy - dh * 1.45f, sx + dw * 0.55f, sy - dh * 0.7f)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 14f * scale, 14f * scale, strokePaint)
                // Nozzle
                fillPaint.color = Color.parseColor("#263238")
                tempRect.set(sx + dw * 0.5f, sy - dh * 1.35f, sx + dw * 0.85f, sy - dh * 0.8f)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, fillPaint)
                canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, strokePaint)
            }
        }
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

        val scale = min(width, height) / 140f
        val footY = when (itemType) {
            GameItemType.COZY_RUG -> cy + 4f * scale
            GameItemType.CAT_TREE, GameItemType.FLOOR_LAMP, GameItemType.FLOOR_FAN, GameItemType.WATER_FAUCET ->
                cy + 36f * scale
            else -> cy + 22f * scale
        }
        ItemRenderer.drawItem(canvas, itemType, cx, footY, scale)
    }
}
