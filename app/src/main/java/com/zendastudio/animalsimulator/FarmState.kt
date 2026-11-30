package com.zendastudio.animalsimulator

import kotlin.random.Random

enum class FarmCrop(
    val title: String,
    val icon: String,
    val seedPrice: Int,
    val growSeconds: Int,
    val minLevel: Int = 1,
    val xpReward: Int = 10
) {
    CARROT("Cà rốt", "🥕", 8, 60, 1, 8),
    CORN("Bắp", "🌽", 12, 120, 1, 12),
    PUMPKIN("Bí đỏ", "🎃", 16, 180, 1, 16),
    OATS("Yến mạch", "🌾", 10, 120, 1, 10),
    CAT_GRASS("Cỏ mèo", "🌿", 7, 60, 1, 8),
    TOMATO("Cà chua", "🍅", 14, 90, 2, 15),
    SWEET_POTATO("Khoai lang", "🍠", 18, 150, 3, 20),
    STRAWBERRY("Dâu tây", "🍓", 24, 180, 4, 26),
    ROYAL_CATNIP("Bạc hà hoàng gia", "✨", 30, 210, 5, 34)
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
    TUNA_POTATO_PIE(
        "Bánh cá ngừ khoai lang", "🥧",
        mapOf(FarmCrop.SWEET_POTATO to 1, FarmCrop.CORN to 1),
        62, 30, 28,
        fishIngredients = mapOf(PondFish.TUNA to 1),
        minLevel = 3
    ),
    BERRY_CATNIP_CAKE(
        "Bánh kem dâu bạc hà", "🍰",
        mapOf(FarmCrop.STRAWBERRY to 2, FarmCrop.ROYAL_CATNIP to 1),
        68, 35, 42,
        minLevel = 5
    );

    val price: Int get() = nutrition + 5 + fishIngredients.entries.sumOf { (f, n) -> f.baseValue * n / 2 }
    val isSeafood: Boolean get() = fishIngredients.isNotEmpty()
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
    val fish: MutableMap<PondFish, Int> = mutableMapOf()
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
    var totalFishCaught: Int = 0
    var totalMealsFed: Int = 0
    var totalCatCareActions: Int = 0
    var ordersCompleted: Int = 0
    var prestigeClaimedAtOrders: Int = 0
    var currentChapterIndex: Int = 0
    var nextOrderId: Int = 1

    val unlockedRooms: MutableSet<RoomType> = linkedSetOf(
        RoomType.LIVING_ROOM,
        RoomType.BED_ROOM,
        RoomType.BATH_ROOM
    )
    val visitedRooms: MutableSet<RoomType> = linkedSetOf(RoomType.LIVING_ROOM)
    val activeOrders: MutableList<VillageOrder> = mutableListOf()

    fun xpForNextLevel(): Int = xpRequiredForLevel(level)

    fun addXp(amount: Int): Int {
        if (amount <= 0) return 0
        xp += amount
        var gained = 0
        while (xp >= xpRequiredForLevel(level)) {
            xp -= xpRequiredForLevel(level)
            level += 1
            gained += 1
        }
        return gained
    }

    fun refillWater(): Boolean {
        if (waterCharges >= MAX_WATER) return false
        waterCharges = MAX_WATER
        return true
    }

    fun waterPlot(index: Int, now: Long): Boolean {
        if (waterCharges <= 0) return false
        val plot = plots.getOrNull(index) ?: return false
        if (plot.watered || plot.remainingSeconds(now) <= 0L) return false
        val elapsedMs = (now - plot.plantedAt).coerceAtLeast(0L)
        val remainingMs = (plot.crop.growSeconds * 1000L - elapsedMs).coerceAtLeast(0L)
        val speedupMs = (remainingMs * WATER_SPEEDUP_PERCENT) / 100L
        plots[index] = plot.copy(plantedAt = plot.plantedAt - speedupMs, watered = true)
        waterCharges -= 1
        totalWatered += 1
        addXp(6)
        return true
    }

    fun catchFish(random: Random = Random.Default): PondFish {
        val available = PondFish.entries.filter { it.minLevel <= level }.ifEmpty { listOf(PondFish.SHRIMP) }
        val totalWeight = available.sumOf { it.weight }
        var pick = random.nextInt(totalWeight)
        var chosen = available.first()
        for (candidate in available) {
            if (pick < candidate.weight) {
                chosen = candidate
                break
            }
            pick -= candidate.weight
        }
        fish[chosen] = (fish[chosen] ?: 0) + 1
        totalFishCaught += 1
        addXp(chosen.xpReward)
        return chosen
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
        plots[index] = FarmPlot(crop, now, watered = false)
        return true
    }

    fun harvest(index: Int, now: Long): FarmCrop? {
        val plot = plots.getOrNull(index) ?: return null
        if (plot.remainingSeconds(now) > 0) return null
        plots[index] = null
        produce[plot.crop] = (produce[plot.crop] ?: 0) + HARVEST_YIELD
        totalHarvested += 1
        harvestedByCrop[plot.crop] = (harvestedByCrop[plot.crop] ?: 0) + HARVEST_YIELD
        addXp(plot.crop.xpReward)
        return plot.crop
    }

    fun canCook(meal: FarmMeal): Boolean {
        if (meal.minLevel > level) return false
        val cropsOk = meal.ingredients.all { (crop, count) -> (produce[crop] ?: 0) >= count }
        val fishOk = meal.fishIngredients.all { (f, count) -> (fish[f] ?: 0) >= count }
        return cropsOk && fishOk
    }

    fun cook(meal: FarmMeal): Boolean {
        if (!canCook(meal)) return false
        meal.ingredients.forEach { (crop, count) -> produce[crop] = (produce[crop] ?: 0) - count }
        meal.fishIngredients.forEach { (f, count) -> fish[f] = (fish[f] ?: 0) - count }
        meals[meal] = (meals[meal] ?: 0) + 1
        totalCooked += 1
        if (meal.isSeafood) seafoodCooked += 1
        addXp(14 + if (meal.isSeafood) 8 else 0)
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
            activeOrders.add(StoryProgression.generateOrder(nextOrderId++, level, random))
        }
    }

    companion object {
        const val HARVEST_YIELD = 3
        const val MAX_WATER = 4
        const val WATER_SPEEDUP_PERCENT = 40L
        const val ORDER_SLOTS = 3

        fun xpRequiredForLevel(lvl: Int): Int = 60 + (lvl.coerceAtLeast(1) - 1) * 45
    }
}
