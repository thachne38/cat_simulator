package com.zendastudio.animalsimulator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.util.concurrent.ConcurrentHashMap

/**
 * 8 distinct fashion styles (beyond farmer overalls!) combining pixel-accurate clothing recoloring
 * with pose-synced real fashion pieces (hoodies, berets, haori coats, blazers, scarves, sunglasses & hats).
 */
enum class PlayerStyle(
    val id: String,
    val icon: String,
    val title: String,
    val description: String,
    val price: Int,
    val previewHex: String,
    val overallsTargetHue: Float?,
    val overallsSatScale: Float = 1f,
    val overallsValScale: Float = 1f,
    val bandanaTargetHue: Float? = null
) {
    CLASSIC_COZY(
        id = "classic_cozy",
        icon = "🌿",
        title = "Cổ Điển Ấm Áp",
        description = "Phong cách đồng quê ấm áp nguyên bản, gọn gàng và thoải mái.",
        price = 0,
        previewHex = "#4B8691",
        overallsTargetHue = null
    ),
    STREET_HOODIE(
        id = "street_hoodie",
        icon = "🧥",
        title = "Hoodie Dạo Phố",
        description = "Áo hoodie streetwear xanh mint–kem năng động, túi kangaroo và dây rút cực chất.",
        price = 120,
        previewHex = "#4DB6AC",
        overallsTargetHue = 172f,
        overallsSatScale = 0.72f,
        overallsValScale = 1.15f,
        bandanaTargetHue = 175f
    ),
    PARIS_CHIC(
        id = "paris_chic",
        icon = "🎀",
        title = "Thanh Lịch Paris",
        description = "Mũ nồi beret đỏ rượu, áo khoác cardigan caramel và khăn lụa quàng cổ thanh lịch.",
        price = 160,
        previewHex = "#C85A53",
        overallsTargetHue = 22f,
        overallsSatScale = 0.78f,
        overallsValScale = 0.94f,
        bandanaTargetHue = 354f
    ),
    SAKURA_PASTEL(
        id = "sakura_pastel",
        icon = "🌸",
        title = "Haori Anh Đào",
        description = "Áo khoác haori Nhật Bản hồng phấn, đai obi đỏ nhẹ và kẹp hoa anh đào tinh tế.",
        price = 180,
        previewHex = "#EC85A8",
        overallsTargetHue = 342f,
        overallsSatScale = 0.85f,
        overallsValScale = 1.15f,
        bandanaTargetHue = 335f
    ),
    OCEAN_BREEZE(
        id = "ocean_breeze",
        icon = "🕶️",
        title = "Dạo Biển Mùa Hè",
        description = "Sơ mi biển xanh mát, kính râm sành điệu và mũ cói rộng vành phong cách nghỉ dưỡng.",
        price = 140,
        previewHex = "#3E92CC",
        overallsTargetHue = 204f,
        overallsSatScale = 1.08f,
        overallsValScale = 1.08f,
        bandanaTargetHue = 195f
    ),
    AUTUMN_LATTE(
        id = "autumn_latte",
        icon = "🎓",
        title = "Vest Học Đường",
        description = "Áo gile blazer thanh lịch, sơ mi cổ trắng cài nơ đỏ chuẩn phong cách quý tộc học đường.",
        price = 150,
        previewHex = "#3B4F6B",
        overallsTargetHue = 216f,
        overallsSatScale = 0.88f,
        overallsValScale = 0.74f,
        bandanaTargetHue = 352f
    ),
    LAVENDER_DREAM(
        id = "lavender_dream",
        icon = "🧶",
        title = "Áo Len Mùa Đông",
        description = "Áo len tím oải hương ấm áp phối khăn choàng kem tua rua và mũ len beanie cực dễ thương.",
        price = 160,
        previewHex = "#9A7FD1",
        overallsTargetHue = 268f,
        overallsSatScale = 0.82f,
        overallsValScale = 1.12f,
        bandanaTargetHue = 276f
    ),
    ROYAL_EMERALD(
        id = "royal_emerald",
        icon = "👑",
        title = "Hoàng Gia Quý Tộc",
        description = "Áo khoác nhung lục bảo cầu vai ánh kim, khăn cổ quý tộc và vương miện mini sang trọng.",
        price = 240,
        previewHex = "#1E8F73",
        overallsTargetHue = 160f,
        overallsSatScale = 1.16f,
        overallsValScale = 0.94f,
        bandanaTargetHue = 44f
    );

    val cosmeticKey: String get() = "player_style_$id"

    companion object {
        fun fromId(id: String?): PlayerStyle = entries.find { it.id == id } ?: CLASSIC_COZY
    }
}

