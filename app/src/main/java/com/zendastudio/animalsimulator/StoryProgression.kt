package com.zendastudio.animalsimulator

import kotlin.random.Random

data class VillageOrder(
    val id: Int,
    val npcIcon: String,
    val npcName: String,
    val note: String,
    val crops: Map<FarmCrop, Int> = emptyMap(),
    val fish: Map<PondFish, Int> = emptyMap(),
    val meals: Map<FarmMeal, Int> = emptyMap(),
    val rewardGold: Int,
    val rewardXp: Int
) {
    val isRareOrder: Boolean
        get() = crops.keys.any { it.isRare } ||
            fish.keys.any { it == PondFish.GOLDEN_KOI } ||
            meals.keys.any { it == FarmMeal.BERRY_CATNIP_CAKE }

    fun canFulfill(farm: FarmState): Boolean =
        crops.all { (c, n) -> (farm.produce[c] ?: 0) >= n } &&
            fish.all { (f, n) -> (farm.fish[f] ?: 0) >= n } &&
            meals.all { (m, n) -> (farm.meals[m] ?: 0) >= n }

    fun summaryRequirements(farm: FarmState): String {
        val parts = mutableListOf<String>()
        crops.forEach { (c, n) -> parts.add("${c.icon} ${farm.produce[c] ?: 0}/$n ${c.title}") }
        fish.forEach { (f, n) -> parts.add("${f.icon} ${farm.fish[f] ?: 0}/$n ${f.title}") }
        meals.forEach { (m, n) -> parts.add("${m.icon} ${farm.meals[m] ?: 0}/$n ${m.title}") }
        return parts.joinToString("  •  ")
    }
}

data class OrderDeliveryResult(
    val order: VillageOrder,
    val goldEarned: Int,
    val xpEarned: Int,
    val levelsGained: Int
)

data class QuestGoalProgress(
    val icon: String,
    val description: String,
    val current: Int,
    val target: Int
) {
    val completed: Boolean get() = current >= target
}

data class ChapterRewardClaim(
    val chapterNumber: Int,
    val chapterTitle: String,
    val goldEarned: Int,
    val xpEarned: Int,
    val levelsGained: Int,
    val unlockedRoom: RoomType? = null,
    val bonusItems: Map<GameItemType, Int> = emptyMap(),
    val unlockedCosmetics: List<String> = emptyList(),
    val summaryText: String
)

data class StoryChapterDef(
    val number: Int,
    val icon: String,
    val title: String,
    val narrator: String,
    val storyText: String,
    val rewardGold: Int,
    val rewardXp: Int,
    val unlockRoom: RoomType? = null,
    val bonusItems: Map<GameItemType, Int> = emptyMap(),
    val unlockCosmetics: List<String> = emptyList(),
    val rewardLabel: String,
    val evaluateGoals: (FarmState, List<PlacedItem>) -> List<QuestGoalProgress>
)

object StoryProgression {

    private data class NpcVillager(val icon: String, val name: String, val quotes: List<String>)

    private val villagers = listOf(
        NpcVillager("🐻", "Bác Gấu Đầu Bếp", listOf(
            "Quán súp đầu làng đang cần nguyên liệu tươi trong ngày!",
            "Nông sản vườn cháu lúc nào cũng thơm ngon nhất vùng!"
        )),
        NpcVillager("🐰", "Cô Thỏ Tiệm Bánh", listOf(
            "Tiệm bánh mùa thu đang thiếu chút nông sản ngọt lành!",
            "Giúp cô chuẩn bị mẻ bánh mới cho lũ trẻ trong làng nhé!"
        )),
        NpcVillager("🦉", "Ông Cú Thông Thái", listOf(
            "Trà chiều nay mà có thêm món ngon từ trang trại thì tuyệt!",
            "Ông đang nghiên cứu công thức bổ dưỡng cho các bé mèo."
        )),
        NpcVillager("🐿️", "Bé Sóc Nhỏ", listOf(
            "Kho dự trữ trên cây sồi cần thêm lương thực tươi ngon!",
            "Anh chị ơi, đổi nông sản lấy đồng vàng lấp lánh nè!"
        )),
        NpcVillager("🐱", "Bà Mèo Tam Thể", listOf(
            "Mấy đứa cháu mèo nhà bà mê món ăn bếp cháu nấu lắm!",
            "Hôm nay ao làng nhiều cá tươi, nhớ ghé câu thử nhé!"
        ))
    )

