package com.zendastudio.animalsimulator

import kotlin.random.Random

internal object CatRoutine {
    enum class Activity { EAT, NAP, PLAY, LOUNGE, EXPLORE }

    enum class Period(
        val mealWeight: Int,
        val napWeight: Int,
        val playWeight: Int,
        val loungeWeight: Int,
        val exploreWeight: Int,
        val roomChangeChance: Int,
        val napSeconds: IntRange
    ) {
        DAWN(23, 9, 28, 10, 28, 24, 8..16),
        DAY(7, 36, 10, 25, 15, 9, 16..34),
        DUSK(25, 8, 35, 8, 30, 28, 8..16),
        NIGHT(6, 43, 8, 20, 14, 12, 18..38)
    }

    fun periodAt(hour: Int): Period = when (hour) {
        in 5..8 -> Period.DAWN
        in 9..16 -> Period.DAY
        in 17..21 -> Period.DUSK
        else -> Period.NIGHT
    }

    fun chooseActivity(
        period: Period,
        hunger: Int,
        energy: Int,
        happiness: Int,
        canEat: Boolean,
        canNap: Boolean,
        hasToy: Boolean,
        random: Random,
        playBonus: Int = 0,
        napBonus: Int = 0,
        loungeBonus: Int = 0
    ): Activity {
        val eat = if (canEat && hunger >= 18) (period.mealWeight + hunger / 2).coerceAtLeast(1) else 0
        val nap = if (canNap && energy < 95) (period.napWeight + (100 - energy) / 3 + napBonus).coerceAtLeast(1) else 0
        val play = if (hasToy && energy >= 20) (period.playWeight + (100 - happiness) / 4 + playBonus).coerceAtLeast(1) else 0
        val lounge = (period.loungeWeight + loungeBonus).coerceAtLeast(2)
        val explore = period.exploreWeight.coerceAtLeast(2)
        val roll = random.nextInt(eat + nap + play + lounge + explore)
        return when {
            roll < eat -> Activity.EAT
            roll < eat + nap -> Activity.NAP
            roll < eat + nap + play -> Activity.PLAY
            roll < eat + nap + play + lounge -> Activity.LOUNGE
            else -> Activity.EXPLORE
        }
    }

    enum class Message(val text: String) {
        HUNGRY("🐟 Đói rồi!"),
        DIRTY("🫧 Ngứa quá!"),
        EMPTY_BOWLS("🍲 Hết đồ ăn rồi!"),
        PLAY_REQUEST("🧶 Chơi với em đi!"),
        CALM("🐾")
    }

    private val needMessages = listOf(Message.HUNGRY, Message.DIRTY, Message.EMPTY_BOWLS)

    fun Message.applies(hunger: Int, dirtiness: Int, emptyBowls: Boolean, canAskToPlay: Boolean): Boolean = when (this) {
        Message.HUNGRY -> hunger >= 45
        Message.DIRTY -> dirtiness >= 55
        Message.EMPTY_BOWLS -> emptyBowls
        Message.PLAY_REQUEST -> canAskToPlay
        Message.CALM -> true
    }

    fun nextMessage(
        previous: Message,
        hunger: Int,
        dirtiness: Int,
        emptyBowls: Boolean,
        canAskToPlay: Boolean,
        random: Random
    ): Message {
        val notices = needMessages.filter { it.applies(hunger, dirtiness, emptyBowls, canAskToPlay) }
        val askToPlay = canAskToPlay && previous != Message.PLAY_REQUEST && random.nextInt(5) == 0
        val available = if (askToPlay) notices + Message.PLAY_REQUEST else notices
        if (available.isEmpty()) return Message.CALM
        return available[(available.indexOf(previous) + 1) % available.size]
    }
}
