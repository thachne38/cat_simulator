package com.zendastudio.animalsimulator

import com.zendastudio.animalsimulator.CatRoutine.Activity
import com.zendastudio.animalsimulator.CatRoutine.Message
import com.zendastudio.animalsimulator.CatRoutine.Period
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CatRoutineTest {
    @Test fun activeHoursFavorPlayAndRestHoursFavorNaps() {
        fun simulate(hour: Int): Map<Activity, Int> {
            val random = Random(42)
            val period = CatRoutine.periodAt(hour)
            return List(500) {
                CatRoutine.chooseActivity(period, 40, 65, 80, true, true, true, random)
            }.groupingBy { it }.eachCount()
        }

        assertEquals(Period.DAWN, CatRoutine.periodAt(5))
        assertEquals(Period.NIGHT, CatRoutine.periodAt(0))
        val dawn = simulate(6)
        val day = simulate(13)
        val dusk = simulate(19)
        val night = simulate(23)
        assertTrue(dawn.getValue(Activity.PLAY) > day.getValue(Activity.PLAY))
        assertTrue(dusk.getValue(Activity.EXPLORE) > night.getValue(Activity.EXPLORE))
        assertTrue(day.getValue(Activity.NAP) > dawn.getValue(Activity.NAP))
        assertTrue(night.getValue(Activity.NAP) > dusk.getValue(Activity.NAP))
    }

    @Test fun unavailableActivitiesAreSkippedButExploringAndLoungingRemainPossible() {
        val random = Random(81)
        val choices = List(100) {
            CatRoutine.chooseActivity(Period.NIGHT, 90, 35, 75, false, false, false, random)
        }.toSet()
        assertEquals(setOf(Activity.LOUNGE, Activity.EXPLORE), choices)
    }

    @Test fun messagesRotateAmongNeedsAndOccasionallyAskForPlay() {
        val random = Random(23)
        var message = Message.CALM
        val needs = List(4) {
            CatRoutine.nextMessage(message, 50, 55, true, false, random).also { message = it }
        }
        assertEquals(listOf(Message.HUNGRY, Message.DIRTY, Message.EMPTY_BOWLS, Message.HUNGRY), needs)

        val occasional = List(100) {
            CatRoutine.nextMessage(message, 0, 0, false, true, random).also { message = it }
        }
        assertTrue(Message.PLAY_REQUEST in occasional)
        assertTrue(Message.CALM in occasional)
        assertTrue(occasional.zipWithNext().none { (first, second) ->
            first == Message.PLAY_REQUEST && second == Message.PLAY_REQUEST
        })
    }
}
