package com.zendastudio.animalsimulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmMapTest {
    @Test fun joystickCanSteerAlongFenceAndReverseWithoutRelease() {
        var pos = FarmMap.move(1080f,675f,40f,0f,true)
        val contact = pos
        repeat(15) {
            pos = FarmMap.move(pos.x,pos.y,2f,0f,true)
            assertTrue(FarmMap.clear(pos.x,pos.y))
        }
        assertTrue(kotlin.math.abs(pos.x-contact.x) < .05f)
        repeat(8) { pos = FarmMap.move(pos.x,pos.y,2f,1f,true) }
        assertTrue(pos.y > contact.y + 7f && pos.x < 1100f)
        val away = FarmMap.move(pos.x,pos.y,-3f,-1f,true)
        assertTrue(away.x < pos.x-2.9f && FarmMap.clear(away.x,away.y))
    }

    @Test fun diagonalFencePreservesMovementAlongItsSlope() {
        val hit = FarmMap.move(600f,750f,0f,80f,false)
        val along = FarmMap.move(hit.x,hit.y,4f,5f,true)
        assertTrue(along.x > hit.x+3f && along.y > hit.y+1f)
        assertTrue(FarmMap.clear(along.x,along.y))
    }

    @Test fun contactStaysStillUntilDirectionChanges() {
        val x = 600f
        var y = 700f
        y += 155f * FarmMap.allowedFraction(x,y,x,y+155f)
        val contact = y
        repeat(60) { y += 6f * FarmMap.allowedFraction(x,y,x,y+6f) }
        assertTrue(kotlin.math.abs(y-contact) < .02f)
        assertTrue(FarmMap.allowedFraction(x,y,x,y-12f) == 1f)
    }

    @Test fun fenceStopsLongStepsButGateConnectsGardenToKitchen() {
        assertFalse(FarmMap.canMove(600f,700f,600f,855f))
        val path = listOf(1005f to 680f,1030f to 716f,1070f to 760f,
            1260f to 770f,1290f to 620f,1280f to 532f,FarmMap.KITCHEN_X to FarmMap.KITCHEN_Y)
        path.zipWithNext().forEach { (a,b) ->
            assertTrue("Blocked path from $a to $b", FarmMap.canMove(a.first,a.second,b.first,b.second))
        }
    }

    @Test fun solidPropsAndOpenGateLeafStopMovement() {
        assertFalse(FarmMap.clear(1180f,352f))
        assertFalse(FarmMap.clear(490f,267f))
        assertFalse(FarmMap.clear(95f,680f))
        assertFalse(FarmMap.canMove(1160f,745f,1160f,680f))
    }

    @Test fun pathfinderConnectsGardenToKitchenOrderBoardPondAndWell() {
        val landmarks = listOf(
            FarmMap.KITCHEN_X to FarmMap.KITCHEN_Y,
            FarmMap.ORDER_X to FarmMap.ORDER_Y,
            FarmMap.RANCH_X to FarmMap.RANCH_Y,
            FarmMap.POND_X to FarmMap.POND_Y,
            FarmMap.WELL_X to FarmMap.WELL_Y
        )
        for ((gx, gy) in landmarks) {
            assertTrue("Landmark ($gx, $gy) must be clear", FarmMap.clear(gx, gy))
            val path = FarmMap.findPath(1030f, 716f, gx, gy)
            assertTrue("Path to ($gx, $gy) must not be empty", path.isNotEmpty())
            var curX = 1030f
            var curY = 716f
            for (step in path) {
                assertTrue(
                    "Segment ($curX,$curY)->(${step.x},${step.y}) must be walkable",
                    FarmMap.canMove(curX, curY, step.x, step.y)
                )
                curX = step.x
                curY = step.y
            }
            assertTrue(kotlin.math.hypot(curX - gx, curY - gy) < 0.01f)
        }
    }
}
