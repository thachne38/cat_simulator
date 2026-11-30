package com.zendastudio.animalsimulator

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class StoryProgressionTest {

    @Test
    fun wateringSpeedsUpRemainingGrowTimeOncePerPlot() {
        val farm = FarmState()
        farm.tilled.add(0)
        assertTrue(farm.plant(0, FarmCrop.CORN, 50, 1000L)) // 120s crop
        assertEquals(100L, farm.plots[0]!!.remainingSeconds(21_000L))

        val chargesBefore = farm.waterCharges
        assertTrue(farm.waterPlot(0, 21_000L))
        assertEquals(chargesBefore - 1, farm.waterCharges)
        // 40% reduction of 100s -> 60s remaining
        assertEquals(60L, farm.plots[0]!!.remainingSeconds(21_000L))
        // Cannot water same plot twice
        assertFalse(farm.waterPlot(0, 22_000L))

        assertTrue(farm.refillWater())
        assertEquals(FarmState.MAX_WATER, farm.waterCharges)
    }

    @Test
    fun fishingAndSeafoodCookingRespectLevelAndIngredients() {
        val farm = FarmState()
        val caught = farm.catchFish(Random(42))
        assertTrue(caught.minLevel <= 1)
        assertEquals(1, farm.totalFishCaught)
        assertEquals(1, farm.fish[caught])

        // Level 2 crop & recipe gated at Level 1
        farm.tilled.add(1)
        assertFalse(farm.plant(1, FarmCrop.TOMATO, 100, 0L))

        // Level up to Lv.2
        val gained = farm.addXp(100)
        assertTrue(gained >= 1)
        assertTrue(farm.level >= 2)
        assertTrue(farm.plant(1, FarmCrop.TOMATO, 100, 0L))

        farm.produce[FarmCrop.TOMATO] = 1
        farm.produce[FarmCrop.CAT_GRASS] = 1
        farm.fish[PondFish.SALMON] = 1
        assertTrue(farm.cook(FarmMeal.SALMON_FEAST))
        assertEquals(1, farm.seafoodCooked)
        assertEquals(1, farm.meals[FarmMeal.SALMON_FEAST])
    }

    @Test
    fun deliveringVillageOrderConsumesStockGrantsRewardsAndRotatesSlot() {
        val farm = FarmState()
        val rng = Random(7)
        farm.ensureOrdersFilled(rng)
        assertEquals(FarmState.ORDER_SLOTS, farm.activeOrders.size)

        val first = farm.activeOrders[0]
        assertFalse(first.canFulfill(farm))
        assertNull(StoryProgression.deliverOrder(farm, 0, rng))

        first.crops.forEach { (c, n) -> farm.produce[c] = n }
        first.fish.forEach { (f, n) -> farm.fish[f] = n }
        first.meals.forEach { (m, n) -> farm.meals[m] = n }
        assertTrue(first.canFulfill(farm))

        val result = StoryProgression.deliverOrder(farm, 0, rng)
        assertNotNull(result)
        assertEquals(first.rewardGold, result!!.goldEarned)
        assertEquals(1, farm.ordersCompleted)
        assertNotEquals(first.id, farm.activeOrders[0].id)
    }

    @Test
    fun storyChaptersUnlockNewRoomsAndTrackAllFiveChaptersToPrestige() {
        val farm = FarmState()
        val placed = mutableListOf<PlacedItem>()

        assertFalse(farm.isRoomUnlocked(RoomType.DINING_ROOM))
        assertFalse(farm.isRoomUnlocked(RoomType.SUN_ROOM))

        // Chapter 1: 2 harvests, 1 water, 1 cook -> Unlocks DINING_ROOM
        farm.totalHarvested = 2
        farm.totalWatered = 1
        farm.totalCooked = 1
        assertTrue(StoryProgression.canClaimCurrentChapter(farm, placed))
        val c1 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(RoomType.DINING_ROOM, c1.unlockedRoom)
        assertTrue(farm.isRoomUnlocked(RoomType.DINING_ROOM))
        assertEquals(1, farm.currentChapterIndex)

        // Chapter 2: visit Dining Room, feed 2 bowls, complete 2 orders
        farm.recordRoomVisited(RoomType.DINING_ROOM)
        farm.totalMealsFed = 2
        farm.ordersCompleted = 2
        val c2 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertTrue(c2.bonusItems.containsKey(GameItemType.FRIDGE_CREAM))

        // Chapter 3: 3 fish, 3 Tomato/SweetPotato, 1 seafood meal -> Unlocks SUN_ROOM
        farm.totalFishCaught = 3
        farm.harvestedByCrop[FarmCrop.TOMATO] = 3
        farm.seafoodCooked = 1
        val c3 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(RoomType.SUN_ROOM, c3.unlockedRoom)
        assertTrue(farm.isRoomUnlocked(RoomType.SUN_ROOM))

        // Chapter 4: 3 items in SUN_ROOM, 3 cat care actions, 6 orders
        repeat(3) { idx ->
            placed.add(PlacedItem(idx + 1L, RoomType.SUN_ROOM, GameItemType.SUN_LOUNGER, 0.5f, 0.6f))
        }
        farm.totalCatCareActions = 3
        farm.ordersCompleted = 6
        val c4 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertTrue(c4.unlockedCosmetics.contains(CatOutfit.ANGEL_WINGS.id))

        // Chapter 5: Lv.5, 3 Strawberry/Catnip, 10 orders
        farm.level = 5
        farm.harvestedByCrop[FarmCrop.STRAWBERRY] = 3
        farm.ordersCompleted = 10
        val c5 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(5, c5.chapterNumber)
        assertNull(StoryProgression.currentChapter(farm))

        // Endless Prestige Chest every +5 orders after Chapter 5
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
        farm.ordersCompleted = 15
        assertTrue(StoryProgression.canClaimPrestigeChest(farm))
        val chest = StoryProgression.claimPrestigeChest(farm)
        assertNotNull(chest)
        assertEquals(350, chest!!.goldEarned)
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
    }
}
