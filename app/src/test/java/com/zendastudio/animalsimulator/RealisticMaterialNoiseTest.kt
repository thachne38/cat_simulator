package com.zendastudio.animalsimulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealisticMaterialNoiseTest {

    @Test
    fun hashAndSmoothNoiseStayBoundedAndDeterministic() {
        for (x in -10..10) {
            for (y in -10..10) {
                val h1 = ProceduralNoise.hash2D(x, y, 42)
                val h2 = ProceduralNoise.hash2D(x, y, 42)
                assertEquals(h1, h2, 0.00001f)
                assertTrue("hash2D out of [0,1]: $h1", h1 in 0f..1f)
            }
        }
    }

    @Test
    fun tileableFbmWrapsSeamlesslyAtTextureEdges() {
        val edgeLeft = ProceduralNoise.fbmTileable(0f, 0.35f, 4, 4, 3, 777)
        val edgeRight = ProceduralNoise.fbmTileable(1f, 0.35f, 4, 4, 3, 777)
        assertEquals(edgeLeft, edgeRight, 0.0001f)

        val edgeTop = ProceduralNoise.fbmTileable(0.62f, 0f, 4, 4, 3, 777)
        val edgeBottom = ProceduralNoise.fbmTileable(0.62f, 1f, 4, 4, 3, 777)
        assertEquals(edgeTop, edgeBottom, 0.0001f)

        assertTrue(edgeLeft in 0f..1f)
        assertTrue(edgeTop in 0f..1f)
    }

    @Test
    fun allSoilStatesAndMaterialKindsAreDefined() {
        assertEquals(4, FarmBotanicalRenderer.SoilVisualState.entries.size)
        assertTrue(RealisticMaterialEngine.MaterialKind.entries.size >= 9)
        assertEquals(12, FarmCrop.entries.size)
    }
}