    val chapters: List<StoryChapterDef> = listOf(
        StoryChapterDef(
            number = 1,
            icon = "🏡",
            title = "Chương 1: Khởi Đầu Ấm Áp",
            narrator = "🐻 Bác Gấu Trưởng Làng",
            storyText = "Chào mừng bạn và bé mèo đến với Làng Mèo! Khu vườn nhỏ sau nhà đã ngủ yên từ lâu — hãy múc nước giếng tưới cây, thu hoạch mùa vụ đầu tiên và nhóm lửa Nhà Bếp nhé.",
            rewardGold = 90,
            rewardXp = 50,
            unlockRoom = RoomType.DINING_ROOM,
            rewardLabel = "+90 🪙  •  +50 XP  •  Mở khóa Phòng Ăn 🍽️",
            evaluateGoals = { farm, _ ->
                listOf(
                    QuestGoalProgress("🌾", "Thu hoạch 2 vụ cây tại nông trại", farm.totalHarvested.coerceAtMost(2), 2),
                    QuestGoalProgress("💧", "Múc nước giếng & tưới 1 luống cây", farm.totalWatered.coerceAtMost(1), 1),
                    QuestGoalProgress("🍲", "Nấu 1 món ăn tại Nhà Bếp", farm.totalCooked.coerceAtMost(1), 1)
                )
            }
        ),
        StoryChapterDef(
            number = 2,
            icon = "🍽️",
            title = "Chương 2: Hương Thơm Phòng Ăn",
            narrator = "🐰 Cô Thỏ Tiệm Bánh",
            storyText = "Phòng Ăn mới đã mở cửa! Hàng xóm quanh làng bắt đầu ghé bảng đen trước bếp để gửi đơn đặt hàng. Hãy chăm sóc vườn tược, dọn bữa cho mèo cưng và giao những chuyến hàng đầu tiên!",
            rewardGold = 140,
            rewardXp = 85,
            bonusItems = mapOf(GameItemType.FRIDGE_CREAM to 1),
            rewardLabel = "+140 🪙  •  +85 XP  •  Tặng Tủ Lạnh Kem 🧊",
            evaluateGoals = { farm, _ ->
                val visitedDining = if (RoomType.DINING_ROOM in farm.visitedRooms) 1 else 0
                listOf(
                    QuestGoalProgress("🚪", "Bước vào khám phá Phòng Ăn mới", visitedDining, 1),
                    QuestGoalProgress("🌾", "Thu hoạch tổng cộng 5 vụ cây", farm.totalHarvested.coerceAtMost(5), 5),
                    QuestGoalProgress("🥣", "Đổ thức ăn vào bát cho mèo 3 lần", farm.totalMealsFed.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành 3 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(3), 3)
                )
            }
        ),
        StoryChapterDef(
            number = 3,
            icon = "🎣",
            title = "Chương 3: Bí Mật Bên Ao Cá",
            narrator = "🦉 Ông Cú Thông Thái",
            storyText = "Phía sau hàng rào vườn có lối mòn dẫn ra cầu gỗ bên Ao Cá xanh ngắt! Thử thách khó hơn rồi đây: hãy câu cá tươi, gieo trồng giống cây cấp cao và chế biến tiệc hải sản!",
            rewardGold = 200,
            rewardXp = 130,
            unlockRoom = RoomType.SUN_ROOM,
            rewardLabel = "+200 🪙  •  +130 XP  •  Mở khóa Phòng Sân Nắng 🌿",
            evaluateGoals = { farm, _ ->
                val midCrops = (farm.harvestedByCrop[FarmCrop.TOMATO] ?: 0) +
                    (farm.harvestedByCrop[FarmCrop.SWEET_POTATO] ?: 0)
                listOf(
                    QuestGoalProgress("🐟", "Câu được 6 chú cá/tôm ở Ao Cá", farm.totalFishCaught.coerceAtMost(6), 6),
                    QuestGoalProgress("🍅", "Thu hoạch 6 Cà chua hoặc Khoai lang", midCrops.coerceAtMost(6), 6),
                    QuestGoalProgress("🍣", "Nấu 3 món Hải sản tại Nhà Bếp", farm.seafoodCooked.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 6 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(6), 6)
                )
            }
        ),
        StoryChapterDef(
            number = 4,
            icon = "🌿",
            title = "Chương 4: Thiên Đường Ánh Nắng",
            narrator = "🐱 Bà Mèo Tam Thể",
            storyText = "Phòng Sân Nắng ngập tràn ánh ban mai đã mở! Hãy trang trí không gian nghỉ dưỡng thật ấm cúng, chăm sóc mèo cưng chu đáo và mở rộng uy tín nông trại khắp làng.",
            rewardGold = 280,
            rewardXp = 180,
            bonusItems = mapOf(GameItemType.FISH_AQUARIUM to 1),
            unlockCosmetics = listOf(CatOutfit.ANGEL_WINGS.id),
            rewardLabel = "+280 🪙  •  +180 XP  •  Bể Cá Cảnh 🐠 & Cánh Thiên Thần 🪽",
            evaluateGoals = { farm, placed ->
                val sunItems = placed.count { it.room == RoomType.SUN_ROOM }
                listOf(
                    QuestGoalProgress("🪑", "Đặt ít nhất 4 món nội thất ở Sân Nắng", sunItems.coerceAtMost(4), 4),
                    QuestGoalProgress("🧶", "Chăm sóc/chơi đùa/tắm rửa cho mèo 8 lần", farm.totalCatCareActions.coerceAtMost(8), 8),
                    QuestGoalProgress("🍲", "Nấu tổng cộng 8 món ăn tại Nhà Bếp", farm.totalCooked.coerceAtMost(8), 8),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 12 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(12), 12)
                )
            }
        ),
        StoryChapterDef(
            number = 5,
            icon = "👑",
            title = "Chương 5: Huyền Thoại Biệt Thự Mèo",
            narrator = "🐻 Bác Gấu Trưởng Làng",
            storyText = "Lễ Hội Mùa Thu của Làng Mèo đã tới! Đây là thử thách đỉnh cao dành cho chủ trang trại thực thụ: đạt Cấp 6, ươm trồng giống quý hiếm và chinh phục 20 đơn hàng làng!",
            rewardGold = 420,
            rewardXp = 260,
            unlockCosmetics = listOf(CatFurColor.LAVENDER_PURPLE.id, CatOutfit.HERO_CAPE.id),
            rewardLabel = "+420 🪙  •  +260 XP  •  Lông Tím 💜 & Áo Choàng Anh Hùng 🦸",
            evaluateGoals = { farm, _ ->
                val rareCrops = (farm.harvestedByCrop[FarmCrop.STRAWBERRY] ?: 0) +
                    (farm.harvestedByCrop[FarmCrop.ROYAL_CATNIP] ?: 0)
                listOf(
                    QuestGoalProgress("⭐", "Đạt Cấp độ Gắn kết Lv.6", farm.level.coerceAtMost(6), 6),
                    QuestGoalProgress("🍓", "Thu hoạch 8 Dâu tây hoặc Bạc hà hoàng gia", rareCrops.coerceAtMost(8), 8),
                    QuestGoalProgress("🐟", "Câu tổng cộng 15 chú cá/tôm ở Ao Cá", farm.totalFishCaught.coerceAtMost(15), 15),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 20 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(20), 20)
                )
            }
        )
    )

    fun currentChapter(farm: FarmState): StoryChapterDef? =
        chapters.getOrNull(farm.currentChapterIndex)

    fun canClaimCurrentChapter(farm: FarmState, placedItems: List<PlacedItem>): Boolean {
        val chapter = currentChapter(farm) ?: return false
        return chapter.evaluateGoals(farm, placedItems).all { it.completed }
    }

    fun claimCurrentChapter(farm: FarmState, placedItems: List<PlacedItem>): ChapterRewardClaim? {
        val chapter = currentChapter(farm) ?: return null
        if (!canClaimCurrentChapter(farm, placedItems)) return null
        chapter.unlockRoom?.let { farm.unlockedRooms.add(it) }
        val levelsGained = farm.addXp(chapter.rewardXp)
        farm.currentChapterIndex += 1
        return ChapterRewardClaim(
            chapterNumber = chapter.number,
            chapterTitle = chapter.title,
            goldEarned = chapter.rewardGold,
            xpEarned = chapter.rewardXp,
            levelsGained = levelsGained,
            unlockedRoom = chapter.unlockRoom,
            bonusItems = chapter.bonusItems,
            unlockedCosmetics = chapter.unlockCosmetics,
            summaryText = chapter.rewardLabel
        )
    }

    fun canClaimPrestigeChest(farm: FarmState): Boolean {
        if (farm.currentChapterIndex < chapters.size) return false
        val milestoneTarget = nextPrestigeTarget(farm)
        return farm.ordersCompleted >= milestoneTarget
    }

    fun nextPrestigeTarget(farm: FarmState): Int {
        val base = maxOf(20, farm.prestigeClaimedAtOrders)
        val tier = ((base - 20) / 6).coerceAtLeast(0)
        val step = (6 + tier * 2).coerceAtMost(14)
        return base + step
    }

    fun claimPrestigeChest(farm: FarmState): ChapterRewardClaim? {
        if (!canClaimPrestigeChest(farm)) return null
        val target = nextPrestigeTarget(farm)
        farm.prestigeClaimedAtOrders = target
        val gold = 180
        val xp = 100
        val levels = farm.addXp(xp)
        return ChapterRewardClaim(
            chapterNumber = chapters.size + 1,
            chapterTitle = "Rương Mùa Vụ Huyền Thoại",
            goldEarned = gold,
            xpEarned = xp,
            levelsGained = levels,
            summaryText = "+$gold 🪙  •  +$xp XP"
        )
    }

    fun generateOrder(orderId: Int, level: Int, random: Random = Random.Default): VillageOrder {
        val villager = villagers[random.nextInt(villagers.size)]
        val quote = villager.quotes[random.nextInt(villager.quotes.size)]
        val unlockedCrops = FarmCrop.entries.filter { it.minLevel <= level }.ifEmpty { listOf(FarmCrop.CARROT) }
        val unlockedMeals = FarmMeal.entries.filter { it.minLevel <= level }
        val unlockedFish = PondFish.entries.filter { it.minLevel <= level }

        val diffTier = (level - 1).coerceIn(0, 5)
        val rareUnlockedCrops = unlockedCrops.filter { it.isRare }
        val roll = random.nextInt(100)
        return when {
            // High-Value Rare / Legendary VIP Order (3h/4h/24h prestige crops -> big payout!)
            rareUnlockedCrops.isNotEmpty() && roll < 30 -> {
                val rareCrop = rareUnlockedCrops[random.nextInt(rareUnlockedCrops.size)]
                val rareQty = if (rareCrop.rarity == CropRarity.LEGENDARY) 1 else random.nextInt(1, 3)
                val sideCandidates = unlockedCrops.filter { it != rareCrop }
                val cropsMap = linkedMapOf(rareCrop to rareQty)
                if (sideCandidates.isNotEmpty()) {
                    val side = sideCandidates[random.nextInt(sideCandidates.size)]
                    cropsMap[side] = random.nextInt(1, 3)
                }
                val baseValue = cropsMap.entries.sumOf { (c, qty) -> c.orderUnitValue * qty }
                val vipBonus = if (rareCrop.rarity == CropRarity.LEGENDARY) 120 else 45 + diffTier * 8
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = "${villager.name} (VIP)",
                    note = quote,
                    crops = cropsMap,
                    rewardGold = baseValue + vipBonus,
                    rewardXp = if (rareCrop.rarity == CropRarity.LEGENDARY) 95 else 42 + diffTier * 6
                )
            }
            // Meal + side crop order (tight anti-inflation margin for standard crops)
            roll < 58 && unlockedMeals.isNotEmpty() -> {
                val meal = unlockedMeals[random.nextInt(unlockedMeals.size)]
                val mealQty = if (diffTier >= 3 && meal != FarmMeal.BERRY_CATNIP_CAKE && random.nextInt(100) < 35) 2 else 1
                val extraCrop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = if (extraCrop.rarity == CropRarity.LEGENDARY) 1 else random.nextInt(1 + diffTier / 2, 3 + diffTier / 2)
                val baseValue = meal.price * mealQty + extraCrop.orderUnitValue * cropQty
                val rareBonus = if (meal == FarmMeal.BERRY_CATNIP_CAKE || extraCrop.isRare) 38 else 0
                val margin = (12 + diffTier * 3).coerceAtMost(26) + rareBonus
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.npcNameWithFallback(),
                    note = quote,
                    crops = mapOf(extraCrop to cropQty),
                    meals = mapOf(meal to mealQty),
                    rewardGold = baseValue + margin,
                    rewardXp = 20 + diffTier * 5 + if (rareBonus > 0) 20 else 0
                )
            }
            // Fresh catch + crop order
            roll < 80 && unlockedFish.isNotEmpty() -> {
                val chosenFish = unlockedFish[random.nextInt(unlockedFish.size)]
                val fishQty = if (chosenFish == PondFish.GOLDEN_KOI) 1 else random.nextInt(1, 2 + (diffTier + 1) / 2)
                val crop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = if (crop.rarity == CropRarity.LEGENDARY) 1 else random.nextInt(2 + diffTier / 2, 4 + diffTier / 2)
                val baseValue = chosenFish.baseValue * fishQty + crop.orderUnitValue * cropQty
                val rareBonus = if (chosenFish == PondFish.GOLDEN_KOI || crop.isRare) 32 else 0
                val margin = (10 + diffTier * 3).coerceAtMost(24) + rareBonus
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.name,
                    note = quote,
                    crops = mapOf(crop to cropQty),
                    fish = mapOf(chosenFish to fishQty),
                    rewardGold = baseValue + margin,
                    rewardXp = 18 + diffTier * 5 + if (rareBonus > 0) 16 else 0
                )
            }
            // Pure harvest basket order (modest margin for short crops to prevent gold inflation)
            else -> {
                val first = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val secondCandidates = unlockedCrops.filter { it != first }
                val firstQty = if (first.rarity == CropRarity.LEGENDARY) 1 else random.nextInt(2 + diffTier / 2, 4 + diffTier)
                val cropsMap = linkedMapOf(first to firstQty)
                if (secondCandidates.isNotEmpty() && (diffTier >= 1 || random.nextBoolean())) {
                    val second = secondCandidates[random.nextInt(secondCandidates.size)]
                    val secondQty = if (second.rarity == CropRarity.LEGENDARY) 1 else random.nextInt(2, 3 + diffTier)
                    cropsMap[second] = secondQty
                }
                val baseValue = cropsMap.entries.sumOf { (c, qty) -> c.orderUnitValue * qty }
                val margin = (8 + diffTier * 3).coerceAtMost(22)
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.name,
                    note = quote,
                    crops = cropsMap,
                    rewardGold = baseValue + margin,
                    rewardXp = 16 + diffTier * 4
                )
            }
        }
    }

    private fun NpcVillager.npcNameWithFallback(): String = name

    fun deliverOrder(farm: FarmState, slotIndex: Int, random: Random = Random.Default): OrderDeliveryResult? {
        farm.ensureOrdersFilled(random)
        val order = farm.activeOrders.getOrNull(slotIndex) ?: return null
        if (!order.canFulfill(farm)) return null

        order.crops.forEach { (c, n) -> farm.produce[c] = (farm.produce[c] ?: 0) - n }
        order.fish.forEach { (f, n) -> farm.fish[f] = (farm.fish[f] ?: 0) - n }
        order.meals.forEach { (m, n) -> farm.meals[m] = (farm.meals[m] ?: 0) - n }

        farm.ordersCompleted += 1
        val levelsGained = farm.addXp(order.rewardXp)
        farm.activeOrders[slotIndex] = generateOrder(farm.nextOrderId++, farm.level, random)
        return OrderDeliveryResult(
            order = order,
            goldEarned = order.rewardGold,
            xpEarned = order.rewardXp,
            levelsGained = levelsGained
        )
    }

    fun refreshOrder(farm: FarmState, slotIndex: Int, random: Random = Random.Default): Boolean {
        farm.ensureOrdersFilled(random)
        if (slotIndex !in farm.activeOrders.indices) return false
        farm.activeOrders[slotIndex] = generateOrder(farm.nextOrderId++, farm.level, random)
        return true
    }
}