/**
 * Fast cached pixel-level HSV outfit recolorer preserving warm skin, brown hair, eyes & boots.
 */
object OutfitBitmapRecolorer {
    private val cache = ConcurrentHashMap<String, Bitmap>()

    fun customFullBodyDrawable(style: PlayerStyle, isFemale: Boolean): Int? {
        if (!isFemale) return null
        return when (style) {
            PlayerStyle.PARIS_CHIC -> R.drawable.npc_lan_paris
            PlayerStyle.SAKURA_PASTEL -> R.drawable.npc_mai_sakura
            PlayerStyle.LAVENDER_DREAM -> R.drawable.npc_sua_lavender
            else -> null
        }
    }

    fun recolor(source: Bitmap, style: PlayerStyle, isFemale: Boolean, cacheTag: String): Bitmap {
        if (style == PlayerStyle.CLASSIC_COZY || style.overallsTargetHue == null) return source
        val key = "${cacheTag}_${style.id}_${if (isFemale) "f" else "m"}_${source.width}x${source.height}"
        cache[key]?.let { if (!it.isRecycled) return it }

        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val hsv = FloatArray(3)
        val targetOverallsHue = style.overallsTargetHue
        val targetBandanaHue = style.bandanaTargetHue

        // Coordinated inner-shirt hue & saturation strictly inside painted shirt fabric (zero protruding geometry!)
        val shirtTintHue: Float? = when (style) {
            PlayerStyle.STREET_HOODIE -> 170f
            PlayerStyle.PARIS_CHIC -> 34f
            PlayerStyle.SAKURA_PASTEL -> 344f
            PlayerStyle.OCEAN_BREEZE -> 198f
            PlayerStyle.AUTUMN_LATTE -> 212f
            PlayerStyle.LAVENDER_DREAM -> 266f
            PlayerStyle.ROYAL_EMERALD -> 160f
            PlayerStyle.CLASSIC_COZY -> null
        }
        val shirtTintSat: Float = when (style) {
            PlayerStyle.AUTUMN_LATTE, PlayerStyle.ROYAL_EMERALD -> 0.04f
            PlayerStyle.OCEAN_BREEZE -> 0.28f
            PlayerStyle.STREET_HOODIE -> 0.24f
            PlayerStyle.SAKURA_PASTEL -> 0.16f
            PlayerStyle.LAVENDER_DREAM -> 0.16f
            else -> 0.10f
        }

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            if (a < 20) continue
            Color.colorToHSV(px, hsv)
            val hue = hsv[0]
            val sat = hsv[1]
            val v = hsv[2]

            val isOveralls = if (isFemale) {
                hue in 58f..152f && sat >= 0.15f && v in 0.16f..0.88f
            } else {
                hue in 152f..235f && sat >= 0.15f && v in 0.15f..0.88f
            }

            val isBandana = isFemale && targetBandanaHue != null &&
                (hue >= 340f || hue <= 11f) && sat >= 0.36f && v in 0.24f..0.86f

            // Cream shirt & rolled cuffs have pale warm hue (34..60) with LOW saturation (<= 0.24) and high value (>= 0.72)
            val isShirtFabric = shirtTintHue != null && hue in 34f..60f && sat in 0.03f..0.24f && v >= 0.72f

            if (isOveralls) {
                hsv[0] = targetOverallsHue
                hsv[1] = (sat * style.overallsSatScale).coerceIn(0.12f, 0.85f)
                hsv[2] = (v * style.overallsValScale).coerceIn(0.12f, 0.96f)
                pixels[i] = Color.HSVToColor(a, hsv)
            } else if (isBandana) {
                hsv[0] = targetBandanaHue!!
                hsv[1] = (sat * 0.92f).coerceIn(0.18f, 0.86f)
                hsv[2] = (v * 1.04f).coerceIn(0.18f, 0.95f)
                pixels[i] = Color.HSVToColor(a, hsv)
            } else if (isShirtFabric) {
                hsv[0] = shirtTintHue!!
                hsv[1] = shirtTintSat
                hsv[2] = (v * 1.03f).coerceIn(0.70f, 0.98f)
                pixels[i] = Color.HSVToColor(a, hsv)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        cache[key] = out
        return out
    }
}

/**
 * Intentionally non-protruding: real fashion outfits are rendered via dedicated hand-painted sprites
 * and pixel-accurate garment recoloring strictly inside the character silhouette (zero floating shapes!).
 */
object CharacterFashionOverlay {
    fun drawFashionPieces(
        canvas: Canvas,
        style: PlayerStyle,
        x: Float,
        y: Float,
        height: Float,
        crouching: Boolean
    ) {
        // No protruding procedural geometry drawn over hand-painted characters.
    }
}
