package com.zendastudio.animalsimulator

import kotlin.random.Random

enum class FarmCrop(
    val title: String,
    val icon: String,
    val seedPrice: Int,
    val growSeconds: Int,
    val minLevel: Int = 1,
    val xpReward: Int = 10,
    val bestSeason: FarmSeason = FarmSeason.SPRING
) {
    CARROT("Cà rốt", "🥕", 8, 60, 1, 8, FarmSeason.SPRING),
    CORN("Bắp", "🌽", 12, 120, 1, 12, FarmSeason.SUMMER),
    PUMPKIN("Bí đỏ", "🎃", 16, 180, 1, 16, FarmSeason.AUTUMN),
    OATS("Yến mạch", "🌾", 10, 120, 1, 10, FarmSeason.WINTER),
    CAT_GRASS("Cỏ mèo", "🌿", 7, 60, 1, 8, FarmSeason.SPRING),
    TOMATO("Cà chua", "🍅", 14, 90, 2, 15, FarmSeason.SUMMER),
    SWEET_POTATO("Khoai lang", "🍠", 18, 150, 3, 20, FarmSeason.AUTUMN),
    STRAWBERRY("Dâu tây", "🍓", 24, 180, 4, 26, FarmSeason.SPRING),
    ROYAL_CATNIP("Bạc hà hoàng gia", "✨", 30, 210, 5, 34, FarmSeason.WINTER)
}

enum class PondFish(
    val title: String,
    val icon: String,
    val minLevel: Int,
    val weight: Int,
    val xpReward: Int,
    val baseValue: Int
) {
    SHRIMP("Tôm sông", "🦐", 1, 40, 10, 16),
    SALMON("Cá hồi", "🐟", 1, 32, 14, 24),
    TUNA("Cá ngừ", "🐠", 2, 20, 20, 34),
    GOLDEN_KOI("Cá chép vàng", "🐡", 4, 8, 36, 65)
}

