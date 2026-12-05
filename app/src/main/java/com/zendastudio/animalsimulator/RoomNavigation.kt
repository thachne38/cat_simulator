package com.zendastudio.animalsimulator

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal class RoomNavigation(
    private val obstacles: List<Footprint>,
    private val onFloor: (Point) -> Boolean
) {
    data class Point(val x: Float, val y: Float) {
        fun distanceTo(other: Point): Float = hypot(x - other.x, y - other.y)
    }

    data class Footprint(val center: Point, val halfWidth: Float, val halfDepth: Float) {
        fun contains(point: Point, margin: Float = 1f): Boolean {
            val x = (point.x - center.x) / halfWidth
            val y = (point.y - center.y) / halfDepth
            return x * x + y * y < margin * margin
        }

        fun crosses(from: Point, to: Point): Boolean {
            val x = (from.x - center.x) / halfWidth
            val y = (from.y - center.y) / halfDepth
            val dx = (to.x - from.x) / halfWidth
            val dy = (to.y - from.y) / halfDepth
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0f) 0f else (-(x * dx + y * dy) / lengthSquared).coerceIn(0f, 1f)
            val nearestX = x + dx * t
            val nearestY = y + dy * t
            return nearestX * nearestX + nearestY * nearestY < 1f
        }

        fun perimeter(margin: Float): List<Point> = directions.map { (x, y) ->
            Point(center.x + x * halfWidth * margin, center.y + y * halfDepth * margin)
        }
    }

    private fun isClear(point: Point): Boolean = onFloor(point) && obstacles.none { it.contains(point) }

    // Room floors are convex, so a segment between two floor points stays on the floor.
    fun canTravel(from: Point, to: Point): Boolean = onFloor(from) && onFloor(to) &&
        obstacles.none { it.crosses(from, to) }

    fun nearestClear(point: Point): Point? {
        if (isClear(point)) return point
        for (step in 1..45) {
            val radius = step * .012f
            val nearby = directions.firstNotNullOfOrNull { (x, y) ->
                Point(point.x + radius * x, point.y + radius * y).takeIf(::isClear)
            }
            if (nearby != null) return nearby
        }
        return null
    }

    fun move(from: Point, target: Point): Point {
        val reached = moveUntilBlocked(from, target)
        if (reached == target) return reached
        val horizontal = moveUntilBlocked(reached, Point(target.x, reached.y))
        val vertical = moveUntilBlocked(reached, Point(reached.x, target.y))
        return if (horizontal.distanceTo(target) <= vertical.distanceTo(target)) horizontal else vertical
    }

    private fun moveUntilBlocked(from: Point, to: Point): Point {
        if (canTravel(from, to)) return to
        var clear = from
        var blocked = to
        repeat(8) {
            val middle = Point((clear.x + blocked.x) / 2f, (clear.y + blocked.y) / 2f)
            if (canTravel(clear, middle)) clear = middle else blocked = middle
        }
        return clear
    }

    fun pathTo(from: Point, target: Point): List<Point> {
        val obstacle = obstacles.firstOrNull { it.contains(target) }
        if (obstacle != null) return pathToItem(from, obstacle)
        val goal = nearestClear(target) ?: return emptyList()
        return pathToAny(from, listOf(goal))
    }

    fun pathToItem(from: Point, footprint: Footprint): List<Point> =
        pathToAny(from, footprint.perimeter(1.12f).filter(::isClear))

    private fun pathToAny(from: Point, goals: List<Point>): List<Point> {
        if (!isClear(from) || goals.isEmpty()) return emptyList()
        val direct = goals.sortedBy(from::distanceTo).firstOrNull { canTravel(from, it) }
        if (direct != null) return listOf(direct)

        val points = listOf(from) + goals + obstacles.flatMap { it.perimeter(1.20f) }.filter(::isClear)
        val distance = FloatArray(points.size) { Float.POSITIVE_INFINITY }.apply { this[0] = 0f }
        val previous = IntArray(points.size) { -1 }
        val visited = BooleanArray(points.size)
        while (true) {
            var next = -1
            var best = Float.POSITIVE_INFINITY
            for (index in points.indices) {
                if (!visited[index] && distance[index] < best) {
                    next = index
                    best = distance[index]
                }
            }
            if (next < 0) return emptyList()
            if (next in 1..goals.size) {
                val path = mutableListOf<Point>()
                var index = next
                while (index > 0) {
                    path.add(points[index])
                    index = previous[index]
                }
                return path.asReversed()
            }
            visited[next] = true
            for (candidate in 1 until points.size) {
                if (visited[candidate]) continue
                val cost = distance[next] + points[next].distanceTo(points[candidate])
                if (cost < distance[candidate] && canTravel(points[next], points[candidate])) {
                    distance[candidate] = cost
                    previous[candidate] = next
                }
            }
        }
    }

    private companion object {
        val directions = List(12) { index ->
            val angle = index * 2 * PI / 12
            cos(angle).toFloat() to sin(angle).toFloat()
        }
    }
}
