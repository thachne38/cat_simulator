package com.zendastudio.animalsimulator.presentation

import com.zendastudio.animalsimulator.CatMoment
import com.zendastudio.animalsimulator.CatProfile
import com.zendastudio.animalsimulator.CheckInRewardDef
import com.zendastudio.animalsimulator.CozyWeather
import com.zendastudio.animalsimulator.DailyRetentionState
import com.zendastudio.animalsimulator.DailyTaskKind
import com.zendastudio.animalsimulator.FarmMeal
import com.zendastudio.animalsimulator.PlayerStyle
import com.zendastudio.animalsimulator.QuestGoalProgress
import com.zendastudio.animalsimulator.StoryChapterDef
import com.zendastudio.animalsimulator.StoryProgression
import com.zendastudio.animalsimulator.domain.AdGateway
import com.zendastudio.animalsimulator.domain.BuyMealUseCase
import com.zendastudio.animalsimulator.domain.ClaimDailyCheckInUseCase
import com.zendastudio.animalsimulator.domain.ClaimDailyTaskUseCase
import com.zendastudio.animalsimulator.domain.ClaimPrestigeChestUseCase
import com.zendastudio.animalsimulator.domain.ClaimStoryChapterUseCase
import com.zendastudio.animalsimulator.domain.DailyRetentionGateway
import com.zendastudio.animalsimulator.domain.DoubleDailyCheckInUseCase
import com.zendastudio.animalsimulator.domain.FoodShopGateway
import com.zendastudio.animalsimulator.domain.RewardedPlacement
import com.zendastudio.animalsimulator.domain.SelectWeatherUseCase
import com.zendastudio.animalsimulator.domain.SettingsGateway
import com.zendastudio.animalsimulator.domain.StoryJournalGateway
import com.zendastudio.animalsimulator.domain.SwitchAvatarGenderUseCase
import com.zendastudio.animalsimulator.domain.ToggleMusicUseCase
import com.zendastudio.animalsimulator.domain.ToggleSfxUseCase

// ==================== 1. Daily Retention ViewModel ====================

data class DailyTaskRowUi(
    val kind: DailyTaskKind,
    val progress: Int,
    val claimed: Boolean,
    val ready: Boolean
)

data class DailyRetentionUiState(
    val checkInStreak: Int,
    val canCheckInToday: Boolean,
    val canDoubleCheckInWithAd: Boolean,
    val nextCheckInDay: Int,
    val nextReward: CheckInRewardDef,
    val tasks: List<DailyTaskRowUi>,
    val feedback: String? = null
)

class DailyRetentionViewModel(
    private val gateway: DailyRetentionGateway,
    private val adGateway: AdGateway? = null
) {
    private val claimCheckInUseCase = ClaimDailyCheckInUseCase(gateway)
    private val claimTaskUseCase = ClaimDailyTaskUseCase(gateway)
    private val doubleCheckInUseCase = DoubleDailyCheckInUseCase(gateway)

    val uiState = UiStateHolder(buildSnapshot(feedback = null))

    private fun buildSnapshot(feedback: String?): DailyRetentionUiState {
        val today = gateway.todayDayKey()
        val r = gateway.retentionState
        r.syncToDay(today)
        val canCheckIn = r.canCheckInToday(today)
        val nextDay = r.nextCheckInDayNumber()
        val canDoubleAd = !canCheckIn &&
            r.checkInStreak > 0 &&
            adGateway?.isRewardedAvailable(RewardedPlacement.DAILY_CHECKIN_DOUBLE) == true
        return DailyRetentionUiState(
            checkInStreak = r.checkInStreak,
            canCheckInToday = canCheckIn,
            canDoubleCheckInWithAd = canDoubleAd,
            nextCheckInDay = nextDay,
            nextReward = DailyRetentionState.CHECK_IN_REWARDS[nextDay - 1],
            tasks = DailyTaskKind.entries.map { kind ->
                DailyTaskRowUi(
                    kind = kind,
                    progress = r.progressOf(kind, today),
                    claimed = kind in r.claimedTasks,
                    ready = r.canClaimTask(kind, today)
                )
            },
            feedback = feedback
        )
    }

    fun onClaimCheckIn() {
        val result = claimCheckInUseCase()
        uiState.emit(buildSnapshot(feedback = result.message))
    }

    fun onDoubleCheckInWithAd() {
        val ads = adGateway ?: return
        if (!uiState.value.canDoubleCheckInWithAd) return
        ads.showRewarded(
            placement = RewardedPlacement.DAILY_CHECKIN_DOUBLE,
            onRewardEarned = {
                val res = doubleCheckInUseCase()
                uiState.emit(buildSnapshot(feedback = res.message))
            },
            onClosedWithoutReward = {
                uiState.emit(buildSnapshot(feedback = "ℹ️ Bạn đã đóng quảng cáo sớm nên chưa nhận thưởng x2."))
            }
        )
    }

    fun onClaimTask(task: DailyTaskKind) {
        val result = claimTaskUseCase(task)
        if (result.success) {
            uiState.emit(buildSnapshot(feedback = result.message))
        }
    }
}