enum class FarmMeal(
    val title: String,
    val icon: String,
    val ingredients: Map<FarmCrop, Int>,
    val nutrition: Int,
    val energy: Int,
    val happiness: Int,
    val fishIngredients: Map<PondFish, Int> = emptyMap(),
    val specialIngredients: Map<AnimalProduct, Int> = emptyMap(),
    val minLevel: Int = 1
) {
    CARROT_MASH("Cà rốt nghiền", "🥣", mapOf(FarmCrop.CARROT to 2), 15, 5, 3),
    CORN_PORRIDGE("Cháo bắp", "🍲", mapOf(FarmCrop.CORN to 2, FarmCrop.CARROT to 1), 30, 12, 6),
    PUMPKIN_SOUP("Súp bí đỏ", "🍵", mapOf(FarmCrop.PUMPKIN to 2, FarmCrop.CORN to 1), 45, 20, 10),
    OAT_BITES("Bánh yến mạch", "🍪", mapOf(FarmCrop.OATS to 2), 22, 8, 6),
    GRASS_TREATS("Snack cỏ mèo", "🍘", mapOf(FarmCrop.CAT_GRASS to 2, FarmCrop.OATS to 1), 18, 5, 12),
    PUMPKIN_KIBBLE("Hạt bí đỏ", "🫘", mapOf(FarmCrop.PUMPKIN to 1, FarmCrop.OATS to 2), 35, 10, 7),
    SHRIMP_NOODLES(
        "Mì tôm tươi", "🍜",
        mapOf(FarmCrop.OATS to 1, FarmCrop.CARROT to 1),
        42, 18, 18,
        fishIngredients = mapOf(PondFish.SHRIMP to 1),
        minLevel = 1
    ),
    SALMON_FEAST(
        "Đại tiệc cá hồi", "🍣",
        mapOf(FarmCrop.TOMATO to 1, FarmCrop.CAT_GRASS to 1),
        52, 24, 24,
        fishIngredients = mapOf(PondFish.SALMON to 1),
        minLevel = 2
    ),
    EGG_PUDDING(
        "Bánh flan trứng sữa", "🍮",
        emptyMap(),
        48, 26, 26,
        specialIngredients = mapOf(AnimalProduct.EGG to 1, AnimalProduct.MILK to 1),
        minLevel = 2
    ),
    TUNA_POTATO_PIE(
        "Bánh cá ngừ khoai lang", "🥧",
        mapOf(FarmCrop.SWEET_POTATO to 1, FarmCrop.CORN to 1),
        62, 30, 28,
        fishIngredients = mapOf(PondFish.TUNA to 1),
        minLevel = 3
    ),
    HONEY_PANCAKE(
        "Bánh kếp mật ong", "🥞",
        mapOf(FarmCrop.OATS to 1),
        56, 30, 32,
        specialIngredients = mapOf(AnimalProduct.EGG to 1, AnimalProduct.WILD_HONEY to 1),
        minLevel = 3
    ),
    MUSHROOM_CREAM_SOUP(
        "Súp kem nấm rừng", "🍲",
        mapOf(FarmCrop.SWEET_POTATO to 1),
        60, 32, 30,
        specialIngredients = mapOf(AnimalProduct.MILK to 1, AnimalProduct.FOREST_MUSHROOM to 1),
        minLevel = 3
    ),
    CHEESE_CRAB_GRATIN(
        "Cua biển đút lò sữa", "🦀",
        mapOf(FarmCrop.TOMATO to 1),
        72, 36, 38,
        specialIngredients = mapOf(AnimalProduct.MILK to 1, AnimalProduct.SEA_CRAB to 1),
        minLevel = 4
    ),
    STRAWBERRY_MILKSHAKE(
        "Sữa lắc dâu mật ong", "🥤",
        mapOf(FarmCrop.STRAWBERRY to 1),
        64, 38, 40,
        specialIngredients = mapOf(AnimalProduct.MILK to 1, AnimalProduct.WILD_HONEY to 1),
        minLevel = 4
    ),
    BERRY_CATNIP_CAKE(
        "Bánh kem dâu bạc hà", "🍰",
        mapOf(FarmCrop.STRAWBERRY to 2, FarmCrop.ROYAL_CATNIP to 1),
        68, 35, 42,
        minLevel = 5
    ),
    ROYAL_OCEAN_FEAST(
        "Đại tiệc Hoàng Gia", "👑",
        mapOf(FarmCrop.ROYAL_CATNIP to 1),
        82, 45, 50,
        fishIngredients = mapOf(PondFish.GOLDEN_KOI to 1),
        specialIngredients = mapOf(AnimalProduct.SEA_CRAB to 1, AnimalProduct.EGG to 1),
        minLevel = 6
    );

    val price: Int
        get() = nutrition + 5 +
            fishIngredients.entries.sumOf { (f, n) -> f.baseValue * n / 2 } +
            specialIngredients.entries.sumOf { (s, n) -> s.baseValue * n / 2 }

    val isSeafood: Boolean
        get() = fishIngredients.isNotEmpty() || AnimalProduct.SEA_CRAB in specialIngredients
}

data class FarmPlot(val crop: FarmCrop, val plantedAt: Long, val watered: Boolean = false) {
    fun remainingSeconds(now: Long): Long =
        ((crop.growSeconds * 1000L - (now - plantedAt).coerceAtLeast(0) + 999) / 1000).coerceAtLeast(0)
}

