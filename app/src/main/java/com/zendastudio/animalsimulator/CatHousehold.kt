package com.zendastudio.animalsimulator

import kotlin.random.Random

enum class CatPersonality(
    val id: String,
    val icon: String,
    val title: String,
    val description: String,
    val playBonus: Int,
    val napBonus: Int,
    val loungeBonus: Int
) {
    AFFECTIONATE(
        "affectionate",
        "💕",
        "Quấn Chủ",
        "Rất thích được bế ẵm, xoa đầu và hay chạy ra đón bạn về nhà.",
        playBonus = 4,
        napBonus = 2,
        loungeBonus = 12
    ),
    PLAYFUL(
        "playful",
        "🧶",
        "Tinh Nghịch",
        "Tràn đầy năng lượng, mê rượt bóng len và chạy tung tăng ngoài công viên.",
        playBonus = 18,
        napBonus = -4,
        loungeBonus = 0
    ),
    FOODIE(
        "foodie",
        "🍲",
        "Ham Ăn Đáng Yêu",
        "Đánh hơi bát đồ ăn thơm cực nhạy, ăn ngon miệng và mũm mĩm.",
        playBonus = 2,
        napBonus = 8,
        loungeBonus = 8
    ),
    CALM_DREAMER(
        "calm_dreamer",
        "☁️",
        "Mơ Màng Điềm Tĩnh",
        "Thích nằm phơi nắng bên cửa sổ và cuộn tròn ngủ cạnh bạn mèo khác.",
        playBonus = -4,
        napBonus = 16,
        loungeBonus = 14
    );

    companion object {
        fun fromId(id: String?): CatPersonality = entries.find { it.id == id } ?: AFFECTIONATE
    }
}

enum class CatMoment(
    val id: String,
    val icon: String,
    val title: String,
    val caption: String
) {
    FIRST_DAY_HOME("first_day_home", "🍼", "Ngày Đầu Về Nhà", "Bé mèo con bé xíu lần đầu bước chân vào tổ ấm."),
    WARM_MILK_MEAL("warm_milk_meal", "🥣", "Bữa Sữa Ấm Đầu Tiên", "Cái bụng tròn xoe sau bữa ăn tự tay chủ nấu."),
    SQUEAKY_CLEAN("squeaky_clean", "🛁", "Tắm Thơm Bông Xốp", "Hoàn thành đủ 4 bước tắm sấy, lông thơm phức!"),
    PURR_THERAPY("purr_therapy", "💕", "Tiếng Rừ Rừ Hạnh Phúc", "Lim dim đôi mắt khi được bạn gãi cằm vuốt ve."),
    SUNBEAM_NAP("sunbeam_nap", "☀️", "Ngủ Quên Trong Vệt Nắng", "Nằm sưởi nắng ấm áp trên sàn nhà yên bình."),
    PARK_FIRST_STROLL("park_first_stroll", "🌳", "Lần Đầu Đi Công Viên", "Hít hà mùi cỏ mới và ngắm bướm bay ngoài trời."),
    NEW_KITTEN_RESCUED("new_kitten_rescued", "🐾", "Đón Bạn Mèo Lạc Về Nhà", "Kiên nhẫn đút ăn làm quen và có thêm thành viên mới!"),
    CUDDLE_PUDDLE("cuddle_puddle", "💤", "Đàn Mèo Ngủ Cuộn Tròn", "Các bé mèo rúc vào nhau ngủ ngon lành."),
    GROOM_BUDDIES("groom_buddies", "🫧", "Anh Chị Em Liếm Lông", "Mèo lớn dịu dàng chải chuốt cho mèo em."),
    GROWN_TO_TEEN("grown_to_teen", "🧶", "Lớn Thành Mèo Nhỡ!", "Chân dài hơn, chạy nhảy tinh nghịch khắp các phòng."),
    GROWN_TO_ADULT("grown_to_adult", "👑", "Trưởng Thành Rực Rỡ!", "Từ chú mèo sữa ngày nào nay đã lớn khôn chững chạc.");

    companion object {
        fun fromId(id: String?): CatMoment? = entries.find { it.id == id }
    }
}