// ==================== 2. Settings ViewModel ====================

data class SettingsUiState(
    val musicEnabled: Boolean,
    val sfxEnabled: Boolean,
    val selectedWeather: CozyWeather,
    val timeAtmosphereLabel: String,
    val playerStyle: PlayerStyle,
    val isFemaleAvatar: Boolean,
    val feedback: String? = null
)

class SettingsViewModel(
    private val gateway: SettingsGateway
) {
    private val toggleMusicUseCase = ToggleMusicUseCase(gateway)
    private val toggleSfxUseCase = ToggleSfxUseCase(gateway)
    private val selectWeatherUseCase = SelectWeatherUseCase(gateway)
    private val switchGenderUseCase = SwitchAvatarGenderUseCase(gateway)

    val uiState = UiStateHolder(buildSnapshot(feedback = null))

    private fun buildSnapshot(feedback: String?): SettingsUiState = SettingsUiState(
        musicEnabled = gateway.isMusicEnabled(),
        sfxEnabled = gateway.isSfxEnabled(),
        selectedWeather = gateway.currentWeather(),
        timeAtmosphereLabel = gateway.currentTimeLabel(),
        playerStyle = gateway.currentPlayerStyle(),
        isFemaleAvatar = gateway.isFemaleAvatar(),
        feedback = feedback
    )

    fun onToggleMusic() {
        val res = toggleMusicUseCase()
        uiState.emit(buildSnapshot(res.message))
    }

    fun onToggleSfx() {
        val res = toggleSfxUseCase()
        uiState.emit(buildSnapshot(res.message))
    }

    fun onSelectWeather(weather: CozyWeather) {
        val res = selectWeatherUseCase(weather)
        uiState.emit(buildSnapshot(res.message))
    }

    fun onSwitchGender() {
        val res = switchGenderUseCase()
        uiState.emit(buildSnapshot(res.message))
    }
}

// ==================== 3. Cat Household & Album Journal ViewModel ====================

data class CatJournalUiState(
    val selectedTab: Int,
    val activeCatId: Long,
    val catCount: Int,
    val unlockedMoments: Set<CatMoment>,
    val revision: Long = 0L,
    val feedback: String? = null,
    val preserveScroll: Boolean = true
)

