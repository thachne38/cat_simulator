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
        assertFalse(farm.plant(0, FarmCrop.CARROT, 9, 1000))
        assertNull(farm.plots[0])
        assertFalse(farm.plant(0, FarmCrop.CARROT, 10, 1000))
        farm.tilled.add(0)
        assertFalse(farm.plant(0, FarmCrop.CARROT, 9, 1000))
        assertTrue(farm.plant(0, FarmCrop.CARROT, 10, 1000))
        assertFalse(farm.plant(0, FarmCrop.CORN, 100, 2000))
        assertEquals(FarmCrop.CARROT, farm.plots[0]?.crop)
        assertFalse(farm.plant(-1, FarmCrop.CARROT, 100, 1000))
    }

    @Test fun harvestUsesElapsedTimeAndPerCropBalancedYield() {
        val farm = FarmState()
        farm.tilled.add(0)
        farm.plant(0, FarmCrop.CARROT, 10, 1000)
        assertNull(farm.harvest(0, 60999))
        assertEquals(FarmCrop.CARROT, farm.harvest(0, 61000))
        assertEquals(FarmCrop.CARROT.harvestYield, farm.produce[FarmCrop.CARROT])
        assertNull(farm.harvest(0, 999999))
        assertEquals(FarmCrop.CARROT.harvestYield, farm.produce[FarmCrop.CARROT])
        assertFalse(farm.plant(0, FarmCrop.PUMPKIN, 22, 1000000))
        farm.tilled.add(0)
        assertTrue(farm.plant(0, FarmCrop.PUMPKIN, 22, 1000000))
        // Rare endgame crop yields 1 unit to prevent late-game inflation
        assertEquals(1, FarmCrop.ROYAL_CATNIP.harvestYield)
    }

    @Test fun backwardsClockDoesNotCompleteCropEarly() {
        val plot = FarmPlot(FarmCrop.CORN, 5000)
        assertEquals(120L, plot.remainingSeconds(0))
        assertEquals(1L, plot.remainingSeconds(124999))
        assertEquals(0L, plot.remainingSeconds(125000))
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
