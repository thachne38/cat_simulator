package com.zendastudio.animalsimulator

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.*
import android.widget.*
import com.zendastudio.animalsimulator.domain.AdGateway
import com.zendastudio.animalsimulator.domain.FarmPopupGateway
import com.zendastudio.animalsimulator.presentation.FarmPopupUiState
import com.zendastudio.animalsimulator.presentation.FarmPopupViewModel
import com.zendastudio.animalsimulator.presentation.FarmSheetPage
import kotlin.math.*
import kotlin.random.Random

class FarmScreen(
    context: Context,
    private val avatarRes: Int,
    private val playerStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY,
    private val state: FarmState,
    private val adGateway: AdGateway? = null,
    private val gold: () -> Int,
    private val placedItemsProvider: () -> List<PlacedItem>,
    private val onPlant: (Int, FarmCrop) -> Boolean,
    private val onUnlockPlotZone: (FarmPlotZone) -> Boolean,
    private val onCraftBouquetItem: (GameItemType) -> Unit = {},
    private val onDailyFarmProgress: (DailyTaskKind) -> Unit = {},
    private val onRewardGold: (Int) -> Unit,
    private val onClaimChapterReward: (ChapterRewardClaim) -> Unit,
    private val onChanged: () -> Unit,
    private val onExit: () -> Unit
) : FrameLayout(context) {

    private lateinit var scene: ScrollingFarmCanvas
    private lateinit var statusPill: TextView
    private lateinit var chapterPill: TextView
    private lateinit var hint: TextView
    private lateinit var action: Button
    private lateinit var skipCheckpoint: Button
    private lateinit var quickHarvestBtn: Button
    private lateinit var springRainAdBtn: Button
    private lateinit var queuedSeedBtn: Button

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private val sheetHost = MintUi.MintOverlaySheetHost(this)
    private val popupViewModel: FarmPopupViewModel
    private var unsubscribePopup: (() -> Unit)? = null
    private var subtitleBar: NpcSubtitleDialogueBar? = null
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f

    private val isPanelOpen: Boolean
        get() = sheetHost.isShowing

    private data class ZoneAnchor(val zone: FarmPlotZone, val cx: Float, val cy: Float)

    private data class PlotBed(val index: Int, val zone: FarmPlotZone, val wx: Float, val wy: Float)

    // kind: 0=oak, 1=maple, 2=bush, 3=kitchenCottage, 4=orderBoard, 5=stoneWell, 6=player, 7=merchantNpc,
    //       8=appleTree, 9=picnicDecor, 10=entranceArch, 11=wildflowerBush
    private data class FarmDepthItem(
        val sortY: Float,
        val kind: Int,
        val wx: Float = 0f,
        val wy: Float = 0f,
        val widthWorld: Float = 0f,
        val flipped: Boolean = false
    )

    private enum class FishingPhase { IDLE, WAITING, BITE_TIMING }

    private enum class Landmark(val icon: String, val label: String, val wx: Float, val wy: Float, val radius: Float) {
        KITCHEN("🍲", "🍲 Nhà Bếp", -585f, -235f, 126f),
        POND("🎣", "🎣 Thả câu trên cầu gỗ", -545f, 305f, 122f),
        ORDERS("📋", "📋 Bảng Đơn Hàng", 485f, -265f, 112f),
        MERCHANT("💬", "💬 Nói chuyện với Anh Khôi", 640f, -255f, 108f),
        WELL("🪣", "🪣 Múc nước giếng", 720f, 85f, 120f)
    }

    init {
        state.ensureOrdersFilled()
        popupViewModel = FarmPopupViewModel(
            gateway = object : FarmPopupGateway {
                override val farmState: FarmState get() = state
                override fun placedItems(): List<PlacedItem> = placedItemsProvider()
                override fun applyChapterReward(claim: ChapterRewardClaim) {
                    SoundManager.playCoin()
                    onClaimChapterReward(claim)
                    refreshHud()
                }
                override fun currentGold(): Int = gold()
                override fun craftBouquetItemToBag(item: GameItemType) = onCraftBouquetItem(item)
                override fun rewardGold(amount: Int) = onRewardGold(amount)
                override fun unlockPlotZone(zone: FarmPlotZone): Boolean = onUnlockPlotZone(zone)
                override fun playCoinSound() = SoundManager.playCoin()
                override fun playHarvestSound() = SoundManager.playHarvest()
                override fun persistAndRefresh() {
                    onChanged()
                    refreshHud()
                }
            },
            adGateway = adGateway
        )
        scene = ScrollingFarmCanvas(context)
        addView(scene, LayoutParams(-1, -1))

        // Top-Left: Clean Compact Status + Chapter Pill
        val topLeft = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusPill = TextView(context).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
            background = MintUi.cardDrawable(context, 0xECFFFFFF.toInt(), 0xFFD2ECE5.toInt(), 13f, 1.2f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        topLeft.addView(statusPill)

        chapterPill = TextView(context).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_GOLD)
            background = MintUi.cardDrawable(context, 0xF2FFF6DC.toInt(), Color.WHITE, 13f, 1.2f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { openStoryJournal() }
        }
        topLeft.addView(chapterPill, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        addView(topLeft, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(10)
            marginStart = dp(12)
        })

        // Top-Right: Polaroid Snapshot + Home Return Button
        val topRight = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRight.addView(button("📷 Ảnh", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) {
            SoundManager.playCamera()
            val file = PhotoAlbumManager.capturePolaroid(context, scene, "🌾 Nông Trại Nắng Ấm")
            notice(if (file != null) "📷 Đã lưu ảnh Polaroid vào Album Kỷ Niệm!" else "Không thể chụp ảnh lúc này.")
        })
        topRight.addView(button("🏠 Về nhà", MintUi.MINT_PRIMARY, Color.WHITE) {
            SoundManager.playPop()
            onChanged()
            onExit()
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        addView(topRight, LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(10)
            marginEnd = dp(12)
        })

        // Top-Center Toast Banner (clear of buttons)
        hint = TextView(context).apply {
            setTextColor(MintUi.TEXT_PRIMARY)
            background = MintUi.cardDrawable(context, 0xF2F7FEFC.toInt(), 0xFFD2ECE5.toInt(), 14f, 1.2f)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(6), dp(14), dp(6))
            textSize = 12.2f
            setTypeface(null, Typeface.BOLD)
            visibility = View.GONE
        }
        addView(hint, LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(52)
        })

        // Bottom-Left: Unified 360 Virtual Joystick
        stick.contentDescription = "Điều khiển nhân vật 360 độ"
        stick.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                stickX = if (!isPanelOpen) dx else 0f
                stickY = if (!isPanelOpen) dy else 0f
                scene.stopMovement()
                scene.postInvalidateOnAnimation()
            }
        }
        addView(stick, LayoutParams(dp(FarmerAnimator.JOYSTICK_SIZE_DP), dp(FarmerAnimator.JOYSTICK_SIZE_DP), Gravity.BOTTOM or Gravity.START))
        FarmerAnimator.applyUnifiedJoystickLayout(stick, 0, 0)

        // Bottom-Right: Clean Compact Utility Dock
        val dock = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dock.addView(button("🎒 Kho", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) { inventory() })
        dock.addView(button("🌱 Hạt", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) { seeds() },
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5) })
        dock.addView(button("📋 Đơn", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) { openOrdersBoard() },
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5) })
        dock.addView(button("🍲 Bếp", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) { kitchen() },
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5) })
        addView(dock, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = dp(14)
            marginEnd = dp(12)
        })

        // Bottom-Center Contextual Action Button + Smart Quick-Harvest All & Active Seed Indicator
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        action = button("") { scene.interact() }
        actions.addView(action)
        skipCheckpoint = button("Bỏ qua", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { scene.skipCheckpoint() }
        actions.addView(skipCheckpoint, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        quickHarvestBtn = button("🌾 Thu nhanh", MintUi.HONEY_BG, MintUi.TEXT_GOLD) {
            scene.harvestAllRipePlots()
        }.apply { visibility = View.GONE }
        actions.addView(quickHarvestBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        springRainAdBtn = button("🌧️ Mưa Xuân 🎬", MintUi.CARD_READY, MintUi.TEXT_PRIMARY) {
            popupViewModel.onTriggerSpringRainWithAd(System.currentTimeMillis()) { res ->
                notice(res.message)
                scene.updateAction()
                scene.postInvalidateOnAnimation()
            }
        }.apply { visibility = View.GONE }
        actions.addView(springRainAdBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        queuedSeedBtn = button("", MintUi.CARD_READY, MintUi.TEXT_PRIMARY) {
            scene.queuedSeed = null
            scene.updateAction()
            notice("Đã bỏ chọn hạt giống đang cầm.")
        }.apply { visibility = View.GONE }
        actions.addView(queuedSeedBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        addView(actions, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(60)
        })

        refreshHud()
        notice("Dùng joystick góc dưới trái để di chuyển, trồng trọt và mở rộng khu vườn!")
        scene.updateAction()
        unsubscribePopup = popupViewModel.uiState.observe { popupState ->
            renderPopupState(popupState)
        }
    }

    override fun onDetachedFromWindow() {
        unsubscribePopup?.invoke()
        unsubscribePopup = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        FarmerAnimator.applyUnifiedJoystickLayout(stick, w, h)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun refreshHud() {
        statusPill.text = "⭐ Lv.${state.level}  •  🪣 ${state.waterCharges}/${FarmState.MAX_WATER}  •  🪙 ${gold()}"
        val chapter = StoryProgression.currentChapter(state)
        if (chapter != null) {
            val goals = chapter.evaluateGoals(state, placedItemsProvider())
            val done = goals.count { it.completed }
            val prefix = if (done == goals.size) "🎁 " else "📖 "
            chapterPill.text = "${prefix}C.${chapter.number} ($done/${goals.size})"
        } else {
            chapterPill.text = "👑 Đơn: ${state.ordersCompleted}"
        }
    }

    private fun notice(message: String) {
        hint.text = message
        hint.visibility = View.VISIBLE
        hint.removeCallbacks(clearHint)
        hint.postDelayed(clearHint, 3400)
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

    private fun surface(fill: Int, radiusDp: Int = 13, strokeColor: Int = Color.WHITE) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), strokeColor)
    }

    private fun button(
        label: String,
        tint: Int = MintUi.MINT_PRIMARY,
        textColor: Int = if (tint == MintUi.MINT_PRIMARY) Color.WHITE else MintUi.TEXT_PRIMARY,
        click: () -> Unit
    ) = Button(context).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        setTextColor(ColorStateList(states, intArrayOf(0xFF7D9E97.toInt(), textColor)))
        backgroundTintList = null
        val colors = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), surface(0xFFD9EAE5.toInt(), 13, 0xFFC5DDD6.toInt()))
            addState(intArrayOf(), surface(tint, 13))
        }
        background = RippleDrawable(ColorStateList.valueOf(0x2814423A), colors, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(35)
        minimumHeight = dp(35)
        setPadding(dp(10), dp(5), dp(10), dp(6))
        setOnClickListener { click() }
    }

    private fun line(value: String, sizeSp: Float = 13f, bold: Boolean = false, secondary: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = sizeSp
            if (bold) setTypeface(null, Typeface.BOLD)
            setTextColor(if (secondary) MintUi.TEXT_SECONDARY else MintUi.TEXT_PRIMARY)
            setLineSpacing(0f, 1.18f)
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }

    fun back() {
        when {
            subtitleBar != null -> closeSubtitleBar()
            popupViewModel.navigateBack() -> Unit
            else -> onExit()
        }
    }

    private fun closeSubtitleBar() {
        subtitleBar?.let {
            subtitleBar = null
            it.dismiss()
        }
        scene.updateAction()
    }

    private fun closePanel() {
        closeSubtitleBar()
        if (popupViewModel.uiState.value.isOpen) {
            popupViewModel.close()
        } else if (sheetHost.isShowing) {
            sheetHost.dismiss()
            refreshHud()
            scene.updateAction()
        }
    }

    private fun renderPopupState(ui: FarmPopupUiState) {
        val page = ui.page
        if (page == null) {
            if (sheetHost.isShowing) {
                sheetHost.dismiss()
                refreshHud()
                scene.updateAction()
            }
            return
        }

        closeSubtitleBar()
        stickX = 0f
        stickY = 0f
        scene.stopMovement()
        hint.removeCallbacks(clearHint)
        hint.visibility = View.GONE

        val title = when (page) {
            is FarmSheetPage.UnlockZone -> "🔓 Mở Khóa ${page.zone.title}"
            is FarmSheetPage.Seeds -> if (page.plotIndex == null) "🌱 Hạt Giống (Lv.${state.level})" else "🌱 Chọn Hạt Gieo"
            is FarmSheetPage.SeedDetail -> "${page.crop.icon} ${page.crop.title}"
            FarmSheetPage.Inventory -> "🎒 Kho Nông Trại"
            is FarmSheetPage.CropDetail -> "${page.crop.icon} ${page.crop.title}"
            is FarmSheetPage.FishDetail -> "${page.fish.icon} ${page.fish.title}"
            FarmSheetPage.Kitchen -> "🍲 Nhà Bếp & Cắm Hoa"
            is FarmSheetPage.MealRecipe -> "${page.meal.icon} ${page.meal.title}"
            FarmSheetPage.Orders -> "📋 Đơn Hàng Làng Mèo"
            FarmSheetPage.StoryJournal -> "📖 Nhật Ký • Lv.${state.level}"
        }
        val badge = when (page) {
            FarmSheetPage.Orders,
            FarmSheetPage.Kitchen,
            is FarmSheetPage.Seeds,
            is FarmSheetPage.UnlockZone -> "🪙 ${ui.gold}"
            FarmSheetPage.Inventory -> "⭐ Lv.${ui.level}"
            FarmSheetPage.StoryJournal -> "⭐ Lv.${ui.level}"
            else -> null
        }
        val wide = when (page) {
            FarmSheetPage.Inventory,
            FarmSheetPage.Kitchen,
            FarmSheetPage.Orders,
            FarmSheetPage.StoryJournal -> true
            else -> false
        }

        sheetHost.showOrUpdate(
            title = title,
            badge = badge,
            maxWidthDp = if (wide) 500f else 420f,
            showBack = ui.hasParentPage,
            preserveScroll = ui.preserveScroll,
            onHeaderAction = { popupViewModel.navigateBack() },
            onBackdropClick = { popupViewModel.close() }
        ) { rows ->
            when (page) {
                is FarmSheetPage.UnlockZone -> renderUnlockZoneBody(rows, page.zone, ui.feedback)
                is FarmSheetPage.Seeds -> renderSeedsBody(rows, page.plotIndex)
                is FarmSheetPage.SeedDetail -> renderSeedDetailBody(rows, page.crop, page.plotIndex)
                FarmSheetPage.Inventory -> renderInventoryBody(rows)
                is FarmSheetPage.CropDetail -> renderCropDetailBody(rows, page.crop)
                is FarmSheetPage.FishDetail -> renderFishDetailBody(rows, page.fish)
                FarmSheetPage.Kitchen -> renderKitchenBody(rows, ui.feedback)
                is FarmSheetPage.MealRecipe -> renderMealRecipeBody(rows, page.meal, page.fromInventory, ui.feedback)
                FarmSheetPage.Orders -> renderOrdersBody(rows, ui.feedback, ui.remainingOrderBonusAds)
                FarmSheetPage.StoryJournal -> renderStoryJournalBody(rows, ui.feedback)
            }
        }
        scene.updateAction()
    }

    private data class Tile(val icon: String, val name: String, val detail: String, val tint: Int = Color.WHITE, val open: () -> Unit)

    private fun grid(rows: LinearLayout, tiles: List<Tile>) {
        val gap = dp(4)
        tiles.chunked(3).forEach { group ->
            val row = LinearLayout(context).apply { isBaselineAligned = false }
            group.forEach { tile ->
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    background = RippleDrawable(
                        ColorStateList.valueOf(0x2814423A),
                        MintUi.cardDrawable(context, tile.tint, 0xFFD5ECE6.toInt(), 13f, 1f),
                        null
                    )
                    setPadding(dp(6), dp(7), dp(6), dp(7))
                    isFocusable = true
                    setOnClickListener { tile.open() }
                }
                cell.addView(TextView(context).apply {
                    text = tile.icon
                    textSize = 20f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(-1, dp(26)))
                cell.addView(TextView(context).apply {
                    text = tile.name
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_PRIMARY)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
                cell.addView(TextView(context).apply {
                    text = tile.detail
                    textSize = 11.2f
                    setTextColor(MintUi.TEXT_SECONDARY)
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(1) })
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(gap, gap, gap, gap)
                })
            }
            repeat(3 - group.size) {
                row.addView(Space(context), LinearLayout.LayoutParams(0, 1, 1f).apply {
                    setMargins(gap, 0, gap, 0)
                })
            }
            rows.addView(row)
        }
    }

    private fun openUnlockZoneSheet(zone: FarmPlotZone) {
        popupViewModel.open(FarmSheetPage.UnlockZone(zone))
    }

    private fun renderUnlockZoneBody(rows: LinearLayout, zone: FarmPlotZone, feedback: String?) {
        if (!feedback.isNullOrBlank()) {
            rows.addView(line(feedback, 12.5f, bold = true))
        }
        rows.addView(
            MintUi.infoBox(
                context,
                "Mở rộng thêm 6 ô đất mới xếp gọn thành hình chữ nhật ngay cạnh vườn hiện tại (+30 XP khi mở khóa).\n\n" +
                    "Chi phí: ${zone.unlockCost} 🪙   •   Đang có: ${gold()} 🪙"
            )
        )
        val affordable = gold() >= zone.unlockCost
        rows.addView(button(if (affordable) "🔓 Mở Khóa Ngay (${zone.unlockCost} 🪙)" else "Cần thêm ${zone.unlockCost - gold()} 🪙") {
            val res = popupViewModel.onUnlockZone(zone)
            if (res.success) {
                notice(res.message)
                scene.postInvalidateOnAnimation()
            }
        }.apply {
            isEnabled = affordable
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        })
    }

    private fun seeds(index: Int? = null) {
        popupViewModel.open(FarmSheetPage.Seeds(index))
    }

    private fun renderSeedsBody(rows: LinearLayout, index: Int?) {
        rows.addView(MintUi.infoBox(context, "Chọn giống cây phù hợp: cây ngắn phút để xoay vòng nhanh, cây 1g–4g & 1 ngày cho Đơn Hàng Quý trả rất nhiều vàng!"))
        grid(rows, FarmCrop.entries.map { crop ->
            val unlocked = crop.minLevel <= state.level
            val price = if (unlocked) "🪙 ${crop.seedPrice} • ${FarmCrop.formatDuration(crop.growSeconds.toLong())}" else "🔒 Lv.${crop.minLevel}"
            val tint = when {
                !unlocked -> MintUi.CARD_MUTED
                crop.isRare -> MintUi.HONEY_BG
                else -> Color.WHITE
            }
            Tile(crop.icon, crop.title, price, tint) {
                popupViewModel.open(FarmSheetPage.SeedDetail(crop, index))
            }
        })
    }

    private fun renderSeedDetailBody(rows: LinearLayout, crop: FarmCrop, index: Int?) {
        val unlocked = crop.minLevel <= state.level
        val rarityLine = if (crop.rarity.badge.isNotEmpty()) "\nPhẩm chất: ${crop.rarity.badge} (Đơn hàng trả thưởng cao!)" else ""
        rows.addView(
            MintUi.infoBox(
                context,
                "Giá giống: ${crop.seedPrice} 🪙   •   Sản lượng: ${crop.harvestYield} quả\n" +
                    "Thời gian lớn: ${FarmCrop.formatDuration(crop.growSeconds.toLong())}   •   Kinh nghiệm: +${crop.xpReward} XP$rarityLine"
            )
        )
        if (!unlocked) {
            rows.addView(line("🔒 Cần Cấp độ Gắn kết Lv.${crop.minLevel} (hiện Lv.${state.level})", 12.5f, bold = true))
        } else {
            rows.addView(button(if (index == null) "🌱 Chọn hạt này" else "🌱 Gieo hạt ngay") {
                popupViewModel.close()
                if (index == null) {
                    scene.queuedSeed = crop
                    scene.updateAction()
                    notice("Đã chọn ${crop.title}. Đến ô đất đã cuốc để gieo!")
                } else {
                    notice(if (onPlant(index, crop)) "Đã gieo ${crop.title}! Tưới nước 💧 để nhanh lớn." else "Không đủ vàng.")
                    refreshHud()
                    scene.updateAction()
                }
            }.apply {
                isEnabled = gold() >= crop.seedPrice
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        }
    }

    private fun inventory() {
        popupViewModel.open(FarmSheetPage.Inventory)
    }

    private fun renderInventoryBody(rows: LinearLayout) {
        rows.addView(
            MintUi.infoBox(
                context,
                "⭐ Lv.${state.level} (${state.xp}/${state.xpForNextLevel()} XP)   •   🪣 ${state.waterCharges}/${FarmState.MAX_WATER}   •   🪙 ${gold()}"
            )
        )
        rows.addView(MintUi.sectionLabel(context, "🌾 Nông sản"))
        grid(rows, FarmCrop.entries.map { crop ->
            val qty = state.produce[crop] ?: 0
            Tile(crop.icon, crop.title, "×$qty") {
                popupViewModel.open(FarmSheetPage.CropDetail(crop))
            }
        })
        rows.addView(MintUi.sectionLabel(context, "🐟 Thủy sản Ao Cá"))
        grid(rows, PondFish.entries.map { f ->
            val qty = state.fish[f] ?: 0
            Tile(f.icon, f.title, "×$qty", 0xFFEAF9F5.toInt()) {
                popupViewModel.open(FarmSheetPage.FishDetail(f))
            }
        })
        rows.addView(MintUi.sectionLabel(context, "🍲 Món ăn đã nấu"))
        grid(rows, FarmMeal.entries.map { meal ->
            val qty = state.meals[meal] ?: 0
            Tile(meal.icon, meal.title, "×$qty", MintUi.HONEY_BG) {
                popupViewModel.open(FarmSheetPage.MealRecipe(meal, fromInventory = true))
            }
        })
    }

    private fun renderCropDetailBody(rows: LinearLayout, crop: FarmCrop) {
        val qty = state.produce[crop] ?: 0
        rows.addView(MintUi.infoBox(context, "Trong kho: $qty\nTổng đã thu hoạch: ${state.harvestedByCrop[crop] ?: 0}"))
    }

    private fun renderFishDetailBody(rows: LinearLayout, fish: PondFish) {
        val qty = state.fish[fish] ?: 0
        rows.addView(MintUi.infoBox(context, "Trong kho: $qty\nCâu tại Ao Cá (Mở từ Lv.${fish.minLevel})"))
    }

    private fun kitchen() {
        popupViewModel.open(FarmSheetPage.Kitchen)
    }

    private fun renderKitchenBody(rows: LinearLayout, feedback: String?) {
        rows.addView(MintUi.infoBox(context, "Nấu bữa ngon cho mèo cưng, giao Đơn hàng Làng Mèo hoặc cắm hoa vừa trồng thành đồ trang trí nhà cửa!"))
        if (!feedback.isNullOrBlank()) {
            rows.addView(line(feedback, 12.5f, bold = true))
        }
        rows.addView(MintUi.sectionLabel(context, "🍳 Món Ăn Nông Trại"))
        grid(rows, FarmMeal.entries.map { meal ->
            val unlocked = meal.minLevel <= state.level
            val ready = state.canCook(meal)
            val label = if (!unlocked) "🔒 Lv.${meal.minLevel}" else "×${state.meals[meal] ?: 0}"
            val tint = when {
                !unlocked -> MintUi.CARD_MUTED
                ready -> MintUi.CARD_READY
                else -> Color.WHITE
            }
            Tile(meal.icon, meal.title, label, tint) {
                popupViewModel.open(FarmSheetPage.MealRecipe(meal, fromInventory = false))
            }
        })
        rows.addView(MintUi.sectionLabel(context, "💐 Cắm Bình Hoa Trang Trí Nhà (Vào Túi Đồ)"))
        FlowerBouquetRecipe.entries.forEach { rec ->
            val req = rec.flowers.entries.joinToString(" + ") { (c, n) -> "${c.icon} ${state.produce[c] ?: 0}/$n" }
            val ready = state.canCraftBouquet(rec)
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = rec.icon,
                titleText = rec.title,
                subtitleText = "Cần: $req  •  Nhận đồ trang trí nhà +${rec.xpReward} XP",
                trailingBadge = if (ready) "💐 Cắm ngay" else "Thiếu hoa",
                highlighted = ready
            ) {
                popupViewModel.onCraftBouquet(rec)
            }
        }
    }

    private fun renderMealRecipeBody(rows: LinearLayout, meal: FarmMeal, fromInventory: Boolean, feedback: String?) {
        val reqParts = mutableListOf<String>()
        meal.ingredients.forEach { (crop, count) ->
            reqParts.add("${crop.icon} ${crop.title} ${state.produce[crop] ?: 0}/$count")
        }
        meal.fishIngredients.forEach { (f, count) ->
            reqParts.add("${f.icon} ${f.title} ${state.fish[f] ?: 0}/$count")
        }
        rows.addView(
            MintUi.infoBox(
                context,
                "Nguyên liệu: ${reqParts.joinToString("  •  ")}\n" +
                    "Hiệu quả: -${meal.nutrition} đói  •  +${meal.energy} năng lượng  •  +${meal.happiness} vui"
            )
        )
        if (meal.minLevel > state.level) {
            rows.addView(line("🔒 Mở khóa ở Cấp độ Gắn kết Lv.${meal.minLevel}", 12.5f, bold = true))
        }
        rows.addView(line(feedback ?: "Trong kho: ${state.meals[meal] ?: 0} phần", 12.5f, bold = feedback != null))
        rows.addView(button("🍳 Nấu 1 phần") {
            popupViewModel.onCookMeal(meal, fromInventory)
        }.apply {
            isEnabled = state.canCook(meal)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        })
    }

    private fun openOrdersBoard() {
        popupViewModel.open(FarmSheetPage.Orders)
    }

    private fun renderOrdersBody(rows: LinearLayout, feedback: String?, remainingOrderBonusAds: Int) {
        state.ensureOrdersFilled()
        rows.addView(MintUi.infoBox(context, "Đã giao: ${state.ordersCompleted} đơn   •   🪙 ${gold()}   •   ⭐ Lv.${state.level}"))
        if (!feedback.isNullOrBlank()) {
            rows.addView(line(feedback, 12.5f, bold = true))
        }
        state.activeOrders.forEachIndexed { idx, order ->
            val ready = order.canFulfill(state)
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11), dp(9), dp(11), dp(9))
                val fill = when {
                    ready -> MintUi.CARD_READY
                    order.isRareOrder -> MintUi.HONEY_BG
                    else -> Color.WHITE
                }
                val stroke = when {
                    ready -> MintUi.MINT_PRIMARY
                    order.isRareOrder -> 0xFFE5B54D.toInt()
                    else -> 0xFFD5ECE6.toInt()
                }
                background = MintUi.cardDrawable(
                    context,
                    fill,
                    stroke,
                    14f,
                    if (ready || order.isRareOrder) 1.5f else 1f
                )
            }
            val vipTag = if (order.isRareOrder) "👑 " else ""
            box.addView(line("$vipTag${order.npcIcon} ${order.npcName}   •   +${order.rewardGold} 🪙  +${order.rewardXp} XP", 13.5f, bold = true))
            box.addView(line("Cần: ${order.summaryRequirements(state)}", 12.5f, secondary = true))
            val btnRow = LinearLayout(context).apply { gravity = Gravity.END }
            btnRow.addView(button("🔄 Đổi", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                popupViewModel.onRefreshOrder(idx)
            })
            if (ready && remainingOrderBonusAds > 0) {
                btnRow.addView(Space(context), LinearLayout.LayoutParams(dp(6), 1))
                btnRow.addView(button("🎬 x1.5 🪙", MintUi.HONEY_BG, MintUi.TEXT_GOLD) {
                    popupViewModel.onDeliverOrderWithAdBonus(idx)
                })
            }
            btnRow.addView(Space(context), LinearLayout.LayoutParams(dp(6), 1))
            btnRow.addView(button("🚚 Giao hàng") {
                popupViewModel.onDeliverOrder(idx)
            }.apply { isEnabled = ready })
            box.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            rows.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
    }

    private var merchantChattedThisVisit = false

    private fun showMerchantSubtitleDialogue() {
        closePanel()
        val bar = NpcSubtitleDialogueBar(context) {
            subtitleBar = null
            scene.updateAction()
        }
        subtitleBar = bar
        addView(bar, LayoutParams(-1, -1))
        scene.updateAction()

        val speaker = "🎓 Anh Khôi • Chủ Tiệm & Yêu Mèo 🇬🇧"

        fun branchCookingSecrets(): SubtitleDialogueNode = SubtitleDialogueNode(
            speaker = speaker,
            subtitle = "“Bí quyết của mình là trồng Yến mạch nấu 🍼 Sữa ấm cho mèo con, rồi câu thêm Tôm sông & Cá hồi ở ao làm 🍣 Đại tiệc cá hồi. Bé Bánh Bao nhà mình ăn xong lông mượt lắm!”",
            choices = listOf(
                SubtitleChoice("🌻 Còn hoa trong vườn thì dùng làm gì?", highlighted = true) {
                    SoundManager.playPop()
                    SubtitleDialogueNode(
                        speaker = speaker,
                        subtitle = "“Thu hoạch 🌻 Hướng dương, 🌷 Tulip hay 🌹 Hoa hồng xong mang vào Nhà Bếp cắm bình trang trí nhà, hoặc sang Công Viên tặng Cô Bán Sữa để được giảm giá sữa ấm tới 35% đó!”",
                        choices = listOf(
                            SubtitleChoice("📋 Xem nhanh Bảng Đơn Hàng", highlighted = true) {
                                closeSubtitleBar()
                                openOrdersBoard()
                                null
                            },
                            SubtitleChoice("👍 Cảm ơn anh nhé!") {
                                SoundManager.playPop()
                                null
                            }
                        )
                    )
                },
                SubtitleChoice("📋 Mở ngay Bảng Đơn Hàng") {
                    SoundManager.playPop()
                    closeSubtitleBar()
                    openOrdersBoard()
                    null
                }
            )
        )

        fun branchCatStories(): SubtitleDialogueNode {
            SoundManager.playHappyChirp()
            if (!merchantChattedThisVisit) {
                merchantChattedThisVisit = true
                state.addXp(8)
                onChanged()
                refreshHud()
            }
            return SubtitleDialogueNode(
                speaker = speaker,
                subtitle = "“Nghe bạn kể chuyện đàn mèo ở nhà ấm lòng ghê! Bé Bánh Bao nhà mình cũng thích nhất là được quỳ xuống gãi cằm rồi kêu rừ rừ suốt buổi. (+8 XP cảm hứng chăm vườn ✨)”",
                choices = listOf(
                    SubtitleChoice("🪙 Hỏi mẹo mở khóa đủ 4 khu đất", highlighted = true) {
                        SoundManager.playPop()
                        SubtitleDialogueNode(
                            speaker = speaker,
                            subtitle = "“Cứ cuốc đất khô hạn lên tơi xốp màu mỡ, gieo cây ngắn ngày rồi tưới nước giếng để đất ẩm và nhanh thu hoạch. Giao đều Đơn Hàng Làng Mèo là mở sạch Khu Tây, Đông, Nam ngay!”",
                            choices = listOf(
                                SubtitleChoice("📋 Giao đơn hàng ngay", highlighted = true) {
                                    closeSubtitleBar()
                                    openOrdersBoard()
                                    null
                                },
                                SubtitleChoice("👋 Hẹn gặp lại anh Khôi!") {
                                    SoundManager.playPop()
                                    null
                                }
                            )
                        )
                    },
                    SubtitleChoice("👋 Chào anh, mình ra chăm vườn đây!") {
                        SoundManager.playPop()
                        null
                    }
                )
            )
        }

        bar.showNode(
            SubtitleDialogueNode(
                speaker = speaker,
                subtitle = "“Chào bạn! Vườn hôm nay nắng đẹp quá. Ở nhà mình cũng nuôi bé Anh Lông Ngắn tên Bánh Bao tròn như cục bông ấy! Bạn muốn trò chuyện chuyện gì nào?”",
                choices = listOf(
                    SubtitleChoice("🐟 Hỏi bí quyết nấu ăn cho mèo", highlighted = true) {
                        SoundManager.playPop()
                        branchCookingSecrets()
                    },
                    SubtitleChoice("🐱 Kể chuyện đàn mèo cưng ở nhà") {
                        branchCatStories()
                    }
                )
            )
        )
    }

    private fun openStoryJournal() {
        popupViewModel.open(FarmSheetPage.StoryJournal)
    }

    private fun renderStoryJournalBody(rows: LinearLayout, feedback: String?) {
        if (!feedback.isNullOrBlank()) {
            rows.addView(line(feedback, 12.8f, bold = true))
        }
        val placed = placedItemsProvider()
        val chapter = StoryProgression.currentChapter(state)
        if (chapter != null) {
            rows.addView(line("${chapter.icon} ${chapter.title}", 14.5f, bold = true))
            rows.addView(MintUi.infoBox(context, "${chapter.narrator}: “${chapter.storyText}”"))
            val goals = chapter.evaluateGoals(state, placed)
            goals.forEach { g ->
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = g.icon,
                    titleText = g.description,
                    trailingBadge = if (g.completed) "✅ ${g.current}/${g.target}" else "${g.current}/${g.target}",
                    highlighted = g.completed
                )
            }
            rows.addView(
                MintUi.infoBox(context, "🎁 Thưởng: ${chapter.rewardLabel}").apply {
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_GOLD)
                    background = MintUi.cardDrawable(context, MintUi.HONEY_BG, Color.WHITE, 13f, 1.2f)
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                }
            )
            val claimable = goals.all { it.completed }
            rows.addView(button(if (claimable) "🎉 Nhận Thưởng Chương ${chapter.number}" else "Đang thực hiện...") {
                popupViewModel.onClaimChapter()
            }.apply {
                isEnabled = claimable
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        } else {
            val target = StoryProgression.nextPrestigeTarget(state)
            val canClaim = StoryProgression.canClaimPrestigeChest(state)
            rows.addView(line("👑 Chủ Trang Trại Huyền Thoại", 14.5f, bold = true))
            rows.addView(MintUi.infoBox(context, "Giao đủ mốc Đơn hàng Làng Mèo tăng dần để nhận Rương Mùa Vụ."))
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = "🎁",
                titleText = "Rương Mùa Vụ tiếp theo",
                trailingBadge = "${state.ordersCompleted}/$target đơn",
                highlighted = canClaim
            )
            rows.addView(button("🎁 Mở Rương (+180 🪙 +100 XP)") {
                popupViewModel.onClaimPrestigeChest()
            }.apply {
                isEnabled = canClaim
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        }
    }

    /**
     * Hand-Painted 2.5D Scrollable Countryside Farm Canvas:
     * - Full 16:9 hand-painted farmyard terrain (`farm_terrain_map`) with smooth camera follow & clean edge clamping.
     * - Authentic 3-state wooden-framed soil beds (Dry Parched -> Tilled Chestnut Loam -> Moist Watered Espresso Loam)
     *   and 12 hand-painted botanical crop species via `FarmBotanicalRenderer`.
     * - Full Y-depth-sorted hand-painted 2.5D landmarks, apple orchards, shade trees, Koi & Lotus pond, and wildflowers.
     */
    private inner class ScrollingFarmCanvas(context: Context) : View(context) {
        private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val dest = RectF()
        private val terrainRect = RectF()

        private fun decodeNoDpi(resId: Int, maxDim: Int = 512, rgb565: Boolean = false): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, resId, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
                if (rgb565) inPreferredConfig = Bitmap.Config.RGB_565
            }
            return BitmapFactory.decodeResource(resources, resId, opts)
        }

        private val terrainMapBmp = decodeNoDpi(R.drawable.farm_terrain_map, 1920, rgb565 = true)
        private val pondBmp = decodeNoDpi(R.drawable.park_pond, 512)
        private val farmer = decodeNoDpi(avatarRes, 512)
        private val merchantRawBmp = decodeNoDpi(R.drawable.farm_farmer, 320)
        private val merchantAnimator = FarmerAnimator(resources, R.drawable.farm_farmer, merchantRawBmp, PlayerStyle.AUTUMN_LATTE)
        private val kitchenHouseBmp = decodeNoDpi(R.drawable.farm_kitchen_house, 512)
        private val picnicDecorBmp = decodeNoDpi(R.drawable.farm_picnic_decor, 440)
        private val orderBoardBmp = decodeNoDpi(R.drawable.farm_order_board, 384)
        private val stoneWellBmp = decodeNoDpi(R.drawable.farm_stone_well, 480)
        private val entranceArchBmp = decodeNoDpi(R.drawable.farm_entrance_arch, 520)
        private val appleTreeBmp = decodeNoDpi(R.drawable.farm_apple_tree, 512)
        private val oakTreeBmp = decodeNoDpi(R.drawable.park_tree_oak, 448)
        private val mapleTreeBmp = decodeNoDpi(R.drawable.park_tree_maple, 448)
        private val bushFlowersBmp = decodeNoDpi(R.drawable.park_bush_flowers, 280)
        private val wildflowerBushBmp = decodeNoDpi(R.drawable.farm_wildflower_bush, 280)

        private val contactShadowShader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x501E2D14, 0x221E2D14, 0x001E2D14),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        private val lockedZoneDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xAA8A643E.toInt()
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }

        private val motion = FarmerAnimator(resources, avatarRes, farmer, playerStyle)

        // Exact 16:9 Large Countryside Map Bounds matching `farm_terrain_map` (2560 × 1440 world units)
        private val mapMinX = -1280f
        private val mapMaxX = 1280f
        private val mapMinY = -720f
        private val mapMaxY = 720f

        // Walkable Farmyard Interior enclosed by the painted white wooden rail fence
        private val worldMinX = -930f
        private val worldMaxX = 930f
        private val worldMinY = -465f
        private val worldMaxY = 485f

        // SW Hand-Painted Stone-Rimmed Koi & Lotus Pond center (wooden fishing dock sits at (-545, 305))
        private val pondCenterX = -675f
        private val pondCenterY = 235f
        private val pondWidthWorld = 455f

        // 4 Wooden-Framed 3×2 Garden Zones placed naturally on the 4 green grass lawns between the sandy trails!
        private val bedStepX = 112f
        private val bedStepY = 70f
        private val zoneAnchors = listOf(
            ZoneAnchor(FarmPlotZone.CENTER, -108f, 48f),
            ZoneAnchor(FarmPlotZone.WEST, -95f, -268f),
            ZoneAnchor(FarmPlotZone.EAST, 415f, -102f),
            ZoneAnchor(FarmPlotZone.SOUTH, 395f, 208f)
        )

        private val beds: List<PlotBed> = buildList {
            for (za in zoneAnchors) {
                val baseIdx = za.zone.zoneIndex * FarmPlotZone.PLOTS_PER_ZONE
                var local = 0
                for (row in 0..1) {
                    for (col in 0..2) {
                        val wx = za.cx + (col - 1) * bedStepX
                        val wy = za.cy + (row - 0.5f) * bedStepY
                        add(PlotBed(baseIdx + local, za.zone, wx, wy))
                        local++
                    }
                }
            }
        }

        // Rich Hand-Painted 2.5D Landmarks, Apple Orchards, Shade Trees & Wildflower Bushes
        private val staticProps = listOf(
            // Interactive Farm Landmarks & Scenic Courtyard Props
            FarmDepthItem(-310f, 3, -610f, -310f, 360f, false),    // NW Red-Roofed Kitchen Cottage
            FarmDepthItem(-195f, 9, -835f, -195f, 225f, false),    // NW Rustic Wooden Picnic Table + Vase + Barrel + Hay
            FarmDepthItem(-315f, 4, 485f, -315f, 182f, false),     // NE Village Order Notice Board
            FarmDepthItem(-280f, 7, 640f, -280f, 122f, false),     // Friendly Merchant NPC (Anh Khôi)
            FarmDepthItem(58f, 5, 765f, 58f, 235f, false),         // East Red-Roofed Cobblestone Water Well
            FarmDepthItem(505f, 10, 0f, 505f, 395f, false),        // South Wooden Entrance Archway bridging the Fence Gate!

            // Interior Estate Trees & Wildflower Bushes (nestled naturally in corners & beside landmarks!)
            FarmDepthItem(-365f, 8, -855f, -365f, 255f, false),    // Apple tree behind Kitchen Cottage
            FarmDepthItem(-355f, 8, 825f, -355f, 250f, true),      // Apple tree in NE orchard corner
            FarmDepthItem(365f, 8, 775f, 365f, 230f, false),       // Cozy apple shade tree in SE lawn corner
            FarmDepthItem(-295f, 11, -405f, -295f, 96f, false),    // Wildflowers beside Kitchen stepping stones
            FarmDepthItem(-145f, 11, -935f, -145f, 102f, true),    // Wildflowers beside Picnic Table
            FarmDepthItem(-325f, 11, 365f, -325f, 94f, false),     // Wildflowers west of Order Board
            FarmDepthItem(-330f, 2, 575f, -330f, 112f, true),      // Flowering shrub behind Order Board
            FarmDepthItem(-445f, 2, -285f, -445f, 116f, false),    // Shrub nestled inside North white fence
            FarmDepthItem(-445f, 11, 185f, -445f, 104f, true),     // Wildflowers nestled inside North white fence
            FarmDepthItem(25f, 11, 895f, 25f, 100f, false),        // Wildflowers behind Stone Well
            FarmDepthItem(128f, 2, 640f, 128f, 106f, false),       // Flowering shrub beside Stone Well path
            FarmDepthItem(405f, 2, 585f, 405f, 122f, true),        // Rounded flowering bush inside SE fence
            FarmDepthItem(105f, 2, -895f, 105f, 128f, false),      // Lush shrub on NW Pond bank
            FarmDepthItem(368f, 11, -465f, 368f, 96f, false),      // Wildflowers beside Pond fishing dock
            FarmDepthItem(525f, 11, -245f, 525f, 106f, false),     // Wildflowers flanking West Entrance Gate post
            FarmDepthItem(525f, 11, 245f, 525f, 106f, true),       // Wildflowers flanking East Entrance Gate post

            // Outer Lush Orchard & Countryside Perimeter (100% unclipped inside map borders!)
            // North rolling meadow & apple/oak orchard row right behind the top white fence
            FarmDepthItem(-535f, 8, -1020f, -535f, 265f, false),
            FarmDepthItem(-545f, 0, -700f, -545f, 255f, true),
            FarmDepthItem(-548f, 8, -365f, -548f, 250f, false),
            FarmDepthItem(-548f, 1, -20f, -548f, 245f, false),
            FarmDepthItem(-545f, 0, 335f, -545f, 255f, true),
            FarmDepthItem(-540f, 8, 685f, -540f, 260f, false),
            FarmDepthItem(-532f, 0, 1025f, -532f, 270f, true),

            // West outer orchard bordering the white fence
            FarmDepthItem(-245f, 0, -1105f, -245f, 275f, false),
            FarmDepthItem(35f, 8, -1120f, 35f, 270f, true),
            FarmDepthItem(315f, 1, -1115f, 315f, 265f, false),
            FarmDepthItem(495f, 2, -1015f, 495f, 140f, false),

            // East outer orchard bordering the white fence
            FarmDepthItem(-225f, 1, 1105f, -225f, 268f, true),
            FarmDepthItem(95f, 8, 1120f, 95f, 275f, false),
            FarmDepthItem(365f, 0, 1105f, 365f, 270f, true),
            FarmDepthItem(505f, 2, 1010f, 505f, 138f, true),

            // South sunny country road borders outside the Wooden Entrance Archway
            FarmDepthItem(655f, 8, -900f, 655f, 265f, false),
            FarmDepthItem(625f, 2, -610f, 625f, 142f, true),
            FarmDepthItem(638f, 11, -365f, 638f, 114f, false),
            FarmDepthItem(638f, 11, 365f, 638f, 114f, true),
            FarmDepthItem(625f, 2, 615f, 625f, 142f, false),
            FarmDepthItem(655f, 0, 915f, 655f, 270f, true)
        )

        // World-space butterflies fluttering organically between wildflower bushes & garden beds!
        private val farmButterflies = listOf(
            WorldButterfly(-835f, -195f, -405f, -295f, 0xFFFF9800.toInt(), 0xFFFFD54F.toInt(), 1.05f, 0.3f),
            WorldButterfly(-895f, 105f, -465f, 368f, 0xFF4FC3F7.toInt(), 0xFFB3E5FC.toInt(), 0.94f, 1.8f),
            WorldButterfly(365f, -325f, 625f, 125f, 0xFFF48FB1.toInt(), 0xFFFCE4EC.toInt(), 1.12f, 3.1f),
            WorldButterfly(-210f, 468f, 210f, 468f, 0xFFFFEB3B.toInt(), 0xFFFFF59D.toInt(), 0.98f, 4.4f),
            WorldButterfly(-195f, -92f, 195f, 118f, 0xFFCE93D8.toInt(), 0xFFF3E5F5.toInt(), 0.84f, 2.5f)
        )
        private val depthQueue = ArrayList<FarmDepthItem>(staticProps.size + 4)

        init {
            shadowPaint.shader = contactShadowShader
            FarmBotanicalRenderer.ensureLoaded(context)
        }

        var queuedSeed: FarmCrop? = null
        var facingRight = true

        // Player spawns right inside the sunny Wooden Entrance Archway facing the 4 garden zones!
        var playerWx = 0f
        var playerWy = 360f
        var targetWx = playerWx
        var targetWy = playerWy
        var camWx = playerWx
        var camWy = playerWy - 75f

        var last = 0L
        var swingEnd = 0L
        var waterAnimUntil = 0L
        var workingPlot = -1
        private var fishPhase = FishingPhase.IDLE
        private var fishBiteAtMs = 0L
        private var fishExpireAtMs = 0L
        private var fishCursor = 0.1f
        private var fishDir = 1f
        private var fishSweetStart = 0.38f
        private var fishSweetWidth = 0.24f
        var lastLabel = ""
        private var skippedLandmark: Landmark? = null

        private fun isFishing(): Boolean = fishPhase != FishingPhase.IDLE

        private fun startFishing() {
            val now = SystemClock.uptimeMillis()
            fishPhase = FishingPhase.WAITING
            fishBiteAtMs = now + 1100L + Random.nextLong(1100L)
            fishExpireAtMs = 0L
            fishCursor = 0.08f
            fishDir = 1f
            facingRight = pondCenterX >= playerWx
            notice("🎣 Đã thả câu xuống hồ sen... Chờ phao động đậy nhé!")
        }

        private fun resolveFishingTap() {
            if (fishPhase == FishingPhase.WAITING) {
                fishPhase = FishingPhase.IDLE
                notice("💨 Kéo sớm quá! Hãy đợi cá cắn câu rồi mới nhấn.")
            } else if (fishPhase == FishingPhase.BITE_TIMING) {
                val hit = fishCursor in fishSweetStart..(fishSweetStart + fishSweetWidth)
                fishPhase = FishingPhase.IDLE
                if (hit) {
                    val caught = state.catchFish()
                    SoundManager.playHarvest()
                    onDailyFarmProgress(DailyTaskKind.EXPLORE_FISH)
                    onChanged()
                    refreshHud()
                    notice("🎣 Chuẩn xác! Câu được 1 ${caught.icon} ${caught.title} (+${caught.xpReward} XP)!")
                } else {
                    SoundManager.playWater()
                    notice("💨 Câu trượt mất rồi! Nhấn khi thanh lực đi vào vùng xanh nhé.")
                }
            }
            updateAction()
            postInvalidateOnAnimation()
        }

        private fun worldScale(): Float = min(width, height).coerceAtLeast(1) / 700f
        private fun w2sx(wx: Float): Float = width * 0.5f + (wx - camWx) * worldScale()
        private fun w2sy(wy: Float): Float = height * 0.5f + (wy - camWy) * worldScale()
        private fun s2wx(sx: Float): Float = camWx + (sx - width * 0.5f) / worldScale()
        private fun s2wy(sy: Float): Float = camWy + (sy - height * 0.5f) / worldScale()

        fun stopMovement() {
            targetWx = playerWx
            targetWy = playerWy
        }

        private fun resolveCollisions(wx: Float, wy: Float): Pair<Float, Float> {
            var ry = wy.coerceIn(worldMinY, worldMaxY)
            // Follow the gentle 2.5D perspective taper of the painted white side fences
            val northT = ((worldMaxY - ry) / (worldMaxY - worldMinY)).coerceIn(0f, 1f)
            val dynamicMaxX = worldMaxX - northT * 105f
            var rx = wx.coerceIn(-dynamicMaxX, dynamicMaxX)

            // Keep player out of the deep water of `park_pond` while leaving its SE wooden fishing dock walkable!
            val waterCx = pondCenterX - 18f
            val waterCy = pondCenterY - 8f
            val pdx = rx - waterCx
            val pdy = (ry - waterCy) * 1.35f
            val pd = hypot(pdx, pdy)
            val pondMinR = 165f
            if (pd < pondMinR && pd > 0.01f) {
                rx = (waterCx + pdx / pd * pondMinR).coerceIn(-dynamicMaxX, dynamicMaxX)
                ry = (waterCy + (pdy / pd * pondMinR) / 1.35f).coerceIn(worldMinY, worldMaxY)
            }
            return rx to ry
        }

        private fun nearbyLandmark(): Landmark? =
            Landmark.entries
                .filter { hypot(it.wx - playerWx, it.wy - playerWy) <= it.radius }
                .minByOrNull { hypot(it.wx - playerWx, it.wy - playerWy) }

        private fun nearbyLockedZone(): ZoneAnchor? =
            zoneAnchors
                .filter { it.zone !in state.unlockedZones }
                .firstOrNull {
                    abs(playerWx - it.cx) <= 205f && abs(playerWy - it.cy) <= 118f
                }

        private fun nearestUnlockedPlot(): Int {
            val best = beds
                .filter { state.isPlotUnlocked(it.index) }
                .minByOrNull { hypot(it.wx - playerWx, it.wy - playerWy) }
                ?: return -1
            return if (hypot(best.wx - playerWx, best.wy - playerWy) <= 82f) best.index else -1
        }

        fun skipCheckpoint() {
            skippedLandmark = nearbyLandmark()
            updateAction()
        }

        fun harvestAllRipePlots() {
            if (isPanelOpen || workingPlot >= 0 || isFishing()) return
            val nowMs = System.currentTimeMillis()
            var harvestedPlots = 0
            var totalYield = 0
            var totalXp = 0
            for (i in state.plots.indices) {
                val p = state.plots[i] ?: continue
                if (p.remainingSeconds(nowMs) == 0L) {
                    val crop = state.harvest(i, nowMs)
                    if (crop != null) {
                        harvestedPlots++
                        totalYield += crop.harvestYield
                        totalXp += crop.xpReward
                        onDailyFarmProgress(DailyTaskKind.FARM_TEND)
                    }
                }
            }
            if (harvestedPlots > 0) {
                waterAnimUntil = SystemClock.uptimeMillis() + 550L
                SoundManager.playHarvest()
                onChanged()
                refreshHud()
                notice("🌾 Thu nhanh $harvestedPlots ô đất: +$totalYield nông sản (+$totalXp XP)!")
                updateAction()
                postInvalidateOnAnimation()
            }
        }

        fun updateAction() {
            val lm = nearbyLandmark()
            if (lm != skippedLandmark) skippedLandmark = null
            val showSkip = !isPanelOpen && subtitleBar == null && workingPlot < 0 && !isFishing() &&
                (lm == Landmark.KITCHEN || lm == Landmark.ORDERS || lm == Landmark.MERCHANT) && lm != skippedLandmark
            val skipVis = if (showSkip) View.VISIBLE else View.GONE
            if (skipCheckpoint.visibility != skipVis) skipCheckpoint.visibility = skipVis

            val nowMs = System.currentTimeMillis()
            val ripeCount = if (isPanelOpen || subtitleBar != null || isFishing()) 0 else
                state.plots.count { it != null && it.remainingSeconds(nowMs) == 0L }
            val showQuickHarvest = ripeCount >= 2
            val quickVis = if (showQuickHarvest) View.VISIBLE else View.GONE
            if (quickHarvestBtn.visibility != quickVis) quickHarvestBtn.visibility = quickVis
            if (showQuickHarvest) {
                val qLabel = "🌾 Thu tất cả ($ripeCount)"
                if (quickHarvestBtn.text != qLabel) quickHarvestBtn.text = qLabel
            }

            val growingCount = if (isPanelOpen || subtitleBar != null || isFishing()) 0 else
                state.plots.count { it != null && it.remainingSeconds(nowMs) > 0L }
            val rainAdsRem = popupViewModel.remainingSpringRainAdsToday
            val showSpringRain = growingCount >= 2 && rainAdsRem > 0
            val rainVis = if (showSpringRain) View.VISIBLE else View.GONE
            if (springRainAdBtn.visibility != rainVis) springRainAdBtn.visibility = rainVis
            if (showSpringRain) {
                val rLabel = "🌧️ Mưa Xuân 🎬 ($rainAdsRem)"
                if (springRainAdBtn.text != rLabel) springRainAdBtn.text = rLabel
            }

            val seed = queuedSeed
            val showSeedPill = !isPanelOpen && subtitleBar == null && !isFishing() && seed != null
            val seedVis = if (showSeedPill) View.VISIBLE else View.GONE
            if (queuedSeedBtn.visibility != seedVis) queuedSeedBtn.visibility = seedVis
            if (showSeedPill) {
                val sLabel = "${seed.icon} ${seed.title} ✕"
                if (queuedSeedBtn.text != sLabel) queuedSeedBtn.text = sLabel
            }

            if (isPanelOpen || subtitleBar != null) {
                if (action.visibility != View.GONE) action.visibility = View.GONE
                return
            }

            val plotIdx = nearestUnlockedPlot()
            val lockedZone = nearbyLockedZone()
            var enabled = true
            val label = when {
                workingPlot >= 0 -> {
                    enabled = false
                    "⛏️ Đang cuốc đất..."
                }
                fishPhase == FishingPhase.WAITING -> {
                    enabled = false
                    "🎣 Đang chờ cá cắn câu..."
                }
                fishPhase == FishingPhase.BITE_TIMING -> "🎣 KÉO CẦN NGAY!"
                lm == Landmark.WELL -> {
                    enabled = state.waterCharges < FarmState.MAX_WATER
                    if (enabled) "🪣 Múc nước (${state.waterCharges}/${FarmState.MAX_WATER})"
                    else "🪣 Bình nước đã đầy"
                }
                lm == Landmark.POND -> "🎣 Thả câu"
                lm != null && lm != skippedLandmark -> lm.label
                lockedZone != null -> "🔓 Mở ${lockedZone.zone.title} (${lockedZone.zone.unlockCost} 🪙)"
                plotIdx >= 0 -> {
                    val plot = state.plots[plotIdx]
                    when {
                        plot != null -> {
                            val sec = plot.remainingSeconds(nowMs)
                            val remStr = FarmCrop.formatDuration(sec)
                            when {
                                sec == 0L -> "🌾 Thu hoạch ${plot.crop.title}"
                                !plot.watered && state.waterCharges > 0 -> "💧 Tưới ($remStr)"
                                !plot.watered -> {
                                    enabled = false
                                    "🌱 Còn $remStr (Cần múc nước)"
                                }
                                else -> {
                                    enabled = false
                                    "🌿 Đã tưới • $remStr"
                                }
                            }
                        }
                        plotIdx in state.tilled -> "🌱 Gieo hạt"
                        else -> "⛏️ Cuốc đất"
                    }
                }
                else -> ""
            }
            val visible = label.isNotEmpty()
            if (lastLabel != label || (action.visibility == View.VISIBLE) != visible || action.isEnabled != enabled) {
                action.visibility = if (visible) View.VISIBLE else View.GONE
                action.text = label
                action.isEnabled = enabled
                lastLabel = label
            }
        }

        fun interact() {
            if (isPanelOpen || workingPlot >= 0) return
            if (fishPhase == FishingPhase.BITE_TIMING) {
                resolveFishingTap()
                return
            }
            if (isFishing()) return
            stopMovement()

            val lm = nearbyLandmark()
            if (lm != null && lm != skippedLandmark) {
                when (lm) {
                    Landmark.WELL -> {
                        if (state.refillWater()) {
                            SoundManager.playWater()
                            onChanged()
                            refreshHud()
                            notice("🪣 Đã múc đầy ${FarmState.MAX_WATER} gàu nước mát!")
                        }
                        updateAction()
                        postInvalidateOnAnimation()
                        return
                    }
                    Landmark.POND -> {
                        SoundManager.playWater()
                        startFishing()
                        updateAction()
                        postInvalidateOnAnimation()
                        return
                    }
                    Landmark.KITCHEN -> {
                        kitchen()
                        return
                    }
                    Landmark.ORDERS -> {
                        openOrdersBoard()
                        return
                    }
                    Landmark.MERCHANT -> {
                        SoundManager.playPop()
                        showMerchantSubtitleDialogue()
                        return
                    }
                }
            }

            val lockedZone = nearbyLockedZone()
            if (lockedZone != null) {
                openUnlockZoneSheet(lockedZone.zone)
                return
            }

            val i = nearestUnlockedPlot()
            if (i < 0) return
            val nowMs = System.currentTimeMillis()
            val plot = state.plots[i]
            when {
                plot != null -> {
                    if (plot.remainingSeconds(nowMs) == 0L) {
                        state.harvest(i, nowMs)?.let { crop ->
                            waterAnimUntil = SystemClock.uptimeMillis() + 500L
                            SoundManager.playHarvest()
                            onDailyFarmProgress(DailyTaskKind.FARM_TEND)
                            onChanged()
                            refreshHud()
                            notice("🌾 Thu được ${crop.harvestYield} ${crop.title} (+${crop.xpReward} XP)!")
                        }
                    } else if (!plot.watered && state.waterCharges > 0) {
                        if (state.waterPlot(i, nowMs)) {
                            waterAnimUntil = SystemClock.uptimeMillis() + 650L
                            SoundManager.playWater()
                            onDailyFarmProgress(DailyTaskKind.FARM_TEND)
                            onChanged()
                            refreshHud()
                            val newSec = state.plots[i]?.remainingSeconds(nowMs) ?: 0L
                            notice("💧 Đã tưới nước! Đất tơi ẩm màu mỡ • Còn ${FarmCrop.formatDuration(newSec)} (+6 XP).")
                        }
                    }
                }
                i in state.tilled -> {
                    val seed = queuedSeed
                    if (seed == null) {
                        seeds(i)
                    } else {
                        notice(if (onPlant(i, seed)) "🌱 Đã gieo ${seed.title}!" else "Không đủ vàng.")
                        queuedSeed = null
                        refreshHud()
                    }
                }
                else -> {
                    workingPlot = i
                    swingEnd = SystemClock.uptimeMillis() + 600L
                }
            }
            updateAction()
            postInvalidateOnAnimation()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (isPanelOpen) return false
            if (e.actionMasked == MotionEvent.ACTION_DOWN && isFishing()) {
                performClick()
                resolveFishingTap()
                return true
            }
            if (e.actionMasked == MotionEvent.ACTION_UP && workingPlot < 0 && !isFishing() && width > 0 && height > 0) {
                performClick()
                val wx = s2wx(e.x)
                val wy = s2wy(e.y)

                val hitLocked = zoneAnchors.firstOrNull {
                    it.zone !in state.unlockedZones && abs(wx - it.cx) <= 188f && abs(wy - it.cy) <= 95f
                }
                if (hitLocked != null) {
                    if (hypot(hitLocked.cx - playerWx, hitLocked.cy - playerWy) <= 245f) {
                        openUnlockZoneSheet(hitLocked.zone)
                    } else {
                        notice("🕹️ Dùng joystick đi lại gần ${hitLocked.zone.title} để mở khóa!")
                    }
                    return true
                }

                val hitLm = Landmark.entries.firstOrNull { hypot(wx - it.wx, wy - it.wy) <= 120f }
                if (hitLm != null) {
                    skippedLandmark = null
                    if (hypot(hitLm.wx - playerWx, hitLm.wy - playerWy) <= hitLm.radius) {
                        interact()
                    } else {
                        notice("🕹️ Dùng joystick di chuyển lại gần ${hitLm.label}!")
                    }
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        private fun drawShadow(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float) {
            c.save()
            c.translate(cx, cy)
            c.scale(rx, ry)
            c.drawCircle(0f, 0f, 1f, shadowPaint)
            c.restore()
        }

        private fun drawAnchored(
            c: Canvas,
            bmp: Bitmap,
            cx: Float,
            cy: Float,
            targetW: Float,
            footRatio: Float = 0.90f,
            flipped: Boolean = false,
            swayDeg: Float = 0f
        ) {
            val hPx = targetW * bmp.height / bmp.width.coerceAtLeast(1)
            dest.set(cx - targetW * 0.5f, cy - hPx * footRatio, cx + targetW * 0.5f, cy + hPx * (1f - footRatio))
            c.save()
            if (swayDeg != 0f) c.rotate(swayDeg, cx, cy)
            if (flipped) c.scale(-1f, 1f, cx, cy)
            c.drawBitmap(bmp, null, dest, spritePaint)
            c.restore()
        }

        private fun drawLandmarkBadge(c: Canvas, lm: Landmark, scale: Float) {
            val sx = w2sx(lm.wx)
            val sy = w2sy(lm.wy)
            if (sx < -80f || sx > width + 80f || sy < -80f || sy > height + 80f) return
            val r = 20f * scale
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = 0xCC1B5E4F.toInt()
            c.drawCircle(sx, sy, r, shapePaint)
            shapePaint.style = Paint.Style.STROKE
            shapePaint.color = Color.WHITE
            shapePaint.strokeWidth = 2.4f * scale
            c.drawCircle(sx, sy, r, shapePaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 18f * scale
            c.drawText(lm.icon, sx, sy - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val now = SystemClock.uptimeMillis()
            val dtSec = if (last == 0L) 0f else ((now - last).coerceIn(0L, 50L) / 1000f)
            last = now

            val scale = worldScale()
            val worldStep = dtSec * FarmerAnimator.UNIFIED_SCREEN_SPEED * 720f
            val busy = workingPlot >= 0 || isFishing()
            val steering = !isPanelOpen && !busy && (stickX != 0f || stickY != 0f)
            val prevWx = playerWx
            val prevWy = playerWy

            if (!busy) {
                if (steering) {
                    val (nx, ny) = resolveCollisions(playerWx + stickX * worldStep, playerWy + stickY * worldStep)
                    if (abs(nx - playerWx) > 0.1f) facingRight = nx > playerWx
                    playerWx = nx
                    playerWy = ny
                    targetWx = playerWx
                    targetWy = playerWy
                } else {
                    val d = hypot(targetWx - playerWx, targetWy - playerWy)
                    if (d > 2f) {
                        val r = min(1f, worldStep / d)
                        val (nx, ny) = resolveCollisions(
                            playerWx + (targetWx - playerWx) * r,
                            playerWy + (targetWy - playerWy) * r
                        )
                        if (abs(nx - playerWx) > 0.1f) facingRight = nx > playerWx
                        playerWx = nx
                        playerWy = ny
                    }
                }
            }

            if (workingPlot >= 0 && now >= swingEnd) {
                state.tilled.add(workingPlot)
                workingPlot = -1
                onChanged()
                notice("⛏️ Đất khô đã được cuốc tơi xốp màu mỡ! Chọn Gieo hạt để trồng cây.")
            }

            // Advance interactive fishing state machine
            if (fishPhase == FishingPhase.WAITING && now >= fishBiteAtMs) {
                fishPhase = FishingPhase.BITE_TIMING
                fishExpireAtMs = now + 4600L
                fishSweetWidth = (0.26f - (state.level - 1) * 0.015f).coerceIn(0.17f, 0.26f)
                fishSweetStart = 0.18f + Random.nextFloat() * (0.64f - fishSweetWidth)
                fishCursor = 0.05f
                fishDir = 1f
                notice("❗ CÁ CẮN CÂU! Chạm màn hình khi thanh lực vào vùng xanh!")
            } else if (fishPhase == FishingPhase.BITE_TIMING) {
                val speed = (1.35f + (state.level - 1) * 0.10f).coerceAtMost(1.85f)
                fishCursor += fishDir * dtSec * speed
                if (fishCursor >= 1f) {
                    fishCursor = 1f
                    fishDir = -1f
                } else if (fishCursor <= 0f) {
                    fishCursor = 0f
                    fishDir = 1f
                }
                if (now >= fishExpireAtMs) {
                    fishPhase = FishingPhase.IDLE
                    notice("💨 Chậm tay rồi! Cá đã bơi mất, thử thả câu lại nhé.")
                }
            }

            if (subtitleBar != null && hypot(Landmark.MERCHANT.wx - playerWx, Landmark.MERCHANT.wy - playerWy) > 175f) {
                closeSubtitleBar()
            }

            // Smooth camera follow with strict Farm-Game Map-Edge Clamping (stops cleanly at map borders!)
            val halfViewW = (width * 0.5f) / scale
            val halfViewH = (height * 0.5f) / scale
            val minCamX = mapMinX + halfViewW
            val maxCamX = mapMaxX - halfViewW
            val minCamY = mapMinY + halfViewH
            val maxCamY = mapMaxY - halfViewH
            val desiredCamX = if (minCamX < maxCamX) playerWx.coerceIn(minCamX, maxCamX) else 0f
            val desiredCamY = if (minCamY < maxCamY) playerWy.coerceIn(minCamY, maxCamY) else 0f
            val camLerp = if (dtSec <= 0f) 1f else (dtSec * 8.5f).coerceIn(0.12f, 1f)
            camWx += (desiredCamX - camWx) * camLerp
            camWy += (desiredCamY - camWy) * camLerp
            if (minCamX < maxCamX) camWx = camWx.coerceIn(minCamX, maxCamX)
            if (minCamY < maxCamY) camWy = camWy.coerceIn(minCamY, maxCamY)

            // ======== 1. Hand-Painted 16:9 Farmyard Terrain Map (Meadow, White Fence, Sandy Trails & Stepping Stones) ========
            terrainRect.set(w2sx(mapMinX), w2sy(mapMinY), w2sx(mapMaxX), w2sy(mapMaxY))
            if (terrainRect.left > 0f || terrainRect.top > 0f || terrainRect.right < width || terrainRect.bottom < height) {
                c.drawColor(0xFF83B84E.toInt())
            }
            c.drawBitmap(terrainMapBmp, null, terrainRect, spritePaint)

            // ======== 2. Hand-Painted SW Stone-Rimmed Koi & Lotus Pond with Built-in Wooden Fishing Dock ========
            val pondSx = w2sx(pondCenterX)
            val pondSy = w2sy(pondCenterY)
            val pondW = pondWidthWorld * scale
            val pondH = pondW * pondBmp.height / pondBmp.width.coerceAtLeast(1)
            if (pondSx + pondW * 0.55f >= 0f && pondSx - pondW * 0.55f <= width &&
                pondSy + pondH * 0.55f >= 0f && pondSy - pondH * 0.55f <= height
            ) {
                drawShadow(c, pondSx, pondSy + pondH * 0.06f, pondW * 0.48f, pondH * 0.44f)
                dest.set(pondSx - pondW * 0.5f, pondSy - pondH * 0.5f, pondSx + pondW * 0.5f, pondSy + pondH * 0.5f)
                c.drawBitmap(pondBmp, null, dest, spritePaint)

                // Subtle living sunlight ripples on the Koi pond surface
                val glint = (sin(now / 540.0) * 0.5 + 0.5).toFloat()
                shapePaint.style = Paint.Style.STROKE
                shapePaint.strokeWidth = 1.6f * scale
                shapePaint.color = Color.argb((45 + glint * 85).toInt(), 240, 254, 255)
                val r1 = (24f + glint * 10f) * scale
                c.drawOval(pondSx - pondW * 0.16f - r1, pondSy - r1 * 0.42f, pondSx - pondW * 0.16f + r1, pondSy + r1 * 0.42f, shapePaint)
            }

            // ======== 3. 2×2 Wooden-Framed Garden Zones (Dry Cracked -> Tilled Brown -> Watered Espresso Soil + Botanical Crops!) ========
            val sway = sin(now / 720.0).toFloat()
            val zoneHalfW = bedStepX * 1.5f + 4f
            val zoneHalfH = bedStepY * 1.0f + 4f
            for (za in zoneAnchors) {
                val zLeft = w2sx(za.cx - zoneHalfW)
                val zTop = w2sy(za.cy - zoneHalfH)
                val zRight = w2sx(za.cx + zoneHalfW)
                val zBottom = w2sy(za.cy + zoneHalfH)
                if (zRight < -80f || zLeft > width + 80f || zBottom < -80f || zTop > height + 80f) continue

                if (za.zone in state.unlockedZones) {
                    FarmBotanicalRenderer.drawUnlockedZoneGroundCushion(c, zLeft, zTop, zRight, zBottom, scale)
                } else {
                    // Charming staked meadow expansion plot with rustic wooden gold signpost
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0x28C6B47B
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 12f * scale, 12f * scale, shapePaint)
                    lockedZoneDashPaint.strokeWidth = 2.6f * scale
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 10f * scale, 10f * scale, lockedZoneDashPaint)

                    val stakePts = arrayOf(zLeft to zTop, zRight to zTop, zLeft to zBottom, zRight to zBottom)
                    for ((sx, sy) in stakePts) {
                        shapePaint.style = Paint.Style.FILL
                        shapePaint.color = 0xFF7B4E27.toInt()
                        c.drawRoundRect(sx - 3.6f * scale, sy - 13f * scale, sx + 3.6f * scale, sy + 2f * scale, 2f * scale, 2f * scale, shapePaint)
                        shapePaint.color = 0xFFC58C52.toInt()
                        c.drawCircle(sx, sy - 13f * scale, 3.8f * scale, shapePaint)
                    }

                    val scx = w2sx(za.cx)
                    val scy = w2sy(za.cy)
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0xFF6E4726.toInt()
                    c.drawRoundRect(scx - 4f * scale, scy + 8f * scale, scx + 4f * scale, scy + 28f * scale, 2f * scale, 2f * scale, shapePaint)

                    val tag = "🔒 ${za.zone.title}  •  ${za.zone.unlockCost} 🪙"
                    textPaint.textSize = 13.5f * scale
                    val tw = textPaint.measureText(tag) * 0.5f + 15f * scale
                    val th = 15.5f * scale
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0xF5FFF7DF.toInt()
                    c.drawRoundRect(scx - tw, scy - th, scx + tw, scy + th, 10f * scale, 10f * scale, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = 0xFF9C6B37.toInt()
                    shapePaint.strokeWidth = 2.1f * scale
                    c.drawRoundRect(scx - tw, scy - th, scx + tw, scy + th, 10f * scale, 10f * scale, shapePaint)
                    textPaint.color = MintUi.TEXT_GOLD
                    c.drawText(tag, scx, scy - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
                }
            }

            // Render each individual 2.5D hand-painted wooden soil bed & planted botanical crops (top row before bottom row!)
            val tileHalfW = (bedStepX * 0.5f - 1.5f) * scale
            val tileHalfH = (bedStepY * 0.5f - 1.0f) * scale
            val realNowMs = System.currentTimeMillis()
            for (bed in beds) {
                if (!state.isPlotUnlocked(bed.index)) continue
                val bx = w2sx(bed.wx)
                val by = w2sy(bed.wy)
                if (bx < -150f || bx > width + 150f || by < -150f || by > height + 150f) continue

                val plot = state.plots[bed.index]
                val isTilled = bed.index in state.tilled
                val remaining = plot?.remainingSeconds(realNowMs) ?: 0L
                val isWet = plot != null && plot.watered && remaining > 0L

                val soilState = when {
                    isWet -> FarmBotanicalRenderer.SoilVisualState.PLANTED_WET
                    plot != null -> FarmBotanicalRenderer.SoilVisualState.PLANTED_DRY
                    isTilled -> FarmBotanicalRenderer.SoilVisualState.TILLED_DRY
                    else -> FarmBotanicalRenderer.SoilVisualState.DRY_UNTILLED
                }

                FarmBotanicalRenderer.drawSoilTile(
                    context = context,
                    canvas = c,
                    left = bx - tileHalfW,
                    top = by - tileHalfH,
                    right = bx + tileHalfW,
                    bottom = by + tileHalfH,
                    state = soilState,
                    scale = scale
                )

                if (plot != null) {
                    val stage = when {
                        remaining == 0L -> 2
                        remaining < plot.crop.growSeconds / 2 -> 1
                        else -> 0
                    }
                    FarmBotanicalRenderer.drawPlantedCrops(
                        context = context,
                        canvas = c,
                        cx = bx,
                        cy = by,
                        plotIndex = bed.index,
                        crop = plot.crop,
                        stage = stage,
                        watered = isWet,
                        ready = remaining == 0L,
                        scale = scale,
                        nowMs = now
                    )
                }
            }

            // Clean Landmark Interact Badges
            for (lm in Landmark.entries) {
                drawLandmarkBadge(c, lm, scale)
            }

            // ======== 4. Full Y-Depth Sorted Hand-Painted Trees, Wildflowers, Structures & Player ========
            depthQueue.clear()
            depthQueue.addAll(staticProps)
            depthQueue.add(FarmDepthItem(playerWy, 6))
            depthQueue.sortBy { it.sortY }

            val charH = 128f * scale
            val movedWorld = hypot(playerWx - prevWx, playerWy - prevWy)
            motion.advance(if (busy) 0f else (movedWorld * scale) / charH)

            for (item in depthQueue) {
                when (item.kind) {
                    0 -> {
                        val tx = w2sx(item.wx); val ty = w2sy(item.wy); val tw = item.widthWorld * scale
                        if (tx in -280f..(width + 280f) && ty in -280f..(height + 320f)) {
                            drawShadow(c, tx + 8f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchored(c, oakTreeBmp, tx, ty, tw, 0.92f, item.flipped, sway * 0.65f)
                        }
                    }
                    1 -> {
                        val tx = w2sx(item.wx); val ty = w2sy(item.wy); val tw = item.widthWorld * scale
                        if (tx in -280f..(width + 280f) && ty in -280f..(height + 320f)) {
                            drawShadow(c, tx + 8f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchored(c, mapleTreeBmp, tx, ty, tw, 0.92f, item.flipped, sway * 0.8f)
                        }
                    }
                    8 -> {
                        val tx = w2sx(item.wx); val ty = w2sy(item.wy); val tw = item.widthWorld * scale
                        if (tx in -280f..(width + 280f) && ty in -280f..(height + 320f)) {
                            drawShadow(c, tx + 7f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchored(c, appleTreeBmp, tx, ty, tw, 0.93f, item.flipped, sway * 0.72f)
                        }
                    }
                    2 -> {
                        val bx = w2sx(item.wx); val by = w2sy(item.wy); val bw = item.widthWorld * scale
                        if (bx in -160f..(width + 160f) && by in -160f..(height + 160f)) {
                            drawShadow(c, bx, by + 2f * scale, bw * 0.45f, bw * 0.19f)
                            drawAnchored(c, bushFlowersBmp, bx, by, bw, 0.86f, item.flipped, sway * 0.55f)
                        }
                    }
                    11 -> {
                        val bx = w2sx(item.wx); val by = w2sy(item.wy); val bw = item.widthWorld * scale
                        if (bx in -150f..(width + 150f) && by in -150f..(height + 150f)) {
                            drawShadow(c, bx, by + 2f * scale, bw * 0.42f, bw * 0.16f)
                            drawAnchored(c, wildflowerBushBmp, bx, by, bw, 0.90f, item.flipped, sway * 0.9f)
                        }
                    }
                    3 -> {
                        val kx = w2sx(item.wx); val ky = w2sy(item.wy); val kw = item.widthWorld * scale
                        if (kx in -340f..(width + 340f) && ky in -340f..(height + 340f)) {
                            drawShadow(c, kx, ky + 6f * scale, kw * 0.46f, kw * 0.18f)
                            drawAnchored(c, kitchenHouseBmp, kx, ky, kw, 0.88f)
                            shapePaint.style = Paint.Style.FILL
                            for (p in 0..2) {
                                val t = ((now / 2600.0 + p * 0.33) % 1.0).toFloat()
                                val smokeX = kx - kw * 0.08f + sin(t * 5f + p).toFloat() * 9f * scale
                                val smokeY = ky - kw * 0.84f - t * 60f * scale
                                shapePaint.color = Color.argb(((1f - t) * 115).toInt(), 255, 252, 245)
                                c.drawCircle(smokeX, smokeY, (6.5f + t * 12.5f) * scale, shapePaint)
                            }
                        }
                    }
                    9 -> {
                        val px = w2sx(item.wx); val py = w2sy(item.wy); val pw = item.widthWorld * scale
                        if (px in -240f..(width + 240f) && py in -240f..(height + 240f)) {
                            drawShadow(c, px, py + 4f * scale, pw * 0.46f, pw * 0.20f)
                            drawAnchored(c, picnicDecorBmp, px, py, pw, 0.88f)
                        }
                    }
                    4 -> {
                        val ox = w2sx(item.wx); val oy = w2sy(item.wy); val ow = item.widthWorld * scale
                        if (ox in -200f..(width + 200f) && oy in -200f..(height + 200f)) {
                            drawShadow(c, ox, oy + 4f * scale, ow * 0.44f, ow * 0.17f)
                            drawAnchored(c, orderBoardBmp, ox, oy, ow, 0.90f)
                        }
                    }
                    5 -> {
                        val wx = w2sx(item.wx); val wy = w2sy(item.wy); val ww = item.widthWorld * scale
                        if (wx in -240f..(width + 240f) && wy in -240f..(height + 260f)) {
                            drawShadow(c, wx, wy + 5f * scale, ww * 0.47f, ww * 0.19f)
                            drawAnchored(c, stoneWellBmp, wx, wy, ww, 0.88f)
                        }
                    }
                    10 -> {
                        val ax = w2sx(item.wx); val ay = w2sy(item.wy); val aw = item.widthWorld * scale
                        if (ax in -340f..(width + 340f) && ay in -340f..(height + 380f)) {
                            drawShadow(c, ax - aw * 0.34f, ay + 2f * scale, aw * 0.12f, aw * 0.05f)
                            drawShadow(c, ax + aw * 0.34f, ay + 2f * scale, aw * 0.12f, aw * 0.05f)
                            drawAnchored(c, entranceArchBmp, ax, ay, aw, 0.96f)
                        }
                    }
                    7 -> {
                        val mx = w2sx(item.wx); val my = w2sy(item.wy)
                        if (mx in -160f..(width + 160f) && my in -160f..(height + 160f)) {
                            val bob = sin(now / 460.0).toFloat() * 1.8f * scale
                            val mh = charH * 0.94f
                            drawShadow(c, mx, my + 2f * scale, 28f * scale, 10f * scale)
                            merchantAnimator.drawWalkStep(c, mx, my + bob, mh, false, -1)
                            val tag = "🎓 Anh Khôi • 💬"
                            textPaint.textSize = 12f * scale
                            val hw = textPaint.measureText(tag) * 0.5f + 8f * scale
                            val hh = 10f * scale
                            val ty = my - mh - 9f * scale
                            shapePaint.style = Paint.Style.FILL
                            shapePaint.color = Color.WHITE
                            c.drawRoundRect(mx - hw - 1.5f, ty - hh - 1.5f, mx + hw + 1.5f, ty + hh + 1.5f, hh, hh, shapePaint)
                            shapePaint.color = 0xFFFFF5DC.toInt()
                            c.drawRoundRect(mx - hw, ty - hh, mx + hw, ty + hh, hh, hh, shapePaint)
                            textPaint.color = MintUi.TEXT_GOLD
                            c.drawText(tag, mx, ty - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
                        }
                    }
                    6 -> {
                        val px = w2sx(playerWx)
                        val py = w2sy(playerWy)
                        drawShadow(c, px, py + 2f * scale, 34f * scale, 12f * scale)
                        val interactingNow = workingPlot >= 0 || now < waterAnimUntil
                        if (isFishing()) {
                            val facePondRight = pondCenterX >= playerWx
                            val rodPullDeg = if (fishPhase == FishingPhase.BITE_TIMING) {
                                sin(now / 52.0).toFloat() * 5.2f + 2.5f
                            } else {
                                sin(now / 420.0).toFloat() * 1.4f
                            }
                            val (tipX, tipY) = motion.drawFishing(c, px, py, charH, facePondRight, rodPullDeg)
                            val bobberX = w2sx(pondCenterX + 18f)
                            val bobberDip = if (fishPhase == FishingPhase.BITE_TIMING) {
                                (8f + abs(sin(now / 55.0).toFloat()) * 7f) * scale
                            } else {
                                sin(now / 300.0).toFloat() * 2.5f * scale
                            }
                            val bobberY = w2sy(pondCenterY + 6f) + bobberDip

                            shapePaint.style = Paint.Style.STROKE
                            shapePaint.strokeCap = Paint.Cap.ROUND
                            shapePaint.color = 0xDDECF7FF.toInt()
                            shapePaint.strokeWidth = 1.6f * scale
                            c.drawLine(tipX, tipY, bobberX, bobberY, shapePaint)

                            val ripT = ((now % 900L) / 900f)
                            shapePaint.color = Color.argb(((1f - ripT) * 185).toInt(), 255, 255, 255)
                            shapePaint.strokeWidth = (if (fishPhase == FishingPhase.BITE_TIMING) 2.8f else 1.8f) * scale
                            val ripR = (8f + ripT * (if (fishPhase == FishingPhase.BITE_TIMING) 32f else 18f)) * scale
                            c.drawOval(bobberX - ripR, bobberY - ripR * 0.45f, bobberX + ripR, bobberY + ripR * 0.45f, shapePaint)

                            shapePaint.style = Paint.Style.FILL
                            shapePaint.color = 0xFFE53935.toInt()
                            c.drawCircle(bobberX, bobberY - 3f * scale, 5.5f * scale, shapePaint)
                            shapePaint.color = Color.WHITE
                            c.drawCircle(bobberX, bobberY + 2f * scale, 4.5f * scale, shapePaint)
                        } else if (interactingNow) {
                            val bob = sin(now / 95.0).toFloat() * 2.5f * scale
                            motion.drawInteracting(c, px, py, charH, facingRight, bob)
                            if (workingPlot >= 0) {
                                c.save()
                                c.rotate((sin(now / 66.0) * 36).toFloat(), px, py - 32f * scale)
                                textPaint.color = Color.WHITE
                                textPaint.textSize = 32f * scale
                                c.drawText("⛏️", px + (if (facingRight) 28f else -28f) * scale, py - 18f * scale, textPaint)
                                c.restore()
                            }
                        } else {
                            motion.draw(c, px, py, charH, facingRight, 0f, false)
                        }
                    }
                }
            }

            // ======== 5. Interactive Fishing Bite Timing Bar Overlay ========
            if (fishPhase == FishingPhase.BITE_TIMING) {
                val barW = 260f * scale
                val barH = 26f * scale
                val barLeft = width * 0.5f - barW * 0.5f
                val barTop = height * 0.20f
                val barRight = barLeft + barW
                val barBottom = barTop + barH

                textPaint.textSize = 15f * scale
                val prompt = "❗ CÁ CẮN CÂU! CHẠM MÀN HÌNH!"
                val pw = textPaint.measureText(prompt) * 0.5f + 16f * scale
                shapePaint.style = Paint.Style.FILL
                shapePaint.color = 0xE6EF6C57.toInt()
                c.drawRoundRect(width * 0.5f - pw, barTop - 36f * scale, width * 0.5f + pw, barTop - 8f * scale, 12f * scale, 12f * scale, shapePaint)
                textPaint.color = Color.WHITE
                c.drawText(prompt, width * 0.5f, barTop - 17f * scale, textPaint)

                shapePaint.color = 0xDD13352E.toInt()
                c.drawRoundRect(barLeft, barTop, barRight, barBottom, barH * 0.5f, barH * 0.5f, shapePaint)

                val sweetL = barLeft + fishSweetStart * barW
                val sweetR = sweetL + fishSweetWidth * barW
                shapePaint.color = 0xFF26D07C.toInt()
                c.drawRoundRect(sweetL, barTop + 3f * scale, sweetR, barBottom - 3f * scale, 8f * scale, 8f * scale, shapePaint)
                shapePaint.color = 0x88B9F6CA.toInt()
                c.drawRoundRect(sweetL + 4f * scale, barTop + 5f * scale, sweetR - 4f * scale, barTop + barH * 0.45f, 5f * scale, 5f * scale, shapePaint)

                shapePaint.style = Paint.Style.STROKE
                shapePaint.color = Color.WHITE
                shapePaint.strokeWidth = 2.6f * scale
                c.drawRoundRect(barLeft, barTop, barRight, barBottom, barH * 0.5f, barH * 0.5f, shapePaint)

                val curX = barLeft + fishCursor * barW
                shapePaint.style = Paint.Style.FILL
                shapePaint.color = 0xFFFFEB3B.toInt()
                c.drawRoundRect(curX - 4.5f * scale, barTop - 5f * scale, curX + 4.5f * scale, barBottom + 5f * scale, 4f * scale, 4f * scale, shapePaint)
                shapePaint.style = Paint.Style.STROKE
                shapePaint.color = 0xFF5D4037.toInt()
                shapePaint.strokeWidth = 2f * scale
                c.drawRoundRect(curX - 4.5f * scale, barTop - 5f * scale, curX + 4.5f * scale, barBottom + 5f * scale, 4f * scale, 4f * scale, shapePaint)
            }

            // ======== 6. World-Space Flower Butterflies, Cozy Lantern Halos & Dynamic Atmosphere ========
            for (bf in farmButterflies) {
                WorldNatureRenderer.drawWorldButterfly(c, bf, ::w2sx, ::w2sy, width, height, scale, now)
            }
            if (AtmosphereEngine.currentTimeAtmosphere().warmLanterns) {
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(-610f), w2sy(-345f), 120f * scale, now)
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(555f), w2sy(-345f), 85f * scale, now)
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(-145f), w2sy(385f), 84f * scale, now)
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(145f), w2sy(395f), 84f * scale, now)
            }
            AtmosphereEngine.drawOutdoorAtmosphere(c, width, height, scale, now)
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = 0x45FFF9C4
            for (m in 0..4) {
                val pmx = ((m * 263f + now * 0.014f) % width.coerceAtLeast(1))
                val pmy = ((m * 149f + sin(now / 880.0 + m).toFloat() * 16f) % height.coerceAtLeast(1))
                c.drawCircle(pmx, pmy, (2.2f + m % 2) * scale, shapePaint)
            }

            updateAction()
            val activeAnim = steering ||
                hypot(targetWx - playerWx, targetWy - playerWy) > 2f ||
                hypot(playerWx - camWx, playerWy - camWy) > 1.5f ||
                workingPlot >= 0 ||
                isFishing() ||
                now < waterAnimUntil
            if (activeAnim) {
                postInvalidateOnAnimation()
            } else {
                postInvalidateDelayed(33L)
            }
        }
    }
}