enum class SocialAction {
    NONE,
    CUDDLE_NAP,
    GROOM_FRIEND,
    PLAY_TOGETHER
}

class CatProfile(
    var id: Long,
    var name: String,
    var adoptedAtMs: Long,
    var carePoints: Int = 0,
    var personality: CatPersonality = CatPersonality.AFFECTIONATE,
    var favoriteMeal: FarmMeal = FarmMeal.WARM_KITTEN_MILK,
    var furColor: CatFurColor = CatFurColor.ORANGE,
    var breed: CatBreed = CatBreed.VIETNAMESE_TABBY,
    var equippedHat: CatOutfit? = null,
    var equippedGlasses: CatOutfit? = null,
    var equippedNeck: CatOutfit? = CatOutfit.RED_BOW,
    var equippedBack: CatOutfit? = null,
    var room: RoomType = RoomType.LIVING_ROOM,
    var u: Float = 0.50f,
    var v: Float = 0.62f,
    var facingLeft: Boolean = false,
    var dirtiness: Int = 18,
    var health: Int = 96,
    var hunger: Int = 25,
    var happiness: Int = 92,
    var energy: Int = 90
) {
    // Runtime-only animation & AI fields
    var state: CatState = CatState.IDLE
    internal val route: ArrayDeque<RoomNavigation.Point> = ArrayDeque()
    var plannedTargetRoom: RoomType? = null
    var plannedDoorArrivalX: Float = 0.5f
    var plannedDoorArrivalY: Float = 0.6f
    var plannedItem: PlacedItem? = null
    var activeActionState: CatState? = null
    var activeInteractingItem: PlacedItem? = null
    var actionElapsedSec: Float = 0f
    var actionDurationSec: Float = 3f
    var decisionDelaySec: Float = 3.5f
    var nextMealTimeSec: Float = 0f
    var nextSleepTimeSec: Float = 0f
    var walkCycleDist: Float = 0f
    internal var message: CatRoutine.Message = CatRoutine.Message.CALM
    var messageSeconds: Float = 0f
    internal val bathRoutine: BathRoutine = BathRoutine()
    var bathingActive: Boolean = false
    var bathFinishedUntilSec: Float = 0f
    var socialAction: SocialAction = SocialAction.NONE
    var socialPartnerId: Long = -1L
    var headScreenX: Float = 0f
    var headScreenY: Float = 0f

    fun ageDays(nowMs: Long = System.currentTimeMillis()): Int =
        CatGrowth.ageInDays(adoptedAtMs, nowMs, carePoints)

    fun lifeStage(nowMs: Long = System.currentTimeMillis()): CatLifeStage =
        CatGrowth.stageFor(adoptedAtMs, nowMs, carePoints)

    fun addCareGrowth(points: Int, nowMs: Long = System.currentTimeMillis()): CatLifeStage? {
        if (points <= 0) return null
        val before = lifeStage(nowMs)
        carePoints += points
        val after = lifeStage(nowMs)
        return if (after != before) after else null
    }
}

