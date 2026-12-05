package com.zendastudio.animalsimulator

import com.zendastudio.animalsimulator.RoomNavigation.Footprint
import com.zendastudio.animalsimulator.RoomNavigation.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomNavigationTest {
    private val furniture = Footprint(Point(.5f, .5f), .09f, .05f)
    private val room = RoomNavigation(listOf(furniture)) { it.x in .1f.. .9f && it.y in .3f.. .8f }

    @Test fun doorwayOnlyCatchesFeetNearItsShortMarkedSegment() {
        val door = RoomDoorway(Point(.1f, .5f), Point(.9f, .5f), .5f)
        assertEquals(.5f, door.center.x, .00001f)
        assertEquals(.5f, door.center.y, .00001f)
        assertTrue(door.contains(Point(.51f, .505f)))
        assertFalse(door.contains(Point(.5f, .52f)))
        assertFalse(door.contains(Point(.54f, .5f)))
        assertFalse(door.contains(door.icon))
        assertTrue(door.icon.y < door.center.y)
    }

    @Test fun joystickStopsBeforeFurnitureAndCanSlideAlongIt() {
        val start = Point(.30f, .50f)
        val stop = room.move(start, Point(.70f, .50f))
        assertTrue(stop.x in .40f.. .41f)
        assertTrue(room.canTravel(start, stop))
        val slide = room.move(stop, Point(.43f, .54f))
        assertTrue(slide.y > stop.y)
        assertTrue(room.canTravel(stop, slide))
        assertFalse(furniture.contains(slide))
    }

    @Test fun walkingRoutesAroundFurnitureAndReachesOtherSide() {
        val start = Point(.30f, .50f)
        val goal = Point(.70f, .50f)
        val route = room.pathTo(start, goal)
        assertFalse(room.canTravel(start, goal))
        assertTrue(route.size > 1)
        assertEquals(goal, route.last())
        assertTrue((listOf(start) + route).zipWithNext().all { (from, to) -> room.canTravel(from, to) })
    }

    @Test fun itemApproachStopsOutsideItsFootprintAndSpawnCanEscapeOverlap() {
        val start = Point(.30f, .50f)
        val route = room.pathToItem(start, furniture)
        val approach = route.last()
        assertEquals(route, room.pathTo(start, furniture.center))
        assertTrue(furniture.contains(approach, 1.20f))
        assertFalse(furniture.contains(approach))
        assertTrue((listOf(start) + route).zipWithNext().all { (from, to) -> room.canTravel(from, to) })
        val clearSpawn = requireNotNull(room.nearestClear(furniture.center))
        assertFalse(furniture.contains(clearSpawn))
    }
}
