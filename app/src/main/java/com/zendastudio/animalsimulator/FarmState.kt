package com.zendastudio.animalsimulator

import kotlin.random.Random

enum class CropRarity(val badge: String, val orderPremiumMultiplier: Float) {
    COMMON("", 1.0f),
    UNCOMMON("🌿 Vụ giờ", 1.18f),
    RARE("💎 Quý hiếm", 1.50f),
    LEGENDARY("👑 Huyền thoại", 1.85f)
}

enum class FarmCrop(
    val title: String,
    val icon: String,
    val seedPrice: Int,
    val growSeconds: Int,
    val minLevel: Int = 1,
    val xpReward: Int = 10,
    val harvestYield: Int = 2,
    val rarity: CropRarity = CropRarity.COMMON
) {
    CAT_GRASS("Cỏ mèo", "🌿", 10, 180, 1, 8, 2, CropRarity.COMMON),
    CARROT("Cà rốt", "🥕", 12, 300, 1, 10, 2, CropRarity.COMMON),
    OATS("Yến mạch", "🌾", 15, 900, 1, 14, 3, CropRarity.COMMON),
    CORN("Bắp", "🌽", 20, 1800, 1, 18, 2, CropRarity.COMMON),
    SUNFLOWER("Hoa hướng dương", "🌻", 28, 3600, 1, 26, 2, CropRarity.UNCOMMON),
    TOMATO("Cà chua", "🍅", 30, 3600, 2, 28, 2, CropRarity.UNCOMMON),
    PUMPKIN("Bí đỏ", "🎃", 42, 7200, 1, 38, 2, CropRarity.UNCOMMON),
    TULIP("Hoa tulip", "🌷", 45, 7200, 2, 40, 2, CropRarity.UNCOMMON),
    SWEET_POTATO("Khoai lang mật", "🍠", 62, 10800, 3, 56, 2, CropRarity.RARE),
    GARDEN_ROSE("Hoa hồng vườn", "🌹", 76, 14400, 3, 68, 2, CropRarity.RARE),
    STRAWBERRY("Dâu tây quý", "🍓", 88, 14400, 4, 78, 2, CropRarity.RARE),
    ROYAL_CATNIP("Bạc hà hoàng gia", "✨", 165, 86400, 5, 190, 1, CropRarity.LEGENDARY);

    val isRare: Boolean get() = rarity == CropRarity.RARE || rarity == CropRarity.LEGENDARY

    /** Balanced per-unit raw crop value used to keep order & meal pricing inflation-free. */
    val unitValue: Int get() = ((seedPrice + harvestYield - 1) / harvestYield).coerceAtLeast(5)

    /** Value per harvested unit when fulfilled in Village Orders (rewards patience on 1h-24h crops). */
    val orderUnitValue: Int get() = (unitValue * rarity.orderPremiumMultiplier).toInt().coerceAtLeast(unitValue + 2)

    companion object {
        fun formatDuration(totalSeconds: Long): String {
            val sec = totalSeconds.coerceAtLeast(0L)
            if (sec == 0L) return "Xong"
            val days = sec / 86400L
            val hours = (sec % 86400L) / 3600L
            val mins = (sec % 3600L) / 60L
            val remSec = sec % 60L
            return when {
                days > 0L && hours > 0L -> "${days} ngày ${hours}g"
                days > 0L -> "$days ngày"
                hours > 0L && mins > 0L -> "${hours}g ${mins}p"
                hours > 0L -> "${hours}g"
                mins > 0L && remSec > 0L -> "${mins}p ${remSec}s"
                mins > 0L -> "${mins}p"
                else -> "${remSec}s"
            }
        }
    }
}

enum class PondFish(
    val title: String,
    val icon: String,
    val minLevel: Int,
    val weight: Int,
    val xpReward: Int,
    val baseValue: Int
) {
    SHRIMP("Tôm sông", "🦐", 1, 42, 9, 10),
    SALMON("Cá hồi", "🐟", 1, 32, 13, 16),
    TUNA("Cá ngừ", "🐠", 2, 19, 18, 24),
    GOLDEN_KOI("Cá chép vàng", "🐡", 4, 7, 32, 42)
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
    ),
    WARM_KITTEN_MILK(
        "Sữa ấm mèo con", "🍼",
        mapOf(FarmCrop.OATS to 1),
        28, 18, 22,
        minLevel = 1
    );

    val price: Int
        get() {
            val cropCost = ingredients.entries.sumOf { (c, n) -> c.unitValue * n }
            val fishCost = fishIngredients.entries.sumOf { (f, n) -> f.baseValue * n }
            return (cropCost + fishCost + 8 + minLevel * 3).coerceAtLeast(16)
        }
    val isSeafood: Boolean get() = fishIngredients.isNotEmpty()
}

enum class FarmPlotZone(
    val zoneIndex: Int,
    val title: String,
    val unlockCost: Int
) {
    CENTER(0, "Khu Vườn Chính", 0),
    WEST(1, "Khu Vườn Tây", 220),
    EAST(2, "Khu Vườn Đông", 380),
    SOUTH(3, "Khu Vườn Nam", 560);

    val plotRange: IntRange get() = (zoneIndex * PLOTS_PER_ZONE) until ((zoneIndex + 1) * PLOTS_PER_ZONE)

    companion object {
        const val PLOTS_PER_ZONE = 6
        fun fromId(id: String): FarmPlotZone? = entries.find { it.name == id }
    }
}