data class StrayKittenState(
    val seedIndex: Int,
    val suggestedName: String,
    val furColor: CatFurColor,
    val personality: CatPersonality,
    val favoriteMeal: FarmMeal,
    var trust: Int = 0,
    var lastPettedAtMs: Long = 0L,
    val breed: CatBreed = CatBreed.VIETNAMESE_TABBY,
    var lastFedAtMs: Long = 0L
) {
    val isReadyToAdopt: Boolean get() = trust >= 100

    fun petRemainingSeconds(nowMs: Long): Long =
        if (lastPettedAtMs <= 0L) 0L
        else ((PET_COOLDOWN_MS - (nowMs - lastPettedAtMs)).coerceAtLeast(0L) + 999L) / 1000L

    fun feedRemainingSeconds(nowMs: Long): Long =
        if (lastFedAtMs <= 0L) 0L
        else ((FEED_COOLDOWN_MS - (nowMs - lastFedAtMs)).coerceAtLeast(0L) + 999L) / 1000L

    fun canFeed(nowMs: Long): Boolean = feedRemainingSeconds(nowMs) == 0L

    fun previewMealTrustGain(meal: FarmMeal): Int = when {
        meal == favoriteMeal -> TRUST_FAVORITE_MEAL
        CatGrowth.isKittenSoftMeal(meal) -> TRUST_SOFT_MEAL
        else -> TRUST_REGULAR_MEAL
    }

    fun feedMeal(meal: FarmMeal, nowMs: Long = System.currentTimeMillis()): Int {
        if (!canFeed(nowMs)) return 0
        lastFedAtMs = nowMs
        val gain = previewMealTrustGain(meal)
        trust = (trust + gain).coerceAtMost(100)
        return gain
    }

    /** Daily Rewarded Ad bonus warm milk (1/day): gentle +14% trust without breaking 2-3 day pacing. */
    fun feedAdBonusMilk(): Int {
        val gain = TRUST_AD_MILK
        trust = (trust + gain).coerceAtMost(100)
        return gain
    }

    fun gentlePet(nowMs: Long): Int {
        if (lastPettedAtMs > 0L && nowMs - lastPettedAtMs < PET_COOLDOWN_MS) return 0
        lastPettedAtMs = nowMs
        val gain = TRUST_GENTLE_PET
        trust = (trust + gain).coerceAtMost(100)
        return gain
    }

    companion object {
        // 4-hour real-time cooldowns for both petting & feeding -> ~2-3 cozy days to reach 100% trust!
        const val PET_COOLDOWN_MS = 4L * 60L * 60L * 1000L
        const val FEED_COOLDOWN_MS = 4L * 60L * 60L * 1000L

        const val TRUST_GENTLE_PET = 8
        const val TRUST_REGULAR_MEAL = 10
        const val TRUST_SOFT_MEAL = 13
        const val TRUST_FAVORITE_MEAL = 16
        const val TRUST_AD_MILK = 14

        private data class StrayTemplate(
            val name: String,
            val breed: CatBreed,
            val fur: CatFurColor,
            val personality: CatPersonality
        )

        private val strayTemplates = listOf(
            StrayTemplate("Mochi Xiêm", CatBreed.SIAMESE_ROYAL, CatFurColor.CREAM_WHITE, CatPersonality.AFFECTIONATE),
            StrayTemplate("Cụp Bông", CatBreed.SCOTTISH_FOLD, CatFurColor.CREAM_WHITE, CatPersonality.CALM_DREAMER),
            StrayTemplate("Mi-ke May Mắn", CatBreed.JAPANESE_CALICO, CatFurColor.CREAM_WHITE, CatPersonality.PLAYFUL),
            StrayTemplate("Búp Bê Ragdoll", CatBreed.AMERICAN_RAGDOLL, CatFurColor.CREAM_WHITE, CatPersonality.AFFECTIONATE),
            StrayTemplate("Báo Nhỏ Bengal", CatBreed.BENGAL_LEOPARD, CatFurColor.GOLDEN_SUN, CatPersonality.PLAYFUL),
            StrayTemplate("Ngọc Nga", CatBreed.RUSSIAN_BLUE, CatFurColor.BRITISH_GRAY, CatPersonality.CALM_DREAMER),
            StrayTemplate("Tuyết Ba Tư", CatBreed.PERSIAN_ROYAL, CatFurColor.CREAM_WHITE, CatPersonality.CALM_DREAMER),
            StrayTemplate("Sư Tử Maine", CatBreed.MAINE_COON, CatFurColor.ORANGE, CatPersonality.FOODIE)
        )

        fun createNext(seedIndex: Int, ownedColors: Set<CatFurColor> = emptySet()): StrayKittenState {
            val preferred = strayTemplates.withIndex().firstOrNull { (_, tpl) -> tpl.fur !in ownedColors }
            val chosenIdx = preferred?.index ?: (seedIndex.coerceAtLeast(0) % strayTemplates.size)
            val tpl = strayTemplates[(chosenIdx + seedIndex.coerceAtLeast(0)) % strayTemplates.size]
            val favMeals = listOf(
                FarmMeal.WARM_KITTEN_MILK,
                FarmMeal.CORN_PORRIDGE,
                FarmMeal.SHRIMP_NOODLES,
                FarmMeal.PUMPKIN_SOUP,
                FarmMeal.SALMON_FEAST
            )
            val fav = favMeals[seedIndex.coerceAtLeast(0) % favMeals.size]
            return StrayKittenState(
                seedIndex = seedIndex,
                suggestedName = tpl.name,
                furColor = tpl.fur,
                personality = tpl.personality,
                favoriteMeal = fav,
                trust = 0,
                breed = tpl.breed
            )
        }
    }
}

