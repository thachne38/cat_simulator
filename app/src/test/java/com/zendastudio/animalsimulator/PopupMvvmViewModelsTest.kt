package com.zendastudio.animalsimulator

import com.zendastudio.animalsimulator.domain.DailyRetentionGateway
import com.zendastudio.animalsimulator.domain.FarmPopupGateway
import com.zendastudio.animalsimulator.domain.FoodShopGateway
import com.zendastudio.animalsimulator.domain.ParkPopupGateway
import com.zendastudio.animalsimulator.domain.SettingsGateway
import com.zendastudio.animalsimulator.domain.StoryJournalGateway
import com.zendastudio.animalsimulator.presentation.CatJournalViewModel
import com.zendastudio.animalsimulator.presentation.DailyRetentionViewModel
import com.zendastudio.animalsimulator.presentation.FarmPopupViewModel
import com.zendastudio.animalsimulator.presentation.FarmSheetPage
import com.zendastudio.animalsimulator.presentation.FoodShopViewModel
import com.zendastudio.animalsimulator.presentation.ParkPopupViewModel
import com.zendastudio.animalsimulator.presentation.ParkSheetPage
import com.zendastudio.animalsimulator.presentation.SettingsViewModel
import com.zendastudio.animalsimulator.presentation.StoryJournalViewModel
import com.zendastudio.animalsimulator.presentation.UiStateHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupMvvmViewModelsTest {

    @Test
    fun uiStateHolder_emitsImmediately_andUnsubscribesCleanly() {
        val holder = UiStateHolder(10)
        val seen = mutableListOf<Int>()
        val unsub = holder.observe { seen.add(it) }

        holder.set(10) // identical -> no duplicate emission
        holder.set(20)
        holder.update { it + 5 }
        unsub()
        holder.set(99)

        assertEquals(listOf(10, 20, 25), seen)
    }

    @Test
    fun dailyRetentionViewModel_claimsCheckInAndTaskInPlace() {
        val retention = DailyRetentionState()
        val farm = FarmState()
        var gold = 100
        var persisted = 0
        val today = 20261212
        retention.syncToDay(today)
        repeat(DailyTaskKind.CARE_CAT.target) {
            retention.recordTaskProgress(DailyTaskKind.CARE_CAT, today)
        }

        val vm = DailyRetentionViewModel(
            gateway = object : DailyRetentionGateway {
                override val retentionState: DailyRetentionState = retention
                override val farmState: FarmState = farm
                override fun todayDayKey(): Int = today
                override fun grantGold(amount: Int) { gold += amount }
                override fun onCheckInClaimedSound() {}
                override fun persistAndRefresh() { persisted++ }
            }
        )

        var emissions = 0
        val unsub = vm.uiState.observe { emissions++ }
        assertTrue(vm.uiState.value.canCheckInToday)

        vm.onClaimCheckIn()
        assertFalse(vm.uiState.value.canCheckInToday)
        assertEquals(1, vm.uiState.value.checkInStreak)
        assertTrue(vm.uiState.value.feedback?.contains("Ngày 1") == true)
        assertTrue(gold > 100)

        vm.onClaimTask(DailyTaskKind.CARE_CAT)
        val careTask = vm.uiState.value.tasks.first { it.kind == DailyTaskKind.CARE_CAT }
        assertTrue(careTask.claimed)
        assertEquals(2, persisted)
        assertEquals(3, emissions)
        unsub()
    }

    @Test
    fun settingsViewModel_togglesAudioWeatherAndGenderInPlace() {
        var music = true
        var sfx = true
        var currentWeatherState = CozyWeather.entries[0]
        val targetWeather = CozyWeather.entries[1]
        var femaleAvatar = false

        val vm = SettingsViewModel(
            gateway = object : SettingsGateway {
                override fun isMusicEnabled(): Boolean = music
                override fun setMusicEnabled(enabled: Boolean) { music = enabled }
                override fun isSfxEnabled(): Boolean = sfx
                override fun setSfxEnabled(enabled: Boolean) { sfx = enabled }
                override fun currentWeather(): CozyWeather = currentWeatherState
                override fun setWeather(weather: CozyWeather) { currentWeatherState = weather }
                override fun currentTimeLabel(): String = "Sáng sớm"
                override fun currentPlayerStyle(): PlayerStyle = PlayerStyle.CLASSIC_COZY
                override fun isFemaleAvatar(): Boolean = femaleAvatar
                override fun setFemaleAvatar(female: Boolean) { femaleAvatar = female }
                override fun playClickSound() {}
            }
        )

        vm.onToggleMusic()
        assertFalse(vm.uiState.value.musicEnabled)
        vm.onToggleSfx()
        assertFalse(vm.uiState.value.sfxEnabled)
        vm.onSelectWeather(targetWeather)
        assertEquals(targetWeather, vm.uiState.value.selectedWeather)
        vm.onSwitchGender()
        assertTrue(vm.uiState.value.isFemaleAvatar)
        assertNotNull(vm.uiState.value.feedback)
    }

    @Test
    fun catJournalViewModel_switchesTabsAndRenamesInPlace() {
        val cat = CatProfile(id = 1L, name = "Miu", adoptedAtMs = 1_000L)
        val vm = CatJournalViewModel(
            catsProvider = { listOf(cat) },
            initialActiveCatId = 1L,
            unlockedMoments = setOf(CatMoment.entries.first()),
            initialTab = 0,
            onRenamePersist = { target, newName -> target.name = newName }
        )

        vm.onSelectTab(1)
        assertEquals(1, vm.uiState.value.selectedTab)
        assertFalse(vm.uiState.value.preserveScroll)

        vm.onSelectTab(0)
        vm.onRenameCat(cat, "  Bánh Bao  ")
        assertEquals("Bánh Bao", cat.name)
        assertTrue(vm.uiState.value.preserveScroll)
        assertTrue(vm.uiState.value.feedback?.contains("Bánh Bao") == true)
    }

    @Test
    fun foodShopViewModel_buysMealAndRejectsWhenInsufficientGold() {
        val farm = FarmState()
        var gold = FarmMeal.WARM_KITTEN_MILK.price
        val vm = FoodShopViewModel(
            gateway = object : FoodShopGateway {
                override val farmState: FarmState = farm
                override fun currentGold(): Int = gold
                override fun spendGold(amount: Int): Boolean {
                    if (gold < amount) return false
                    gold -= amount
                    return true
                }
                override fun onPurchasedSound() {}
                override fun persistAndRefresh() {}
            }
        )

        vm.onBuyMeal(FarmMeal.WARM_KITTEN_MILK)
        assertEquals(0, vm.uiState.value.gold)
        assertEquals(1, farm.meals[FarmMeal.WARM_KITTEN_MILK])
        assertTrue(vm.uiState.value.feedback?.startsWith("✅") == true)

        vm.onBuyMeal(FarmMeal.WARM_KITTEN_MILK)
        assertEquals(1, farm.meals[FarmMeal.WARM_KITTEN_MILK])
        assertTrue(vm.uiState.value.feedback?.contains("Chưa đủ vàng") == true)
    }

    @Test
    fun farmPopupViewModel_navigatesAndCooksInPlaceWithoutClosing() {
        val farm = FarmState()
        farm.produce[FarmCrop.CAT_GRASS] = 10
        farm.produce[FarmCrop.OATS] = 10
        var gold = 200
        val craftedBag = mutableListOf<GameItemType>()

        val vm = FarmPopupViewModel(
            gateway = object : FarmPopupGateway {
                override val farmState: FarmState = farm
                override fun placedItems(): List<PlacedItem> = emptyList()
                override fun applyChapterReward(claim: ChapterRewardClaim) { gold += claim.goldEarned }
                override fun currentGold(): Int = gold
                override fun craftBouquetItemToBag(item: GameItemType) { craftedBag.add(item) }
                override fun rewardGold(amount: Int) { gold += amount }
                override fun unlockPlotZone(zone: FarmPlotZone): Boolean = true
                override fun playCoinSound() {}
                override fun playHarvestSound() {}
                override fun persistAndRefresh() {}
            }
        )

        vm.open(FarmSheetPage.Kitchen)
        assertTrue(vm.uiState.value.isOpen)
        assertFalse(vm.uiState.value.hasParentPage)

        vm.open(FarmSheetPage.MealRecipe(FarmMeal.GRASS_TREATS, fromInventory = false))
        assertTrue(vm.uiState.value.hasParentPage)

        vm.onCookMeal(FarmMeal.GRASS_TREATS, fromInventory = false)
        assertEquals(FarmSheetPage.MealRecipe(FarmMeal.GRASS_TREATS, fromInventory = false), vm.uiState.value.page)
        assertTrue(vm.uiState.value.preserveScroll)
        assertEquals(1, farm.meals[FarmMeal.GRASS_TREATS])

        assertTrue(vm.navigateBack())
        assertEquals(FarmSheetPage.Kitchen, vm.uiState.value.page)
        assertTrue(vm.navigateBack())
        assertNull(vm.uiState.value.page)
    }

    @Test
    fun parkPopupViewModel_updatesCafeAndStrayInPlace() {
        val farm = FarmState()
        val daily = DailyRetentionState()
        val cat = CatProfile(id = 1L, name = "Mochi", adoptedAtMs = 1_000L, hunger = 50, happiness = 60)
        val stray = StrayKittenState.createNext(0, emptySet())
        var gold = 300
        var now = 100_000L

        val vm = ParkPopupViewModel(
            gateway = object : ParkPopupGateway {
                override val farmState: FarmState = farm
                override val dailyState: DailyRetentionState = daily
                override fun currentGold(): Int = gold
                override fun spendGold(amount: Int): Boolean {
                    if (gold < amount) return false
                    gold -= amount
                    return true
                }
                override fun currentCompanion(): CatProfile = cat
                override fun currentStray(): StrayKittenState = stray
                override fun nowMs(): Long = now
                override fun onWarmMilkFed(cat: CatProfile) {}
                override fun playCoinSound() {}
                override fun playHarvestSound() {}
                override fun playPopSound() {}
                override fun saveDailyState() {}
                override fun persistAndRefresh() {}
            }
        )

        vm.open(ParkSheetPage.CafeCart)
        vm.onBuyCafeMeal(FarmMeal.WARM_KITTEN_MILK)
        assertEquals(ParkSheetPage.CafeCart, vm.uiState.value.page)
        assertTrue(vm.uiState.value.preserveScroll)
        assertEquals(1, farm.meals[FarmMeal.WARM_KITTEN_MILK])
        assertTrue(gold < 300)

        vm.open(ParkSheetPage.StrayKitten)
        vm.onGentlePetStray()
        assertEquals(ParkSheetPage.StrayKitten, vm.uiState.value.page)
        assertEquals(StrayKittenState.TRUST_GENTLE_PET, vm.uiState.value.strayTrust)

        vm.onFeedStrayMeal(FarmMeal.WARM_KITTEN_MILK)
        assertTrue(vm.uiState.value.strayTrust > StrayKittenState.TRUST_GENTLE_PET)
        assertEquals(0, farm.meals[FarmMeal.WARM_KITTEN_MILK])
    }

    @Test
    fun storyJournalViewModel_buildsInitialSnapshot() {
        val farm = FarmState()
        val vm = StoryJournalViewModel(
            gateway = object : StoryJournalGateway {
                override val farmState: FarmState = farm
                override fun placedItems(): List<PlacedItem> = emptyList()
                override fun applyChapterReward(claim: ChapterRewardClaim) {}
            }
        )

        assertEquals(1, vm.uiState.value.level)
        assertNotNull(vm.uiState.value.chapter)
        assertFalse(vm.uiState.value.canClaimChapter)
    }
}
