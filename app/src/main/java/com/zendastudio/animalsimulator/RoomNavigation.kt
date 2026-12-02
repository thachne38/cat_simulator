package com.zendastudio.animalsimulator

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Obstacle-aware navigation, doorway geometry, daily cat routines, and 4-step bath sequence
 * used by [LivingRoomGameView].
 */
internal class RoomNavigation(
    private val footprints: List<Footprint>,
    private val insideFloor: (Point) -> Boolean
) {
    data class Point(val x: Float, val y: Float) {
        fun distanceTo(other: Point): Float = hypot(x - other.x, y - other.y)
    }

    data class Footprint(val center: Point, val halfWidth: Float, val halfDepth: Float) {
        fun contains(p: Point, scale: Float = 1f): Boolean {
            val rx = (halfWidth * scale).coerceAtLeast(0.004f)
            val ry = (halfDepth * scale).coerceAtLeast(0.004f)
            val nx = (p.x - center.x) / rx
            val ny = (p.y - center.y) / ry
            return nx * nx + ny * ny <= 1f
        }
    }

    fun isClear(p: Point): Boolean =
        insideFloor(p) && footprints.none { it.contains(p, 1f) }

    fun nearestClear(origin: Point): Point? {
        if (isClear(origin)) return origin
        for (ring in 1..18) {
            val radius = ring * 0.014f
            val samples = 12 + ring * 4
            var best: Point? = null
            var bestDist = Float.MAX_VALUE
            for (i in 0 until samples) {
                val angle = (2.0 * Math.PI * i / samples).toFloat()
                val candidate = Point(
                    origin.x + cos(angle) * radius,
                    origin.y + sin(angle) * radius * 0.72f
                )
                if (isClear(candidate)) {
                    val d = origin.distanceTo(candidate)
                    if (d < bestDist) {
                        bestDist = d
                        best = candidate
                    }
                }
            }
            if (best != null) return best
        }
        return if (insideFloor(origin)) origin else Point(0.50f, 0.62f)
    }

    fun canTravel(from: Point, to: Point): Boolean {
        if (!insideFloor(to)) return false
        val dist = from.distanceTo(to)
        if (dist <= 0.0001f) return true
        val steps = ceil(dist / 0.012f).toInt().coerceAtLeast(1)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val sample = Point(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
            if (!isClear(sample)) return false
        }
        return true
    }

    fun move(from: Point, desired: Point): Point {
        if (canTravel(from, desired)) return desired
        val dx = desired.x - from.x
        val dy = desired.y - from.y
        // Binary search direct advance + axis/tangent slide
        var lo = 0f
        var hi = 1f
        repeat(8) {
            val mid = (lo + hi) * 0.5f
            val test = Point(from.x + dx * mid, from.y + dy * mid)
            if (canTravel(from, test)) lo = mid else hi = mid
        }
        val base = Point(from.x + dx * lo, from.y + dy * lo)
        val rem = 1f - lo
        if (rem <= 0.02f) return base

        val slideCandidates = listOf(
            Point(base.x + dx * rem, base.y),
            Point(base.x, base.y + dy * rem),
            Point(base.x + dx * rem * 0.7f, base.y - dy * rem * 0.35f),
            Point(base.x - dx * rem * 0.35f, base.y + dy * rem * 0.7f)
        )
        return slideCandidates.firstOrNull { canTravel(base, it) } ?: base
    }

    fun pathTo(from: Point, rawGoal: Point): List<Point> {
        val goal = nearestClear(rawGoal) ?: return emptyList()
        val start = nearestClear(from) ?: from
        if (canTravel(start, goal)) return listOf(goal)

        // Build compact 24x24 grid A* over normalized room U/V [0.05..0.95] x [0.36..0.92]
        val cols = 26
        val rows = 26
        val minU = 0.06f
        val maxU = 0.94f
        val minV = 0.37f
        val maxV = 0.91f
        val stepU = (maxU - minU) / (cols - 1)
        val stepV = (maxV - minV) / (rows - 1)

        fun cellPoint(c: Int, r: Int) = Point(minU + c * stepU, minV + r * stepV)
        fun nearestCell(p: Point): Pair<Int, Int>? {
            val c0 = ((p.x - minU) / stepU).toInt().coerceIn(0, cols - 1)
            val r0 = ((p.y - minV) / stepV).toInt().coerceIn(0, rows - 1)
            if (isClear(cellPoint(c0, r0))) return c0 to r0
            var best: Pair<Int, Int>? = null
            var bestD = Float.MAX_VALUE
            for (dc in -4..4) {
                for (dr in -4..4) {
                    val c = c0 + dc
                    val r = r0 + dr
                    if (c !in 0 until cols || r !in 0 until rows) continue
                    val pt = cellPoint(c, r)
                    if (isClear(pt)) {
                        val d = p.distanceTo(pt)
                        if (d < bestD) {
                            bestD = d
                            best = c to r
                        }
                    }
                }
            }
            return best
        }

        val startCell = nearestCell(start) ?: return listOf(goal)
        val goalCell = nearestCell(goal) ?: return listOf(goal)

        val total = cols * rows
        fun idx(c: Int, r: Int) = r * cols + c
        val gScore = FloatArray(total) { Float.POSITIVE_INFINITY }
        val parent = IntArray(total) { -1 }
        val closed = BooleanArray(total)

        data class Node(val id: Int, val f: Float)
        val open = PriorityQueue<Node>(compareBy { it.f })
        val startId = idx(startCell.first, startCell.second)
        val goalId = idx(goalCell.first, goalCell.second)
        gScore[startId] = 0f
        open.add(Node(startId, cellPoint(startCell.first, startCell.second).distanceTo(goal)))

        val dirs = arrayOf(
            -1 to 0, 1 to 0, 0 to -1, 0 to 1,
            -1 to -1, -1 to 1, 1 to -1, 1 to 1
        )

        while (open.isNotEmpty()) {
            val current = open.poll() ?: break
            if (current.id == goalId) break
            if (closed[current.id]) continue
            closed[current.id] = true

            val cc = current.id % cols
            val cr = current.id / cols
            val curPt = cellPoint(cc, cr)

            for ((dc, dr) in dirs) {
                val nc = cc + dc
                val nr = cr + dr
                if (nc !in 0 until cols || nr !in 0 until rows) continue
                val nid = idx(nc, nr)
                if (closed[nid]) continue
                val nextPt = cellPoint(nc, nr)
                if (!isClear(nextPt)) continue
                val tentative = gScore[current.id] + curPt.distanceTo(nextPt)
                if (tentative < gScore[nid]) {
                    gScore[nid] = tentative
                    parent[nid] = current.id
                    open.add(Node(nid, tentative + nextPt.distanceTo(goal)))
                }
            }
        }

        if (parent[goalId] == -1 && startId != goalId) {
            return if (canTravel(start, goal)) listOf(goal) else emptyList()
        }

        val rawPath = ArrayList<Point>()
        var cur = goalId
        while (cur != -1 && cur != startId) {
            rawPath.add(cellPoint(cur % cols, cur / cols))
            cur = parent[cur]
        }
        rawPath.reverse()
        rawPath.add(goal)

        // String-pull / smooth path so movement looks natural
        val smoothed = ArrayList<Point>()
        var anchor = start
        var i = 0
        while (i < rawPath.size) {
            var farthest = i
            for (j in rawPath.lastIndex downTo i + 1) {
                if (canTravel(anchor, rawPath[j])) {
                    farthest = j
                    break
                }
            }
            val chosen = rawPath[farthest]
            smoothed.add(chosen)
            anchor = chosen
            i = farthest + 1
        }
        return smoothed
    }

    fun pathToItem(from: Point, footprint: Footprint): List<Point> {
        val candidates = ArrayList<Point>(12)
        for (i in 0 until 12) {
            val angle = (2.0 * Math.PI * i / 12.0).toFloat()
            val candidate = Point(
                footprint.center.x + cos(angle) * footprint.halfWidth * 1.08f,
                footprint.center.y + sin(angle) * footprint.halfDepth * 1.08f
            )
            if (isClear(candidate)) candidates.add(candidate)
        }
        val sorted = candidates.sortedBy { from.distanceTo(it) }
        for (cand in sorted) {
            val route = pathTo(from, cand)
            if (route.isNotEmpty()) return route
        }
        return emptyList()
    }
}

