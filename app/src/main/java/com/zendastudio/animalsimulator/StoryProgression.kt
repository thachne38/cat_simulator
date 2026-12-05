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
            rewardGold = 200,
            rewardXp = 60,
            unlockRoom = RoomType.DINING_ROOM,
            rewardLabel = "+200 🪙  •  +60 XP  •  Mở khóa Phòng Ăn 🍽️",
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
            storyText = "Phòng Ăn mới đã mở cửa! Hàng xóm quanh làng bắt đầu ghé bảng đen trước bếp để gửi đơn đặt hàng. Hãy dọn bữa cho mèo cưng và giao những chuyến hàng đầu tiên!",
            rewardGold = 280,
            rewardXp = 90,
            bonusItems = mapOf(GameItemType.FRIDGE_CREAM to 1),
            rewardLabel = "+280 🪙  •  +90 XP  •  Tặng Tủ Lạnh Kem 🧊",
            evaluateGoals = { farm, _ ->
                val visitedDining = if (RoomType.DINING_ROOM in farm.visitedRooms) 1 else 0
                listOf(
                    QuestGoalProgress("🚪", "Bước vào khám phá Phòng Ăn mới", visitedDining, 1),
                    QuestGoalProgress("🥣", "Đổ thức ăn vào bát cho mèo 2 lần", farm.totalMealsFed.coerceAtMost(2), 2),
                    QuestGoalProgress("📦", "Hoàn thành 2 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(2), 2)
                )
            }
        ),
        StoryChapterDef(
            number = 3,
            icon = "🎣",
            title = "Chương 3: Bí Mật Bên Ao Cá",
            narrator = "🦉 Ông Cú Thông Thái",
            storyText = "Phía sau hàng rào vườn có lối mòn dẫn ra cầu gỗ bên Ao Cá xanh ngắt! Hãy thử tài câu cá tươi và kết hợp cùng giống cây mới để nấu đại tiệc hải sản.",
            rewardGold = 400,
            rewardXp = 140,
            unlockRoom = RoomType.SUN_ROOM,
            rewardLabel = "+400 🪙  •  +140 XP  •  Mở khóa Phòng Sân Nắng 🌿",
            evaluateGoals = { farm, _ ->
                val midCrops = (farm.harvestedByCrop[FarmCrop.TOMATO] ?: 0) +
                    (farm.harvestedByCrop[FarmCrop.SWEET_POTATO] ?: 0)
                listOf(
                    QuestGoalProgress("🐟", "Câu được 3 chú cá/tôm ở Ao Cá", farm.totalFishCaught.coerceAtMost(3), 3),
                    QuestGoalProgress("🍅", "Thu hoạch 3 Cà chua hoặc Khoai lang", midCrops.coerceAtMost(3), 3),
                    QuestGoalProgress("🍣", "Nấu 1 món Hải sản tại Nhà Bếp", farm.seafoodCooked.coerceAtMost(1), 1)
                )
            }
        ),
        StoryChapterDef(
            number = 4,
            icon = "🌿",
            title = "Chương 4: Thiên Đường Ánh Nắng",
            narrator = "🐱 Bà Mèo Tam Thể",
            storyText = "Phòng Sân Nắng ngập tràn ánh ban mai đã mở! Hãy trang trí không gian nghỉ dưỡng thật xinh cho bé mèo, chăm sóc bé sạch thơm và mở rộng uy tín nông trại.",
            rewardGold = 550,
            rewardXp = 180,
            bonusItems = mapOf(GameItemType.FISH_AQUARIUM to 1),
            unlockCosmetics = listOf(CatOutfit.ANGEL_WINGS.id),
            rewardLabel = "+550 🪙  •  +180 XP  •  Bể Cá Cảnh 🐠 & Cánh Thiên Thần 🪽",
            evaluateGoals = { farm, placed ->
                val sunItems = placed.count { it.room == RoomType.SUN_ROOM }
                listOf(
                    QuestGoalProgress("🪑", "Đặt ít nhất 3 món nội thất ở Sân Nắng", sunItems.coerceAtMost(3), 3),
                    QuestGoalProgress("🧶", "Chơi đùa hoặc tắm rửa cho mèo 3 lần", farm.totalCatCareActions.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 6 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(6), 6)
                )
            }
        ),
        StoryChapterDef(
            number = 5,
            icon = "👑",
            title = "Chương 5: Huyền Thoại Biệt Thự Mèo",
            narrator = "🐻 Bác Gấu Trưởng Làng",
            storyText = "Lễ Hội Mùa Thu của Làng Mèo đã tới! Hãy đạt Cấp độ Gắn kết 5, ươm trồng những giống cây quý hiếm bậc nhất để khắc tên vào sổ vàng Chủ Trang Trại Huyền Thoại!",
            rewardGold = 1000,
            rewardXp = 300,
            unlockCosmetics = listOf(CatFurColor.LAVENDER_PURPLE.id, CatOutfit.HERO_CAPE.id),
            rewardLabel = "+1000 🪙  •  +300 XP  •  Lông Tím 💜 & Áo Choàng Anh Hùng 🦸",
            evaluateGoals = { farm, _ ->
                val rareCrops = (farm.harvestedByCrop[FarmCrop.STRAWBERRY] ?: 0) +
                    (farm.harvestedByCrop[FarmCrop.ROYAL_CATNIP] ?: 0)
                listOf(
                    QuestGoalProgress("⭐", "Đạt Cấp độ Gắn kết Lv.5", farm.level.coerceAtMost(5), 5),
                    QuestGoalProgress("🍓", "Thu hoạch 3 Dâu tây hoặc Bạc hà hoàng gia", rareCrops.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 10 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(10), 10)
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
        val base = maxOf(10, farm.prestigeClaimedAtOrders)
        return base + 5
    }

    fun claimPrestigeChest(farm: FarmState): ChapterRewardClaim? {
        if (!canClaimPrestigeChest(farm)) return null
        val target = nextPrestigeTarget(farm)
        farm.prestigeClaimedAtOrders = target
        val gold = 350
        val xp = 120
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

        val roll = random.nextInt(100)
        return when {
            // Meal + side crop order
            roll < 38 && unlockedMeals.isNotEmpty() -> {
                val meal = unlockedMeals[random.nextInt(unlockedMeals.size)]
                val extraCrop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = random.nextInt(1, 3)
                val gold = meal.price * 2 + extraCrop.seedPrice * cropQty + 28
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.npcNameWithFallback(),
                    note = quote,
                    crops = mapOf(extraCrop to cropQty),
                    meals = mapOf(meal to 1),
                    rewardGold = gold,
                    rewardXp = 26 + level * 4
                )
            }
            // Fresh catch + crop order
            roll < 68 && unlockedFish.isNotEmpty() -> {
                val chosenFish = unlockedFish[random.nextInt(unlockedFish.size)]
                val fishQty = if (chosenFish == PondFish.GOLDEN_KOI) 1 else random.nextInt(1, 3)
                val crop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = random.nextInt(2, 4)
                val gold = chosenFish.baseValue * fishQty + crop.seedPrice * cropQty + 24
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.name,
                    note = quote,
                    crops = mapOf(crop to cropQty),
                    fish = mapOf(chosenFish to fishQty),
                    rewardGold = gold,
                    rewardXp = 24 + level * 4
                )
            }
            // Pure harvest basket order
            else -> {
                val first = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val secondCandidates = unlockedCrops.filter { it != first }
                val cropsMap = linkedMapOf(first to random.nextInt(2, 5))
                if (secondCandidates.isNotEmpty() && random.nextBoolean()) {
                    val second = secondCandidates[random.nextInt(secondCandidates.size)]
                    cropsMap[second] = random.nextInt(2, 4)
                }
                val baseCost = cropsMap.entries.sumOf { (c, qty) -> c.seedPrice * qty }
                VillageOrder(
                    id = orderId,
                    npcIcon = villager.icon,
                    npcName = villager.name,
                    note = quote,
                    crops = cropsMap,
                    rewardGold = baseCost + 42 + level * 6,
                    rewardXp = 20 + level * 3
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
