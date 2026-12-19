package com.zendastudio.animalsimulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CatHouseholdTest {

    @Test
    fun strayKittenBuildsTrustThroughGentlePetsAndMealsUntilReadyToAdopt() {
        val stray = StrayKittenState.createNext(0, setOf(CatFurColor.ORANGE))
        // Prefers fur color not yet in household
        assertTrue(stray.furColor != CatFurColor.ORANGE)
        assertFalse(stray.isReadyToAdopt)

        assertEquals(StrayKittenState.TRUST_GENTLE_PET, stray.gentlePet(10_000L))
        // Cooldown prevents spamming pet immediately (4-hour real-time cooldown)
        assertEquals(0, stray.gentlePet(10_000L + 60_000L))
        val visit2 = 10_000L + StrayKittenState.PET_COOLDOWN_MS
        assertEquals(StrayKittenState.TRUST_GENTLE_PET, stray.gentlePet(visit2))

        // Feeding also respects 4-hour real-time cooldown (~2-3 days to adopt!)
        assertEquals(StrayKittenState.TRUST_FAVORITE_MEAL, stray.feedMeal(stray.favoriteMeal, visit2))
        assertEquals(0, stray.feedMeal(FarmMeal.WARM_KITTEN_MILK, visit2 + 60_000L))
        assertFalse(stray.isReadyToAdopt)

        // Simulate steady visits over ~2.5 days until reaching 100% trust
        var t = visit2 + StrayKittenState.FEED_COOLDOWN_MS
        while (!stray.isReadyToAdopt) {
            stray.gentlePet(t)
            stray.feedMeal(stray.favoriteMeal, t)
            t += StrayKittenState.FEED_COOLDOWN_MS
        }
        assertEquals(100, stray.trust)
        assertTrue(stray.isReadyToAdopt)
    }

    @Test
    fun litterBoxAccumulatesDigestedMealsAndCleansWithOneScoop() {
        val box = LitterBoxState()
        assertFalse(box.needsScooping)
        box.recordMealDigested()
        box.recordMealDigested()
        assertTrue(box.needsScooping)
        assertTrue(box.scoopClean())
        assertEquals(0, box.wasteLevel)
        assertFalse(box.scoopClean())
    }

    @Test
    fun offlineCatDiaryGeneratesCozyNotesAndPreservesGentleStatFloors() {
        val t0 = 1_700_000_000_000L
        val catA = CatProfile(id = 1L, name = "Bé Cam", adoptedAtMs = t0, happiness = 60, hunger = 30)
        val catB = CatProfile(id = 2L, name = "Bé Kem", adoptedAtMs = t0, happiness = 60, hunger = 30)

        // Short 10-minute absence -> no diary popup
        assertNull(OfflineCatDiary.applyOfflineReturn(listOf(catA, catB), t0, t0 + 10 * 60_000L, 14, Random(1)))

        // 4-hour absence -> warm welcome-back notes & gentle stat floor
        val summary = OfflineCatDiary.applyOfflineReturn(listOf(catA, catB), t0, t0 + 240 * 60_000L, 18, Random(1))
        assertNotNull(summary)
        assertEquals(240L, summary!!.awayMinutes)
        assertEquals(2, summary.notes.size)
        assertTrue(catA.happiness >= 52)
        assertTrue(catA.hunger <= 80)
    }
}
