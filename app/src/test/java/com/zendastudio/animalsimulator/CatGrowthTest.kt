package com.zendastudio.animalsimulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatGrowthTest {

    @Test
    fun newlyAdoptedCatStartsAsDayOneBabyKittenAndGrowsWithRealDays() {
        val t0 = 1_700_000_000_000L
        assertEquals(1, CatGrowth.ageInDays(t0, t0, carePoints = 0))
        assertEquals(CatLifeStage.BABY_KITTEN, CatGrowth.stageFor(t0, t0, carePoints = 0))
        assertEquals(0.58f, CatGrowth.stageFor(t0, t0, 0).sizeScale, 0.001f)
        assertEquals("0.6 kg", CatGrowth.formatWeight(1))

        // After 3 real days -> Day 4 -> Teen Kitten (78% size)
        val day4 = t0 + 3L * CatGrowth.MS_PER_DAY
        assertEquals(4, CatGrowth.ageInDays(t0, day4, carePoints = 0))
        assertEquals(CatLifeStage.TEEN_KITTEN, CatGrowth.stageFor(t0, day4, carePoints = 0))
        assertEquals(0.78f, CatGrowth.stageFor(t0, day4, 0).sizeScale, 0.001f)

        // After 9 real days -> Day 10 -> Adult Cat (100% size)
        val day10 = t0 + 9L * CatGrowth.MS_PER_DAY
        assertEquals(10, CatGrowth.ageInDays(t0, day10, carePoints = 0))
        assertEquals(CatLifeStage.ADULT, CatGrowth.stageFor(t0, day10, carePoints = 0))
        assertEquals(1.00f, CatGrowth.stageFor(t0, day10, 0).sizeScale, 0.001f)
        assertEquals(100, CatGrowth.progressToNextStagePercent(t0, day10, carePoints = 0))
    }

    @Test
    fun dailyCarePointsAdvanceGrowthProgressAndEmitStageTransitions() {
        val now = 1_700_000_000_000L
        val kitten = CatProfile(id = 1L, name = "Mochi", adoptedAtMs = now, carePoints = 0)
        assertEquals(CatLifeStage.BABY_KITTEN, kitten.lifeStage(now))

        // Partial care advances progress % without jumping stage prematurely
        assertNull(kitten.addCareGrowth(45, now))
        assertEquals(CatLifeStage.BABY_KITTEN, kitten.lifeStage(now))
        assertTrue(CatGrowth.progressToNextStagePercent(now, now, kitten.carePoints) in 40..60)

        // Reaching 90 care points (+3 equivalent days -> Day 4) transitions to TEEN_KITTEN
        val transition = kitten.addCareGrowth(45, now)
        assertEquals(CatLifeStage.TEEN_KITTEN, transition)
        assertEquals(CatLifeStage.TEEN_KITTEN, kitten.lifeStage(now))
    }

    @Test
    fun kittenSoftMealsIncludeWarmMilkAndPorridge() {
        assertTrue(CatGrowth.isKittenSoftMeal(FarmMeal.WARM_KITTEN_MILK))
        assertTrue(CatGrowth.isKittenSoftMeal(FarmMeal.CORN_PORRIDGE))
        assertTrue(CatGrowth.isKittenSoftMeal(FarmMeal.CARROT_MASH))
    }
}
