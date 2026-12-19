package com.zendastudio.animalsimulator.domain

import com.zendastudio.animalsimulator.CatGrowth
import com.zendastudio.animalsimulator.CatProfile
import com.zendastudio.animalsimulator.ChapterRewardClaim
import com.zendastudio.animalsimulator.CozyWeather
import com.zendastudio.animalsimulator.DailyRetentionState
import com.zendastudio.animalsimulator.DailyTaskKind
import com.zendastudio.animalsimulator.FarmCrop
import com.zendastudio.animalsimulator.FarmMeal
import com.zendastudio.animalsimulator.FarmPlotZone
import com.zendastudio.animalsimulator.FarmState
import com.zendastudio.animalsimulator.FlowerBouquetRecipe
import com.zendastudio.animalsimulator.GameItemType
import com.zendastudio.animalsimulator.PlacedItem
import com.zendastudio.animalsimulator.PlayerStyle
import com.zendastudio.animalsimulator.StoryProgression
import com.zendastudio.animalsimulator.StrayKittenState

/**
 * Pure-Kotlin result returned by domain UseCases to drive reactive MVVM UiState updates.
 */
data class PopupActionResult(
    val success: Boolean,
    val message: String
)

// ==================== 1. Daily Retention UseCases ====================

interface DailyRetentionGateway {
    val retentionState: DailyRetentionState
    val farmState: FarmState
    fun todayDayKey(): Int
    fun grantGold(amount: Int)
    fun onCheckInClaimedSound()
    fun persistAndRefresh()
}

class ClaimDailyCheckInUseCase(private val gateway: DailyRetentionGateway) {
    operator fun invoke(): PopupActionResult {
        val today = gateway.todayDayKey()
        gateway.retentionState.syncToDay(today)
        val claimed = gateway.retentionState.claimDailyCheckIn(today)
            ?: return PopupActionResult(false, "Bạn đã điểm danh hôm nay rồi. Hẹn gặp lại ngày mai nhé!")
        if (claimed.gold > 0) gateway.grantGold(claimed.gold)
        if (claimed.xp > 0) gateway.farmState.addXp(claimed.xp)
        claimed.bonusMeal?.let { m ->
            gateway.farmState.meals[m] = (gateway.farmState.meals[m] ?: 0) + claimed.bonusMealQty
        }
        claimed.bonusCrop?.let { c ->
            gateway.farmState.produce[c] = (gateway.farmState.produce[c] ?: 0) + claimed.bonusCropQty
        }
        gateway.onCheckInClaimedSound()
        gateway.persistAndRefresh()
        return PopupActionResult(
            true,
            "🎉 Đã nhận quà Điểm danh Ngày ${claimed.dayNumber}: ${claimed.label}!"
        )
    }
}

class ClaimDailyTaskUseCase(private val gateway: DailyRetentionGateway) {
    operator fun invoke(task: DailyTaskKind): PopupActionResult {
        val today = gateway.todayDayKey()
        gateway.retentionState.syncToDay(today)
        if (!gateway.retentionState.claimTask(task, today)) {
            return PopupActionResult(false, "Nhiệm vụ chưa sẵn sàng để nhận thưởng.")
        }
        gateway.grantGold(task.rewardGold)
        gateway.farmState.addXp(task.rewardXp)
        gateway.onCheckInClaimedSound()
        gateway.persistAndRefresh()
        return PopupActionResult(
            true,
            "🎉 Hoàn thành nhiệm vụ: +${task.rewardGold} 🪙 & +${task.rewardXp} XP!"
        )
    }
}

class DoubleDailyCheckInUseCase(private val gateway: DailyRetentionGateway) {
    operator fun invoke(): PopupActionResult {
        val r = gateway.retentionState
        val streakIdx = (r.checkInStreak - 1).coerceIn(0, DailyRetentionState.CHECK_IN_REWARDS.lastIndex)
        val reward = DailyRetentionState.CHECK_IN_REWARDS[streakIdx]
        if (reward.gold > 0) gateway.grantGold(reward.gold)
        if (reward.xp > 0) gateway.farmState.addXp(reward.xp)
        reward.bonusMeal?.let { m ->
            gateway.farmState.meals[m] = (gateway.farmState.meals[m] ?: 0) + reward.bonusMealQty
        }
        reward.bonusCrop?.let { c ->
            gateway.farmState.produce[c] = (gateway.farmState.produce[c] ?: 0) + reward.bonusCropQty
        }
        gateway.onCheckInClaimedSound()
        gateway.persistAndRefresh()
        return PopupActionResult(
            true,
            "🎬 Đã nhân đôi Quà Điểm Danh Ngày ${reward.dayNumber}: +${reward.label}!"
        )
    }
}

