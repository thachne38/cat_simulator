package com.zendastudio.animalsimulator

import android.content.Context
import java.util.Calendar

enum class DailyTaskKind(
    val id: String,
    val icon: String,
    val title: String,
    val target: Int,
    val rewardGold: Int,
    val rewardXp: Int
) {
    CARE_CAT("care_cat", "💕", "Vuốt ve / chăm sóc mèo 3 lần", 3, 30, 25),
    FARM_TEND("farm_tend", "🌾", "Tưới cây hoặc thu hoạch 3 lần", 3, 35, 30),
    EXPLORE_FISH("explore_fish", "🎣", "Câu trúng cá hoặc dạo công viên", 1, 35, 30)
}

data class CheckInRewardDef(
    val dayNumber: Int, // 1..7
    val icon: String,
    val label: String,
    val gold: Int = 0,
    val xp: Int = 0,
    val bonusMeal: FarmMeal? = null,
    val bonusMealQty: Int = 0,
    val bonusCrop: FarmCrop? = null,
    val bonusCropQty: Int = 0
)

/**
 * Pure game rules & persistence for 7-Day Cozy Login Check-in & 3 Auto-Resetting Daily Tasks.
 * Designed with anti-inflation moderate rewards to encourage cozy daily visits.
 */
class DailyRetentionState(
    var lastDayKey: Int = 0,          // yyyyMMdd
    var lastCheckInDayKey: Int = 0,   // yyyyMMdd when last checked in
    var checkInStreak: Int = 0,       // 0..7
    val taskProgress: MutableMap<DailyTaskKind, Int> = mutableMapOf(),
    val claimedTasks: MutableSet<DailyTaskKind> = mutableSetOf(),
    var parkNpcFriendship: Int = 0    // 0..100 friendship points with Park Cafe Vendor
) {
    fun syncToDay(todayKey: Int) {
        if (lastDayKey != todayKey) {
            lastDayKey = todayKey
            taskProgress.clear()
            claimedTasks.clear()
        }
    }

    fun canCheckInToday(todayKey: Int): Boolean = lastCheckInDayKey != todayKey

    fun nextCheckInDayNumber(): Int = (checkInStreak % 7) + 1

    fun claimDailyCheckIn(todayKey: Int): CheckInRewardDef? {
        syncToDay(todayKey)
        if (!canCheckInToday(todayKey)) return null
        val dayNum = nextCheckInDayNumber()
        checkInStreak = dayNum
        lastCheckInDayKey = todayKey
        return CHECK_IN_REWARDS[dayNum - 1]
    }

    fun recordTaskProgress(kind: DailyTaskKind, todayKey: Int, amount: Int = 1) {
        if (amount <= 0) return
        syncToDay(todayKey)
        val cur = taskProgress[kind] ?: 0
        taskProgress[kind] = (cur + amount).coerceAtMost(kind.target)
    }

    fun progressOf(kind: DailyTaskKind, todayKey: Int): Int {
        syncToDay(todayKey)
        return (taskProgress[kind] ?: 0).coerceAtMost(kind.target)
    }

    fun canClaimTask(kind: DailyTaskKind, todayKey: Int): Boolean {
        syncToDay(todayKey)
        return kind !in claimedTasks && progressOf(kind, todayKey) >= kind.target
    }

    fun claimTask(kind: DailyTaskKind, todayKey: Int): Boolean {
        if (!canClaimTask(kind, todayKey)) return false
        claimedTasks.add(kind)
        return true
    }

    fun hasUnclaimedRewards(todayKey: Int): Boolean {
        syncToDay(todayKey)
        return canCheckInToday(todayKey) || DailyTaskKind.entries.any { canClaimTask(it, todayKey) }
    }

    fun parkDiscountPercent(): Int = when {
        parkNpcFriendship >= 80 -> 35
        parkNpcFriendship >= 50 -> 25
        parkNpcFriendship >= 25 -> 15
        else -> 0
    }

    fun parkFriendshipLevel(): Int = (parkNpcFriendship / 20 + 1).coerceIn(1, 5)

    fun giftFlowerToParkNpc(crop: FarmCrop): Int {
        val gain = when (crop) {
            FarmCrop.GARDEN_ROSE -> 22
            FarmCrop.TULIP -> 16
            FarmCrop.SUNFLOWER -> 12
            else -> 8
        }
        parkNpcFriendship = (parkNpcFriendship + gain).coerceAtMost(100)
        return gain
    }

    fun save(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putInt("lastDayKey", lastDayKey)
            putInt("lastCheckInDayKey", lastCheckInDayKey)
            putInt("checkInStreak", checkInStreak)
            putInt("parkNpcFriendship", parkNpcFriendship)
            DailyTaskKind.entries.forEach { k ->
                putInt("prog_${k.id}", taskProgress[k] ?: 0)
                putBoolean("claim_${k.id}", k in claimedTasks)
            }
            apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "cat_home_daily_retention"

        val CHECK_IN_REWARDS: List<CheckInRewardDef> = listOf(
            CheckInRewardDef(1, "🪙", "+40 Vàng", gold = 40, xp = 15),
            CheckInRewardDef(2, "🍼", "2 Sữa ấm mèo con", bonusMeal = FarmMeal.WARM_KITTEN_MILK, bonusMealQty = 2, xp = 20),
            CheckInRewardDef(3, "🪙", "+55 Vàng", gold = 55, xp = 25),
            CheckInRewardDef(4, "🌻", "2 Hướng dương + 30 XP", bonusCrop = FarmCrop.SUNFLOWER, bonusCropQty = 2, xp = 30),
            CheckInRewardDef(5, "🪙", "+70 Vàng", gold = 70, xp = 30),
            CheckInRewardDef(6, "🍣", "1 Đại tiệc cá hồi + 45 XP", bonusMeal = FarmMeal.SALMON_FEAST, bonusMealQty = 1, xp = 45),
            CheckInRewardDef(7, "🎁", "+120 Vàng + 80 XP", gold = 120, xp = 80)
        )

        fun todayDayKey(nowMs: Long = System.currentTimeMillis()): Int {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
            return cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
        }

        fun load(context: Context, todayKey: Int = todayDayKey()): DailyRetentionState {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val state = DailyRetentionState(
                lastDayKey = prefs.getInt("lastDayKey", 0),
                lastCheckInDayKey = prefs.getInt("lastCheckInDayKey", 0),
                checkInStreak = prefs.getInt("checkInStreak", 0).coerceIn(0, 7),
                parkNpcFriendship = prefs.getInt("parkNpcFriendship", 0).coerceIn(0, 100)
            )
            DailyTaskKind.entries.forEach { k ->
                val p = prefs.getInt("prog_${k.id}", 0)
                if (p > 0) state.taskProgress[k] = p
                if (prefs.getBoolean("claim_${k.id}", false)) state.claimedTasks.add(k)
            }
            state.syncToDay(todayKey)
            return state
        }
    }
}