/** Pure game rules; callers persist successful changes together with the player's gold/stats. */
class FarmState(
    val plots: MutableList<FarmPlot?> = MutableList(6) { null },
    val produce: MutableMap<FarmCrop, Int> = mutableMapOf(),
    val meals: MutableMap<FarmMeal, Int> = mutableMapOf(),
    val tilled: MutableSet<Int> = mutableSetOf(),
    val fish: MutableMap<PondFish, Int> = mutableMapOf(),
    val goods: MutableMap<AnimalProduct, Int> = mutableMapOf()
) {
    val bowls = mutableMapOf<Long, FarmMeal>()

    // Progression, Well Watering, Fishing & Story State
    var level: Int = 1
    var xp: Int = 0
    var waterCharges: Int = 2
    var totalHarvested: Int = 0
    val harvestedByCrop: MutableMap<FarmCrop, Int> = mutableMapOf()
    var totalWatered: Int = 0
    var totalCooked: Int = 0
    var seafoodCooked: Int = 0
    var ranchMealsCooked: Int = 0
    var totalFishCaught: Int = 0
    var totalMealsFed: Int = 0
    var totalCatCareActions: Int = 0
    var ordersCompleted: Int = 0
    var prestigeClaimedAtOrders: Int = 0
    var currentChapterIndex: Int = 0
    var nextOrderId: Int = 1

    // 4-Season & Weather State
    var currentSeason: FarmSeason = FarmSeason.SPRING
    var currentWeather: FarmWeather = FarmWeather.SUNNY
    var weatherActionTick: Int = 0
    var seasonShiftTick: Int = 0

    // Livestock Ranching (Chicken Coop & Cow Pasture)
    var chickenUnlocked: Boolean = false
    var chickenFedAt: Long = 0L
    var cowUnlocked: Boolean = false
    var cowFedAt: Long = 0L
    var totalRanchCollected: Int = 0

    // Tool Upgrades (Levels 1..3)
    var wateringCanLevel: Int = 1
    var fishingRodLevel: Int = 1
    var soilCharmLevel: Int = 1

    // World Exploration, Multi-Cat Companions, Villager Friendship & Contests
    val adoptedCompanions: MutableSet<CompanionCatSpec> = linkedSetOf()
    val companionCustomNames: MutableMap<CompanionCatSpec, String> = mutableMapOf()
    val villagerHearts: MutableMap<VillagerNpc, Int> = mutableMapOf()
    val villagerPoints: MutableMap<VillagerNpc, Int> = mutableMapOf()
    val claimedVillagerMilestones: MutableSet<String> = mutableSetOf()
    var totalForestForaged: Int = 0
    var totalSeaCaught: Int = 0
    var totalButterfliesCaught: Int = 0
    var fashionShowWins: Int = 0
    var lastForageAtMs: Long = 0L

    val unlockedRooms: MutableSet<RoomType> = linkedSetOf(
        RoomType.LIVING_ROOM,
        RoomType.BED_ROOM,
        RoomType.BATH_ROOM
    )
    val visitedRooms: MutableSet<RoomType> = linkedSetOf(RoomType.LIVING_ROOM)
    val activeOrders: MutableList<VillageOrder> = mutableListOf()

    fun maxWaterCapacity(): Int = when (wateringCanLevel.coerceIn(1, 3)) {
        1 -> MAX_WATER
        2 -> 8
        else -> 12
    }

    fun currentWaterSpeedupPercent(): Long = when (wateringCanLevel.coerceIn(1, 3)) {
        1 -> WATER_SPEEDUP_PERCENT
        2 -> 55L
        else -> 70L
    }

    fun currentHarvestYield(): Int = HARVEST_YIELD + (soilCharmLevel.coerceIn(1, 3) - 1)

    fun toolLevel(type: FarmToolType): Int = when (type) {
        FarmToolType.WATERING_CAN -> wateringCanLevel
        FarmToolType.FISHING_ROD -> fishingRodLevel
        FarmToolType.SOIL_CHARM -> soilCharmLevel
    }

    fun toolUpgradeCost(type: FarmToolType): Int? = when (toolLevel(type)) {
        1 -> type.level2Cost
        2 -> type.level3Cost
        else -> null
    }

    fun upgradeTool(type: FarmToolType, availableGold: Int): Int? {
        val cost = toolUpgradeCost(type) ?: return null
        if (availableGold < cost) return null
        when (type) {
            FarmToolType.WATERING_CAN -> {
                wateringCanLevel = (wateringCanLevel + 1).coerceAtMost(3)
                waterCharges = maxWaterCapacity()
            }
            FarmToolType.FISHING_ROD -> fishingRodLevel = (fishingRodLevel + 1).coerceAtMost(3)
            FarmToolType.SOIL_CHARM -> soilCharmLevel = (soilCharmLevel + 1).coerceAtMost(3)
        }
        addXp(25)
        return cost
    }

    fun totalToolUpgrades(): Int =
        (wateringCanLevel - 1) + (fishingRodLevel - 1) + (soilCharmLevel - 1)

    fun xpForNextLevel(): Int = xpRequiredForLevel(level)

    fun addXp(amount: Int): Int {
        if (amount <= 0) return 0
        val effective = if (currentWeather == FarmWeather.RAINBOW) (amount * 3) / 2 else amount
        xp += effective
        var gained = 0
        while (xp >= xpRequiredForLevel(level)) {
            xp -= xpRequiredForLevel(level)
            level += 1
            gained += 1
        }
        return gained
    }

    fun tickWeatherCycle(random: Random = Random.Default): Boolean {
        weatherActionTick += 1
        if (weatherActionTick < 5) return false
        weatherActionTick = 0
        seasonShiftTick += 1
        if (seasonShiftTick >= 3) {
            seasonShiftTick = 0
            currentSeason = currentSeason.next()
        }
        val roll = random.nextInt(100)
        currentWeather = when {
            roll < 55 -> FarmWeather.SUNNY
            roll < 85 -> FarmWeather.RAINY
            else -> FarmWeather.RAINBOW
        }
        return true
    }

    fun refillWater(): Boolean {
        val cap = maxWaterCapacity()
        if (waterCharges >= cap) return false
        waterCharges = cap
        return true
    }

    fun waterPlot(index: Int, now: Long): Boolean {
        if (waterCharges <= 0) return false
        val plot = plots.getOrNull(index) ?: return false
        if (plot.watered || plot.remainingSeconds(now) <= 0L) return false
        val elapsedMs = (now - plot.plantedAt).coerceAtLeast(0L)
        val remainingMs = (plot.crop.growSeconds * 1000L - elapsedMs).coerceAtLeast(0L)
        val speedupMs = (remainingMs * currentWaterSpeedupPercent()) / 100L
        plots[index] = plot.copy(plantedAt = plot.plantedAt - speedupMs, watered = true)
        waterCharges -= 1
        totalWatered += 1
        addXp(6)
        return true
    }

    fun catchFish(random: Random = Random.Default, bonusMultiplier: Int = 1): PondFish {
        val available = PondFish.entries.filter { it.minLevel <= level }.ifEmpty { listOf(PondFish.SHRIMP) }
        val rodBoost = (fishingRodLevel - 1) * 8
        val weights = available.map { candidate ->
            if (candidate == PondFish.GOLDEN_KOI || candidate == PondFish.TUNA) candidate.weight + rodBoost
            else candidate.weight
        }
        val totalWeight = weights.sum()
        var pick = random.nextInt(totalWeight.coerceAtLeast(1))
        var chosen = available.first()
        for (i in available.indices) {
            if (pick < weights[i]) {
                chosen = available[i]
                break
            }
            pick -= weights[i]
        }
        val qty = bonusMultiplier.coerceAtLeast(1)
        fish[chosen] = (fish[chosen] ?: 0) + qty
        totalFishCaught += qty
        addXp(chosen.xpReward * qty)
        return chosen
    }

    fun catchOceanTreasure(perfectHit: Boolean, random: Random = Random.Default): AnimalProduct {
        val pearlChance = 18 + (fishingRodLevel - 1) * 14 + if (perfectHit) 22 else 0
        val caught = if (random.nextInt(100) < pearlChance) {
            AnimalProduct.SEA_PEARL
        } else {
            AnimalProduct.SEA_CRAB
        }
        val qty = if (perfectHit && caught == AnimalProduct.SEA_CRAB) 2 else 1
        goods[caught] = (goods[caught] ?: 0) + qty
        totalSeaCaught += qty
        addXp(caught.xpReward * qty)
        return caught
    }

    fun forageForest(nowMs: Long, random: Random = Random.Default): AnimalProduct? {
        if (nowMs - lastForageAtMs < FORAGE_COOLDOWN_MS && lastForageAtMs > 0L) return null
        lastForageAtMs = nowMs
        val item = if (random.nextInt(100) < 60) AnimalProduct.FOREST_MUSHROOM else AnimalProduct.WILD_HONEY
        goods[item] = (goods[item] ?: 0) + 1
        totalForestForaged += 1
        addXp(item.xpReward)
        return item
    }

    fun forageCooldownRemainingSec(nowMs: Long): Long {
        if (lastForageAtMs <= 0L) return 0L
        val rem = FORAGE_COOLDOWN_MS - (nowMs - lastForageAtMs).coerceAtLeast(0L)
        return if (rem <= 0L) 0L else (rem + 999L) / 1000L
    }

    // ---- Livestock Ranching ----
    fun unlockChickenCoop(gold: Int): Int? {
        if (chickenUnlocked || gold < CHICKEN_UNLOCK_COST) return null
        chickenUnlocked = true
        addXp(20)
        return CHICKEN_UNLOCK_COST
    }

    fun unlockCowPasture(gold: Int): Int? {
        if (cowUnlocked || gold < COW_UNLOCK_COST) return null
        cowUnlocked = true
        addXp(28)
        return COW_UNLOCK_COST
    }

    fun chickenRemainingSeconds(nowMs: Long): Long {
        if (!chickenUnlocked || chickenFedAt <= 0L) return -1L
        return ((CHICKEN_PRODUCE_SEC * 1000L - (nowMs - chickenFedAt).coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
    }

    fun cowRemainingSeconds(nowMs: Long): Long {
        if (!cowUnlocked || cowFedAt <= 0L) return -1L
        return ((COW_PRODUCE_SEC * 1000L - (nowMs - cowFedAt).coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
    }

    fun feedChicken(nowMs: Long): Boolean {
        if (!chickenUnlocked || chickenFedAt > 0L) return false
        val feedCrop = listOf(FarmCrop.OATS, FarmCrop.CORN, FarmCrop.CARROT).firstOrNull { (produce[it] ?: 0) > 0 }
            ?: return false
        produce[feedCrop] = (produce[feedCrop] ?: 1) - 1
        chickenFedAt = nowMs.coerceAtLeast(1L)
        addXp(8)
        return true
    }

    fun collectEggs(nowMs: Long): Int {
        if (chickenRemainingSeconds(nowMs) != 0L) return 0
        chickenFedAt = 0L
        val qty = 2
        goods[AnimalProduct.EGG] = (goods[AnimalProduct.EGG] ?: 0) + qty
        totalRanchCollected += qty
        addXp(AnimalProduct.EGG.xpReward * qty)
        return qty
    }

    fun feedCow(nowMs: Long): Boolean {
        if (!cowUnlocked || cowFedAt > 0L) return false
        val feedCrop = listOf(FarmCrop.CAT_GRASS, FarmCrop.CARROT, FarmCrop.CORN).firstOrNull { (produce[it] ?: 0) > 0 }
            ?: return false
        produce[feedCrop] = (produce[feedCrop] ?: 1) - 1
        cowFedAt = nowMs.coerceAtLeast(1L)
        addXp(10)
        return true
    }

    fun collectMilk(nowMs: Long): Int {
        if (cowRemainingSeconds(nowMs) != 0L) return 0
        cowFedAt = 0L
        val qty = 2
        goods[AnimalProduct.MILK] = (goods[AnimalProduct.MILK] ?: 0) + qty
        totalRanchCollected += qty
        addXp(AnimalProduct.MILK.xpReward * qty)
        return qty
    }

    // ---- Villager Friendship & Companion Cats ----
    fun heartsFor(npc: VillagerNpc): Int = (villagerHearts[npc] ?: 0).coerceIn(0, 5)

    fun pointsFor(npc: VillagerNpc): Int = (villagerPoints[npc] ?: 0).coerceAtLeast(0)

    fun addVillagerAffinity(npc: VillagerNpc, points: Int): Boolean {
        if (points <= 0) return false
        var curHearts = heartsFor(npc)
        if (curHearts >= 5) return false
        var curPts = pointsFor(npc) + points
        var heartUp = false
        while (curHearts < 5 && curPts >= VillagerNpc.maxPointsForHeart(curHearts)) {
            curPts -= VillagerNpc.maxPointsForHeart(curHearts)
            curHearts += 1
            heartUp = true
        }
        villagerHearts[npc] = curHearts
        villagerPoints[npc] = if (curHearts >= 5) 0 else curPts
        addXp(points / 2 + 4)
        return heartUp
    }

    fun adoptCompanion(spec: CompanionCatSpec, availableGold: Int, freeByChapter: Boolean = false): Int? {
        if (spec in adoptedCompanions) return null
        val cost = if (freeByChapter) 0 else spec.adoptCostGold
        if (availableGold < cost) return null
        adoptedCompanions.add(spec)
        addXp(35)
        return cost
    }

    fun fillBowl(uid: Long, meal: FarmMeal): Boolean {
        if (uid <= 0 || uid in bowls || !consume(meal)) return false
        bowls[uid] = meal
        totalMealsFed += 1
        addXp(8)
        return true
    }

    fun returnBowlFood(uid: Long) {
        val meal = bowls.remove(uid) ?: return
        meals[meal] = (meals[meal] ?: 0) + 1
    }

    fun plant(index: Int, crop: FarmCrop, gold: Int, now: Long): Boolean {
        if (crop.minLevel > level) return false
        if (index !in tilled || index !in plots.indices || plots[index] != null || gold < crop.seedPrice) return false
        tilled.remove(index)
        val autoRainWater = currentWeather == FarmWeather.RAINY
        val plantedTimestamp = if (autoRainWater) {
            now - (crop.growSeconds * 1000L * WATER_SPEEDUP_PERCENT) / 100L
        } else {
            now
        }
        plots[index] = FarmPlot(crop, plantedTimestamp, watered = autoRainWater)
        return true
    }

    fun harvest(index: Int, now: Long): FarmCrop? {
        val plot = plots.getOrNull(index) ?: return null
        if (plot.remainingSeconds(now) > 0) return null
        plots[index] = null
        val yieldCount = currentHarvestYield()
        produce[plot.crop] = (produce[plot.crop] ?: 0) + yieldCount
        totalHarvested += 1
        harvestedByCrop[plot.crop] = (harvestedByCrop[plot.crop] ?: 0) + yieldCount
        val seasonBonusXp = if (plot.crop.bestSeason == currentSeason) 4 else 0
        addXp(plot.crop.xpReward + seasonBonusXp)
        return plot.crop
    }

    fun canCook(meal: FarmMeal): Boolean {
        if (meal.minLevel > level) return false
        val cropsOk = meal.ingredients.all { (crop, count) -> (produce[crop] ?: 0) >= count }
        val fishOk = meal.fishIngredients.all { (f, count) -> (fish[f] ?: 0) >= count }
        val specialOk = meal.specialIngredients.all { (s, count) -> (goods[s] ?: 0) >= count }
        return cropsOk && fishOk && specialOk
    }

    fun cook(meal: FarmMeal): Boolean {
        if (!canCook(meal)) return false
        meal.ingredients.forEach { (crop, count) -> produce[crop] = (produce[crop] ?: 0) - count }
        meal.fishIngredients.forEach { (f, count) -> fish[f] = (fish[f] ?: 0) - count }
        meal.specialIngredients.forEach { (s, count) -> goods[s] = (goods[s] ?: 0) - count }
        meals[meal] = (meals[meal] ?: 0) + 1
        totalCooked += 1
        if (meal.isSeafood) seafoodCooked += 1
        if (meal.specialIngredients.isNotEmpty()) ranchMealsCooked += 1
        addXp(14 + if (meal.isSeafood || meal.specialIngredients.isNotEmpty()) 10 else 0)
        return true
    }

    fun consume(meal: FarmMeal): Boolean {
        val count = meals[meal] ?: 0
        if (count <= 0) return false
        meals[meal] = count - 1
        return true
    }

    fun recordRoomVisited(room: RoomType) {
        visitedRooms.add(room)
    }

    fun recordCatCareAction(): Int {
        totalCatCareActions += 1
        return addXp(6)
    }

    fun isRoomUnlocked(room: RoomType): Boolean = room in unlockedRooms

    fun unlockRoomWithGold(room: RoomType, currentGold: Int): Int? {
        if (room in unlockedRooms) return null
        val cost = room.unlockGoldCost
        if (currentGold < cost) return null
        unlockedRooms.add(room)
        addXp(25)
        return cost
    }

    fun ensureOrdersFilled(random: Random = Random.Default) {
        while (activeOrders.size < ORDER_SLOTS) {
            activeOrders.add(StoryProgression.generateOrder(nextOrderId++, level, random, this))
        }
    }

    companion object {
        const val HARVEST_YIELD = 3
        const val MAX_WATER = 4
        const val WATER_SPEEDUP_PERCENT = 40L
        const val ORDER_SLOTS = 3
        const val CHICKEN_UNLOCK_COST = 180
        const val COW_UNLOCK_COST = 320
        const val CHICKEN_PRODUCE_SEC = 50L
        const val COW_PRODUCE_SEC = 75L
        const val FORAGE_COOLDOWN_MS = 25_000L

        fun xpRequiredForLevel(lvl: Int): Int = 60 + (lvl.coerceAtLeast(1) - 1) * 45
    }
}
