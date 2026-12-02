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
        first.goods.forEach { (g, n) -> farm.goods[g] = n }
        first.meals.forEach { (m, n) -> farm.meals[m] = n }
        assertTrue(first.canFulfill(farm))

        val result = StoryProgression.deliverOrder(farm, 0, rng)
        assertNotNull(result)
        assertEquals(first.rewardGold, result!!.goldEarned)
        assertEquals(1, farm.ordersCompleted)
        assertNotEquals(first.id, farm.activeOrders[0].id)
    }

    @Test
    fun storyChaptersUnlockRoomsCompanionsAndTrackAllTenChaptersToPrestige() {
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

        // Chapter 6: 1 Villager Heart, 2 Forest Forages, 1 Adopted Companion -> Unlocks Chicken Coop Free
        farm.villagerHearts[VillagerNpc.BEAR_CHEF] = 1
        farm.totalForestForaged = 2
        assertNotNull(farm.adoptCompanion(CompanionCatSpec.MOCHI_CREAM, 500))
        val c6 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(6, c6.chapterNumber)
        assertTrue(farm.chickenUnlocked)

        // Chapter 7: 4 Ranch items, 2 Ranch meals, 14 orders
        farm.totalRanchCollected = 4
        farm.ranchMealsCooked = 2
        farm.ordersCompleted = 14
        val c7 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(7, c7.chapterNumber)
        assertTrue(c7.bonusItems.containsKey(GameItemType.WARDROBE))

        // Chapter 8: 8 Butterflies, 2 Tool Upgrades, 3 Hearts with 1 Villager -> Grants SMOKEY_BLUE
        farm.totalButterfliesCaught = 8
        farm.wateringCanLevel = 2
        farm.fishingRodLevel = 2
        farm.villagerHearts[VillagerNpc.BEAR_CHEF] = 3
        val c8 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(8, c8.chapterNumber)
        assertEquals(CompanionCatSpec.SMOKEY_BLUE, c8.adoptedCompanion)
        assertTrue(CompanionCatSpec.SMOKEY_BLUE in farm.adoptedCompanions)

        // Chapter 9: 4 Sea catches, 3 Seafood meals, 20 orders
        farm.totalSeaCaught = 4
        farm.seafoodCooked = 3
        farm.ordersCompleted = 20
        val c9 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(9, c9.chapterNumber)
        assertTrue(c9.unlockedCosmetics.contains(CatOutfit.COOL_SUNGLASSES.id))

        // Chapter 10: 2 Fashion Cups, 2 Adopted Companions, 10 Total Villager Hearts -> Grants SAKURA_PRINCESS
        farm.fashionShowWins = 2
        farm.villagerHearts[VillagerNpc.BUNNY_BAKER] = 4
        farm.villagerHearts[VillagerNpc.OWL_SAGE] = 3
        val c10 = StoryProgression.claimCurrentChapter(farm, placed)!!
        assertEquals(10, c10.chapterNumber)
        assertEquals(CompanionCatSpec.SAKURA_PRINCESS, c10.adoptedCompanion)
        assertTrue(CompanionCatSpec.SAKURA_PRINCESS in farm.adoptedCompanions)
        assertNull(StoryProgression.currentChapter(farm))

        // Endless Prestige Chest every +5 orders after Chapter 10 (target = 25)
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
        farm.ordersCompleted = 25
        assertTrue(StoryProgression.canClaimPrestigeChest(farm))
        val chest = StoryProgression.claimPrestigeChest(farm)
        assertNotNull(chest)
        assertEquals(420, chest!!.goldEarned)
        assertFalse(StoryProgression.canClaimPrestigeChest(farm))
    }

    @Test
    fun ranchingToolsForagingAndVillagerGiftsWorkEndToEnd() {
        val farm = FarmState()
        farm.level = 4

        // Unlock Chicken & Cow, feed & collect
        assertEquals(FarmState.CHICKEN_UNLOCK_COST, farm.unlockChickenCoop(500))
        assertEquals(FarmState.COW_UNLOCK_COST, farm.unlockCowPasture(500))
        farm.produce[FarmCrop.OATS] = 1
        farm.produce[FarmCrop.CAT_GRASS] = 1

        assertTrue(farm.feedChicken(1000L))
        assertEquals(0, farm.collectEggs(10_000L))
        assertEquals(2, farm.collectEggs(1000L + FarmState.CHICKEN_PRODUCE_SEC * 1000L))

        assertTrue(farm.feedCow(2000L))
        assertEquals(2, farm.collectMilk(2000L + FarmState.COW_PRODUCE_SEC * 1000L))
        assertEquals(4, farm.totalRanchCollected)

        // Cook Egg Pudding using Ranch Eggs + Milk
        assertTrue(farm.cook(FarmMeal.EGG_PUDDING))
        assertEquals(1, farm.ranchMealsCooked)
        assertEquals(1, farm.meals[FarmMeal.EGG_PUDDING])

        // Upgrade Watering Can & Soil Charm
        assertEquals(FarmToolType.WATERING_CAN.level2Cost, farm.upgradeTool(FarmToolType.WATERING_CAN, 500))
        assertEquals(8, farm.maxWaterCapacity())
        assertEquals(FarmToolType.SOIL_CHARM.level2Cost, farm.upgradeTool(FarmToolType.SOIL_CHARM, 500))
        assertEquals(4, farm.currentHarvestYield())

        // Forage Mushroom Forest & Catch Ocean Treasure
        val foraged = farm.forageForest(50_000L, Random(1))
        assertNotNull(foraged)
        assertNull(farm.forageForest(55_000L, Random(1))) // Cooldown active
        val sea = farm.catchOceanTreasure(perfectHit = true, Random(2))
        assertTrue(sea == AnimalProduct.SEA_CRAB || sea == AnimalProduct.SEA_PEARL)

        // Gift favorite specialty to Bunny Baker up to 3 Hearts -> Milestone Claim
        farm.goods[AnimalProduct.MILK] = 6
        var milestoneFound: ChapterRewardClaim? = null
        repeat(5) {
            val res = StoryProgression.giveSpecialGift(farm, VillagerNpc.BUNNY_BAKER, AnimalProduct.MILK)
            if (res?.milestoneClaim != null) milestoneFound = res.milestoneClaim
        }
        assertTrue(farm.heartsFor(VillagerNpc.BUNNY_BAKER) >= 3)
        assertNotNull(milestoneFound)
        assertTrue(milestoneFound!!.bonusItems.containsKey(GameItemType.TREAT_PLATTER))
    }
}
