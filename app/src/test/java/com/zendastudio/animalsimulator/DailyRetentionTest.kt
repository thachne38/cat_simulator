package com.zendastudio.animalsimulator

import org.junit.Assert.*
import org.junit.Test

class DailyRetentionTest {

    @Test
    fun checkInAdvancesStreakAndRejectsDuplicateSameDayClaim() {
        val state = DailyRetentionState()
        val day1 = 20261212
        assertTrue(state.canCheckInToday(day1))
        assertTrue(state.hasUnclaimedRewards(day1))

        val r1 = state.claimDailyCheckIn(day1)
        assertNotNull(r1)
        assertEquals(1, r1!!.dayNumber)
        assertEquals(40, r1.gold)
        assertFalse(state.canCheckInToday(day1))
        assertNull(state.claimDailyCheckIn(day1))

        // Next calendar day allows Day 2 check-in (2 Warm Kitten Milk)
        val day2 = 20261213
        assertTrue(state.canCheckInToday(day2))
        val r2 = state.claimDailyCheckIn(day2)
        assertNotNull(r2)
        assertEquals(2, r2!!.dayNumber)
        assertEquals(FarmMeal.WARM_KITTEN_MILK, r2.bonusMeal)
        assertEquals(2, r2.bonusMealQty)
    }

    @Test
    fun dailyTasksResetOnNewCalendarDayAndClaimOnce() {
        val state = DailyRetentionState()
        val day1 = 20261212
        assertFalse(state.canClaimTask(DailyTaskKind.CARE_CAT, day1))

        state.recordTaskProgress(DailyTaskKind.CARE_CAT, day1, 2)
        assertEquals(2, state.progressOf(DailyTaskKind.CARE_CAT, day1))
        assertFalse(state.canClaimTask(DailyTaskKind.CARE_CAT, day1))

        state.recordTaskProgress(DailyTaskKind.CARE_CAT, day1, 5)
        assertEquals(DailyTaskKind.CARE_CAT.target, state.progressOf(DailyTaskKind.CARE_CAT, day1))
        assertTrue(state.canClaimTask(DailyTaskKind.CARE_CAT, day1))
        assertTrue(state.claimTask(DailyTaskKind.CARE_CAT, day1))
        assertFalse(state.claimTask(DailyTaskKind.CARE_CAT, day1))

        // New day clears progress & claimed flags
        val day2 = 20261213
        assertEquals(0, state.progressOf(DailyTaskKind.CARE_CAT, day2))
        assertFalse(state.canClaimTask(DailyTaskKind.CARE_CAT, day2))
    }

    @Test
    fun flowerGiftingRaisesParkFriendshipAndDiscountTiers() {
        val state = DailyRetentionState()
        assertEquals(0, state.parkDiscountPercent())
        assertEquals(1, state.parkFriendshipLevel())

        state.giftFlowerToParkNpc(FarmCrop.GARDEN_ROSE) // +22
        state.giftFlowerToParkNpc(FarmCrop.SUNFLOWER)   // +12 => 34
        assertEquals(15, state.parkDiscountPercent())

        state.giftFlowerToParkNpc(FarmCrop.GARDEN_ROSE) // +22 => 56
        assertEquals(25, state.parkDiscountPercent())

        state.giftFlowerToParkNpc(FarmCrop.GARDEN_ROSE) // +22 => 78
        state.giftFlowerToParkNpc(FarmCrop.SUNFLOWER)   // +12 => 90
        assertEquals(35, state.parkDiscountPercent())
        assertEquals(5, state.parkFriendshipLevel())
    }

    @Test
    fun flowerBouquetCraftingConsumesFlowersAndGrantsDecorItem() {
        val farm = FarmState()
        assertFalse(farm.canCraftBouquet(FlowerBouquetRecipe.SUNFLOWER_JAR))
        farm.produce[FarmCrop.SUNFLOWER] = 2
        assertTrue(farm.canCraftBouquet(FlowerBouquetRecipe.SUNFLOWER_JAR))
        val crafted = farm.craftBouquet(FlowerBouquetRecipe.SUNFLOWER_JAR)
        assertEquals(GameItemType.SUNFLOWER_VASE, crafted)
        assertEquals(0, farm.produce[FarmCrop.SUNFLOWER])
    }

    @Test
    fun atmosphereEngineMapsHoursAndWeatherModesCorrectly() {
        assertEquals(TimeAtmosphere.MORNING, AtmosphereEngine.timeAtmosphereForHour(7))
        assertEquals(TimeAtmosphere.DAY, AtmosphereEngine.timeAtmosphereForHour(12))
        assertEquals(TimeAtmosphere.GOLDEN_HOUR, AtmosphereEngine.timeAtmosphereForHour(17))
        assertTrue(AtmosphereEngine.timeAtmosphereForHour(17).warmLanterns)
        assertEquals(TimeAtmosphere.TWILIGHT, AtmosphereEngine.timeAtmosphereForHour(22))
        assertTrue(AtmosphereEngine.timeAtmosphereForHour(22).warmLanterns)

        AtmosphereEngine.weatherPreference = CozyWeather.GENTLE_RAIN
        assertEquals(CozyWeather.GENTLE_RAIN, AtmosphereEngine.resolveActiveWeather(0L))
        AtmosphereEngine.weatherPreference = CozyWeather.AUTO
    }
}
