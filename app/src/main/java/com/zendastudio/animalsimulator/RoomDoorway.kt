package com.zendastudio.animalsimulator

import com.zendastudio.animalsimulator.RoomNavigation.Point
import kotlin.math.abs

internal class RoomDoorway(edgeStart: Point, edgeEnd: Point, position: Float) {
    private val length = edgeStart.distanceTo(edgeEnd)
    private val tangentX = (edgeEnd.x - edgeStart.x) / length
    private val tangentY = (edgeEnd.y - edgeStart.y) / length
    val center = Point(edgeStart.x + (edgeEnd.x - edgeStart.x) * position,
        edgeStart.y + (edgeEnd.y - edgeStart.y) * position)
    val start = along(-HALF_WIDTH)
    val end = along(HALF_WIDTH)
    val icon = Point(center.x + tangentY * .036f, center.y - tangentX * .036f)

    private fun along(offset: Float): Point = Point(center.x + offset * tangentX, center.y + offset * tangentY)

    fun contains(point: Point, depth: Float = .008f): Boolean {
        val dx = point.x - center.x
        val dy = point.y - center.y
        return abs(dx * tangentX + dy * tangentY) <= HALF_WIDTH &&
            abs(dx * tangentY - dy * tangentX) <= depth
    }

    private companion object {
        const val HALF_WIDTH = .027f
    }
}
