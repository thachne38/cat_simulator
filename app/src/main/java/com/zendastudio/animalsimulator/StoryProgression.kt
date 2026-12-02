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
    val goods: Map<AnimalProduct, Int> = emptyMap(),
    val rewardGold: Int,
    val rewardXp: Int
) {
    fun canFulfill(farm: FarmState): Boolean =
        crops.all { (c, n) -> (farm.produce[c] ?: 0) >= n } &&
            fish.all { (f, n) -> (farm.fish[f] ?: 0) >= n } &&
            meals.all { (m, n) -> (farm.meals[m] ?: 0) >= n } &&
            goods.all { (g, n) -> (farm.goods[g] ?: 0) >= n }

    fun summaryRequirements(farm: FarmState): String {
        val parts = mutableListOf<String>()
        crops.forEach { (c, n) -> parts.add("${c.icon} ${farm.produce[c] ?: 0}/$n ${c.title}") }
        fish.forEach { (f, n) -> parts.add("${f.icon} ${farm.fish[f] ?: 0}/$n ${f.title}") }
        goods.forEach { (g, n) -> parts.add("${g.icon} ${farm.goods[g] ?: 0}/$n ${g.title}") }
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
    val adoptedCompanion: CompanionCatSpec? = null,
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
    val unlockChickenFree: Boolean = false,
    val grantCompanion: CompanionCatSpec? = null,
    val rewardLabel: String,
    val evaluateGoals: (FarmState, List<PlacedItem>) -> List<QuestGoalProgress>
)

data class VillagerGiftResult(
    val npc: VillagerNpc,
    val pointsGained: Int,
    val heartUp: Boolean,
    val newHearts: Int,
    val milestoneClaim: ChapterRewardClaim?
)

object StoryProgression {

    private data class NpcVillager(val npc: VillagerNpc, val quotes: List<String>)

    private val villagers = listOf(
        NpcVillager(VillagerNpc.BEAR_CHEF, listOf(
            "Quán súp đầu làng đang cần nguyên liệu tươi trong ngày!",
            "Nông sản vườn cháu lúc nào cũng thơm ngon nhất vùng!"
        )),
        NpcVillager(VillagerNpc.BUNNY_BAKER, listOf(
            "Tiệm bánh mùa thu đang thiếu chút nông sản ngọt lành!",
            "Giúp cô chuẩn bị mẻ bánh mới cho lũ trẻ trong làng nhé!"
        )),
        NpcVillager(VillagerNpc.OWL_SAGE, listOf(
            "Trà chiều nay mà có thêm món ngon từ trang trại thì tuyệt!",
            "Ông đang nghiên cứu công thức bổ dưỡng cho các bé mèo."
        )),
        NpcVillager(VillagerNpc.SQUIRREL_SCOUT, listOf(
            "Kho dự trữ trên cây sồi cần thêm lương thực tươi ngon!",
            "Anh chị ơi, đổi nông sản lấy đồng vàng lấp lánh nè!"
        )),
        NpcVillager(VillagerNpc.GRANNY_CALICO, listOf(
            "Mấy đứa cháu mèo nhà bà mê món ăn bếp cháu nấu lắm!",
            "Hôm nay ao làng và bờ biển nhiều cá tươi, nhớ ghé câu thử nhé!"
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
            title = "Chương 5: Niềm Tự Hào Mùa Thu",
            narrator = "🐻 Bác Gấu Trưởng Làng",
            storyText = "Tiếng lành đồn xa khắp vùng! Hãy đạt Cấp độ Gắn kết 5 và ươm trồng những giống cây quý hiếm để mở cánh cổng bước ra Quảng Trường Làng Mèo rộng lớn!",
            rewardGold = 800,
            rewardXp = 250,
            unlockCosmetics = listOf(CatFurColor.LAVENDER_PURPLE.id, CatOutfit.HERO_CAPE.id),
            rewardLabel = "+800 🪙  •  +250 XP  •  Lông Tím 💜 & Áo Choàng Anh Hùng 🦸",
            evaluateGoals = { farm, _ ->
                val rareCrops = (farm.harvestedByCrop[FarmCrop.STRAWBERRY] ?: 0) +
                    (farm.harvestedByCrop[FarmCrop.ROYAL_CATNIP] ?: 0)
                listOf(
                    QuestGoalProgress("⭐", "Đạt Cấp độ Gắn kết Lv.5", farm.level.coerceAtMost(5), 5),
                    QuestGoalProgress("🍓", "Thu hoạch 3 Dâu tây hoặc Bạc hà hoàng gia", rareCrops.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 10 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(10), 10)
                )
            }
        ),
        // ---- NEW CHAPTERS 6 -> 10 ----
        StoryChapterDef(
            number = 6,
            icon = "🏘️",
            title = "Chương 6: Tiếng Gọi Quảng Trường Làng",
            narrator = "🐰 Cô Thỏ Tiệm Bánh",
            storyText = "Con đường ra Quảng Trường Làng Mèo, Rừng Nấm và Bờ Biển đã tấp nập! Hãy ghé tặng quà kết thân với hàng xóm, hái lộc rừng và nhận nuôi thêm người bạn mèo mới nhé!",
            rewardGold = 650,
            rewardXp = 220,
            unlockChickenFree = true,
            rewardLabel = "+650 🪙  •  +220 XP  •  Mở miễn phí Chuồng Gà Mơ 🐔",
            evaluateGoals = { farm, _ ->
                val maxHeart = VillagerNpc.entries.maxOfOrNull { farm.heartsFor(it) } ?: 0
                listOf(
                    QuestGoalProgress("❤️", "Tặng quà đạt 1 ❤️ thân thiết với Dân làng", maxHeart.coerceAtMost(1), 1),
                    QuestGoalProgress("🍄", "Hái Nấm hoặc Mật ong ở Rừng Nấm 2 lần", farm.totalForestForaged.coerceAtMost(2), 2),
                    QuestGoalProgress("🐾", "Nhận nuôi 1 bé mèo đồng hành tại Quảng Trường", farm.adoptedCompanions.size.coerceAtMost(1), 1)
                )
            }
        ),
        StoryChapterDef(
            number = 7,
            icon = "🥚",
            title = "Chương 7: Mùa Trứng Sữa Ngọt Lành",
            narrator = "🐻 Bác Gấu Đầu Bếp",
            storyText = "Đàn gà mơ và bò sữa non trên trang trại giúp căn bếp thêm bội phần phong phú! Hãy thu hoạch Trứng, Sữa tươi và chế biến các món bánh kem béo ngậy.",
            rewardGold = 780,
            rewardXp = 260,
            bonusItems = mapOf(GameItemType.WARDROBE to 1),
            unlockCosmetics = listOf(CatOutfit.ROUND_GLASSES.id),
            rewardLabel = "+780 🪙  •  +260 XP  •  Tủ Gỗ 🚪 & Kính Tròn 👓",
            evaluateGoals = { farm, _ ->
                listOf(
                    QuestGoalProgress("🥛", "Thu hoạch 4 Trứng gà hoặc Sữa bò non", farm.totalRanchCollected.coerceAtMost(4), 4),
                    QuestGoalProgress("🍮", "Nấu 2 món từ Trứng, Sữa hoặc Mật ong", farm.ranchMealsCooked.coerceAtMost(2), 2),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 14 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(14), 14)
                )
            }
        ),
        StoryChapterDef(
            number = 8,
            icon = "🍄",
            title = "Chương 8: Phép Màu Rừng Nấm & Tiệm Rèn",
            narrator = "🦉 Ông Cú Thông Thái",
            storyText = "Đàn bướm phấn vàng đang bay rợp Rừng Nấm Tinh Linh! Hãy thử sức bắt bướm nhanh tay và ghé Tiệm Rèn ở Quảng trường nâng cấp bộ nông cụ sắc bén.",
            rewardGold = 920,
            rewardXp = 300,
            grantCompanion = CompanionCatSpec.SMOKEY_BLUE,
            rewardLabel = "+920 🪙  •  +300 XP  •  Đón Bé Lam Khói 🩵 về nhà",
            evaluateGoals = { farm, _ ->
                val heart3Count = VillagerNpc.entries.count { farm.heartsFor(it) >= 3 }
                listOf(
                    QuestGoalProgress("🦋", "Bắt được 8 chú bướm ở Mini-game Rừng Nấm", farm.totalButterfliesCaught.coerceAtMost(8), 8),
                    QuestGoalProgress("⚒️", "Nâng cấp nông cụ 2 lần tại Tiệm Rèn", farm.totalToolUpgrades().coerceAtMost(2), 2),
                    QuestGoalProgress("💖", "Đạt 3 ❤️ thân thiết với ít nhất 1 Dân làng", heart3Count.coerceAtMost(1), 1)
                )
            }
        ),
        StoryChapterDef(
            number = 9,
            icon = "🏖️",
            title = "Chương 9: Kho Báu Bờ Biển Xanh",
            narrator = "🐿️ Bé Sóc Nhỏ",
            storyText = "Ngoài cầu tàu Bờ Biển Xanh có Cua Hoàng Đế và Ngọc Trai Biển lấp lánh dưới làn sóng biếc! Hãy canh chuẩn thanh lực giật cần để rinh kho báu đại dương về nhé!",
            rewardGold = 1200,
            rewardXp = 360,
            unlockCosmetics = listOf(CatOutfit.COOL_SUNGLASSES.id, CatOutfit.WINTER_SCARF.id),
            rewardLabel = "+1200 🪙  •  +360 XP  •  Kính Mát 🕶️ & Khăn Ấm 🧣",
            evaluateGoals = { farm, _ ->
                listOf(
                    QuestGoalProgress("🦀", "Câu được 4 Cua biển hoặc Ngọc trai ở Bờ Biển", farm.totalSeaCaught.coerceAtMost(4), 4),
                    QuestGoalProgress("🍣", "Nấu tổng cộng 3 món Hải sản bất kỳ", farm.seafoodCooked.coerceAtMost(3), 3),
                    QuestGoalProgress("📦", "Hoàn thành tổng cộng 20 Đơn hàng Làng Mèo", farm.ordersCompleted.coerceAtMost(20), 20)
                )
            }
        ),
        StoryChapterDef(
            number = 10,
            icon = "🏆",
            title = "Chương 10: Đại Lễ Hội Mèo Đẹp",
            narrator = "🐱 Bà Mèo Tam Thể",
            storyText = "Đại Lễ Hội Làng Mèo chính thức khai màn tại Sân khấu Quảng trường! Hãy chăm chút trang phục cho đàn mèo tỏa sáng rực rỡ và gắn kết tình thân khắp cả ngôi làng!",
            rewardGold = 2000,
            rewardXp = 500,
            grantCompanion = CompanionCatSpec.SAKURA_PRINCESS,
            rewardLabel = "+2000 🪙  •  +500 XP  •  Đón Bé Đào Hoa 🩷 & Danh Hiệu Đại Sứ!",
            evaluateGoals = { farm, _ ->
                val totalHearts = VillagerNpc.entries.sumOf { farm.heartsFor(it) }
                listOf(
                    QuestGoalProgress("🏆", "Giành Cúp Vàng Cuộc Thi Mèo Đẹp 2 lần", farm.fashionShowWins.coerceAtMost(2), 2),
                    QuestGoalProgress("🐱", "Nhận nuôi ít nhất 2 mèo đồng hành trong nhà", farm.adoptedCompanions.size.coerceAtMost(2), 2),
                    QuestGoalProgress("💞", "Tổng số Tim Thân Thiết dân làng đạt 10 ❤️", totalHearts.coerceAtMost(10), 10)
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
        if (chapter.unlockChickenFree) farm.chickenUnlocked = true
        var extraRefundGold = 0
        chapter.grantCompanion?.let { comp ->
            if (comp in farm.adoptedCompanions) {
                extraRefundGold = comp.adoptCostGold / 2
            } else {
                farm.adoptedCompanions.add(comp)
            }
        }
        val totalGold = chapter.rewardGold + extraRefundGold
        val levelsGained = farm.addXp(chapter.rewardXp)
        farm.currentChapterIndex += 1
        return ChapterRewardClaim(
            chapterNumber = chapter.number,
            chapterTitle = chapter.title,
            goldEarned = totalGold,
            xpEarned = chapter.rewardXp,
            levelsGained = levelsGained,
            unlockedRoom = chapter.unlockRoom,
            bonusItems = chapter.bonusItems,
            unlockedCosmetics = chapter.unlockCosmetics,
            adoptedCompanion = chapter.grantCompanion,
            summaryText = chapter.rewardLabel
        )
    }

    fun canClaimPrestigeChest(farm: FarmState): Boolean {
        if (farm.currentChapterIndex < chapters.size) return false
        val milestoneTarget = nextPrestigeTarget(farm)
        return farm.ordersCompleted >= milestoneTarget
    }

    fun nextPrestigeTarget(farm: FarmState): Int {
        val baseFloor = if (chapters.size >= 10) maxOf(20, farm.prestigeClaimedAtOrders) else 10
        return baseFloor + 5
    }

    fun claimPrestigeChest(farm: FarmState): ChapterRewardClaim? {
        if (!canClaimPrestigeChest(farm)) return null
        val target = nextPrestigeTarget(farm)
        farm.prestigeClaimedAtOrders = target
        val gold = 420
        val xp = 140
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

    fun giveCropGift(farm: FarmState, npc: VillagerNpc, crop: FarmCrop): VillagerGiftResult? {
        val have = farm.produce[crop] ?: 0
        if (have <= 0 || farm.heartsFor(npc) >= 5) return null
        farm.produce[crop] = have - 1
        val pts = if (crop == npc.favoriteCrop) 18 else 9
        return applyVillagerPoints(farm, npc, pts)
    }

    fun giveSpecialGift(farm: FarmState, npc: VillagerNpc, good: AnimalProduct): VillagerGiftResult? {
        val have = farm.goods[good] ?: 0
        if (have <= 0 || farm.heartsFor(npc) >= 5) return null
        farm.goods[good] = have - 1
        val pts = if (good == npc.favoriteSpecial) 28 else 15
        return applyVillagerPoints(farm, npc, pts)
    }

    fun giveMealGift(farm: FarmState, npc: VillagerNpc, meal: FarmMeal): VillagerGiftResult? {
        val have = farm.meals[meal] ?: 0
        if (have <= 0 || farm.heartsFor(npc) >= 5) return null
        farm.meals[meal] = have - 1
        val pts = 22
        return applyVillagerPoints(farm, npc, pts)
    }

    private fun applyVillagerPoints(farm: FarmState, npc: VillagerNpc, pts: Int): VillagerGiftResult {
        val heartUp = farm.addVillagerAffinity(npc, pts)
        val curHearts = farm.heartsFor(npc)
        val milestone = checkAndClaimVillagerMilestone(farm, npc, curHearts)
        return VillagerGiftResult(npc, pts, heartUp, curHearts, milestone)
    }

    private fun checkAndClaimVillagerMilestone(
        farm: FarmState,
        npc: VillagerNpc,
        curHearts: Int
    ): ChapterRewardClaim? {
        if (curHearts >= 3 && "${npc.id}_3" !in farm.claimedVillagerMilestones) {
            farm.claimedVillagerMilestones.add("${npc.id}_3")
            return when (npc) {
                VillagerNpc.BEAR_CHEF -> {
                    farm.meals[FarmMeal.PUMPKIN_SOUP] = (farm.meals[FarmMeal.PUMPKIN_SOUP] ?: 0) + 2
                    ChapterRewardClaim(0, "Quà Thân Thiết 3❤️ (${npc.displayName})", 150, 40, farm.addXp(40), summaryText = npc.heart3RewardTitle)
                }
                VillagerNpc.BUNNY_BAKER -> ChapterRewardClaim(
                    0, "Quà Thân Thiết 3❤️ (${npc.displayName})", 160, 40, farm.addXp(40),
                    bonusItems = mapOf(GameItemType.TREAT_PLATTER to 1),
                    summaryText = npc.heart3RewardTitle
                )
                VillagerNpc.OWL_SAGE -> {
                    farm.goods[AnimalProduct.FOREST_MUSHROOM] = (farm.goods[AnimalProduct.FOREST_MUSHROOM] ?: 0) + 3
                    ChapterRewardClaim(0, "Quà Thân Thiết 3❤️ (${npc.displayName})", 180, 45, farm.addXp(45), summaryText = npc.heart3RewardTitle)
                }
                VillagerNpc.SQUIRREL_SCOUT -> {
                    farm.produce[FarmCrop.STRAWBERRY] = (farm.produce[FarmCrop.STRAWBERRY] ?: 0) + 2
                    ChapterRewardClaim(0, "Quà Thân Thiết 3❤️ (${npc.displayName})", 200, 45, farm.addXp(45), summaryText = npc.heart3RewardTitle)
                }
                VillagerNpc.GRANNY_CALICO -> ChapterRewardClaim(
                    0, "Quà Thân Thiết 3❤️ (${npc.displayName})", 220, 50, farm.addXp(50),
                    unlockedCosmetics = listOf(CatOutfit.GOLD_BELL.id),
                    summaryText = npc.heart3RewardTitle
                )
            }
        }
        if (curHearts >= 5 && "${npc.id}_5" !in farm.claimedVillagerMilestones) {
            farm.claimedVillagerMilestones.add("${npc.id}_5")
            return when (npc) {
                VillagerNpc.BEAR_CHEF -> ChapterRewardClaim(
                    0, "Kỷ Vật Tri Kỷ 5❤️ (${npc.displayName})", 350, 80, farm.addXp(80),
                    bonusItems = mapOf(GameItemType.KITCHEN_COUNTER to 1),
                    summaryText = npc.heart5RewardTitle
                )
                VillagerNpc.BUNNY_BAKER -> ChapterRewardClaim(
                    0, "Kỷ Vật Tri Kỷ 5❤️ (${npc.displayName})", 380, 80, farm.addXp(80),
                    unlockedCosmetics = listOf(CatOutfit.BUNNY_EARS.id),
                    summaryText = npc.heart5RewardTitle
                )
                VillagerNpc.OWL_SAGE -> ChapterRewardClaim(
                    0, "Kỷ Vật Tri Kỷ 5❤️ (${npc.displayName})", 420, 90, farm.addXp(90),
                    unlockedCosmetics = listOf(CatOutfit.WITCH_HAT.id),
                    summaryText = npc.heart5RewardTitle
                )
                VillagerNpc.SQUIRREL_SCOUT -> ChapterRewardClaim(
                    0, "Kỷ Vật Tri Kỷ 5❤️ (${npc.displayName})", 400, 85, farm.addXp(85),
                    bonusItems = mapOf(GameItemType.CAT_WHEEL to 1),
                    summaryText = npc.heart5RewardTitle
                )
                VillagerNpc.GRANNY_CALICO -> ChapterRewardClaim(
                    0, "Kỷ Vật Tri Kỷ 5❤️ (${npc.displayName})", 500, 110, farm.addXp(110),
                    summaryText = npc.heart5RewardTitle
                )
            }
        }
        return null
    }

    fun generateOrder(
        orderId: Int,
        level: Int,
        random: Random = Random.Default,
        farm: FarmState? = null
    ): VillageOrder {
        val entry = villagers[random.nextInt(villagers.size)]
        val quote = entry.quotes[random.nextInt(entry.quotes.size)]
        val unlockedCrops = FarmCrop.entries.filter { it.minLevel <= level }.ifEmpty { listOf(FarmCrop.CARROT) }
        val unlockedMeals = FarmMeal.entries.filter { it.minLevel <= level }
        val unlockedFish = PondFish.entries.filter { it.minLevel <= level }

        val heartBonusPct = (farm?.heartsFor(entry.npc) ?: 0) * 10
        fun applyBonus(baseGold: Int): Int = baseGold + (baseGold * heartBonusPct) / 100

        val roll = random.nextInt(100)
        return when {
            // Ranch / Forest / Sea specialty order when unlocked
            roll < 22 && farm != null && (farm.chickenUnlocked || farm.totalForestForaged > 0) -> {
                val goodPool = buildList {
                    if (farm.chickenUnlocked) add(AnimalProduct.EGG)
                    if (farm.cowUnlocked) add(AnimalProduct.MILK)
                    if (farm.totalForestForaged > 0) {
                        add(AnimalProduct.FOREST_MUSHROOM)
                        add(AnimalProduct.WILD_HONEY)
                    }
                    if (farm.totalSeaCaught > 0) add(AnimalProduct.SEA_CRAB)
                }.ifEmpty { listOf(AnimalProduct.EGG) }
                val chosenGood = goodPool[random.nextInt(goodPool.size)]
                val crop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val baseGold = chosenGood.baseValue * 2 + crop.seedPrice * 2 + 35
                VillageOrder(
                    id = orderId,
                    npcIcon = entry.npc.icon,
                    npcName = entry.npc.displayName,
                    note = quote,
                    crops = mapOf(crop to 2),
                    goods = mapOf(chosenGood to 1),
                    rewardGold = applyBonus(baseGold),
                    rewardXp = 28 + level * 4
                )
            }
            // Meal + side crop order
            roll < 50 && unlockedMeals.isNotEmpty() -> {
                val simpleMeals = unlockedMeals.filter { it.specialIngredients.isEmpty() }.ifEmpty { unlockedMeals }
                val meal = simpleMeals[random.nextInt(simpleMeals.size)]
                val extraCrop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = random.nextInt(1, 3)
                val gold = meal.price * 2 + extraCrop.seedPrice * cropQty + 28
                VillageOrder(
                    id = orderId,
                    npcIcon = entry.npc.icon,
                    npcName = entry.npc.displayName,
                    note = quote,
                    crops = mapOf(extraCrop to cropQty),
                    meals = mapOf(meal to 1),
                    rewardGold = applyBonus(gold),
                    rewardXp = 26 + level * 4
                )
            }
            // Fresh catch + crop order
            roll < 74 && unlockedFish.isNotEmpty() -> {
                val chosenFish = unlockedFish[random.nextInt(unlockedFish.size)]
                val fishQty = if (chosenFish == PondFish.GOLDEN_KOI) 1 else random.nextInt(1, 3)
                val crop = unlockedCrops[random.nextInt(unlockedCrops.size)]
                val cropQty = random.nextInt(2, 4)
                val gold = chosenFish.baseValue * fishQty + crop.seedPrice * cropQty + 24
                VillageOrder(
                    id = orderId,
                    npcIcon = entry.npc.icon,
                    npcName = entry.npc.displayName,
                    note = quote,
                    crops = mapOf(crop to cropQty),
                    fish = mapOf(chosenFish to fishQty),
                    rewardGold = applyBonus(gold),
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
                val seasonMult = if (farm != null && cropsMap.keys.any { it.bestSeason == farm.currentSeason }) 18 else 0
                VillageOrder(
                    id = orderId,
                    npcIcon = entry.npc.icon,
                    npcName = entry.npc.displayName,
                    note = quote,
                    crops = cropsMap,
                    rewardGold = applyBonus(baseCost + 42 + level * 6 + seasonMult),
                    rewardXp = 20 + level * 3
                )
            }
        }
    }

    fun deliverOrder(farm: FarmState, slotIndex: Int, random: Random = Random.Default): OrderDeliveryResult? {
        farm.ensureOrdersFilled(random)
        val order = farm.activeOrders.getOrNull(slotIndex) ?: return null
        if (!order.canFulfill(farm)) return null

        order.crops.forEach { (c, n) -> farm.produce[c] = (farm.produce[c] ?: 0) - n }
        order.fish.forEach { (f, n) -> farm.fish[f] = (farm.fish[f] ?: 0) - n }
        order.goods.forEach { (g, n) -> farm.goods[g] = (farm.goods[g] ?: 0) - n }
        order.meals.forEach { (m, n) -> farm.meals[m] = (farm.meals[m] ?: 0) - n }

        // Delivering an order also builds +5 affinity with that villager!
        VillagerNpc.entries.find { it.displayName == order.npcName }?.let { npc ->
            farm.addVillagerAffinity(npc, 5)
        }

        farm.ordersCompleted += 1
        val levelsGained = farm.addXp(order.rewardXp)
        farm.activeOrders[slotIndex] = generateOrder(farm.nextOrderId++, farm.level, random, farm)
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
        farm.activeOrders[slotIndex] = generateOrder(farm.nextOrderId++, farm.level, random, farm)
        return true
    }
}
