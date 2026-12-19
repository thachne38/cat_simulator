package com.zendastudio.animalsimulator.presentation

import com.zendastudio.animalsimulator.FarmCrop
import com.zendastudio.animalsimulator.FarmMeal
import com.zendastudio.animalsimulator.domain.AdGateway
import com.zendastudio.animalsimulator.domain.BuyParkCafeMealUseCase
import com.zendastudio.animalsimulator.domain.ClaimFreeStrayMilkUseCase
import com.zendastudio.animalsimulator.domain.FeedCompanionWarmMilkUseCase
import com.zendastudio.animalsimulator.domain.FeedStrayMealUseCase
import com.zendastudio.animalsimulator.domain.GentlePetStrayUseCase
import com.zendastudio.animalsimulator.domain.GiftFlowerToVendorUseCase
import com.zendastudio.animalsimulator.domain.ParkPopupGateway
import com.zendastudio.animalsimulator.domain.RewardedPlacement

sealed interface ParkSheetPage {
    data object SwitchCompanion : ParkSheetPage
    data object CafeCart : ParkSheetPage
    data object StrayKitten : ParkSheetPage
}

data class ParkPopupUiState(
    val page: ParkSheetPage? = null,
    val gold: Int = 0,
    val strayTrust: Int = 0,
    val remainingStrayMilkAds: Int = 0,
    val feedback: String? = null,
    val preserveScroll: Boolean = false,
    val revision: Long = 0L
) {
    val isOpen: Boolean get() = page != null
}

/**
 * MVVM ViewModel managing every overlay sheet in ParkScreen (Switch Companion, Warm Milk Cafe Cart,
 * Stray Kitten Rescue). Mutates domain state via UseCases and emits in-place UI updates so the
 * overlay never flashes or re-animates while open.
 */
class ParkPopupViewModel(
    private val gateway: ParkPopupGateway,
    private val adGateway: AdGateway? = null
) {
    private val buyMealUseCase = BuyParkCafeMealUseCase(gateway)
    private val giftFlowerUseCase = GiftFlowerToVendorUseCase(gateway)
    private val feedWarmMilkUseCase = FeedCompanionWarmMilkUseCase(gateway)
    private val gentlePetStrayUseCase = GentlePetStrayUseCase(gateway)
    private val feedStrayMealUseCase = FeedStrayMealUseCase(gateway)
    private val claimFreeStrayMilkUseCase = ClaimFreeStrayMilkUseCase(gateway)

    val uiState = UiStateHolder(ParkPopupUiState())

    private fun emitPage(page: ParkSheetPage?, feedback: String?, preserveScroll: Boolean) {
        val prev = uiState.value
        uiState.emit(
            ParkPopupUiState(
                page = page,
                gold = gateway.currentGold(),
                strayTrust = gateway.currentStray().trust,
                remainingStrayMilkAds = adGateway?.remainingRewardedToday(RewardedPlacement.STRAY_FREE_MILK) ?: 0,
                feedback = feedback,
                preserveScroll = preserveScroll,
                revision = prev.revision + 1L
            )
        )
    }

    fun open(page: ParkSheetPage) {
        val samePage = uiState.value.page == page
        emitPage(page = page, feedback = null, preserveScroll = samePage)
    }

    fun close() {
        if (!uiState.value.isOpen) return
        emitPage(page = null, feedback = null, preserveScroll = false)
    }

    fun onBuyCafeMeal(meal: FarmMeal) {
        val res = buyMealUseCase(meal)
        emitPage(page = ParkSheetPage.CafeCart, feedback = res.message, preserveScroll = true)
    }

    fun onGiftFlower(flower: FarmCrop) {
        val res = giftFlowerUseCase(flower)
        emitPage(page = ParkSheetPage.CafeCart, feedback = res.message, preserveScroll = true)
    }

    fun onFeedCompanionWarmMilk() {
        val res = feedWarmMilkUseCase()
        emitPage(page = ParkSheetPage.CafeCart, feedback = res.message, preserveScroll = true)
    }

    fun onChatWithVendor() {
        gateway.playPopSound()
        val cat = gateway.currentCompanion()
        val stage = cat.lifeStage()
        val quote = "👩‍🍳 Cô Bán Sữa: “Ôi bé ${cat.name} (${cat.breed.flag} ${cat.breed.title}) đang ở giai đoạn ${stage.title} trông ngoan quá! Mèo nhà cô thích nhất là chiều mát ra công viên ngắm cá chép và làm quen với các bạn mèo hàng xóm đấy!”"
        emitPage(page = ParkSheetPage.CafeCart, feedback = quote, preserveScroll = true)
    }

    fun onGentlePetStray() {
        val res = gentlePetStrayUseCase()
        emitPage(page = ParkSheetPage.StrayKitten, feedback = res.message, preserveScroll = true)
    }

    fun onFeedStrayMeal(meal: FarmMeal) {
        val res = feedStrayMealUseCase(meal)
        emitPage(page = ParkSheetPage.StrayKitten, feedback = res.message, preserveScroll = true)
    }

    fun onClaimFreeStrayMilkWithAd() {
        val ads = adGateway ?: return
        if (!ads.isRewardedAvailable(RewardedPlacement.STRAY_FREE_MILK)) return
        ads.showRewarded(
            placement = RewardedPlacement.STRAY_FREE_MILK,
            onRewardEarned = {
                val res = claimFreeStrayMilkUseCase()
                emitPage(page = ParkSheetPage.StrayKitten, feedback = res.message, preserveScroll = true)
            },
            onClosedWithoutReward = {
                emitPage(
                    page = ParkSheetPage.StrayKitten,
                    feedback = "ℹ️ Bạn đã đóng quảng cáo sớm nên chưa nhận Sữa ấm miễn phí.",
                    preserveScroll = true
                )
            }
        )
    }
}