internal class RoomDoorway(
    edgeStart: RoomNavigation.Point,
    edgeEnd: RoomNavigation.Point,
    position: Float
) {
    val start: RoomNavigation.Point
    val end: RoomNavigation.Point
    val center: RoomNavigation.Point
    val icon: RoomNavigation.Point

    init {
        val dx = edgeEnd.x - edgeStart.x
        val dy = edgeEnd.y - edgeStart.y
        val t0 = (position - 0.085f).coerceIn(0.04f, 0.96f)
        val t1 = (position + 0.085f).coerceIn(0.04f, 0.96f)
        start = RoomNavigation.Point(edgeStart.x + dx * t0, edgeStart.y + dy * t0)
        end = RoomNavigation.Point(edgeStart.x + dx * t1, edgeStart.y + dy * t1)

        val midX = edgeStart.x + dx * position
        val midY = edgeStart.y + dy * position
        // Pull center slightly inward toward room center (0.50, 0.63) so player/cat can reach it cleanly
        val inX = (0.50f - midX)
        val inY = (0.63f - midY)
        val inLen = hypot(inX, inY).coerceAtLeast(0.001f)
        center = RoomNavigation.Point(midX + inX / inLen * 0.028f, midY + inY / inLen * 0.028f)
        icon = RoomNavigation.Point(midX - inX / inLen * 0.026f, midY - inY / inLen * 0.026f)
    }

    fun contains(p: RoomNavigation.Point, extraRadius: Float = 0f): Boolean {
        val abx = end.x - start.x
        val aby = end.y - start.y
        val lenSq = abx * abx + aby * aby
        val closest = if (lenSq <= 0.000001f) {
            start
        } else {
            val t = (((p.x - start.x) * abx + (p.y - start.y) * aby) / lenSq).coerceIn(0f, 1f)
            RoomNavigation.Point(start.x + abx * t, start.y + aby * t)
        }
        return p.distanceTo(closest) <= max(0.036f, 0.036f + extraRadius)
    }
}

