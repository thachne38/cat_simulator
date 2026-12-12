package com.zendastudio.animalsimulator.presentation

import com.zendastudio.animalsimulator.FarmCrop
import com.zendastudio.animalsimulator.FarmMeal
import com.zendastudio.animalsimulator.FarmPlotZone
import com.zendastudio.animalsimulator.FlowerBouquetRecipe
import com.zendastudio.animalsimulator.PondFish
import com.zendastudio.animalsimulator.domain.ClaimPrestigeChestUseCase
import com.zendastudio.animalsimulator.domain.ClaimStoryChapterUseCase
import com.zendastudio.animalsimulator.domain.CookMealUseCase
import com.zendastudio.animalsimulator.domain.CraftBouquetUseCase
import com.zendastudio.animalsimulator.domain.DeliverOrderUseCase
import com.zendastudio.animalsimulator.domain.FarmPopupGateway
import com.zendastudio.animalsimulator.domain.PopupActionResult
import com.zendastudio.animalsimulator.domain.RefreshOrderUseCase
import com.zendastudio.animalsimulator.domain.UnlockFarmZoneUseCase

sealed interface FarmSheetPage {
    data class Seeds(val plotIndex: Int? = null) : FarmSheetPage
    data class SeedDetail(val crop: FarmCrop, val plotIndex: Int? = null) : FarmSheetPage
    data object Inventory : FarmSheetPage
    data class CropDetail(val crop: FarmCrop) : FarmSheetPage
    data class FishDetail(val fish: PondFish) : FarmSheetPage
    data object Kitchen : FarmSheetPage
    data class MealRecipe(val meal: FarmMeal, val fromInventory: Boolean = false) : FarmSheetPage
    data object Orders : FarmSheetPage
    data class UnlockZone(val zone: FarmPlotZone) : FarmSheetPage
    data object StoryJournal : FarmSheetPage
}

data class FarmPopupUiState(
    val page: FarmSheetPage? = null,
    val gold: Int = 0,
    val level: Int = 1,
    val feedback: String? = null,
    val preserveScroll: Boolean = false,
    val revision: Long = 0L
) {
    val isOpen: Boolean get() = page != null

    val hasParentPage: Boolean
        get() = parentPageOf(page) != null

    companion object {
        fun parentPageOf(page: FarmSheetPage?): FarmSheetPage? = when (page) {
            is FarmSheetPage.SeedDetail -> FarmSheetPage.Seeds(page.plotIndex)
            is FarmSheetPage.CropDetail -> FarmSheetPage.Inventory
            is FarmSheetPage.FishDetail -> FarmSheetPage.Inventory
            is FarmSheetPage.MealRecipe -> if (page.fromInventory) FarmSheetPage.Inventory else FarmSheetPage.Kitchen
            else -> null
        }
    }
}

/**
 * MVVM ViewModel managing every overlay sheet in FarmScreen.
 * All in-sheet actions mutate state and emit in-place updates (preserving scroll on the same page)
 * so the Mint overlay card never closes & reopens or flickers.
 */
class FarmPopupViewModel(
    private val gateway: FarmPopupGateway
) {
    private val craftBouquetUseCase = CraftBouquetUseCase(gateway)
    private val cookMealUseCase = CookMealUseCase(gateway)
    private val refreshOrderUseCase = RefreshOrderUseCase(gateway)
    private val deliverOrderUseCase = DeliverOrderUseCase(gateway)
    private val unlockZoneUseCase = UnlockFarmZoneUseCase(gateway)
    private val claimChapterUseCase = ClaimStoryChapterUseCase(gateway)
    private val claimPrestigeUseCase = ClaimPrestigeChestUseCase(gateway)

    val uiState = UiStateHolder(FarmPopupUiState())

    private fun emitPage(page: FarmSheetPage?, feedback: String?, preserveScroll: Boolean) {
        val prev = uiState.value
        uiState.emit(
            FarmPopupUiState(
                page = page,
                gold = gateway.currentGold(),
                level = gateway.farmState.level,
                feedback = feedback,
                preserveScroll = preserveScroll,
                revision = prev.revision + 1L
            )
        )
    }

    fun open(page: FarmSheetPage) {
        if (page is FarmSheetPage.Orders) {
            gateway.farmState.ensureOrdersFilled()
        }
        val samePage = uiState.value.page == page
        emitPage(page = page, feedback = null, preserveScroll = samePage)
    }

    fun navigateBack(): Boolean {
        val current = uiState.value.page ?: return false
        val parent = FarmPopupUiState.parentPageOf(current)
        if (parent != null) {
            emitPage(page = parent, feedback = null, preserveScroll = false)
        } else {
            close()
        }
        return true
    }

    fun close() {
        if (!uiState.value.isOpen) return
        emitPage(page = null, feedback = null, preserveScroll = false)
    }

    fun onCraftBouquet(recipe: FlowerBouquetRecipe) {
        val res = craftBouquetUseCase(recipe)
        emitPage(page = FarmSheetPage.Kitchen, feedback = res.message, preserveScroll = true)
    }

    fun onCookMeal(meal: FarmMeal, fromInventory: Boolean) {
        val res = cookMealUseCase(meal)
        emitPage(
            page = FarmSheetPage.MealRecipe(meal, fromInventory),
            feedback = res.message,
            preserveScroll = true
        )
    }

    fun onRefreshOrder(index: Int) {
        val res = refreshOrderUseCase(index)
        emitPage(page = FarmSheetPage.Orders, feedback = res.message, preserveScroll = true)
    }

    fun onDeliverOrder(index: Int) {
        val res = deliverOrderUseCase(index)
        emitPage(page = FarmSheetPage.Orders, feedback = res.message, preserveScroll = true)
    }

    fun onUnlockZone(zone: FarmPlotZone): PopupActionResult {
        val res = unlockZoneUseCase(zone)
        if (res.success) {
            close()
        } else {
            emitPage(page = FarmSheetPage.UnlockZone(zone), feedback = res.message, preserveScroll = true)
        }
        return res
    }

    fun onClaimChapter() {
        val res = claimChapterUseCase()
        emitPage(page = FarmSheetPage.StoryJournal, feedback = res.message, preserveScroll = true)
    }

    fun onClaimPrestigeChest() {
        val res = claimPrestigeUseCase()
        emitPage(page = FarmSheetPage.StoryJournal, feedback = res.message, preserveScroll = true)
    }
}
