package com.zendastudio.animalsimulator

import java.util.Locale

enum class CatLifeStage(
    val id: String,
    val icon: String,
    val title: String,
    val minDay: Int,
    val maxDay: Int,
    val sizeScale: Float,
    val walkSpeedMultiplier: Float,
    val playWeightBonus: Int,
    val napWeightBonus: Int
) {
    BABY_KITTEN(
        id = "baby_kitten",
        icon = "🍼",
        title = "Mèo Con Sữa",
        minDay = 1,
        maxDay = 3,
        sizeScale = 0.58f,
        walkSpeedMultiplier = 1.18f,
        playWeightBonus = 14,
        napWeightBonus = 16
    ),
    TEEN_KITTEN(
        id = "teen_kitten",
        icon = "🧶",
        title = "Mèo Nhỡ Tinh Nghịch",
        minDay = 4,
        maxDay = 9,
        sizeScale = 0.78f,
        walkSpeedMultiplier = 1.12f,
        playWeightBonus = 20,
        napWeightBonus = 4
    ),
    ADULT(
        id = "adult",
        icon = "👑",
        title = "Mèo Trưởng Thành",
        minDay = 10,
        maxDay = Int.MAX_VALUE,
        sizeScale = 1.00f,
        walkSpeedMultiplier = 1.00f,
        playWeightBonus = 0,
        napWeightBonus = 6
    );

    fun nextStage(): CatLifeStage? = when (this) {
        BABY_KITTEN -> TEEN_KITTEN
        TEEN_KITTEN -> ADULT
        ADULT -> null
    }
}

object CatGrowth {
    const val MS_PER_DAY = 86_400_000L
    const val CARE_POINTS_PER_DAY = 30

    /**
     * Computes a cat's age in days (starting at Day 1 when adopted).
     * Advances naturally with real-world calendar days AND gentle daily care milestones.
     */
    fun ageInDays(adoptedAtMs: Long, nowMs: Long, carePoints: Int): Int {
        val realDays = if (adoptedAtMs <= 0L) 0 else ((nowMs - adoptedAtMs).coerceAtLeast(0L) / MS_PER_DAY).toInt()
        val careBonusDays = carePoints.coerceAtLeast(0) / CARE_POINTS_PER_DAY
        return (1 + realDays + careBonusDays).coerceAtLeast(1)
    }

    fun stageForDays(daysOld: Int): CatLifeStage = when {
        daysOld <= CatLifeStage.BABY_KITTEN.maxDay -> CatLifeStage.BABY_KITTEN
        daysOld <= CatLifeStage.TEEN_KITTEN.maxDay -> CatLifeStage.TEEN_KITTEN
        else -> CatLifeStage.ADULT
    }

    fun stageFor(adoptedAtMs: Long, nowMs: Long, carePoints: Int): CatLifeStage =
        stageForDays(ageInDays(adoptedAtMs, nowMs, carePoints))

    /**
     * Progress percentage (0..100) toward the next life stage. Returns 100 for Adult cats.
     */
    fun progressToNextStagePercent(adoptedAtMs: Long, nowMs: Long, carePoints: Int): Int {
        val days = ageInDays(adoptedAtMs, nowMs, carePoints)
        val stage = stageForDays(days)
        val next = stage.nextStage() ?: return 100
        val fractionalSubDay = (carePoints.coerceAtLeast(0) % CARE_POINTS_PER_DAY).toFloat() / CARE_POINTS_PER_DAY
        val span = (next.minDay - stage.minDay).coerceAtLeast(1)
        val progressed = (days - stage.minDay) + fractionalSubDay
        return ((progressed / span) * 100f).toInt().coerceIn(0, 99)
    }

    /**
     * Realistic cat weight in tenths of a kilogram (e.g. 6 -> 0.6 kg, 42 -> 4.2 kg).
     */
    fun weightTenthsKg(daysOld: Int, isFoodie: Boolean = false): Int {
        val baseTenths = when {
            daysOld <= 1 -> 6
            daysOld <= 3 -> 6 + (daysOld - 1) * 3        // 0.6 -> 1.2 kg
            daysOld <= 9 -> 13 + (daysOld - 3) * 3       // 1.3 -> 3.1 kg
            daysOld <= 16 -> 32 + (daysOld - 10) * 2     // 3.2 -> 4.4 kg
            else -> 45
        }
        return baseTenths + if (isFoodie && daysOld >= 4) 3 else 0
    }

    fun formatWeight(daysOld: Int, isFoodie: Boolean = false): String {
        val tenths = weightTenthsKg(daysOld, isFoodie)
        return String.format(Locale.US, "%.1f kg", tenths / 10f)
    }

    /**
     * Soft, easy-to-digest meals especially suited for baby kittens.
     */
    fun isKittenSoftMeal(meal: FarmMeal): Boolean = when (meal) {
        FarmMeal.WARM_KITTEN_MILK,
        FarmMeal.CARROT_MASH,
        FarmMeal.CORN_PORRIDGE,
        FarmMeal.PUMPKIN_SOUP,
        FarmMeal.SHRIMP_NOODLES -> true
        else -> false
    }
}