// ==================== 2. Settings UseCases ====================

interface SettingsGateway {
    fun isMusicEnabled(): Boolean
    fun setMusicEnabled(enabled: Boolean)
    fun isSfxEnabled(): Boolean
    fun setSfxEnabled(enabled: Boolean)
    fun currentWeather(): CozyWeather
    fun setWeather(weather: CozyWeather)
    fun currentTimeLabel(): String
    fun currentPlayerStyle(): PlayerStyle
    fun isFemaleAvatar(): Boolean
    fun setFemaleAvatar(female: Boolean)
    fun playClickSound()
}

class ToggleMusicUseCase(private val gateway: SettingsGateway) {
    operator fun invoke(): PopupActionResult {
        val next = !gateway.isMusicEnabled()
        gateway.setMusicEnabled(next)
        gateway.playClickSound()
        return PopupActionResult(true, if (next) "🎵 Đã bật nhạc nền chill." else "🔇 Đã tắt nhạc nền.")
    }
}

class ToggleSfxUseCase(private val gateway: SettingsGateway) {
    operator fun invoke(): PopupActionResult {
        val next = !gateway.isSfxEnabled()
        gateway.setSfxEnabled(next)
        gateway.playClickSound()
        return PopupActionResult(true, if (next) "🔊 Đã bật hiệu ứng âm thanh." else "🔈 Đã tắt hiệu ứng âm thanh.")
    }
}

class SelectWeatherUseCase(private val gateway: SettingsGateway) {
    operator fun invoke(weather: CozyWeather): PopupActionResult {
        gateway.setWeather(weather)
        gateway.playClickSound()
        return PopupActionResult(true, "🌤️ Thời tiết ngoài trời: ${weather.icon} ${weather.title}")
    }
}

class SwitchAvatarGenderUseCase(private val gateway: SettingsGateway) {
    operator fun invoke(): PopupActionResult {
        val nextFemale = !gateway.isFemaleAvatar()
        gateway.setFemaleAvatar(nextFemale)
        gateway.playClickSound()
        return PopupActionResult(
            true,
            "🔄 Đã chuyển nhân vật sang: ${if (nextFemale) "👧 Nữ" else "👦 Nam"}"
        )
    }
}

// ==================== 3. Food Shop UseCase ====================

interface FoodShopGateway {
    val farmState: FarmState
    fun currentGold(): Int
    fun spendGold(amount: Int): Boolean
    fun onPurchasedSound()
    fun persistAndRefresh()
}

class BuyMealUseCase(private val gateway: FoodShopGateway) {
    operator fun invoke(meal: FarmMeal): PopupActionResult {
        if (gateway.currentGold() < meal.price || !gateway.spendGold(meal.price)) {
            return PopupActionResult(false, "Chưa đủ vàng! Hãy giao đơn hàng ở Nông trại nhé.")
        }
        gateway.farmState.meals[meal] = (gateway.farmState.meals[meal] ?: 0) + 1
        gateway.onPurchasedSound()
        gateway.persistAndRefresh()
        return PopupActionResult(true, "✅ Đã mua 1 ${meal.icon} ${meal.title} vào kho!")
    }
}

// ==================== 4. Story Journal UseCases ====================

interface StoryJournalGateway {
    val farmState: FarmState
    fun placedItems(): List<PlacedItem>
    fun applyChapterReward(claim: ChapterRewardClaim)
}

class ClaimStoryChapterUseCase(private val gateway: StoryJournalGateway) {
    operator fun invoke(): PopupActionResult {
        val claimed = StoryProgression.claimCurrentChapter(gateway.farmState, gateway.placedItems())
            ?: return PopupActionResult(false, "Hãy hoàn thành hết mục tiêu chương hiện tại nhé!")
        gateway.applyChapterReward(claimed)
        return PopupActionResult(true, "🎊 Hoàn thành ${claimed.chapterTitle}! ${claimed.summaryText}")
    }
}

class ClaimPrestigeChestUseCase(private val gateway: StoryJournalGateway) {
    operator fun invoke(): PopupActionResult {
        val claimed = StoryProgression.claimPrestigeChest(gateway.farmState)
            ?: return PopupActionResult(false, "Chưa đủ mốc đơn hàng để mở Rương Mùa Vụ.")
        gateway.applyChapterReward(claimed)
        return PopupActionResult(true, "🎉 Đã nhận Rương Mùa Vụ: ${claimed.summaryText}!")
    }
}

// ==================== 5. Farm Popup UseCases ====================