enum class FlowerBouquetRecipe(
    val title: String,
    val icon: String,
    val rewardItem: GameItemType,
    val flowers: Map<FarmCrop, Int>,
    val xpReward: Int
) {
    SUNFLOWER_JAR(
        "Bình Hoa Hướng Dương",
        "🌻",
        GameItemType.SUNFLOWER_VASE,
        mapOf(FarmCrop.SUNFLOWER to 2),
        24
    ),
    TULIP_LAVENDER_POT(
        "Chậu Tulip & Oải Hương",
        "🌷",
        GameItemType.LAVENDER,
        mapOf(FarmCrop.TULIP to 2, FarmCrop.SUNFLOWER to 1),
        32
    ),
    GARDEN_ROSE_POT(
        "Chậu Hoa Hồng Trang Trí",
        "🌹",
        GameItemType.POTTED_PLANT,
        mapOf(FarmCrop.GARDEN_ROSE to 2, FarmCrop.TULIP to 1),
        42
    )
}

data class FarmPlot(val crop: FarmCrop, val plantedAt: Long, val watered: Boolean = false) {
    fun remainingSeconds(now: Long): Long =
        ((crop.growSeconds * 1000L - (now - plantedAt).coerceAtLeast(0) + 999) / 1000).coerceAtLeast(0)
}

/** Pure game rules; callers persist successful changes together with the player's gold/stats. */
class FarmState(
    val plots: MutableList<FarmPlot?> = MutableList(TOTAL_PLOTS) { null },
    val produce: MutableMap<FarmCrop, Int> = mutableMapOf(),
    val meals: MutableMap<FarmMeal, Int> = mutableMapOf(),
    val tilled: MutableSet<Int> = mutableSetOf(),
    val fish: MutableMap<PondFish, Int> = mutableMapOf(),
    val unlockedZones: MutableSet<FarmPlotZone> = linkedSetOf(FarmPlotZone.CENTER)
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

    fun zoneForPlot(index: Int): FarmPlotZone? = FarmPlotZone.entries.find { index in it.plotRange }

    fun isPlotUnlocked(index: Int): Boolean = zoneForPlot(index)?.let { it in unlockedZones } == true

    fun unlockZone(zone: FarmPlotZone, currentGold: Int): Int? {
        if (zone in unlockedZones) return null
        if (currentGold < zone.unlockCost) return null
        unlockedZones.add(zone)
        addXp(30)
        return zone.unlockCost
    }

    fun plant(index: Int, crop: FarmCrop, gold: Int, now: Long): Boolean {
        if (crop.minLevel > level || !isPlotUnlocked(index)) return false
        if (index !in tilled || index !in plots.indices || plots[index] != null || gold < crop.seedPrice) return false
        tilled.remove(index)
        plots[index] = FarmPlot(crop, now, watered = false)
        return true
    }

    fun harvest(index: Int, now: Long): FarmCrop? {
        val plot = plots.getOrNull(index) ?: return null
        if (plot.remainingSeconds(now) > 0) return null
        plots[index] = null
        val yieldCount = plot.crop.harvestYield
        produce[plot.crop] = (produce[plot.crop] ?: 0) + yieldCount
        totalHarvested += 1
        harvestedByCrop[plot.crop] = (harvestedByCrop[plot.crop] ?: 0) + yieldCount
        addXp(plot.crop.xpReward)
        return plot.crop
    }

    /**
     * Cozy Spring Rain boost (Rewarded Ad placement R3): waters every growing plot and cuts
     * its remaining grow time in half. Returns the number of plots boosted.
     */
    fun triggerSpringRain(now: Long): Int {
        var boosted = 0
        for (i in plots.indices) {
            val plot = plots[i] ?: continue
            val elapsedMs = (now - plot.plantedAt).coerceAtLeast(0L)
            val totalMs = plot.crop.growSeconds * 1000L
            val remainingMs = (totalMs - elapsedMs).coerceAtLeast(0L)
            if (remainingMs > 0L) {
                val shiftMs = (remainingMs / 2L).coerceAtLeast(1000L)
                plots[i] = plot.copy(plantedAt = plot.plantedAt - shiftMs, watered = true)
                boosted++
            }
        }
        if (boosted > 0) {
            addXp(10)
        }
        return boosted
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

    fun canCraftBouquet(recipe: FlowerBouquetRecipe): Boolean =
        recipe.flowers.all { (crop, count) -> (produce[crop] ?: 0) >= count }

    fun craftBouquet(recipe: FlowerBouquetRecipe): GameItemType? {
        if (!canCraftBouquet(recipe)) return null
        recipe.flowers.forEach { (crop, count) ->
            produce[crop] = ((produce[crop] ?: 0) - count).coerceAtLeast(0)
        }
        addXp(recipe.xpReward)
        return recipe.rewardItem
    }

    fun consumeProduce(crop: FarmCrop, count: Int = 1): Boolean {
        val have = produce[crop] ?: 0
        if (count <= 0 || have < count) return false
        produce[crop] = have - count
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
        const val TOTAL_PLOTS = 24
        const val HARVEST_YIELD = 2
        const val MAX_WATER = 4
        const val WATER_SPEEDUP_PERCENT = 40L
        const val ORDER_SLOTS = 3

        fun xpRequiredForLevel(lvl: Int): Int {
            val n = (lvl.coerceAtLeast(1) - 1)
            return 65 + n * 55 + n * n * 10
        }
    }
}
