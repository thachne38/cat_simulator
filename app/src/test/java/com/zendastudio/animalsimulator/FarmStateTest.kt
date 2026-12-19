package com.zendastudio.animalsimulator

import org.junit.Assert.*
import org.junit.Test

class FarmStateTest {
    @Test fun oneServingCanOnlyFillOneEmptyBowl() {
        val farm = FarmState()
        val meal = FarmMeal.OAT_BITES
        farm.meals[meal] = 2
        assertTrue(farm.fillBowl(1, meal))
        assertFalse(farm.fillBowl(1, meal))
        assertTrue(farm.fillBowl(2, meal))
        assertFalse(farm.fillBowl(3, meal))
        farm.returnBowlFood(1)
        farm.returnBowlFood(1)
        assertEquals(1, farm.meals[meal])
        assertEquals(mapOf(2L to meal), farm.bowls)
    }
    @Test fun plantingRejectsOccupiedPlotsAndInsufficientGold() {
        val farm = FarmState()
        val price = FarmCrop.CARROT.seedPrice
        assertFalse(farm.plant(0, FarmCrop.CARROT, price - 1, 1000))
        assertNull(farm.plots[0])
        assertFalse(farm.plant(0, FarmCrop.CARROT, price, 1000))
        farm.tilled.add(0)
        assertFalse(farm.plant(0, FarmCrop.CARROT, price - 1, 1000))
        assertTrue(farm.plant(0, FarmCrop.CARROT, price, 1000))
        assertFalse(farm.plant(0, FarmCrop.CORN, 100, 2000))
        assertEquals(FarmCrop.CARROT, farm.plots[0]?.crop)
        assertFalse(farm.plant(-1, FarmCrop.CARROT, 100, 1000))
    }

    @Test fun harvestUsesElapsedTimeAndPerCropBalancedYield() {
        val farm = FarmState()
        farm.tilled.add(0)
        farm.plant(0, FarmCrop.CARROT, FarmCrop.CARROT.seedPrice, 1000)
        val growMs = FarmCrop.CARROT.growSeconds * 1000L
        assertNull(farm.harvest(0, 1000 + growMs - 1))
        assertEquals(FarmCrop.CARROT, farm.harvest(0, 1000 + growMs))
        assertEquals(FarmCrop.CARROT.harvestYield, farm.produce[FarmCrop.CARROT])
        assertNull(farm.harvest(0, 1000 + growMs + 500_000L))
        assertEquals(FarmCrop.CARROT.harvestYield, farm.produce[FarmCrop.CARROT])
        assertFalse(farm.plant(0, FarmCrop.PUMPKIN, FarmCrop.PUMPKIN.seedPrice, 1_000_000))
        farm.tilled.add(0)
        assertTrue(farm.plant(0, FarmCrop.PUMPKIN, FarmCrop.PUMPKIN.seedPrice, 1_000_000))
        // Rare endgame crop yields 1 unit & grows in 24h (1 day) to prevent late-game inflation
        assertEquals(1, FarmCrop.ROYAL_CATNIP.harvestYield)
        assertEquals(86400, FarmCrop.ROYAL_CATNIP.growSeconds)
        assertEquals("1 ngày", FarmCrop.formatDuration(86400L))
        assertEquals("4g", FarmCrop.formatDuration(14400L))
        assertEquals("3g 45p", FarmCrop.formatDuration(3 * 3600L + 45 * 60L))
    }

    @Test fun backwardsClockDoesNotCompleteCropEarly() {
        val plot = FarmPlot(FarmCrop.CORN, 5000)
        val growSec = FarmCrop.CORN.growSeconds.toLong()
        assertEquals(growSec, plot.remainingSeconds(0))
        assertEquals(1L, plot.remainingSeconds(5000 + growSec * 1000L - 1))
        assertEquals(0L, plot.remainingSeconds(5000 + growSec * 1000L))
    }

    @Test fun cookingAndFeedingConsumeExactlyOneBatch() {
        val farm = FarmState(produce = mutableMapOf(FarmCrop.CORN to 2))
        assertFalse(farm.cook(FarmMeal.CORN_PORRIDGE))
        assertEquals(2, farm.produce[FarmCrop.CORN])
        assertTrue(farm.meals.isEmpty())
        farm.produce[FarmCrop.CARROT] = 3
        assertTrue(farm.cook(FarmMeal.CORN_PORRIDGE))
        assertEquals(0, farm.produce[FarmCrop.CORN])
        assertEquals(2, farm.produce[FarmCrop.CARROT])
        assertEquals(1, farm.meals[FarmMeal.CORN_PORRIDGE])
        assertTrue(farm.consume(FarmMeal.CORN_PORRIDGE))
        assertFalse(farm.consume(FarmMeal.CORN_PORRIDGE))
        assertEquals(0, farm.meals[FarmMeal.CORN_PORRIDGE])
    }

    @Test fun lockedPlotZonesBlockPlantingUntilUnlockedWithGold() {
        val farm = FarmState()
        assertTrue(farm.isPlotUnlocked(0))
        assertFalse(farm.isPlotUnlocked(6)) // WEST zone starts locked
        assertFalse(farm.isPlotUnlocked(12)) // EAST zone starts locked
        assertFalse(farm.isPlotUnlocked(18)) // SOUTH zone starts locked

        farm.tilled.add(6)
        assertFalse(farm.plant(6, FarmCrop.CARROT, 500, 1000))
        assertNull(farm.unlockZone(FarmPlotZone.WEST, FarmPlotZone.WEST.unlockCost - 1))
        assertEquals(FarmPlotZone.WEST.unlockCost, farm.unlockZone(FarmPlotZone.WEST, FarmPlotZone.WEST.unlockCost))
        assertNull(farm.unlockZone(FarmPlotZone.WEST, 999)) // cannot unlock twice
        assertTrue(farm.isPlotUnlocked(6))
        assertTrue(farm.plant(6, FarmCrop.CARROT, 50, 1000))
    }
}