internal object CatRoutine {

    enum class Message(val text: String) {
        CALM("😺 Meow~ Nhà ấm quá!"),
        EMPTY_BOWL("🍲 Bát trống rồi chủ ơi!"),
        HUNGRY("🐟 Bụng em đói meo~"),
        DIRTY("🛁 Lông em hơi bẩn rồi!"),
        PLAYFUL("🧶 Chơi cùng em đi~"),
        COZY("💛 Yêu chủ nhất nhà!")
    }

    fun Message.applies(
        hungerLevel: Int,
        dirtiness: Int,
        emptyBowls: Boolean,
        canAskToPlay: Boolean
    ): Boolean = when (this) {
        Message.EMPTY_BOWL -> hungerLevel >= 22 && emptyBowls
        Message.HUNGRY -> hungerLevel >= 65
        Message.DIRTY -> dirtiness >= 62
        Message.PLAYFUL -> canAskToPlay && hungerLevel < 65 && dirtiness < 62
        Message.CALM, Message.COZY -> hungerLevel < 65 && dirtiness < 62 && !(hungerLevel >= 22 && emptyBowls)
    }

    fun nextMessage(
        current: Message,
        hungerLevel: Int,
        dirtiness: Int,
        emptyBowls: Boolean,
        canAskToPlay: Boolean,
        random: Random
    ): Message {
        if (hungerLevel >= 22 && emptyBowls) return Message.EMPTY_BOWL
        if (hungerLevel >= 65) return Message.HUNGRY
        if (dirtiness >= 62) return Message.DIRTY
        val pool = buildList {
            add(Message.CALM)
            add(Message.COZY)
            if (canAskToPlay) add(Message.PLAYFUL)
        }
        val filtered = pool.filter { it != current }.ifEmpty { pool }
        return filtered[random.nextInt(filtered.size)]
    }