interface FarmPopupGateway : StoryJournalGateway {
    fun currentGold(): Int
    fun craftBouquetItemToBag(item: GameItemType)
    fun rewardGold(amount: Int)
    fun unlockPlotZone(zone: FarmPlotZone): Boolean
    fun playCoinSound()
    fun playHarvestSound()
    fun persistAndRefresh()
}

class CraftBouquetUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(recipe: FlowerBouquetRecipe): PopupActionResult {
        val crafted = gateway.farmState.craftBouquet(recipe)
        return if (crafted != null) {
            gateway.playHarvestSound()
            gateway.craftBouquetItemToBag(crafted)
            gateway.persistAndRefresh()
            PopupActionResult(
                true,
                "✅ Đã cắm xong ${recipe.icon} ${recipe.title} và cất vào Túi Đồ Trang Trí ở nhà!"
            )
        } else {
            val req = recipe.flowers.entries.joinToString(" + ") { (c, n) ->
                "${c.icon} ${gateway.farmState.produce[c] ?: 0}/$n"
            }
            PopupActionResult(false, "Hãy gieo trồng & thu hoạch đủ hoa ($req) rồi quay lại cắm nhé!")
        }
    }
}

class CookMealUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(meal: FarmMeal): PopupActionResult {
        return if (gateway.farmState.cook(meal)) {
            gateway.playHarvestSound()
            gateway.persistAndRefresh()
            PopupActionResult(true, "✅ Đã nấu xong 1 ${meal.icon} ${meal.title}!")
        } else {
            PopupActionResult(false, "Chưa đủ nguyên liệu hoặc cấp độ để nấu ${meal.title}.")
        }
    }
}

class RefreshOrderUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(index: Int): PopupActionResult {
        StoryProgression.refreshOrder(gateway.farmState, index)
        gateway.persistAndRefresh()
        return PopupActionResult(true, "🔄 Đã đổi đơn hàng #${index + 1}.")
    }
}

class DeliverOrderUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(index: Int, adBonusGoldMultiplier: Float = 1f): PopupActionResult {
        val res = StoryProgression.deliverOrder(gateway.farmState, index)
            ?: return PopupActionResult(false, "Chưa đủ nông sản/món ăn để giao đơn này.")
        val totalGold = (res.goldEarned * adBonusGoldMultiplier).toInt().coerceAtLeast(res.goldEarned)
        val extraGold = totalGold - res.goldEarned
        gateway.playCoinSound()
        gateway.rewardGold(totalGold)
        gateway.persistAndRefresh()
        val lvlMsg = if (res.levelsGained > 0) " 🎉 Lên Lv.${gateway.farmState.level}!" else ""
        val bonusMsg = if (extraGold > 0) " (gồm +$extraGold 🪙 thưởng QC 🎬)" else ""
        return PopupActionResult(true, "✅ Giao xong: +$totalGold 🪙$bonusMsg, +${res.xpEarned} XP!$lvlMsg")
    }
}

class TriggerFarmSpringRainUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(nowMs: Long): PopupActionResult {
        val boosted = gateway.farmState.triggerSpringRain(nowMs)
        if (boosted <= 0) {
            return PopupActionResult(false, "Hiện chưa có ô cây đang lớn để gọi Mưa Mùa Xuân.")
        }
        gateway.playHarvestSound()
        gateway.persistAndRefresh()
        return PopupActionResult(
            true,
            "🌧️ Mưa Mùa Xuân đã tưới mát $boosted ô đất & rút ngắn 50% thời gian chín (+10 XP)!"
        )
    }
}

class UnlockFarmZoneUseCase(private val gateway: FarmPopupGateway) {
    operator fun invoke(zone: FarmPlotZone): PopupActionResult {
        return if (gateway.unlockPlotZone(zone)) {
            gateway.playCoinSound()
            gateway.persistAndRefresh()
            PopupActionResult(true, "🎉 Đã mở khóa ${zone.title} (+6 ô đất mới)!")
        } else {
            PopupActionResult(false, "Chưa đủ vàng để mở khóa ${zone.title}.")
        }
    }
}

// ==================== 6. Park Popup UseCases ====================

interface ParkPopupGateway {
    val farmState: FarmState
    val dailyState: DailyRetentionState?
    fun currentGold(): Int
    fun spendGold(amount: Int): Boolean
    fun currentCompanion(): CatProfile
    fun currentStray(): StrayKittenState
    fun nowMs(): Long
    fun onWarmMilkFed(cat: CatProfile)
    fun playCoinSound()
    fun playHarvestSound()
    fun playPopSound()
    fun saveDailyState()
    fun persistAndRefresh()
}

class BuyParkCafeMealUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(meal: FarmMeal): PopupActionResult {
        val discountPct = gateway.dailyState?.parkDiscountPercent() ?: 0
        val finalPrice = (meal.price * (100 - discountPct) / 100).coerceAtLeast(8)
        return if (gateway.spendGold(finalPrice)) {
            gateway.playCoinSound()
            gateway.farmState.meals[meal] = (gateway.farmState.meals[meal] ?: 0) + 1
            gateway.persistAndRefresh()
            PopupActionResult(true, "✅ Đã mua 1 ${meal.icon} ${meal.title} cất vào túi!")
        } else {
            PopupActionResult(
                false,
                "Chưa đủ $finalPrice 🪙! Bạn cũng có thể tự nấu tại Nhà Bếp Vườn nhé."
            )
        }
    }
}

class GiftFlowerToVendorUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(flower: FarmCrop): PopupActionResult {
        if (!gateway.farmState.consumeProduce(flower, 1)) {
            return PopupActionResult(false, "Bạn không còn ${flower.title} trong túi.")
        }
        val gain = gateway.dailyState?.giftFlowerToParkNpc(flower) ?: 12
        gateway.saveDailyState()
        gateway.playHarvestSound()
        val bonusTreat = (gateway.dailyState?.parkNpcFriendship ?: 0) >= 40
        if (bonusTreat) {
            gateway.farmState.meals[FarmMeal.WARM_KITTEN_MILK] =
                (gateway.farmState.meals[FarmMeal.WARM_KITTEN_MILK] ?: 0) + 1
        }
        gateway.persistAndRefresh()
        val msg = if (bonusTreat) {
            "💐 Cô Bán Sữa cực thích ${flower.title} (+$gain 💕) và tặng lại bạn 1 🍼 Sữa ấm!"
        } else {
            "💐 Cô Bán Sữa rất vui khi nhận ${flower.title} (+$gain 💕 thân thiết)!"
        }
        return PopupActionResult(true, msg)
    }
}

class FeedCompanionWarmMilkUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(): PopupActionResult {
        if (!gateway.farmState.consume(FarmMeal.WARM_KITTEN_MILK)) {
            return PopupActionResult(false, "Bạn đã hết Sữa ấm trong túi.")
        }
        val cat = gateway.currentCompanion()
        cat.hunger = (cat.hunger - 28).coerceAtLeast(0)
        cat.happiness = (cat.happiness + 20).coerceAtMost(100)
        cat.energy = (cat.energy + 16).coerceAtMost(100)
        gateway.onWarmMilkFed(cat)
        gateway.persistAndRefresh()
        return PopupActionResult(true, "💕 ${cat.name} uống sữa ấm ngon lành, bụng tròn xoe!")
    }
}

class GentlePetStrayUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(): PopupActionResult {
        val stray = gateway.currentStray()
        val gain = stray.gentlePet(gateway.nowMs())
        return if (gain > 0) {
            gateway.persistAndRefresh()
            PopupActionResult(
                true,
                "💕 Bé mèo con khẽ kêu meo nhỏ rồi tiến lại gần bạn hơn (+$gain% tin cậy)!"
            )
        } else {
            PopupActionResult(
                false,
                "⏳ Hãy để bé bình tĩnh thêm vài giây hoặc đút chút thức ăn ấm nhé!"
            )
        }
    }
}

class FeedStrayMealUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(meal: FarmMeal): PopupActionResult {
        val stray = gateway.currentStray()
        val now = gateway.nowMs()
        if (!stray.canFeed(now)) {
            val remStr = FarmCrop.formatDuration(stray.feedRemainingSeconds(now))
            return PopupActionResult(
                false,
                "🍼 Bé vừa ăn no bụng rồi, hãy quay lại đút tiếp sau $remStr nhé!"
            )
        }
        if (!gateway.farmState.consume(meal)) {
            return PopupActionResult(false, "Bạn đã hết ${meal.title} trong túi.")
        }
        val gained = stray.feedMeal(meal, now)
        gateway.persistAndRefresh()
        val extra = if (CatGrowth.isKittenSoftMeal(meal)) " 🍼" else ""
        return PopupActionResult(
            true,
            "🥣 Bé mèo con ăn hết sạch phần ${meal.title} (+$gained% tin cậy)!$extra"
        )
    }
}

class ClaimFreeStrayMilkUseCase(private val gateway: ParkPopupGateway) {
    operator fun invoke(): PopupActionResult {
        val stray = gateway.currentStray()
        val gained = stray.feedAdBonusMilk()
        gateway.playHarvestSound()
        gateway.persistAndRefresh()
        return PopupActionResult(
            true,
            "🎬 Đã tặng 1 🍼 Sữa ấm miễn phí! Bé mèo con uống ngon lành (+$gained% tin cậy)!"
        )
    }
}