data class LitterBoxState(
    var wasteLevel: Int = 0 // 0..100
) {
    val needsScooping: Boolean get() = wasteLevel >= 40
    val isFull: Boolean get() = wasteLevel >= 80

    fun recordMealDigested() {
        wasteLevel = (wasteLevel + 24).coerceAtMost(100)
    }

    fun scoopClean(): Boolean {
        if (wasteLevel <= 0) return false
        wasteLevel = 0
        return true
    }
}

object OfflineCatDiary {
    data class AwaySummary(
        val awayMinutes: Long,
        val notes: List<String>,
        val unlockedCuddleMoment: Boolean
    )

    /**
     * Applies gentle, non-punishing offline stat changes and returns a cozy story of what the cats did.
     */
    fun applyOfflineReturn(
        cats: List<CatProfile>,
        lastSeenMs: Long,
        nowMs: Long,
        hourOfDay: Int,
        random: Random = Random.Default
    ): AwaySummary? {
        if (lastSeenMs <= 0L || cats.isEmpty()) return null
        val awayMinutes = ((nowMs - lastSeenMs) / 60_000L).coerceAtLeast(0L)
        if (awayMinutes < 25L) return null

        val hoursFactor = (awayMinutes / 60f).coerceAtMost(8f)
        val hasFriends = cats.size >= 2
        for (cat in cats) {
            cat.hunger = (cat.hunger + (hoursFactor * 7f).toInt()).coerceAtMost(80)
            cat.dirtiness = (cat.dirtiness + (hoursFactor * 3f).toInt()).coerceAtMost(68)
            cat.energy = (cat.energy + (hoursFactor * 10f).toInt()).coerceAtMost(100)
            val happyDrop = if (hasFriends) (hoursFactor * 2f).toInt() else (hoursFactor * 4f).toInt()
            cat.happiness = (cat.happiness - happyDrop).coerceAtLeast(52)
        }

        val period = CatRoutine.periodAt(hourOfDay)
        val notes = mutableListOf<String>()
        val first = cats[0]
        notes.add(
            when (period) {
                CatRoutine.Period.DAWN -> "🌅 Sáng sớm nay, ${first.name} đã ngồi cạnh cửa vươn vai chờ bạn thức dậy."
                CatRoutine.Period.DAY -> "☀️ Lúc trưa nắng ấm, ${first.name} nằm lăn dài sưởi nắng ngay giữa sàn nhà."
                CatRoutine.Period.DUSK -> "🌇 Chiều hoàng hôn, ${first.name} cứ ngó ra phía cửa ngóng tiếng bước chân bạn về."
                CatRoutine.Period.NIGHT -> "🌙 Đêm yên tĩnh, ${first.name} cuộn tròn như chiếc bánh sừng bò ngủ ngon lành."
            }
        )

        var cuddle = false
        if (cats.size >= 2) {
            val second = cats[1]
            if (random.nextBoolean()) {
                cuddle = true
                notes.add("💤 ${first.name} và ${second.name} đã rúc vào nhau ngủ chung một ổ thật ấm áp!")
            } else {
                notes.add("🐾 ${second.name} rủ ${first.name} chạy đuổi nhau quanh phòng khách suốt buổi.")
            }
        } else {
            val stage = first.lifeStage(nowMs)
            if (stage == CatLifeStage.BABY_KITTEN) {
                notes.add("🍼 Bé mèo con ${first.name} (${first.ageDays(nowMs)} ngày tuổi) vừa ngủ dậy đã kêu meo meo đòi bạn bế!")
            } else {
                notes.add("🧶 ${first.name} ôm cuộn len lăn qua lăn lại rồi tự liếm bộ lông bóng mượt.")
            }
        }

        return AwaySummary(awayMinutes, notes, cuddle)
    }
}
