package com.zendastudio.animalsimulator

import org.junit.Assert.*
import org.junit.Test

class CatBreedsTest {

    @Test
    fun allTenWorldCatBreedsHaveUniqueIdsAndValidSizes() {
        assertEquals(10, CatBreed.entries.size)
        val uniqueIds = CatBreed.entries.map { it.id }.toSet()
        assertEquals(CatBreed.entries.size, uniqueIds.size)
        assertEquals(3, CatBreed.entries.count { it.isStarter })
        assertTrue(CatBreed.MAINE_COON.sizeMultiplier > CatBreed.VIETNAMESE_TABBY.sizeMultiplier)
        for (breed in CatBreed.entries) {
            assertEquals(breed, CatBreed.fromId(breed.id))
            assertTrue(breed.sizeMultiplier in 0.90f..1.20f)
        }
        assertEquals(CatBreed.VIETNAMESE_TABBY, CatBreed.fromId("unknown_id"))
    }

    @Test
    fun strayKittensSpawnWorldCatBreeds() {
        val seenBreeds = (0..7).map { StrayKittenState.createNext(it).breed }.toSet()
        assertTrue("Strays should feature diverse world breeds", seenBreeds.size >= 5)
        assertTrue(CatBreed.SIAMESE_ROYAL in seenBreeds)
        assertTrue(CatBreed.BENGAL_LEOPARD in seenBreeds)
    }

    @Test
    fun allEightPlayerStylesHaveUniqueIdsAndValidPricing() {
        assertEquals(8, PlayerStyle.entries.size)
        val uniqueIds = PlayerStyle.entries.map { it.id }.toSet()
        assertEquals(PlayerStyle.entries.size, uniqueIds.size)
        assertEquals(0, PlayerStyle.CLASSIC_COZY.price)
        assertNull(PlayerStyle.CLASSIC_COZY.overallsTargetHue)
        for (style in PlayerStyle.entries) {
            assertEquals(style, PlayerStyle.fromId(style.id))
            if (style != PlayerStyle.CLASSIC_COZY) {
                assertTrue(style.price > 0)
                assertNotNull(style.overallsTargetHue)
            }
        }
        assertEquals(PlayerStyle.CLASSIC_COZY, PlayerStyle.fromId(null))
    }
}
