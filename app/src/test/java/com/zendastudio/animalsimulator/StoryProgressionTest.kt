package com.zendastudio.animalsimulator

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class StoryProgressionTest {

    @Test
    fun wateringSpeedsUpRemainingGrowTimeOncePerPlot() {
        val farm = FarmState()
        farm.tilled.add(0)
        assertTrue(farm.plant(0, FarmCrop.CORN, 50, 1000L)) // 1800s (30m) crop
        val expectedBefore = FarmCrop.CORN.growSeconds - 20L
        assertEquals(expectedBefore, farm.plots[0]!!.remainingSeconds(21_000L))

        val chargesBefore = farm.waterCharges
        assertTrue(farm.waterPlot(0, 21_000L))
        assertEquals(chargesBefore - 1, farm.waterCharges)
        // 40% reduction of remaining time
        val expectedAfter = (expectedBefore * (100L - FarmState.WATER_SPEEDUP_PERCENT)) / 100L
        assertEquals(expectedAfter, farm.plots[0]!!.remainingSeconds(21_000L))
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

        // Chapter 2: visit Dining Room, 5 harvests, feed 3 bowls, complete 3 orders
        farm.recordRoomVisited(RoomType.DINING_ROOM)
        farm.totalHarvested = 5
        farm.totalMealsFed = 3
        farm.ordersCompleted = 3
        val c2 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertTrue(c2.bonusItems.containsKey(GameItemType.FRIDGE_CREAM))

        // Chapter 3: 6 fish, 6 Tomato/SweetPotato, 3 seafood meals, 6 orders -> Unlocks SUN_ROOM
        farm.totalFishCaught = 6
        farm.harvestedByCrop[FarmCrop.TOMATO] = 6
        farm.seafoodCooked = 3
        farm.ordersCompleted = 6
        val c3 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(RoomType.SUN_ROOM, c3.unlockedRoom)
        assertTrue(farm.isRoomUnlocked(RoomType.SUN_ROOM))

        // Chapter 4: 4 items in SUN_ROOM, 8 cat care actions, 8 cooked meals, 12 orders
        repeat(4) { idx ->
            placed.add(PlacedItem(idx + 1L, RoomType.SUN_ROOM, GameItemType.SUN_LOUNGER, 0.5f, 0.6f))
        }
        farm.totalCatCareActions = 8
        farm.totalCooked = 8
        farm.ordersCompleted = 12
        val c4 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertTrue(c4.unlockedCosmetics.contains(CatOutfit.ANGEL_WINGS.id))

        // Chapter 5: Lv.6, 8 Strawberry/Catnip, 15 fish, 20 orders
        farm.level = 6
        farm.harvestedByCrop[FarmCrop.STRAWBERRY] = 8
        farm.totalFishCaught = 15
        farm.ordersCompleted = 20
        val c5 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(5, c5.chapterNumber)
        assertNull(StoryProgression.currentChapter(farm))

        // Endless Prestige Chest scales progressively (20 -> 26 -> 34) with anti-inflation reward (180g)
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
        assertEquals(26, StoryProgression.nextPrestigeTarget(farm))
        farm.ordersCompleted = 26
        assertTrue(StoryProgression.canClaimPrestigeChest(farm))
        val chest = StoryProgression.claimPrestigeChest(farm)
        assertNotNull(chest)
        assertEquals(180, chest!!.goldEarned)
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
        assertEquals(34, StoryProgression.nextPrestigeTarget(farm))
    }
}
