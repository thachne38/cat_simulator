package com.zendastudio.animalsimulator

enum class FarmCrop(val title: String, val icon: String, val seedPrice: Int, val growSeconds: Int) {
    CARROT("Cà rốt", "🥕", 8, 60),
    CORN("Bắp", "🌽", 12, 120),
    PUMPKIN("Bí đỏ", "🎃", 16, 180),
    OATS("Yến mạch", "🌾", 10, 120),
    CAT_GRASS("Cỏ mèo", "🌿", 7, 60)
}

enum class FarmMeal(
    val title: String, val icon: String, val ingredients: Map<FarmCrop, Int>,
    val nutrition: Int, val energy: Int, val happiness: Int
) {
    CARROT_MASH("Cà rốt nghiền", "🥣", mapOf(FarmCrop.CARROT to 2), 15, 5, 3),
    CORN_PORRIDGE("Cháo bắp", "🍲", mapOf(FarmCrop.CORN to 2, FarmCrop.CARROT to 1), 30, 12, 6),
    PUMPKIN_SOUP("Súp bí đỏ", "🍵", mapOf(FarmCrop.PUMPKIN to 2, FarmCrop.CORN to 1), 45, 20, 10),
    OAT_BITES("Bánh yến mạch", "🍪", mapOf(FarmCrop.OATS to 2), 22, 8, 6),
    GRASS_TREATS("Snack cỏ mèo", "🍘", mapOf(FarmCrop.CAT_GRASS to 2, FarmCrop.OATS to 1), 18, 5, 12),
    PUMPKIN_KIBBLE("Hạt bí đỏ", "🫘", mapOf(FarmCrop.PUMPKIN to 1, FarmCrop.OATS to 2), 35, 10, 7);

    val price: Int get() = nutrition + 5
}

data class FarmPlot(val crop: FarmCrop, val plantedAt: Long) {
    fun remainingSeconds(now: Long): Long =
        ((crop.growSeconds * 1000L - (now - plantedAt).coerceAtLeast(0) + 999) / 1000).coerceAtLeast(0)
}

/** Pure game rules; callers persist successful changes together with the player's gold/stats. */
class FarmState(
    val plots: MutableList<FarmPlot?> = MutableList(6) { null },
    val produce: MutableMap<FarmCrop, Int> = mutableMapOf(),
    val meals: MutableMap<FarmMeal, Int> = mutableMapOf(),
    val tilled: MutableSet<Int> = mutableSetOf()
) {
    val bowls = mutableMapOf<Long, FarmMeal>()

    fun fillBowl(uid: Long, meal: FarmMeal): Boolean {
        if (uid <= 0 || uid in bowls || !consume(meal)) return false
        bowls[uid] = meal
        return true
    }

    fun returnBowlFood(uid: Long) {
        val meal = bowls.remove(uid) ?: return
        meals[meal] = (meals[meal] ?: 0) + 1
    }

    fun plant(index: Int, crop: FarmCrop, gold: Int, now: Long): Boolean {
        if (index !in tilled || index !in plots.indices || plots[index] != null || gold < crop.seedPrice) return false
        tilled.remove(index)
        plots[index] = FarmPlot(crop, now)
        return true
    }

    fun harvest(index: Int, now: Long): FarmCrop? {
        val plot = plots.getOrNull(index) ?: return null
        if (plot.remainingSeconds(now) > 0) return null
        plots[index] = null
        produce[plot.crop] = (produce[plot.crop] ?: 0) + HARVEST_YIELD
        return plot.crop
    }

    fun canCook(meal: FarmMeal): Boolean = meal.ingredients.all { (crop, count) ->
        (produce[crop] ?: 0) >= count
    }

    fun cook(meal: FarmMeal): Boolean {
        if (!canCook(meal)) return false
        meal.ingredients.forEach { (crop, count) -> produce[crop] = (produce[crop] ?: 0) - count }
        meals[meal] = (meals[meal] ?: 0) + 1
        return true
    }

    fun consume(meal: FarmMeal): Boolean {
        val count = meals[meal] ?: 0
        if (count <= 0) return false
        meals[meal] = count - 1
        return true
    }

    companion object { const val HARVEST_YIELD = 3 }
}
