package com.zendastudio.animalsimulator

import android.content.res.AssetManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import java.util.concurrent.ConcurrentHashMap

/**
 * 10 iconic real-world cat breeds with authentic coat tints, silhouette scale nuances,
 * country of origin, personality affinity, and painterly pose-synced markings overlay.
 */
enum class CatBreed(
    val id: String,
    val flag: String,
    val title: String,
    val origin: String,
    val description: String,
    val price: Int,
    val sizeMultiplier: Float,
    val previewHex: String,
    val defaultFur: CatFurColor,
    val preferredPersonality: CatPersonality,
    val coatMatrix: FloatArray?
) {
    VIETNAMESE_TABBY(
        id = "vietnamese_tabby",
        flag = "🇻🇳",
        title = "Mèo Mướp Việt",
        origin = "Việt Nam",
        description = "Vằn mướp truyền thống với chữ M trên trán, nhanh nhẹn, tình cảm và rất quấn chủ.",
        price = 0,
        sizeMultiplier = 1.00f,
        previewHex = "#E69546",
        defaultFur = CatFurColor.ORANGE,
        preferredPersonality = CatPersonality.AFFECTIONATE,
        coatMatrix = null
    ),
    BRITISH_SHORTHAIR(
        id = "british_shorthair",
        flag = "🇬🇧",
        title = "Anh Lông Ngắn",
        origin = "Anh Quốc",
        description = "Bộ lông xám xanh dày mượt như nhung, đôi má phúng phính và ánh mắt hổ phách hiền hòa.",
        price = 0,
        sizeMultiplier = 1.03f,
        previewHex = "#8D9FAD",
        defaultFur = CatFurColor.BRITISH_GRAY,
        preferredPersonality = CatPersonality.CALM_DREAMER,
        coatMatrix = floatArrayOf(
            0.29f, 0.39f, 0.20f, 0f, 4f,
            0.30f, 0.40f, 0.20f, 0f, 8f,
            0.33f, 0.40f, 0.21f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    JAPANESE_CALICO(
        id = "japanese_calico",
        flag = "🇯🇵",
        title = "Tam Thể Nhật",
        origin = "Nhật Bản",
        description = "Mèo Mi-ke may mắn với bộ lông trắng điểm mảng cam ấm và đen than dịu mắt.",
        price = 0,
        sizeMultiplier = 0.99f,
        previewHex = "#FFF3E0",
        defaultFur = CatFurColor.CREAM_WHITE,
        preferredPersonality = CatPersonality.PLAYFUL,
        coatMatrix = floatArrayOf(
            0.64f, 0.26f, 0.10f, 0f, 20f,
            0.56f, 0.34f, 0.10f, 0f, 18f,
            0.46f, 0.34f, 0.20f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SIAMESE_ROYAL(
        id = "siamese_royal",
        flag = "🇹🇭",
        title = "Xiêm Hoàng Gia",
        origin = "Thái Lan",
        description = "Lông kem thanh lịch điểm mặt nạ, chóp tai nâu socola cùng đôi mắt xanh sapphire rực rỡ.",
        price = 160,
        sizeMultiplier = 0.97f,
        previewHex = "#F5E6CC",
        defaultFur = CatFurColor.CREAM_WHITE,
        preferredPersonality = CatPersonality.AFFECTIONATE,
        coatMatrix = floatArrayOf(
            0.68f, 0.24f, 0.08f, 0f, 16f,
            0.58f, 0.32f, 0.10f, 0f, 12f,
            0.44f, 0.32f, 0.24f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SCOTTISH_FOLD(
        id = "scottish_fold",
        flag = "🏴󠁧󠁢󠁳󠁣󠁴󠁿",
        title = "Tai Cụp Scotland",
        origin = "Scotland",
        description = "Đôi tai cụp tròn xoe như cú mèo nhỏ, gương mặt tròn đáng yêu và tính tình cực kỳ dịu dàng.",
        price = 220,
        sizeMultiplier = 0.98f,
        previewHex = "#D8D2C9",
        defaultFur = CatFurColor.CREAM_WHITE,
        preferredPersonality = CatPersonality.CALM_DREAMER,
        coatMatrix = floatArrayOf(
            0.54f, 0.34f, 0.12f, 0f, 14f,
            0.50f, 0.36f, 0.14f, 0f, 12f,
            0.48f, 0.34f, 0.18f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    RUSSIAN_BLUE(
        id = "russian_blue",
        flag = "🇷🇺",
        title = "Nga Mắt Xanh",
        origin = "Nga",
        description = "Lông xanh bạc ánh ngọc quý phái cùng đôi mắt xanh lục bảo trong vắt đầy cuốn hút.",
        price = 240,
        sizeMultiplier = 1.00f,
        previewHex = "#7B90A6",
        defaultFur = CatFurColor.BRITISH_GRAY,
        preferredPersonality = CatPersonality.CALM_DREAMER,
        coatMatrix = floatArrayOf(
            0.26f, 0.42f, 0.32f, 0f, 0f,
            0.28f, 0.46f, 0.26f, 0f, 4f,
            0.38f, 0.44f, 0.22f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    AMERICAN_RAGDOLL(
        id = "american_ragdoll",
        flag = "🇺🇸",
        title = "Ragdoll Búp Bê",
        origin = "Hoa Kỳ",
        description = "Mềm mại như búp bê vải khi được bế, bờm cổ bông xốp trắng muốt và ánh mắt xanh biển sâu.",
        price = 260,
        sizeMultiplier = 1.06f,
        previewHex = "#EFE8DE",
        defaultFur = CatFurColor.CREAM_WHITE,
        preferredPersonality = CatPersonality.AFFECTIONATE,
        coatMatrix = floatArrayOf(
            0.66f, 0.26f, 0.08f, 0f, 20f,
            0.60f, 0.32f, 0.08f, 0f, 18f,
            0.54f, 0.32f, 0.14f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    PERSIAN_ROYAL(
        id = "persian_royal",
        flag = "🇮🇷",
        title = "Ba Tư Quý Tộc",
        origin = "Ba Tư",
        description = "Bộ lông trắng tuyết xù mịn như mây, đôi má tròn hồng hào và dáng vẻ ung dung quý phái.",
        price = 300,
        sizeMultiplier = 1.02f,
        previewHex = "#FFFFFF",
        defaultFur = CatFurColor.CREAM_WHITE,
        preferredPersonality = CatPersonality.CALM_DREAMER,
        coatMatrix = floatArrayOf(
            0.60f, 0.30f, 0.10f, 0f, 34f,
            0.56f, 0.34f, 0.10f, 0f, 34f,
            0.52f, 0.34f, 0.14f, 0f, 36f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    MAINE_COON(
        id = "maine_coon",
        flag = "🇺🇸",
        title = "Maine Coon Khổng Lồ",
        origin = "Hoa Kỳ",
        description = "Chòm lông tai linh miêu, bờm cổ dày oai vệ và thân hình lớn ấm áp như chú sư tử hiền lành.",
        price = 320,
        sizeMultiplier = 1.11f,
        previewHex = "#B88456",
        defaultFur = CatFurColor.ORANGE,
        preferredPersonality = CatPersonality.FOODIE,
        coatMatrix = floatArrayOf(
            0.84f, 0.16f, 0.00f, 0f, -8f,
            0.34f, 0.54f, 0.12f, 0f, -10f,
            0.14f, 0.24f, 0.62f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    BENGAL_LEOPARD(
        id = "bengal_leopard",
        flag = "🇮🇳",
        title = "Bengal Báo Hoa",
        origin = "Ấn Độ / Mỹ",
        description = "Lông vàng óng ánh nắng điểm hoa văn đốm báo hoang dã cùng đôi mắt lục bảo đầy năng lượng.",
        price = 360,
        sizeMultiplier = 1.04f,
        previewHex = "#F2B63D",
        defaultFur = CatFurColor.GOLDEN_SUN,
        preferredPersonality = CatPersonality.PLAYFUL,
        coatMatrix = floatArrayOf(
            0.94f, 0.06f, 0.00f, 0f, 4f,
            0.44f, 0.56f, 0.00f, 0f, -2f,
            0.00f, 0.18f, 0.82f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f
        )
    );

    val breedColorFilter: ColorMatrixColorFilter? by lazy {
        coatMatrix?.let { ColorMatrixColorFilter(ColorMatrix(it)) }
    }

    val isStarter: Boolean get() = price == 0

    companion object {
        fun fromId(id: String?): CatBreed = entries.find { it.id == id } ?: VIETNAMESE_TABBY

        val rareWildBreeds: List<CatBreed> = entries.filter { !it.isStarter }
    }
}

/**
 * Full 35-frame synchronized activity pack for a SINGLE CatBreed (each breed has its own
 * dedicated rendered PNG folder in `assets/cats/<breed.id>/` — zero cross-breed sharing!).
 */
class CatBreedActivityPack(
    val sit: Array<Bitmap>,
    val walkLeft: Array<Bitmap>,
    val walkRight: Array<Bitmap>,
    val sleep: Array<Bitmap>,
    val relax: Array<Bitmap>,
    val eat: Array<Bitmap>,
    val play: Array<Bitmap>,
    val pounce: Array<Bitmap>,
    val scratch: Array<Bitmap>,
    val watch: Array<Bitmap>,
    val bath: Array<Bitmap>,
    val groom: Bitmap,
    val pet: Array<Bitmap>
)

/**
 * Dedicated per-breed sprite pack resolver & cache for all 10 world cat breeds across ALL 10 activities!
 * Every single breed loads its own dedicated PNGs from `assets/cats/<breed.id>/`, guaranteeing
 * 100% consistent fur, markings, ears, paws & silhouette across sitting, walking, sleeping,
 * relaxing, eating, playing, bathing, grooming, and petting!
 */
object CatBreedSprites {
    private val packCache = ConcurrentHashMap<String, CatBreedActivityPack>()
    private val portraitCache = ConcurrentHashMap<String, Bitmap>()

    private fun decodeAsset(assets: AssetManager, path: String): Bitmap {
        return assets.open(path).use { stream ->
            BitmapFactory.decodeStream(
                stream,
                null,
                BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )!!
        }
    }

    fun getPack(assets: AssetManager, breed: CatBreed): CatBreedActivityPack {
        packCache[breed.id]?.let { return it }
        val base = "cats/${breed.id}"
        val pack = CatBreedActivityPack(
            sit = arrayOf(decodeAsset(assets, "$base/sit_1.png"), decodeAsset(assets, "$base/sit_2.png")),
            walkLeft = Array(8) { i -> decodeAsset(assets, "$base/walk_l_${i + 1}.png") },
            walkRight = Array(8) { i -> decodeAsset(assets, "$base/walk_r_${i + 1}.png") },
            sleep = arrayOf(decodeAsset(assets, "$base/sleep_1.png"), decodeAsset(assets, "$base/sleep_2.png")),
            relax = arrayOf(decodeAsset(assets, "$base/relax_1.png"), decodeAsset(assets, "$base/relax_2.png")),
            eat = Array(4) { i -> decodeAsset(assets, "$base/eat_${i + 1}.png") },
            play = Array(4) { i -> decodeAsset(assets, "$base/play_${i + 1}.png") },
            pounce = Array(4) { i -> decodeAsset(assets, "$base/pounce_${i + 1}.png") },
            scratch = arrayOf(decodeAsset(assets, "$base/scratch_1.png"), decodeAsset(assets, "$base/scratch_2.png")),
            watch = arrayOf(decodeAsset(assets, "$base/watch_1.png"), decodeAsset(assets, "$base/watch_2.png")),
            bath = arrayOf(decodeAsset(assets, "$base/bath_1.png"), decodeAsset(assets, "$base/bath_2.png")),
            groom = decodeAsset(assets, "$base/groom.png"),
            pet = arrayOf(decodeAsset(assets, "$base/pet_1.png"), decodeAsset(assets, "$base/pet_2.png"))
        )
        packCache[breed.id] = pack
        return pack
    }

    fun getPortraitBitmap(assets: AssetManager, breed: CatBreed): Bitmap {
        portraitCache[breed.id]?.let { if (!it.isRecycled) return it }
        packCache[breed.id]?.let { return it.sit[0] }
        val bmp = decodeAsset(assets, "cats/${breed.id}/sit_1.png")
        portraitCache[breed.id] = bmp
        return bmp
    }

    fun drawableFor(breed: CatBreed): Int = when (breed) {
        CatBreed.VIETNAMESE_TABBY -> R.drawable.cat_sits_still
        CatBreed.BRITISH_SHORTHAIR -> R.drawable.cat_breed_british
        CatBreed.JAPANESE_CALICO -> R.drawable.cat_breed_calico
        CatBreed.SIAMESE_ROYAL -> R.drawable.cat_breed_siamese
        CatBreed.SCOTTISH_FOLD -> R.drawable.cat_breed_scottish
        CatBreed.RUSSIAN_BLUE -> R.drawable.cat_breed_russian
        CatBreed.AMERICAN_RAGDOLL -> R.drawable.cat_breed_ragdoll
        CatBreed.PERSIAN_ROYAL -> R.drawable.cat_breed_persian
        CatBreed.MAINE_COON -> R.drawable.cat_breed_mainecoon
        CatBreed.BENGAL_LEOPARD -> R.drawable.cat_breed_bengal
    }

    fun hasDedicatedArt(breed: CatBreed): Boolean = true

    fun getBitmap(resources: Resources, breed: CatBreed, maxDim: Int = 384): Bitmap =
        getPortraitBitmap(resources.assets, breed)
}

/**
 * Clean pose-synced color resolver, natural blink eyelids, and warm rosy blush.
 * Dedicated breed sprites render in full authentic artwork fidelity with zero crude geometric blobs!
 */
object CatBreedRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * Resolves the effective ColorMatrixColorFilter for a cat:
     * - When drawing a dedicated breed portrait sprite on its default fur, returns null so the
     *   authentic hand-drawn coat, eyes & markings shine at 100% original color!
     * - When drawing shared action frames (walking/eating/grooming/petting), applies the breed's
     *   exact coat tint (or custom dyed fur color) so the cat never shifts look mid-animation!
     */
    fun resolveColorFilter(
        breed: CatBreed,
        furColor: CatFurColor,
        isDedicatedBreedSprite: Boolean = false
    ): ColorMatrixColorFilter? {
        val isCustomDyed = furColor != breed.defaultFur && furColor != CatFurColor.ORANGE
        if (isDedicatedBreedSprite) {
            return if (isCustomDyed) furColor.colorFilter else null
        }
        return if (isCustomDyed) {
            furColor.colorFilter
        } else {
            breed.breedColorFilter ?: furColor.colorFilter
        }
    }

    fun drawBreedOverlay(
        canvas: Canvas,
        bounds: RectF,
        breed: CatBreed,
        state: CatState,
        facingLeft: Boolean,
        blinking: Boolean = false,
        happyBlush: Boolean = false,
        visualPose: CatVisualPose? = null
    ) {
        val pose = CatPoseAnchorRegistry.resolveVisualPose(state, facingLeft, visualPose)
        val rig = CatPoseAnchorRegistry.getRig(pose)
        val eyeAnchor = rig.eyes
        val w = bounds.width()
        val h = bounds.height()
        val s = w / 205f
        val ex = bounds.left + eyeAnchor.x * w
        val ey = bounds.top + eyeAnchor.y * h
        val isSide = eyeAnchor.viewMode == AnchorViewMode.SIDE_LEFT || eyeAnchor.viewMode == AnchorViewMode.SIDE_RIGHT

        canvas.save()
        canvas.translate(ex, ey)
        canvas.rotate(eyeAnchor.angleDeg)

        // Periodic natural blink eyelid arcs aligned to exact eye anchor
        if (blinking && (pose == CatVisualPose.SIT || pose == CatVisualPose.WALK_LEFT || pose == CatVisualPose.WALK_RIGHT)) {
            stroke.color = 0xCC4A2B18.toInt()
            stroke.strokeWidth = (2.4f * s).coerceAtLeast(1.1f)
            if (isSide) {
                canvas.drawArc(-6.5f * s, -2f * s, 6.5f * s, 5f * s, 10f, 160f, false, stroke)
            } else {
                canvas.drawArc(-25f * s, -2f * s, -13f * s, 5f * s, 10f, 160f, false, stroke)
                canvas.drawArc(13f * s, -2f * s, 25f * s, 5f * s, 10f, 160f, false, stroke)
            }
        }

        // Soft pastel rosy blush when petted / relaxing / purring
        if (happyBlush && pose != CatVisualPose.SLEEP && pose != CatVisualPose.BATH) {
            fill.color = 0x52FF80AB
            if (isSide) {
                canvas.drawOval(-4f * s, 6f * s, 8f * s, 13f * s, fill)
            } else {
                canvas.drawOval(-29f * s, 6f * s, -17f * s, 13f * s, fill)
                canvas.drawOval(17f * s, 6f * s, 29f * s, 13f * s, fill)
            }
        }
        canvas.restore()
    }
}