class CatJournalViewModel(
    private val catsProvider: () -> List<CatProfile>,
    initialActiveCatId: Long,
    private val unlockedMoments: Set<CatMoment>,
    initialTab: Int = 0,
    private val onRenamePersist: (CatProfile, String) -> Unit
) {
    val uiState = UiStateHolder(
        CatJournalUiState(
            selectedTab = initialTab,
            activeCatId = initialActiveCatId,
            catCount = catsProvider().size,
            unlockedMoments = unlockedMoments,
            revision = 0L,
            feedback = null,
            preserveScroll = false
        )
    )

    val cats: List<CatProfile>
        get() = catsProvider()

    fun onSelectTab(tab: Int) {
        if (uiState.value.selectedTab == tab) return
        uiState.emit(
            uiState.value.copy(
                selectedTab = tab,
                revision = uiState.value.revision + 1L,
                feedback = null,
                preserveScroll = false
            )
        )
    }

    fun onRenameCat(cat: CatProfile, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        onRenamePersist(cat, trimmed)
        uiState.emit(
            uiState.value.copy(
                catCount = catsProvider().size,
                revision = uiState.value.revision + 1L,
                feedback = "✅ Đã đổi tên bé mèo thành \"$trimmed\"!",
                preserveScroll = true
            )
        )
    }
}

// ==================== 4. Food Shop ViewModel ====================

data class FoodShopMealRowUi(
    val meal: FarmMeal,
    val stock: Int,
    val canAfford: Boolean
)

data class FoodShopUiState(
    val gold: Int,
    val meals: List<FoodShopMealRowUi>,
    val feedback: String? = null
)

class FoodShopViewModel(
    private val gateway: FoodShopGateway
) {
    private val buyMealUseCase = BuyMealUseCase(gateway)

    val uiState = UiStateHolder(buildSnapshot(feedback = null))

    private fun buildSnapshot(feedback: String?): FoodShopUiState {
        val gold = gateway.currentGold()
        val rows = FarmMeal.entries
            .filter { it.minLevel <= gateway.farmState.level }
            .map { meal ->
                FoodShopMealRowUi(
                    meal = meal,
                    stock = gateway.farmState.meals[meal] ?: 0,
                    canAfford = gold >= meal.price
                )
            }
        return FoodShopUiState(gold = gold, meals = rows, feedback = feedback)
    }

    fun onBuyMeal(meal: FarmMeal) {
        val res = buyMealUseCase(meal)
        uiState.emit(buildSnapshot(feedback = res.message))
    }
}

// ==================== 5. Story Journal ViewModel ====================

data class StoryJournalUiState(
    val level: Int,
    val xp: Int,
    val xpForNextLevel: Int,
    val chapter: StoryChapterDef?,
    val goals: List<QuestGoalProgress>,
    val canClaimChapter: Boolean,
    val canClaimPrestige: Boolean,
    val ordersCompleted: Int,
    val nextPrestigeTarget: Int,
    val feedback: String? = null
)

class StoryJournalViewModel(
    private val gateway: StoryJournalGateway
) {
    private val claimChapterUseCase = ClaimStoryChapterUseCase(gateway)
    private val claimPrestigeUseCase = ClaimPrestigeChestUseCase(gateway)

    val uiState = UiStateHolder(buildSnapshot(feedback = null))

    private fun buildSnapshot(feedback: String?): StoryJournalUiState {
        val fs = gateway.farmState
        val placed = gateway.placedItems()
        val chapter = StoryProgression.currentChapter(fs)
        val goals = chapter?.evaluateGoals(fs, placed).orEmpty()
        return StoryJournalUiState(
            level = fs.level,
            xp = fs.xp,
            xpForNextLevel = fs.xpForNextLevel(),
            chapter = chapter,
            goals = goals,
            canClaimChapter = StoryProgression.canClaimCurrentChapter(fs, placed),
            canClaimPrestige = StoryProgression.canClaimPrestigeChest(fs),
            ordersCompleted = fs.ordersCompleted,
            nextPrestigeTarget = StoryProgression.nextPrestigeTarget(fs),
            feedback = feedback
        )
    }

    fun onClaimChapter() {
        val res = claimChapterUseCase()
        uiState.emit(buildSnapshot(feedback = res.message))
    }

    fun onClaimPrestigeChest() {
        val res = claimPrestigeUseCase()
        uiState.emit(buildSnapshot(feedback = res.message))
    }
}