    data class Period(
        val napSeconds: IntRange,
        val roomChangeChance: Int,
        val playBoost: Int,
        val napBoost: Int
    )

    enum class Activity {
        EAT,
        PLAY,
        NAP,
        LOUNGE,
        EXPLORE
    }

    fun periodAt(hourOfDay: Int): Period = when (hourOfDay) {
        in 6..10 -> Period(napSeconds = 7..12, roomChangeChance = 32, playBoost = 16, napBoost = 4)
        in 11..15 -> Period(napSeconds = 10..18, roomChangeChance = 20, playBoost = 6, napBoost = 18)
        in 16..21 -> Period(napSeconds = 7..13, roomChangeChance = 35, playBoost = 20, napBoost = 6)
        else -> Period(napSeconds = 12..22, roomChangeChance = 15, playBoost = 4, napBoost = 26)
    }

    fun chooseActivity(
        period: Period,
        hungerLevel: Int,
        energy: Int,
        happiness: Int,
        hasMeal: Boolean,
        sleepReady: Boolean,
        hasToy: Boolean,
        random: Random
    ): Activity {
        if (hasMeal && hungerLevel >= 65) return Activity.EAT
        val eatWeight = if (hasMeal && hungerLevel >= 18) hungerLevel / 2 + 12 else 0
        val sleepWeight = if (sleepReady && energy <= 82) (100 - energy) / 2 + period.napBoost else 0
        val playWeight = if (hasToy && energy >= 20) (100 - happiness) / 3 + period.playBoost else 0
        val loungeWeight = 14
        val exploreWeight = 22
        val total = eatWeight + sleepWeight + playWeight + loungeWeight + exploreWeight
        val roll = random.nextInt(total.coerceAtLeast(1))
        return when {
            roll < eatWeight -> Activity.EAT
            roll < eatWeight + sleepWeight -> Activity.NAP
            roll < eatWeight + sleepWeight + playWeight -> Activity.PLAY
            roll < eatWeight + sleepWeight + playWeight + loungeWeight -> Activity.LOUNGE
            else -> Activity.EXPLORE
        }
    }
}

internal class BathRoutine {
    enum class Action {
        WATER,
        SOAP,
        DRY
    }

    enum class Step(val hint: String, val expected: Action) {
        WET("🛁 Bước 1: Làm ướt lông ở bồn/vòi", Action.WATER),
        LATHER("🧼 Bước 2: Chạm bánh xà phòng", Action.SOAP),
        RINSE("🚿 Bước 3: Tráng sạch bọt nước", Action.WATER),
        DRY("💨 Bước 4: Sấy khô lông bông xù", Action.DRY)
    }

    data class Result(val dirtiness: Int, val advanced: Boolean, val completed: Boolean)

    var step: Step = Step.WET
        private set

    fun reset() {
        step = Step.WET
    }

    fun apply(action: Action, currentDirtiness: Int, inBathroom: Boolean): Result {
        if (!inBathroom) return Result(currentDirtiness, advanced = false, completed = false)
        if (action != step.expected) {
            return Result(currentDirtiness, advanced = false, completed = false)
        }
        return when (step) {
            Step.WET -> {
                step = Step.LATHER
                Result((currentDirtiness - 20).coerceAtLeast(0), advanced = true, completed = false)
            }
            Step.LATHER -> {
                step = Step.RINSE
                Result((currentDirtiness - 30).coerceAtLeast(0), advanced = true, completed = false)
            }
            Step.RINSE -> {
                step = Step.DRY
                Result((currentDirtiness - 30).coerceAtLeast(0), advanced = true, completed = false)
            }
            Step.DRY -> {
                step = Step.WET
                Result(0, advanced = true, completed = true)
            }
        }
    }
}
