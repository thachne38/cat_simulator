package com.zendastudio.animalsimulator

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.text.InputFilter
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Space
import android.widget.TextView
import com.zendastudio.animalsimulator.domain.AdGateway
import com.zendastudio.animalsimulator.domain.ParkPopupGateway
import com.zendastudio.animalsimulator.presentation.ParkPopupUiState
import com.zendastudio.animalsimulator.presentation.ParkPopupViewModel
import com.zendastudio.animalsimulator.presentation.ParkSheetPage
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Smooth 60-FPS Infinite Scrolling Outdoor Park ("Công Viên Nắng Ấm Mở Rộng"):
 * - Camera follows the player seamlessly in all directions; new park chunks (daisy meadows,
 *   cobblestone trails, maple/sakura groves, lily ponds, benches, cafe carts, and stray-kitten
 *   hydrangea shelters) generate deterministically as far as you walk!
 * - Downsampled, zero-allocation sprite rendering eliminates memory bloat and lag.
 * - Pose-accurate CatFashionRenderer keeps outfits snugly fitted on baby kittens & adult cats alike.
 */
class ParkScreen(
    context: Context,
    private val avatarRes: Int,
    private val playerStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY,
    private val householdCats: MutableList<CatProfile>,
    initialCompanionId: Long,
    private val farmState: FarmState,
    private val dailyState: DailyRetentionState? = null,
    private val adGateway: AdGateway? = null,
    private val strayProvider: () -> StrayKittenState,
    private val onAdoptStrayKitten: (String, StrayKittenState) -> CatProfile,
    private val gold: () -> Int,
    private val spendGold: (Int) -> Boolean,
    private val onMomentUnlocked: (CatMoment, CatProfile) -> Unit,
    private val onStageGrown: (CatProfile, CatLifeStage) -> Unit,
    private val onParkDailyProgress: (DailyTaskKind) -> Unit = {},
    private val onGoFarm: () -> Unit,
    private val onChanged: () -> Unit,
    private val onExitHome: () -> Unit
) : FrameLayout(context) {

    enum class StrollMode(val icon: String, val label: String) {
        LEASH("🦮", "Dắt"),
        FREE_LAWN("🌼", "Thả"),
        CARRIED("🤱", "Bế")
    }

    private enum class SpotKind(val icon: String, val label: String, val ringColor: Int) {
        BENCH("🪑", "🪑 Ngồi ghế nghỉ", 0xAA8D6E63.toInt()),
        CAFE_CART("☕", "☕ Xe sữa ấm", 0xAA26A69A.toInt()),
        LILY_POND("🦆", "🦆 Ngắm hồ cá", 0xAA0288D1.toInt()),
        STRAY_SHELTER("🐾", "🐾 Làm quen mèo con", 0xAAEC407A.toInt())
    }

    private data class WorldSpot(
        val id: Long,
        val kind: SpotKind,
        val wx: Float,
        val wy: Float,
        val radius: Float = 95f
    )

    private data class TreeProp(
        val wx: Float,
        val wy: Float,
        val scale: Float,
        val isMaple: Boolean,
        val flipped: Boolean
    )

    private data class BushProp(
        val wx: Float,
        val wy: Float,
        val scale: Float,
        val flipped: Boolean
    )

    private data class NeighborWalker(
        val baseWx: Float,
        val baseWy: Float,
        val breed: CatBreed,
        val fur: CatFurColor,
        val label: String
    )

    private class ParkChunk(
        val cx: Int,
        val cy: Int,
        val hasHorizontalPath: Boolean,
        val hasVerticalPath: Boolean,
        val flowers: List<FlowerCluster>,
        val bushes: List<BushProp>,
        val trees: List<TreeProp>,
        val spots: List<WorldSpot>,
        val neighbor: NeighborWalker?
    )

    private data class ParkNpcWalker(
        val id: Int,
        val name: String,
        val isFemale: Boolean,
        val centerWx: Float,
        val centerWy: Float,
        val rx: Float,
        val ry: Float,
        val speed: Double,
        val phase: Double,
        val outfitStyle: PlayerStyle,
        val catBreed: CatBreed,
        val catName: String,
        val greetingQuote: String,
        val breedTip: String,
        val praiseReply: String,
        val greetCatsReply: String
    )

    private data class DepthDrawable(
        val sortY: Float,
        val kind: Int, // 0=tree, 1=bush, 2=spotProp, 3=neighborCat, 4=strayCat, 5=player, 6=companionCat, 7=vendorNpc, 8=strollNpc, 9=strollNpcCat
        val tree: TreeProp? = null,
        val bush: BushProp? = null,
        val spot: WorldSpot? = null,
        val neighbor: NeighborWalker? = null,
        val npc: ParkNpcWalker? = null
    )

    private var companionCat: CatProfile =
        householdCats.firstOrNull { it.id == initialCompanionId } ?: householdCats.first()
    private var strollMode: StrollMode = StrollMode.LEASH
    private var sittingBenchSpot: WorldSpot? = null
    private val exploredChunks = HashSet<Long>()
    private val chattedNpcIds = HashSet<Int>()
    private var chattedVendorThisVisit = false
    private var subtitleBar: NpcSubtitleDialogueBar? = null
    private var talkingNpcId: Int? = null
    private var talkingSpotId: Long? = null

    private lateinit var parkView: InfiniteParkCanvas
    private lateinit var statusPill: TextView
    private lateinit var modeBtn: Button
    private lateinit var returnGateBtn: Button
    private lateinit var switchCatBtn: Button
    private lateinit var hint: TextView
    private lateinit var actionBtn: Button
    private lateinit var skipBtn: Button

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f
    private val sheetHost = MintUi.MintOverlaySheetHost(this)
    private val popupViewModel: ParkPopupViewModel
    private var unsubscribePopup: (() -> Unit)? = null

    private val isPanelOpen: Boolean
        get() = sheetHost.isShowing

    init {
        popupViewModel = ParkPopupViewModel(
            gateway = object : ParkPopupGateway {
                override val farmState: FarmState get() = this@ParkScreen.farmState
                override val dailyState: DailyRetentionState? get() = this@ParkScreen.dailyState
                override fun currentGold(): Int = gold()
                override fun spendGold(amount: Int): Boolean = this@ParkScreen.spendGold(amount)
                override fun currentCompanion(): CatProfile = companionCat
                override fun currentStray(): StrayKittenState = strayProvider()
                override fun nowMs(): Long = System.currentTimeMillis()
                override fun onWarmMilkFed(cat: CatProfile) {
                    SoundManager.playMeow(if (cat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
                    onMomentUnlocked(CatMoment.WARM_MILK_MEAL, cat)
                    awardParkCare(cat, 4)
                }
                override fun playCoinSound() = SoundManager.playCoin()
                override fun playHarvestSound() = SoundManager.playHarvest()
                override fun playPopSound() = SoundManager.playPop()
                override fun saveDailyState() {
                    dailyState?.save(context)
                }
                override fun persistAndRefresh() {
                    onChanged()
                    refreshHud()
                }
            },
            adGateway = adGateway
        )
        onMomentUnlocked(CatMoment.PARK_FIRST_STROLL, companionCat)
        onParkDailyProgress(DailyTaskKind.EXPLORE_FISH)

        parkView = InfiniteParkCanvas(context)
        addView(parkView, LayoutParams(-1, -1))

        // Top-Left HUD: Current Cat + Explored Zones + Gold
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
        addView(topLeft, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(10)
            marginStart = dp(12)
        })

        // Top-Right Navigation Controls
        val topRight = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        returnGateBtn = button("🧭 Về cổng", MintUi.HONEY_BG, MintUi.TEXT_GOLD) {
            sittingBenchSpot = null
            parkView.teleportToOrigin()
            notice("🧭 Đã quay về Khu Cổng Chính Công Viên!")
        }.apply {
            visibility = View.GONE
        }
        topRight.addView(returnGateBtn, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })

        modeBtn = button("${strollMode.icon} ${strollMode.label}", MintUi.CARD_READY, MintUi.TEXT_PRIMARY) {
            cycleStrollMode()
        }
        topRight.addView(modeBtn)

        switchCatBtn = button("🐱 Đổi mèo", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
            openSwitchCompanionSheet()
        }.apply {
            visibility = if (householdCats.size > 1) View.VISIBLE else View.GONE
        }
        topRight.addView(switchCatBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })

        topRight.addView(button("📷", 0xF0FFFFFF.toInt(), MintUi.TEXT_PRIMARY) {
            SoundManager.playCamera()
            val file = PhotoAlbumManager.capturePolaroid(context, parkView, "🌳 Công Viên • ${companionCat.name}")
            notice(if (file != null) "📷 Đã lưu ảnh Polaroid vào Album Kỷ Niệm!" else "Không thể chụp ảnh lúc này.")
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })

        topRight.addView(button("🌾 Vườn", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
            SoundManager.playPop()
            onChanged()
            onGoFarm()
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })

        topRight.addView(button("🏠 Về nhà", MintUi.MINT_PRIMARY, Color.WHITE) {
            SoundManager.playPop()
            onChanged()
            onExitHome()
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })

        addView(topRight, LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(10)
            marginEnd = dp(12)
        })

        // Hint Toast Banner
        hint = TextView(context).apply {
            setTextColor(MintUi.TEXT_PRIMARY)
            background = MintUi.cardDrawable(context, 0xF2ECFCF8.toInt(), Color.WHITE, 18f, 2f)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(6), dp(16), dp(6))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            visibility = View.GONE
        }
        addView(hint, LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(58)
        })

        // Unified 360 Virtual Joystick
        stick.contentDescription = "Điều khiển đi dạo công viên mở rộng"
        stick.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                if (strength > 0.05f && sittingBenchSpot != null) sittingBenchSpot = null
                stickX = if (!isPanelOpen) dx else 0f
                stickY = if (!isPanelOpen) dy else 0f
                parkView.stopAutoWalk()
                parkView.postInvalidateOnAnimation()
            }
        }
        addView(stick, LayoutParams(dp(FarmerAnimator.JOYSTICK_SIZE_DP), dp(FarmerAnimator.JOYSTICK_SIZE_DP), Gravity.BOTTOM or Gravity.START))
        FarmerAnimator.applyUnifiedJoystickLayout(stick, 0, 0)

        // Contextual Action + Skip Row
        val actionBar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        actionBtn = button("") { parkView.interactNearby() }
        actionBar.addView(actionBtn)
        skipBtn = button("Bỏ qua", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { parkView.skipNearby() }
        actionBar.addView(skipBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        addView(actionBar, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(64)
        })

        exploredChunks.add(chunkKey(0, 0))
        refreshHud()
        parkView.updateActionUi()
        notice("🌳 Đi về bất kỳ hướng nào để khám phá Công Viên mở rộng cùng ${companionCat.name}!")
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

    private fun chunkKey(cx: Int, cy: Int): Long = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).roundToInt()

    private fun surface(fill: Int, radiusDp: Int = 13): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), Color.WHITE)
    }

    private fun button(
        label: String,
        tint: Int = MintUi.MINT_PRIMARY,
        textColor: Int = if (tint == MintUi.MINT_PRIMARY) Color.WHITE else MintUi.TEXT_PRIMARY,
        click: () -> Unit
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        setTextColor(ColorStateList(states, intArrayOf(0xFF7D9E97.toInt(), textColor)))
        backgroundTintList = null
        val bgStates = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), surface(0xFFD9EAE5.toInt(), 13))
            addState(intArrayOf(), surface(tint, 13))
        }
        background = RippleDrawable(ColorStateList.valueOf(0x2814423A), bgStates, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(34)
        minimumHeight = dp(34)
        setPadding(dp(10), dp(5), dp(10), dp(6))
        setOnClickListener { click() }
    }

    private fun notice(msg: String) {
        hint.text = msg
        hint.visibility = View.VISIBLE
        hint.removeCallbacks(clearHint)
        hint.postDelayed(clearHint, 3600L)
    }

    private fun refreshHud() {
        val stage = companionCat.lifeStage()
        statusPill.text = "${stage.icon} ${companionCat.name} (Ngày ${companionCat.ageDays()})  •  🗺️ ${exploredChunks.size}/9 khu  •  🪙 ${gold()}"
        modeBtn.text = "${strollMode.icon} ${strollMode.label}"
        switchCatBtn.visibility = if (householdCats.size > 1) View.VISIBLE else View.GONE
    }

    private fun cycleStrollMode() {
        sittingBenchSpot = null
        strollMode = StrollMode.entries[(strollMode.ordinal + 1) % StrollMode.entries.size]
        refreshHud()
        val msg = when (strollMode) {
            StrollMode.LEASH -> "🦮 ${companionCat.name} ngoan ngoãn đi dạo sát bên chân bạn!"
            StrollMode.FREE_LAWN -> "🌼 Đã thả cho ${companionCat.name} tự do chạy nhảy quanh bạn!"
            StrollMode.CARRIED -> "🤱 Đã bế ${companionCat.name} gọn trong vòng tay!"
        }
        notice(msg)
        parkView.postInvalidateOnAnimation()
    }

    private fun awardParkCare(cat: CatProfile, pts: Int) {
        val grown = cat.addCareGrowth(pts)
        if (grown != null) {
            onMomentUnlocked(
                if (grown == CatLifeStage.TEEN_KITTEN) CatMoment.GROWN_TO_TEEN else CatMoment.GROWN_TO_ADULT,
                cat
            )
            onStageGrown(cat, grown)
            notice("🎉 ${cat.name} đã lớn thành ${grown.icon} ${grown.title}!")
        }
        onChanged()
        refreshHud()
    }

    fun back() {
        when {
            subtitleBar != null -> closeSubtitleBar()
            popupViewModel.uiState.value.isOpen -> popupViewModel.close()
            else -> {
                onChanged()
                onExitHome()
            }
        }
    }

    private fun closeSubtitleBar() {
        talkingNpcId = null
        talkingSpotId = null
        subtitleBar?.let {
            subtitleBar = null
            it.dismiss()
        }
        parkView.updateActionUi()
        parkView.postInvalidateOnAnimation()
    }

    private fun closePanel() {
        closeSubtitleBar()
        if (popupViewModel.uiState.value.isOpen) {
            popupViewModel.close()
        } else if (sheetHost.isShowing) {
            sheetHost.dismiss()
            refreshHud()
            parkView.updateActionUi()
            parkView.postInvalidateOnAnimation()
        }
    }

    private fun renderPopupState(ui: ParkPopupUiState) {
        val page = ui.page
        if (page == null) {
            if (sheetHost.isShowing) {
                sheetHost.dismiss()
                refreshHud()
                parkView.updateActionUi()
                parkView.postInvalidateOnAnimation()
            }
            return
        }

        closeSubtitleBar()
        stickX = 0f
        stickY = 0f
        parkView.stopAutoWalk()

        val title = when (page) {
            ParkSheetPage.SwitchCompanion -> "🐾 Chọn Bé Mèo Đi Dạo Cùng Bạn"
            ParkSheetPage.CafeCart -> "☕ Xe Sữa Ấm • Cô Bán Sữa"
            ParkSheetPage.StrayKitten -> "🐾 Mèo Con Đi Lạc Bên Bụi Hoa"
        }
        val badge = when (page) {
            ParkSheetPage.SwitchCompanion -> "${householdCats.size} bé"
            ParkSheetPage.CafeCart -> "🪙 ${ui.gold}"
            ParkSheetPage.StrayKitten -> "Tin cậy: ${ui.strayTrust}%"
        }

        sheetHost.showOrUpdate(
            title = title,
            badge = badge,
            maxWidthDp = 510f,
            showBack = false,
            preserveScroll = ui.preserveScroll,
            onHeaderAction = { popupViewModel.close() },
            onBackdropClick = { popupViewModel.close() }
        ) { rows ->
            when (page) {
                ParkSheetPage.SwitchCompanion -> renderSwitchCompanionBody(rows)
                ParkSheetPage.CafeCart -> renderCafeCartBody(rows, ui.feedback)
                ParkSheetPage.StrayKitten -> renderStrayKittenBody(rows, ui.feedback, ui.remainingStrayMilkAds)
            }
        }
        parkView.updateActionUi()
    }

    private fun openSwitchCompanionSheet() {
        popupViewModel.open(ParkSheetPage.SwitchCompanion)
    }

    private fun renderSwitchCompanionBody(rows: LinearLayout) {
        householdCats.forEach { cat ->
            val stage = cat.lifeStage()
            val selected = cat.id == companionCat.id
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = stage.icon,
                titleText = "${cat.name}  •  ${cat.furColor.icon} ${cat.furColor.title}",
                subtitleText = "${stage.title} (Ngày ${cat.ageDays()})  •  ${cat.personality.icon} ${cat.personality.title}",
                trailingBadge = if (selected) "✅ Đang đi cùng" else "Chọn",
                highlighted = selected
            ) {
                companionCat = cat
                parkView.syncCatToPlayer()
                onMomentUnlocked(CatMoment.PARK_FIRST_STROLL, cat)
                popupViewModel.close()
                notice("🐾 Đã đổi sang đi dạo cùng ${cat.name}!")
            }
        }
    }

    private fun openParkCafeCart() {
        popupViewModel.open(ParkSheetPage.CafeCart)
    }

    private fun renderCafeCartBody(rows: LinearLayout, feedback: String?) {
        val discountPct = dailyState?.parkDiscountPercent() ?: 0
        val friendLvl = dailyState?.parkFriendshipLevel() ?: 1
        val friendPts = dailyState?.parkNpcFriendship ?: 0
        rows.addView(
            MintUi.infoBox(
                context,
                "💕 Thân thiết Lv.$friendLvl ($friendPts/100)${if (discountPct > 0) "  •  🏷️ Giảm giá -$discountPct%" else "  •  Tặng hoa nông trại để nhận ưu đãi!"}\n" +
                    "Mua nhanh sữa ấm cho mèo con, đồ ăn cho mèo đi lạc hoặc cho ${companionCat.name} ăn lót dạ!"
            )
        )
        if (!feedback.isNullOrBlank()) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        val cartMeals = listOf(
            FarmMeal.WARM_KITTEN_MILK,
            FarmMeal.CARROT_MASH,
            FarmMeal.CORN_PORRIDGE,
            FarmMeal.GRASS_TREATS,
            FarmMeal.SHRIMP_NOODLES
        )
        cartMeals.forEach { meal ->
            val stock = farmState.meals[meal] ?: 0
            val finalPrice = (meal.price * (100 - discountPct) / 100).coerceAtLeast(8)
            val canAfford = gold() >= finalPrice
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = meal.icon,
                titleText = "${meal.title}  (Túi: ×$stock)",
                subtitleText = "Giảm ${meal.nutrition} đói  •  +${meal.happiness} vui${if (CatGrowth.isKittenSoftMeal(meal)) "  •  🍼 Mềm cho mèo con" else ""}",
                trailingBadge = "🪙 $finalPrice",
                highlighted = canAfford
            ) {
                popupViewModel.onBuyCafeMeal(meal)
            }
        }

        // Gift Farm Flowers to Park Cafe Vendor NPC for Friendship + Discounts!
        val giftFlowers = listOf(FarmCrop.SUNFLOWER, FarmCrop.TULIP, FarmCrop.GARDEN_ROSE)
            .filter { (farmState.produce[it] ?: 0) > 0 }
        rows.addView(MintUi.sectionLabel(context, "💐 Tặng Hoa Nông Trại Cho Cô Bán Sữa:"))
        if (giftFlowers.isEmpty()) {
            rows.addView(
                MintUi.infoBox(
                    context,
                    "Trồng 🌻 Hướng dương, 🌷 Tulip hoặc 🌹 Hoa hồng tại Nông Trại rồi mang ra tặng Cô Bán Sữa để tăng thân thiết & giảm giá tới 35%!"
                )
            )
        } else {
            giftFlowers.forEach { fl ->
                val qty = farmState.produce[fl] ?: 0
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = fl.icon,
                    titleText = "Tặng 1 ${fl.title} (Đang có ×$qty)",
                    subtitleText = "Tăng độ thân thiết với Cô Bán Sữa & có cơ hội nhận quà sữa ấm!",
                    trailingBadge = "💐 Tặng",
                    highlighted = true
                ) {
                    popupViewModel.onGiftFlower(fl)
                }
            }
        }

        if ((farmState.meals[FarmMeal.WARM_KITTEN_MILK] ?: 0) > 0) {
            rows.addView(button("🍼 Đút ngay 1 Sữa ấm cho ${companionCat.name}") {
                popupViewModel.onFeedCompanionWarmMilk()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        }

        rows.addView(button("💬 Tâm sự chuyện nuôi mèo với Cô Bán Sữa", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
            popupViewModel.onChatWithVendor()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
        })
    }

    private fun showCafeVendorSubtitle(spotId: Long) {
        closePanel()
        talkingSpotId = spotId
        val bar = NpcSubtitleDialogueBar(context) {
            subtitleBar = null
            talkingSpotId = null
            parkView.updateActionUi()
            parkView.postInvalidateOnAnimation()
        }
        subtitleBar = bar
        addView(bar, LayoutParams(-1, -1))
        parkView.updateActionUi()

        val speaker = "👩‍🍳 Cô Bán Sữa • Xe Sữa Ấm"
        val stage = companionCat.lifeStage()
        val discountPct = dailyState?.parkDiscountPercent() ?: 0
        val discountNote = if (discountPct > 0) " (đang giảm -$discountPct% cho khách quen!)" else ""

        fun branchChatWithVendor(): SubtitleDialogueNode = SubtitleDialogueNode(
            speaker = speaker,
            subtitle = "“Ôi bé ${companionCat.name} (${companionCat.breed.flag} ${companionCat.breed.title}) đang tuổi ${stage.title} trông ngoan quá! Con thích nghe cô kể chuyện mèo đi lạc ở bụi hoa hay bí quyết tặng hoa giảm giá nào?”",
            choices = listOf(
                SubtitleChoice("🐾 Hỏi về bé mèo con đi lạc", highlighted = true) {
                    SoundManager.playHappyChirp()
                    SubtitleDialogueNode(
                        speaker = speaker,
                        subtitle = "“Ở góc đông nam có bụi hoa cẩm tú cầu — một bé mèo con nhút nhát hay trốn ở đó lắm. Con cứ mang 🍼 Sữa ấm qua đút và nhẹ nhàng vuốt ve mỗi ngày, đủ 100% tin cậy là bé theo con về nhà liền!”",
                        choices = listOf(
                            SubtitleChoice("☕ Mua ngay sữa ấm mang qua", highlighted = true) {
                                closeSubtitleBar()
                                openParkCafeCart()
                                null
                            },
                            SubtitleChoice("💕 Cảm ơn cô nhiều ạ!") {
                                SoundManager.playPop()
                                null
                            }
                        )
                    )
                },
                SubtitleChoice("💐 Hỏi chuyện tặng hoa nông trại") {
                    SoundManager.playPop()
                    if (!chattedVendorThisVisit) {
                        chattedVendorThisVisit = true
                        companionCat.happiness = (companionCat.happiness + 5).coerceAtMost(100)
                        awardParkCare(companionCat, 1)
                    }
                    SubtitleDialogueNode(
                        speaker = speaker,
                        subtitle = "“Cô mê hoa 🌻 Hướng dương, 🌷 Tulip và 🌹 Hoa hồng lắm! Con trồng ở Nông Trại rồi mang ra tặng cô, cô giảm giá tới 35% mà còn tặng kèm sữa ấm cho ${companionCat.name} nữa (+5 vui vẻ 💕)!”",
                        choices = listOf(
                            SubtitleChoice("💐 Mở quầy tặng hoa / mua sữa", highlighted = true) {
                                closeSubtitleBar()
                                openParkCafeCart()
                                null
                            },
                            SubtitleChoice("👋 Con đi dạo tiếp đây ạ!") {
                                SoundManager.playPop()
                                null
                            }
                        )
                    )
                }
            )
        )

        bar.showNode(
            SubtitleDialogueNode(
                speaker = speaker,
                subtitle = "“Chào con! Xe sữa hôm nay vừa nấu mẻ sữa ấm thơm lừng$discountNote. Con ghé mua món ngon cho ${companionCat.name} hay muốn ngồi tâm sự một lát nào?”",
                choices = listOf(
                    SubtitleChoice("☕ Mở quầy mua sữa & tặng hoa", highlighted = true) {
                        SoundManager.playPop()
                        closeSubtitleBar()
                        openParkCafeCart()
                        null
                    },
                    SubtitleChoice("💬 Tâm sự chuyện mèo với cô") {
                        SoundManager.playPop()
                        branchChatWithVendor()
                    }
                )
            )
        )
    }

    private fun showNpcSubtitleDialogue(npc: ParkNpcWalker) {
        closePanel()
        talkingNpcId = npc.id
        val bar = NpcSubtitleDialogueBar(context) {
            subtitleBar = null
            talkingNpcId = null
            parkView.updateActionUi()
            parkView.postInvalidateOnAnimation()
        }
        subtitleBar = bar
        addView(bar, LayoutParams(-1, -1))
        parkView.updateActionUi()

        val speaker = "${npc.name} • ${npc.catBreed.flag} Bé ${npc.catName}"
        val alreadyGreeted = npc.id in chattedNpcIds

        fun branchStoryAndCare(): SubtitleDialogueNode {
            SoundManager.playHappyChirp()
            return SubtitleDialogueNode(
                speaker = speaker,
                subtitle = npc.praiseReply,
                choices = listOf(
                    SubtitleChoice("💡 Hỏi bí quyết chăm ${npc.catBreed.title}", highlighted = true) {
                        SoundManager.playPop()
                        SubtitleDialogueNode(
                            speaker = speaker,
                            subtitle = npc.breedTip,
                            choices = listOf(
                                SubtitleChoice("👃 Cho ${companionCat.name} chào ${npc.catName}!", highlighted = true) {
                                    SoundManager.playMeow(if (companionCat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
                                    SoundManager.playHappyChirp()
                                    if (chattedNpcIds.add(npc.id)) {
                                        companionCat.happiness = (companionCat.happiness + 8).coerceAtMost(100)
                                        awardParkCare(companionCat, 2)
                                        onParkDailyProgress(DailyTaskKind.CARE_CAT)
                                    }
                                    SubtitleDialogueNode(
                                        speaker = speaker,
                                        subtitle = npc.greetCatsReply.replace("{cat}", companionCat.name),
                                        choices = listOf(
                                            SubtitleChoice("💕 Hẹn gặp lại ${npc.name} nhé!", highlighted = true) {
                                                SoundManager.playPop()
                                                null
                                            }
                                        )
                                    )
                                },
                                SubtitleChoice("👋 Cảm ơn, chúc đi dạo vui!") {
                                    SoundManager.playPop()
                                    null
                                }
                            )
                        )
                    },
                    SubtitleChoice("👋 Chúc ${npc.name} và ${npc.catName} dạo vui!") {
                        SoundManager.playPop()
                        null
                    }
                )
            )
        }

        fun branchCatsMeet(): SubtitleDialogueNode {
            SoundManager.playMeow(if (companionCat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
            SoundManager.playHappyChirp()
            val bonusTag = if (chattedNpcIds.add(npc.id)) {
                companionCat.happiness = (companionCat.happiness + 8).coerceAtMost(100)
                awardParkCare(companionCat, 2)
                onParkDailyProgress(DailyTaskKind.CARE_CAT)
                " (+8 vui vẻ, +2 gắn kết ✨)"
            } else ""
            return SubtitleDialogueNode(
                speaker = speaker,
                subtitle = npc.greetCatsReply.replace("{cat}", companionCat.name) + bonusTag,
                choices = listOf(
                    SubtitleChoice("💡 Hỏi thêm mẹo chăm ${npc.catBreed.title}", highlighted = true) {
                        SoundManager.playPop()
                        SubtitleDialogueNode(
                            speaker = speaker,
                            subtitle = npc.breedTip,
                            choices = listOf(
                                SubtitleChoice("👍 Hay quá, cảm ơn nhiều!", highlighted = true) {
                                    SoundManager.playPop()
                                    null
                                }
                            )
                        )
                    },
                    SubtitleChoice("🐾 Khen bé ${npc.catName} đáng yêu rồi chào tạm biệt") {
                        SoundManager.playHappyChirp()
                        SubtitleDialogueNode(
                            speaker = speaker,
                            subtitle = npc.praiseReply,
                            choices = listOf(
                                SubtitleChoice("👋 Hẹn gặp lại ở công viên nhé!", highlighted = true) {
                                    SoundManager.playPop()
                                    null
                                }
                            )
                        )
                    }
                )
            )
        }

        bar.showNode(
            SubtitleDialogueNode(
                speaker = speaker,
                subtitle = npc.greetingQuote,
                choices = listOf(
                    SubtitleChoice("🐾 Khen bé ${npc.catName} & trò chuyện", highlighted = true) {
                        branchStoryAndCare()
                    },
                    SubtitleChoice(
                        if (alreadyGreeted) "👃 Cho ${companionCat.name} chơi cùng ${npc.catName}"
                        else "👃 Cho hai bé mèo làm quen (+8 💕)"
                    ) {
                        branchCatsMeet()
                    }
                )
            )
        )
    }

    private fun openStrayKittenSheet() {
        popupViewModel.open(ParkSheetPage.StrayKitten)
    }

    private fun renderStrayKittenBody(rows: LinearLayout, feedback: String?, remainingStrayMilkAds: Int) {
        val stray = strayProvider()

        val heroCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = MintUi.cardDrawable(context, 0xFFEAFBF5.toInt(), Color.WHITE, 18f, 2f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val ivKitten = ImageView(context).apply {
            setImageBitmap(CatBreedSprites.getPortraitBitmap(context.assets, stray.breed))
            scaleType = ImageView.ScaleType.FIT_CENTER
            colorFilter = CatBreedRenderer.resolveColorFilter(stray.breed, stray.furColor, isDedicatedBreedSprite = true)
        }
        heroCard.addView(ivKitten, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginEnd = dp(12) })

        val descCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        descCol.addView(TextView(context).apply {
            text = "🍼 Bé ${stray.suggestedName} (${stray.furColor.icon} ${stray.furColor.title})"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
        })
        descCol.addView(TextView(context).apply {
            text = "Tính cách: ${stray.personality.icon} ${stray.personality.title}\nMón bé thèm nhất: ${stray.favoriteMeal.icon} ${stray.favoriteMeal.title}"
            textSize = 12.5f
            setTextColor(MintUi.TEXT_SECONDARY)
            setLineSpacing(0f, 1.18f)
        })
        val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = stray.trust
            progressTintList = ColorStateList.valueOf(MintUi.MINT_PRIMARY)
        }
        descCol.addView(pb, LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(6) })
        heroCard.addView(descCol, LinearLayout.LayoutParams(0, -2, 1f))
        rows.addView(heroCard)

        if (!feedback.isNullOrBlank()) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        if (stray.isReadyToAdopt) {
            rows.addView(
                MintUi.infoBox(
                    context,
                    "💖 Bé mèo con đã hoàn toàn tin tưởng bạn, dụi đầu vào tay bạn xin về nhà cùng! Hãy đặt tên và đón bé về nuôi từ Ngày 1 nhé!"
                )
            )
            val nameInput = EditText(context).apply {
                setText(stray.suggestedName)
                hint = "Đặt tên cho mèo con..."
                textSize = 15f
                setTextColor(MintUi.TEXT_PRIMARY)
                filters = arrayOf(InputFilter.LengthFilter(18))
                background = MintUi.cardDrawable(context, MintUi.CARD_WHITE, MintUi.MINT_PRIMARY, 14f, 2f)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            rows.addView(nameInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            rows.addView(button("🏡 Đón Bé Mèo Con Về Nhà Ngay!") {
                val chosenName = nameInput.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: stray.suggestedName
                val adoptedCat = onAdoptStrayKitten(chosenName, stray)
                companionCat = adoptedCat
                onMomentUnlocked(CatMoment.NEW_KITTEN_RESCUED, adoptedCat)
                popupViewModel.close()
                refreshHud()
                notice("🎊 Chào mừng bé mèo con ${adoptedCat.name} (Ngày 1) gia nhập gia đình!")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            })
            return
        }

        val now = System.currentTimeMillis()
        val petRemSec = stray.petRemainingSeconds(now)
        val petRemStr = FarmCrop.formatDuration(petRemSec)
        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "✋",
            titleText = if (petRemSec == 0L) "Ngồi xuống khẽ vuốt ve làm quen" else "Đợi bé bớt ngại ($petRemStr)",
            subtitleText = "Nhẹ nhàng đưa tay cho bé ngửi mùi (+${StrayKittenState.TRUST_GENTLE_PET}% tin cậy • mỗi 4 tiếng/lần)",
            trailingBadge = if (petRemSec == 0L) "+${StrayKittenState.TRUST_GENTLE_PET}% 💕" else "⏳ $petRemStr",
            highlighted = petRemSec == 0L
        ) {
            popupViewModel.onGentlePetStray()
        }

        if (remainingStrayMilkAds > 0) {
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = "🎬",
                titleText = "Xem QC tặng 1 🍼 Sữa ấm miễn phí!",
                subtitleText = "Đút ngay sữa ấm cho bé mèo con (+${StrayKittenState.TRUST_AD_MILK}% tin cậy • 1 lần/ngày)",
                trailingBadge = "🎬 +${StrayKittenState.TRUST_AD_MILK}% 🍼",
                highlighted = true
            ) {
                popupViewModel.onClaimFreeStrayMilkWithAd()
            }
        }

        val feedRemSec = stray.feedRemainingSeconds(now)
        val feedRemStr = FarmCrop.formatDuration(feedRemSec)
        rows.addView(
            MintUi.sectionLabel(
                context,
                if (feedRemSec == 0L) "🍲 Đút Thức Ăn Ấm Cho Mèo Con (Mỗi 4 tiếng/lần):"
                else "🍲 Bé Vừa Ăn No Rồi (Quay lại sau $feedRemStr):"
            )
        )
        val availableMeals = FarmMeal.entries.filter { (farmState.meals[it] ?: 0) > 0 }
        if (feedRemSec > 0L) {
            rows.addView(
                MintUi.infoBox(
                    context,
                    "🍼 Bé mèo con vừa ăn no bụng và đang cuộn tròn nghỉ ngơi. Hãy quay lại thăm bé sau $feedRemStr để làm quen dần qua 2–3 ngày nhé!"
                )
            )
        } else if (availableMeals.isEmpty()) {
            rows.addView(
                MintUi.infoBox(
                    context,
                    "Túi thức ăn đang trống! Bạn có thể ghé ☕ Xe Sữa Ấm ở công viên hoặc về Nhà Bếp Nông trại nấu món ăn mang ra nhé."
                )
            )
            rows.addView(button("☕ Mở Xe Sữa Ấm Mua Đồ Ăn", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                openParkCafeCart()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            })
        } else {
            availableMeals.forEach { meal ->
                val qty = farmState.meals[meal] ?: 0
                val isFav = meal == stray.favoriteMeal
                val gainPreview = when {
                    isFav -> "+${StrayKittenState.TRUST_FAVORITE_MEAL}% 🌟"
                    CatGrowth.isKittenSoftMeal(meal) -> "+${StrayKittenState.TRUST_SOFT_MEAL}% 🍼"
                    else -> "+${StrayKittenState.TRUST_REGULAR_MEAL}% 💕"
                }
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = meal.icon,
                    titleText = "${meal.title} (Đang có ×$qty)",
                    subtitleText = if (isFav) "🌟 Đúng món bé thèm nhất! (+${StrayKittenState.TRUST_FAVORITE_MEAL}% tin cậy)" else "Thức ăn thơm ngon giúp bé tin cậy bạn dần mỗi ngày",
                    trailingBadge = gainPreview,
                    highlighted = true
                ) {
                    popupViewModel.onFeedStrayMeal(meal)
                }
            }
        }
    }

    // ---- Lightweight Downsampled Bitmap Decoder (Prevents density bloat & OOM/Lag) ----
    private fun decodeSprite(resId: Int, maxDim: Int = 220): Bitmap {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(resources, resId, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        return BitmapFactory.decodeResource(
            resources,
            resId,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        )
    }

    // ---- 60-FPS Realistic Hand-Painted Infinite Park Canvas ----
    private inner class InfiniteParkCanvas(context: Context) : View(context) {
        private val CHUNK_SIZE = 940f

        private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val catPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val leashPath = Path()
        private val dest = RectF()
        private val tempRect = RectF()
        private val shaderMatrix = Matrix()

        // Seamless Repeating Ground Shaders (Grass Meadow & Flagstone Cobblestone)
        private val grassTile = decodeSprite(R.drawable.park_grass_tile, 512)
        private val pathTile = decodeSprite(R.drawable.park_path_tile, 384)
        private val grassShader = BitmapShader(grassTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        private val pathShader = BitmapShader(pathTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        private val grassShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = grassShader
        }
        private val pathShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = pathShader
        }

        // Hand-Painted Realistic Transparent 2.5D Park Props
        private val treeOakBmp = decodeSprite(R.drawable.park_tree_oak, 448)
        private val treeMapleBmp = decodeSprite(R.drawable.park_tree_maple, 448)
        private val pondBmp = decodeSprite(R.drawable.park_pond, 512)
        private val benchBmp = decodeSprite(R.drawable.park_bench, 320)
        private val cafeCartBmp = decodeSprite(R.drawable.park_cafe_cart, 384)
        private val strayShelterBmp = decodeSprite(R.drawable.park_stray_shelter, 400)
        private val bushFlowersBmp = decodeSprite(R.drawable.park_bush_flowers, 280)

        // Pre-built unit radial contact shadow (scaled smoothly per prop/actor — zero per-frame allocations!)
        private val contactShadowShader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x521B2B14, 0x261B2B14, 0x001B2B14),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )

        private val farmerIdle = decodeSprite(avatarRes, 512)
        private val motion = FarmerAnimator(resources, avatarRes, farmerIdle, playerStyle)
        private val npcMaleBmp = decodeSprite(R.drawable.farm_farmer, 320)
        private val npcFemaleBmp = decodeSprite(R.drawable.farmer_female, 320)
        private val vendorAnimator = FarmerAnimator(resources, R.drawable.farmer_female, npcFemaleBmp, PlayerStyle.LAVENDER_DREAM)

        // Friendly stylish park visitors (Parisian beret, streetwear hoodie, sakura haori, summer resort!)
        // walking World Cat Breeds on leashes — every NPC can be approached & chatted with about cats!
        private val parkWalkers = listOf(
            ParkNpcWalker(
                id = 1,
                name = "🎀 Cô Lan",
                isFemale = true,
                centerWx = -110f,
                centerWy = 185f,
                rx = 155f,
                ry = 52f,
                speed = 0.00055,
                phase = 0.4,
                outfitStyle = PlayerStyle.PARIS_CHIC,
                catBreed = CatBreed.SIAMESE_ROYAL,
                catName = "Mochi",
                greetingQuote = "“Bonjour! Chào bạn nhỏ~ Cô đang dắt bé Mochi (Mèo Xiêm Hoàng Gia) đi hóng nắng chiều. Bé mèo đi cùng bạn trông đáng yêu quá chừng!”",
                breedTip = "“Mèo Xiêm cực kỳ tình cảm và thích ‘tám chuyện’ với chủ lắm! Cứ rảnh là bạn nhớ cúi xuống vuốt ve và cho bé nghe tiếng bạn nói nhé, bé sẽ kêu meo đáp lại ngay.”",
                praiseReply = "“Hihi cảm ơn bạn nhé! Mochi nghe khen là vểnh đôi tai nhọn lên tự hào liền đó. Đôi mắt xanh biếc của bé lúc nào cũng sáng long lanh!”",
                greetCatsReply = "“Ôi kìa! Bé {cat} và Mochi vừa chạm mũi nhau rồi kêu meo chào thật lịch sự! Hai đứa hợp cạ nhau quá luôn 💕”"
            ),
            ParkNpcWalker(
                id = 2,
                name = "🧥 Anh Nam",
                isFemale = false,
                centerWx = 470f,
                centerWy = -60f,
                rx = 120f,
                ry = 88f,
                speed = 0.00048,
                phase = 2.1,
                outfitStyle = PlayerStyle.STREET_HOODIE,
                catBreed = CatBreed.SCOTTISH_FOLD,
                catName = "Bánh Mì",
                greetingQuote = "“Yo! Chào hàng xóm! Mình vừa đổi sang chiếc hoodie mới tinh để dắt Bánh Mì (Mèo Tai Cụp Scotland) ra công viên dạo mát. Bạn hay đưa mèo ra đây không?”",
                breedTip = "“Mèo Tai Cụp nhìn tròn trĩnh hơi lười vận động một chút, nên mỗi ngày bạn nhớ vẫy cần câu lông vũ hoặc thả bé chạy cỏ một lát cho khỏe xương nhé!”",
                praiseReply = "“Haha chuẩn luôn! Đôi tai cụp tròn xoe của Bánh Mì làm ai đi ngang cũng muốn nựng. Ở nhà bé chỉ thích nằm phơi nắng bên cửa sổ thôi!”",
                greetCatsReply = "“Tuyệt vời! {cat} vừa lăn tròn làm quen với Bánh Mì kìa! Nhìn hai bé chơi đùa vui vẻ thế này thật là chill~ 🐾”"
            ),
            ParkNpcWalker(
                id = 3,
                name = "🌸 Bé Mai",
                isFemale = true,
                centerWx = -480f,
                centerWy = -210f,
                rx = 130f,
                ry = 70f,
                speed = 0.00052,
                phase = 3.8,
                outfitStyle = PlayerStyle.SAKURA_PASTEL,
                catBreed = CatBreed.AMERICAN_RAGDOLL,
                catName = "Bông Tuyết",
                greetingQuote = "“Chào anh/chị ạ! Em mặc áo haori hoa anh đào đưa bé Bông Tuyết (Mèo Ragdoll) ra ngắm bướm bay quanh khóm hoa đấy!”",
                breedTip = "“Mèo Ragdoll hiền như búp bê bông vậy, thích nhất là được bế gọn trong tay đi dạo công viên và ăn các món mềm như Sữa ấm hoặc Bánh kem dâu!”",
                praiseReply = "“Em cảm ơn ạ! Lông của Bông Tuyết mềm mịn lắm, mỗi lần tắm xong sấy khô là thơm phức như kẹo bông gòn luôn!”",
                greetCatsReply = "“Áa dễ thương quá! Bông Tuyết nhẹ nhàng cọ má vào bé {cat} kìa, cả hai cùng kêu rừ rừ êm tai lắm luôn 🌸”"
            ),
            ParkNpcWalker(
                id = 4,
                name = "🕶️ Chú Hùng",
                isFemale = false,
                centerWx = 240f,
                centerWy = 430f,
                rx = 165f,
                ry = 55f,
                speed = 0.00046,
                phase = 5.0,
                outfitStyle = PlayerStyle.OCEAN_BREEZE,
                catBreed = CatBreed.BENGAL_LEOPARD,
                catName = "Hổ Con",
                greetingQuote = "“Chào bạn trẻ! Trời nắng đẹp thế này diện áo biển kính râm dắt Hổ Con (Mèo Báo Bengal) đi tuần tra công viên là hết sẩy!”",
                breedTip = "“Mèo Báo Bengal năng lượng dồi dào lắm! Ở nhà bạn nhớ đặt Trụ cào móng và Câu cá hồi ở ao nông trại về nấu cho bé ăn thì bộ lông vằn báo mới bóng đẹp.”",
                praiseReply = "“Haha nhìn vằn báo oai vệ thế thôi chứ Hổ Con thích được gãi đầu lắm đó! Bạn cũng có thể mở khóa giống Bengal ngay trong Tủ Đồ ở nhà đấy.”",
                greetCatsReply = "“Khá lắm! Hổ Con chào hỏi {cat} như hai nhà thám hiểm thực thụ! Chúc bạn và {cat} có buổi dạo chơi thật thư giãn nhé! 🕶️🐾”"
            )
        )
        private val walkerAnimators: Map<Int, FarmerAnimator> = parkWalkers.associate { w ->
            val res = if (w.isFemale) R.drawable.farmer_female else R.drawable.farm_farmer
            val bmp = if (w.isFemale) npcFemaleBmp else npcMaleBmp
            w.id to FarmerAnimator(resources, res, bmp, w.outfitStyle)
        }

        private val pettingHandBmp = decodeSprite(R.drawable.petting_hand, 192)

        init {
            shadowPaint.shader = contactShadowShader
        }

        // World-space butterflies fluttering between the park's real flower beds & flowering bushes!
        private val parkButterflies = listOf(
            WorldButterfly(-320f, -155f, -145f, -235f, 0xFFFF9800.toInt(), 0xFFFFD54F.toInt(), 1.05f, 0.2f),
            WorldButterfly(155f, -295f, 340f, -110f, 0xFF4FC3F7.toInt(), 0xFFB3E5FC.toInt(), 0.94f, 1.5f),
            WorldButterfly(-235f, 215f, -95f, 295f, 0xFFF48FB1.toInt(), 0xFFFCE4EC.toInt(), 1.08f, 2.9f),
            WorldButterfly(160f, 285f, 385f, 220f, 0xFFFFEB3B.toInt(), 0xFFFFF59D.toInt(), 0.90f, 4.1f),
            WorldButterfly(-610f, -310f, -490f, -120f, 0xFFCE93D8.toInt(), 0xFFF3E5F5.toInt(), 0.86f, 0.9f),
            WorldButterfly(565f, -340f, 675f, -165f, 0xFFFF8A65.toInt(), 0xFFFFCC80.toInt(), 0.96f, 2.3f),
            WorldButterfly(-580f, 360f, -415f, 480f, 0xFF80DEEA.toInt(), 0xFFE0F7FA.toInt(), 0.88f, 3.7f),
            WorldButterfly(535f, 415f, 695f, 290f, 0xFFF48FB1.toInt(), 0xFFFFD54F.toInt(), 1.02f, 5.0f)
        )

        // Bounded LRU cache of procedural park chunks
        private val chunkCache = object : LinkedHashMap<Long, ParkChunk>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ParkChunk>?): Boolean = size > 56
        }

        // Player & Camera world coordinates (infinite!)
        var playerWx = 0f
        var playerWy = 60f
        var targetWx = playerWx
        var targetWy = playerWy
        var camWx = playerWx
        var camWy = playerWy
        var facingRight = true

        // Companion Cat world coordinates
        var catWx = 56f
        var catWy = 76f
        var catGoalWx = catWx
        var catGoalWy = catWy
        var catFacingLeft = false
        var catWalkPhase = 0f
        var catMoving = false
        private var lawnRetargetTimer = 1.6f
        private var strollBenefitAccumSec = 0f
        private var greetingCooldownSec = 0f
        private var interactUntilMs = 0L
        private var catHappyUntilMs = 0L

        private val parkMinX = -860f
        private val parkMaxX = 860f
        private val parkMinY = -680f
        private val parkMaxY = 680f

        private var lastMs = 0L
        private var npcSimTimeMs = 0L
        private var skippedSpotId = Long.MIN_VALUE
        private var skippedNpcId = Int.MIN_VALUE
        private var lastLabel = ""

        private val visibleChunks = ArrayList<ParkChunk>(12)
        private val visibleSpots = ArrayList<WorldSpot>(16)
        private val depthQueue = ArrayList<DepthDrawable>(96)

        fun teleportToOrigin() {
            playerWx = 0f
            playerWy = 60f
            targetWx = playerWx
            targetWy = playerWy
            camWx = playerWx
            camWy = playerWy
            syncCatToPlayer()
            updateReturnGateVisibility()
            updateActionUi()
            postInvalidateOnAnimation()
        }

        fun syncCatToPlayer() {
            catWx = playerWx + 54f
            catWy = playerWy + 18f
            catGoalWx = catWx
            catGoalWy = catWy
            postInvalidateOnAnimation()
        }

        fun stopAutoWalk() {
            targetWx = playerWx
            targetWy = playerWy
        }

        private fun getChunk(cx: Int, cy: Int): ParkChunk {
            val key = chunkKey(cx, cy)
            chunkCache[key]?.let { return it }

            val seed = (cx.toLong() * 73856093L) xor (cy.toLong() * 19349663L) xor 0x5DEECE66DL
            val rng = Random(seed)
            val originX = cx * CHUNK_SIZE
            val originY = cy * CHUNK_SIZE

            val spots = ArrayList<WorldSpot>(4)
            val trees = ArrayList<TreeProp>(6)
            val bushes = ArrayList<BushProp>(8)
            val flowers = ArrayList<FlowerCluster>(6)
            var neighbor: NeighborWalker? = null

            fun addNaturalGrove(gx: Float, gy: Float, anchorMaple: Boolean, seedIdx: Int) {
                // Scientific asymmetric grove: 1 tall anchor tree + 1 smaller companion staggered off-axis + hugging bush & flower bed
                val anchorScale = 1.02f + (seedIdx % 3) * 0.08f
                trees.add(TreeProp(gx, gy, anchorScale, anchorMaple, seedIdx % 2 == 0))
                val dx = if (seedIdx % 2 == 0) 92f else -96f
                val dy = if (seedIdx % 3 == 0) -62f else 56f
                trees.add(TreeProp(gx + dx, gy + dy, 0.78f + (seedIdx % 2) * 0.10f, !anchorMaple, seedIdx % 2 == 1))
                bushes.add(BushProp(gx - dx * 0.55f, gy + 46f, 0.86f + (seedIdx % 3) * 0.10f, seedIdx % 2 == 0))
                flowers.add(FlowerCluster(gx + dx * 0.35f, gy + 64f, 34f, seedIdx % 4, seedIdx * 7 + cx * 3 + cy))
            }

            if (cx == 0 && cy == 0) {
                // Central Park Entrance Chunk (0, 0) — curated groves framing landmarks with open sightlines!
                spots.add(WorldSpot(key xor 1L, SpotKind.CAFE_CART, -265f, -55f, 105f))
                spots.add(WorldSpot(key xor 2L, SpotKind.BENCH, -185f, -280f, 95f))
                spots.add(WorldSpot(key xor 3L, SpotKind.LILY_POND, 285f, -210f, 150f))
                spots.add(WorldSpot(key xor 4L, SpotKind.STRAY_SHELTER, 290f, 265f, 115f))

                // Curated natural groves instead of aligned rows
                addNaturalGrove(-395f, -295f, true, 1)
                addNaturalGrove(415f, -355f, false, 2)
                addNaturalGrove(-375f, 285f, false, 3)

                // Ornamental bushes & wildflower beds hugging the pond, cafe, bench & shelter
                bushes.add(BushProp(-325f, -145f, 0.92f, false))
                bushes.add(BushProp(155f, -295f, 0.88f, true))
                bushes.add(BushProp(165f, 285f, 0.94f, false))
                flowers.add(FlowerCluster(-145f, -235f, 32f, 2, 11))
                flowers.add(FlowerCluster(340f, -110f, 34f, 0, 12))
                flowers.add(FlowerCluster(-235f, 215f, 36f, 1, 13))
                flowers.add(FlowerCluster(-95f, 295f, 30f, 3, 14))
                flowers.add(FlowerCluster(385f, 220f, 34f, 1, 15))
                neighbor = NeighborWalker(95f, -45f, CatBreed.BRITISH_SHORTHAIR, CatFurColor.BRITISH_GRAY, "🇬🇧 Mèo Anh Hàng Xóm")
            } else {
                val biome = abs(cx * 3 + cy * 7) % 4
                when (biome) {
                    0 -> {
                        spots.add(WorldSpot(key xor 11L, SpotKind.BENCH, originX + 260f, originY + 265f, 95f))
                        if (rng.nextBoolean()) {
                            neighbor = NeighborWalker(originX + 640f, originY + 555f, CatBreed.PERSIAN_ROYAL, CatFurColor.CREAM_WHITE, "🇮🇷 Mèo Ba Tư Dạo Nắng")
                        }
                    }
                    1 -> {
                        spots.add(WorldSpot(key xor 12L, SpotKind.LILY_POND, originX + 635f, originY + 300f, 150f))
                        spots.add(WorldSpot(key xor 13L, SpotKind.BENCH, originX + 255f, originY + 655f, 95f))
                    }
                    2 -> {
                        spots.add(WorldSpot(key xor 14L, SpotKind.STRAY_SHELTER, originX + 645f, originY + 655f, 115f))
                        neighbor = NeighborWalker(originX + 305f, originY + 325f, CatBreed.JAPANESE_CALICO, CatFurColor.CREAM_WHITE, "🇯🇵 Mèo Tam Thể Ngắm Hoa")
                    }
                    else -> {
                        spots.add(WorldSpot(key xor 15L, SpotKind.CAFE_CART, originX + 295f, originY + 285f, 105f))
                        spots.add(WorldSpot(key xor 16L, SpotKind.BENCH, originX + 645f, originY + 630f, 95f))
                    }
                }

                // Place 2–3 organic botanical groves per outer chunk avoiding paths & interactive landmarks
                repeat(3) { idx ->
                    val gx = originX + 150f + rng.nextFloat() * (CHUNK_SIZE - 300f)
                    val gy = originY + 150f + rng.nextFloat() * (CHUNK_SIZE - 300f)
                    val onCrossPath = (cx == 0 && abs(gx - originX) < 125f) ||
                        abs((gx - originX) - CHUNK_SIZE * 0.5f) < 115f ||
                        abs((gy - originY) - CHUNK_SIZE * 0.5f) < 115f
                    val nearSpot = spots.any { hypot(gx - it.wx, gy - it.wy) < 210f }
                    if (!onCrossPath && !nearSpot) {
                        addNaturalGrove(gx, gy, (biome + idx) % 2 == 0, idx + biome * 3)
                    }
                }
                // Scatter lush wildflower meadow beds organically near spots and clearings
                repeat(4) { idx ->
                    val fx = originX + 110f + rng.nextFloat() * (CHUNK_SIZE - 220f)
                    val fy = originY + 110f + rng.nextFloat() * (CHUNK_SIZE - 220f)
                    val onCrossPath = abs((fx - originX) - CHUNK_SIZE * 0.5f) < 75f ||
                        abs((fy - originY) - CHUNK_SIZE * 0.5f) < 75f
                    val inPond = spots.any { it.kind == SpotKind.LILY_POND && hypot(fx - it.wx, fy - it.wy) < 145f }
                    if (!onCrossPath && !inPond) {
                        flowers.add(FlowerCluster(fx, fy, 28f + rng.nextFloat() * 12f, (biome + idx) % 4, idx * 13 + cx * 5 + cy))
                    }
                }
            }

            val created = ParkChunk(
                cx = cx,
                cy = cy,
                hasHorizontalPath = (cy % 2 == 0) || cx == 0,
                hasVerticalPath = (cx % 2 == 0) || cy == 0,
                flowers = flowers,
                bushes = bushes,
                trees = trees,
                spots = spots,
                neighbor = neighbor
            )
            chunkCache[key] = created
            return created
        }

        private fun worldScale(): Float = min(width, height).coerceAtLeast(1) / 760f

        private fun worldToScreenX(wx: Float): Float = width * 0.5f + (wx - camWx) * worldScale()
        private fun worldToScreenY(wy: Float): Float = height * 0.5f + (wy - camWy) * worldScale()
        private fun screenToWorldX(sx: Float): Float = camWx + (sx - width * 0.5f) / worldScale()
        private fun screenToWorldY(sy: Float): Float = camWy + (sy - height * 0.5f) / worldScale()

        private fun resolvePondCollision(wx: Float, wy: Float): Pair<Float, Float> {
            var rx = wx.coerceIn(parkMinX, parkMaxX)
            var ry = wy.coerceIn(parkMinY, parkMaxY)
            for (spot in visibleSpots) {
                if (spot.kind == SpotKind.LILY_POND) {
                    val dx = rx - spot.wx
                    val dy = ry - (spot.wy - 22f)
                    val d = hypot(dx, dy)
                    val minR = 118f
                    if (d < minR && d > 0.01f) {
                        rx = (spot.wx + dx / d * minR).coerceIn(parkMinX, parkMaxX)
                        ry = ((spot.wy - 22f) + dy / d * minR).coerceIn(parkMinY, parkMaxY)
                    }
                }
            }
            return rx to ry
        }

        private fun npcWorldPos(w: ParkNpcWalker, simMs: Long = npcSimTimeMs): Pair<Float, Float> {
            val angle = simMs * w.speed + w.phase
            return (w.centerWx + cos(angle).toFloat() * w.rx) to (w.centerWy + sin(angle).toFloat() * w.ry)
        }

        private fun nearbyParkNpc(): ParkNpcWalker? {
            return parkWalkers
                .map { w ->
                    val (nx, ny) = npcWorldPos(w)
                    w to hypot(nx - playerWx, ny - playerWy)
                }
                .filter { it.second <= 108f }
                .minByOrNull { it.second }
                ?.first
        }

        private fun nearbySpot(): WorldSpot? {
            return visibleSpots
                .filter { hypot(it.wx - playerWx, it.wy - playerWy) <= it.radius }
                .minByOrNull { hypot(it.wx - playerWx, it.wy - playerWy) }
        }

        fun skipNearby() {
            val spot = nearbySpot()
            if (spot != null && spot.id != skippedSpotId) {
                skippedSpotId = spot.id
            } else {
                skippedNpcId = nearbyParkNpc()?.id ?: Int.MIN_VALUE
            }
            updateActionUi()
        }

        fun interactNearby() {
            if (isPanelOpen || subtitleBar != null) return
            val spot = nearbySpot()
            if (spot != null && spot.id != skippedSpotId) {
                stopAutoWalk()
                when (spot.kind) {
                    SpotKind.BENCH -> {
                        if (sittingBenchSpot?.id == spot.id) {
                            sittingBenchSpot = null
                            notice("🐾 Tiếp tục dạo bước khám phá công viên!")
                        } else {
                            sittingBenchSpot = spot
                            playerWx = spot.wx
                            playerWy = spot.wy + 10f
                            targetWx = playerWx
                            targetWy = playerWy
                            companionCat.happiness = (companionCat.happiness + 10).coerceAtMost(100)
                            companionCat.energy = (companionCat.energy + 12).coerceAtMost(100)
                            awardParkCare(companionCat, 2)
                            notice("🪑 Bạn và ${companionCat.name} ngồi ghế đá hóng gió mát lành~")
                        }
                        postInvalidateOnAnimation()
                    }
                    SpotKind.CAFE_CART -> {
                        SoundManager.playPop()
                        showCafeVendorSubtitle(spot.id)
                    }
                    SpotKind.LILY_POND -> {
                        companionCat.happiness = (companionCat.happiness + 8).coerceAtMost(100)
                        awardParkCare(companionCat, 2)
                        notice("🦆 ${companionCat.name} chăm chú ngắm cá chép bơi dưới tán hoa súng (+8% vui vẻ)!")
                        postInvalidateOnAnimation()
                    }
                    SpotKind.STRAY_SHELTER -> openStrayKittenSheet()
                }
                return
            }

            val npc = nearbyParkNpc()
            if (npc != null && npc.id != skippedNpcId) {
                stopAutoWalk()
                SoundManager.playPop()
                showNpcSubtitleDialogue(npc)
            }
        }

        private fun updateReturnGateVisibility() {
            val farFromOrigin = hypot(playerWx, playerWy) > 540f
            val vis = if (farFromOrigin) View.VISIBLE else View.GONE
            if (returnGateBtn.visibility != vis) returnGateBtn.visibility = vis
        }

        fun updateActionUi() {
            val nearSpot = nearbySpot()
            if (nearSpot?.id != skippedSpotId) skippedSpotId = Long.MIN_VALUE
            val activeSpot = nearSpot?.takeIf { it.id != skippedSpotId }

            val nearNpc = nearbyParkNpc()
            if (nearNpc?.id != skippedNpcId) skippedNpcId = Int.MIN_VALUE
            val activeNpc = if (activeSpot == null) nearNpc?.takeIf { it.id != skippedNpcId } else null

            val show = !isPanelOpen && subtitleBar == null && (activeSpot != null || activeNpc != null)
            val skipVis = if (show) View.VISIBLE else View.GONE
            if (skipBtn.visibility != skipVis) skipBtn.visibility = skipVis

            val label = when {
                !show -> ""
                activeSpot != null && activeSpot.kind == SpotKind.BENCH && sittingBenchSpot?.id == activeSpot.id -> "🐾 Đứng dậy đi dạo tiếp"
                activeSpot != null -> activeSpot.kind.label
                activeNpc != null -> "💬 Nói chuyện với ${activeNpc.name}"
                else -> ""
            }
            if (lastLabel != label || (actionBtn.visibility == View.VISIBLE) != show) {
                actionBtn.text = label
                actionBtn.visibility = if (show) View.VISIBLE else View.GONE
                lastLabel = label
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (isPanelOpen) return false
            if (event.actionMasked == MotionEvent.ACTION_UP && width > 0 && height > 0) {
                performClick()
                val wx = screenToWorldX(event.x)
                val wy = screenToWorldY(event.y)

                val hitSpot = visibleSpots.firstOrNull { hypot(wx - it.wx, wy - it.wy) <= 95f }
                if (hitSpot != null) {
                    skippedSpotId = Long.MIN_VALUE
                    if (hypot(hitSpot.wx - playerWx, hitSpot.wy - playerWy) <= hitSpot.radius) {
                        interactNearby()
                    } else {
                        notice("🕹️ Dùng joystick đi lại gần để tương tác!")
                    }
                    return true
                }

                // Direct tap on a strolling Park NPC -> chat about their cat when close!
                val hitNpc = parkWalkers.firstOrNull { w ->
                    val (nx, ny) = npcWorldPos(w)
                    hypot(wx - nx, wy - (ny - 45f)) <= 80f
                }
                if (hitNpc != null) {
                    skippedNpcId = Int.MIN_VALUE
                    val (nx, ny) = npcWorldPos(hitNpc)
                    if (hypot(nx - playerWx, ny - playerWy) <= 125f) {
                        SoundManager.playPop()
                        showNpcSubtitleDialogue(hitNpc)
                    } else {
                        notice("🕹️ Dùng joystick đi lại gần ${hitNpc.name} để trò chuyện về mèo!")
                    }
                    return true
                }

                if (strollMode != StrollMode.CARRIED && hypot(wx - catWx, wy - catWy) <= 68f) {
                    companionCat.happiness = (companionCat.happiness + 5).coerceAtMost(100)
                    awardParkCare(companionCat, 1)
                    onParkDailyProgress(DailyTaskKind.CARE_CAT)
                    SoundManager.playMeow(if (companionCat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
                    SoundManager.playPurr()
                    facingRight = catWx >= playerWx
                    interactUntilMs = SystemClock.uptimeMillis() + 1250L
                    catHappyUntilMs = SystemClock.uptimeMillis() + 2000L
                    stopAutoWalk()
                    notice("💕 ${companionCat.name} kêu meo dễ thương rồi cọ đầu vào tay bạn!")
                    postInvalidateOnAnimation()
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        private fun drawFeatheredShadow(canvas: Canvas, sx: Float, sy: Float, rx: Float, ry: Float) {
            canvas.save()
            canvas.translate(sx, sy)
            canvas.scale(rx, ry)
            canvas.drawCircle(0f, 0f, 1f, shadowPaint)
            canvas.restore()
        }

        private fun drawAnchoredSprite(
            canvas: Canvas,
            bmp: Bitmap,
            sx: Float,
            sy: Float,
            targetWidthPx: Float,
            footRatioY: Float = 0.90f,
            flipped: Boolean = false
        ) {
            val hPx = targetWidthPx * bmp.height / bmp.width.coerceAtLeast(1)
            dest.set(
                sx - targetWidthPx * 0.5f,
                sy - hPx * footRatioY,
                sx + targetWidthPx * 0.5f,
                sy + hPx * (1f - footRatioY)
            )
            if (flipped) {
                canvas.save()
                canvas.scale(-1f, 1f, sx, sy)
                canvas.drawBitmap(bmp, null, dest, spritePaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(bmp, null, dest, spritePaint)
            }
        }

        private fun drawFenceRail(canvas: Canvas, wx1: Float, wy1: Float, wx2: Float, wy2: Float, scale: Float) {
            val x1 = worldToScreenX(wx1); val y1 = worldToScreenY(wy1)
            val x2 = worldToScreenX(wx2); val y2 = worldToScreenY(wy2)
            // Ground shadow
            strokePaint.color = 0x3C261A0E
            strokePaint.strokeWidth = 9f * scale
            canvas.drawLine(x1, y1 + 4f * scale, x2, y2 + 4f * scale, strokePaint)
            // Lower & upper timber rails
            strokePaint.color = 0xFF7B4E2D.toInt()
            strokePaint.strokeWidth = 6.5f * scale
            canvas.drawLine(x1, y1 - 11f * scale, x2, y2 - 11f * scale, strokePaint)
            strokePaint.color = 0xFF9E6B40.toInt()
            strokePaint.strokeWidth = 6f * scale
            canvas.drawLine(x1, y1 - 24f * scale, x2, y2 - 24f * scale, strokePaint)
            // Wooden posts spaced evenly
            val worldLen = hypot(wx2 - wx1, wy2 - wy1)
            val posts = (worldLen / 95f).toInt().coerceAtLeast(2)
            for (p in 0..posts) {
                val t = p.toFloat() / posts
                val px = x1 + (x2 - x1) * t
                val py = y1 + (y2 - y1) * t
                if (px < -40f || px > width + 40f || py < -60f || py > height + 60f) continue
                groundPaint.color = 0xFF5D3A1F.toInt()
                canvas.drawRoundRect(px - 5f * scale, py - 33f * scale, px + 5f * scale, py + 2f * scale, 2f * scale, 2f * scale, groundPaint)
                groundPaint.color = 0xFF8D5B34.toInt()
                canvas.drawRoundRect(px - 3.5f * scale, py - 32f * scale, px + 2f * scale, py, 2f * scale, 2f * scale, groundPaint)
            }
        }

        private fun drawNamePill(canvas: Canvas, cx: Float, topY: Float, tag: String, scale: Float, warm: Boolean = false) {
            textPaint.textSize = 12f * scale
            val hw = textPaint.measureText(tag) * 0.5f + 8f * scale
            val hh = 10.5f * scale
            groundPaint.color = Color.WHITE
            canvas.drawRoundRect(cx - hw - 1.5f, topY - hh - 1.5f, cx + hw + 1.5f, topY + hh + 1.5f, hh, hh, groundPaint)
            groundPaint.color = if (warm) 0xFFFFF5DC.toInt() else 0xFFEAFBF5.toInt()
            canvas.drawRoundRect(cx - hw, topY - hh, cx + hw, topY + hh, hh, hh, groundPaint)
            textPaint.color = if (warm) MintUi.TEXT_GOLD else MintUi.TEXT_PRIMARY
            canvas.drawText(tag, cx, topY - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = SystemClock.uptimeMillis()
            val dt = if (lastMs == 0L) 0f else ((now - lastMs).coerceIn(0L, 50L) / 1000f)
            lastMs = now
            if (!isPanelOpen && subtitleBar == null) {
                npcSimTimeMs += (dt * 1000f).toLong()
            }
            // Auto-close subtitle bar cleanly if player walks away with the joystick
            if (subtitleBar != null) {
                val tNpc = talkingNpcId?.let { id -> parkWalkers.firstOrNull { it.id == id } }
                val tSpot = talkingSpotId?.let { sid -> visibleSpots.firstOrNull { it.id == sid } }
                if (tNpc != null) {
                    val (nx, ny) = npcWorldPos(tNpc)
                    if (hypot(nx - playerWx, ny - playerWy) > 170f) closeSubtitleBar()
                } else if (tSpot != null) {
                    if (hypot(tSpot.wx - playerWx, tSpot.wy - playerWy) > 170f) closeSubtitleBar()
                }
            }

            val scale = worldScale()
            val worldStep = dt * FarmerAnimator.UNIFIED_SCREEN_SPEED * 760f
            val steering = !isPanelOpen && (stickX != 0f || stickY != 0f)
            val prevWx = playerWx
            val prevWy = playerWy

            val centerCx = floor(camWx / CHUNK_SIZE).toInt().coerceIn(-1, 1)
            val centerCy = floor(camWy / CHUNK_SIZE).toInt().coerceIn(-1, 1)
            visibleChunks.clear()
            visibleSpots.clear()
            for (cy in (centerCy - 1).coerceAtLeast(-1)..(centerCy + 1).coerceAtMost(1)) {
                for (cx in (centerCx - 1).coerceAtLeast(-1)..(centerCx + 1).coerceAtMost(1)) {
                    val ch = getChunk(cx, cy)
                    visibleChunks.add(ch)
                    visibleSpots.addAll(ch.spots)
                }
            }

            val playerCx = floor(playerWx / CHUNK_SIZE).toInt().coerceIn(-1, 1)
            val playerCy = floor(playerWy / CHUNK_SIZE).toInt().coerceIn(-1, 1)
            if (exploredChunks.add(chunkKey(playerCx, playerCy))) {
                refreshHud()
            }

            if (sittingBenchSpot == null) {
                if (steering) {
                    val (nx, ny) = resolvePondCollision(playerWx + stickX * worldStep, playerWy + stickY * worldStep)
                    if (abs(nx - playerWx) > 0.05f) facingRight = nx > playerWx
                    playerWx = nx
                    playerWy = ny
                    targetWx = playerWx
                    targetWy = playerWy
                } else {
                    val d = hypot(targetWx - playerWx, targetWy - playerWy)
                    if (d > 2f) {
                        val r = min(1f, worldStep / d)
                        val (nx, ny) = resolvePondCollision(
                            playerWx + (targetWx - playerWx) * r,
                            playerWy + (targetWy - playerWy) * r
                        )
                        if (abs(nx - playerWx) > 0.05f) facingRight = nx > playerWx
                        playerWx = nx
                        playerWy = ny
                    }
                }
            }

            val camLerp = if (dt <= 0f) 1f else (dt * 10f).coerceIn(0.12f, 1f)
            camWx += (playerWx - camWx) * camLerp
            camWy += (playerWy - camWy) * camLerp
            updateReturnGateVisibility()

            val playerMovedThisFrame = hypot(playerWx - prevWx, playerWy - prevWy) > 0.35f
            val stage = companionCat.lifeStage()
            val sitting = sittingBenchSpot != null
            when {
                sitting || strollMode == StrollMode.CARRIED -> {
                    catWx = playerWx + if (facingRight) 14f else -14f
                    catWy = playerWy
                    catMoving = false
                }
                strollMode == StrollMode.LEASH -> {
                    val followWx = (playerWx + if (facingRight) -58f else 58f).coerceIn(parkMinX, parkMaxX)
                    val followWy = (playerWy + 18f).coerceIn(parkMinY, parkMaxY)
                    val cd = hypot(followWx - catWx, followWy - catWy)
                    // Hysteresis prevents rapid walk/sit 2-frame flicker while strolling
                    val shouldWalk = if (catMoving) {
                        cd > 12f || (playerMovedThisFrame && cd > 8f)
                    } else {
                        cd > 30f || (playerMovedThisFrame && cd > 20f)
                    }
                    if (shouldWalk && cd > 1f) {
                        val speedFactor = when {
                            cd > 95f -> 1.12f
                            cd > 45f -> 1.00f
                            else -> 0.94f
                        }
                        val cr = min(1f, (worldStep * speedFactor) / cd)
                        val nx = catWx + (followWx - catWx) * cr
                        val ny = catWy + (followWy - catWy) * cr
                        if (abs(nx - catWx) > 0.65f) catFacingLeft = nx < catWx
                        catWx = nx
                        catWy = ny
                        catWalkPhase += dt * 10.5f
                        catMoving = true
                    } else {
                        catMoving = false
                    }
                }
                strollMode == StrollMode.FREE_LAWN -> {
                    lawnRetargetTimer -= dt
                    if (lawnRetargetTimer <= 0f || hypot(catGoalWx - playerWx, catGoalWy - playerWy) > 340f) {
                        lawnRetargetTimer = 2.6f + Random.nextFloat() * 2.4f
                        val angle = Random.nextFloat() * 6.28f
                        val rad = 80f + Random.nextFloat() * 180f
                        val (gx, gy) = resolvePondCollision(playerWx + cos(angle) * rad, playerWy + sin(angle) * rad)
                        catGoalWx = gx
                        catGoalWy = gy
                    }
                    val cd = hypot(catGoalWx - catWx, catGoalWy - catWy)
                    val shouldWalk = if (catMoving) cd > 10f else cd > 26f
                    if (shouldWalk && cd > 1f) {
                        val cr = min(1f, (worldStep * 0.90f * stage.walkSpeedMultiplier) / cd)
                        val nx = catWx + (catGoalWx - catWx) * cr
                        val ny = catWy + (catGoalWy - catWy) * cr
                        if (abs(nx - catWx) > 0.65f) catFacingLeft = nx < catWx
                        catWx = nx
                        catWy = ny
                        catWalkPhase += dt * 11f
                        catMoving = true
                    } else {
                        catMoving = false
                    }
                }
            }

            strollBenefitAccumSec += dt
            if (strollBenefitAccumSec >= 13f) {
                strollBenefitAccumSec = 0f
                companionCat.happiness = (companionCat.happiness + 4).coerceAtMost(100)
                if (strollMode == StrollMode.FREE_LAWN) {
                    companionCat.dirtiness = (companionCat.dirtiness + 2).coerceAtMost(85)
                }
                awardParkCare(companionCat, 1)
            }
            if (greetingCooldownSec > 0f) greetingCooldownSec -= dt

            // ======== 1. Seamless Hand-Painted Sunlit Grass Lawn (1 GPU draw call!) ========
            shaderMatrix.reset()
            shaderMatrix.setScale(scale * 0.85f, scale * 0.85f)
            shaderMatrix.postTranslate(worldToScreenX(0f), worldToScreenY(0f))
            grassShader.setLocalMatrix(shaderMatrix)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), grassShaderPaint)

            // ======== 2. Seamless Hand-Painted Flagstone Cobblestone Walkways ========
            shaderMatrix.reset()
            shaderMatrix.setScale(scale * 0.62f, scale * 0.62f)
            shaderMatrix.postTranslate(worldToScreenX(0f), worldToScreenY(0f))
            pathShader.setLocalMatrix(shaderMatrix)

            val pathHalf = 40f * scale
            val edgePad = 6f * scale
            for (ch in visibleChunks) {
                val ox = ch.cx * CHUNK_SIZE
                val oy = ch.cy * CHUNK_SIZE
                if (ch.hasHorizontalPath) {
                    val py = worldToScreenY(oy + if (ch.cy == 0) 60f else CHUNK_SIZE * 0.5f)
                    val x0 = worldToScreenX(ox)
                    val x1 = worldToScreenX(ox + CHUNK_SIZE)
                    groundPaint.color = 0x555E4B32
                    canvas.drawRect(x0, py - pathHalf - edgePad, x1, py + pathHalf + edgePad, groundPaint)
                    canvas.drawRect(x0, py - pathHalf, x1, py + pathHalf, pathShaderPaint)
                }
                if (ch.hasVerticalPath) {
                    val px = worldToScreenX(ox + if (ch.cx == 0) 0f else CHUNK_SIZE * 0.5f)
                    val y0 = worldToScreenY(oy)
                    val y1 = worldToScreenY(oy + CHUNK_SIZE)
                    groundPaint.color = 0x555E4B32
                    canvas.drawRect(px - pathHalf - edgePad, y0, px + pathHalf + edgePad, y1, groundPaint)
                    canvas.drawRect(px - pathHalf, y0, px + pathHalf, y1, pathShaderPaint)
                }
                if (ch.hasHorizontalPath && ch.hasVerticalPath) {
                    val ix = worldToScreenX(ox + if (ch.cx == 0) 0f else CHUNK_SIZE * 0.5f)
                    val iy = worldToScreenY(oy + if (ch.cy == 0) 60f else CHUNK_SIZE * 0.5f)
                    groundPaint.color = 0x555E4B32
                    canvas.drawCircle(ix, iy, pathHalf * 1.48f, groundPaint)
                    canvas.drawCircle(ix, iy, pathHalf * 1.36f, pathShaderPaint)
                }
            }

            // ======== 3. Ground-Level Natural Koi & Water-Lily Ponds ========
            val fMinX = parkMinX - 44f
            val fMaxX = parkMaxX + 44f
            val fMinY = parkMinY - 44f
            val fMaxY = parkMaxY + 44f
            // Back & Side Perimeter Wooden Fence (encloses entire park boundary)
            drawFenceRail(canvas, fMinX, fMinY, fMaxX, fMinY, scale)
            drawFenceRail(canvas, fMinX, fMinY, fMinX, fMaxY, scale)
            drawFenceRail(canvas, fMaxX, fMinY, fMaxX, fMaxY, scale)

            for (spot in visibleSpots) {
                if (spot.kind != SpotKind.LILY_POND) continue
                val sx = worldToScreenX(spot.wx)
                val sy = worldToScreenY(spot.wy)
                if (sx < -280f || sx > width + 280f || sy < -280f || sy > height + 280f) continue
                drawFeatheredShadow(canvas, sx, sy - 10f * scale, 155f * scale, 95f * scale)
                drawAnchoredSprite(canvas, pondBmp, sx, sy + 52f * scale, 310f * scale, footRatioY = 0.86f)
                // Gentle animated water shimmer glints over the painted pond
                val ripple = sin(now / 520.0).toFloat() * 5f * scale
                strokePaint.color = 0x55FFFFFF
                strokePaint.strokeWidth = 2f * scale
                canvas.drawOval(sx - 44f * scale - ripple, sy - 42f * scale, sx + 28f * scale + ripple, sy - 16f * scale, strokePaint)
            }

            // ======== 3b. Organic Wildflower Clusters across Visible Chunks ========
            for (ch in visibleChunks) {
                for (fc in ch.flowers) {
                    val fx = worldToScreenX(fc.wx)
                    val fy = worldToScreenY(fc.wy)
                    if (fx in -100f..(width + 100f) && fy in -100f..(height + 100f)) {
                        WorldNatureRenderer.drawFlowerCluster(canvas, fc, fx, fy, scale, now)
                    }
                }
            }

            // ======== 4. Depth-Sorted Realistic 2.5D Props, Trees, Bushes, Cats & Player ========
            val px = worldToScreenX(playerWx)
            val py = worldToScreenY(playerWy)
            val charH = 136f * scale
            val carriedLift = if (strollMode == StrollMode.CARRIED || sitting) 1f else 0f

            // Soft leash line on ground plane
            if (strollMode == StrollMode.LEASH && !sitting) {
                val handX = px + (if (facingRight) -charH * 0.16f else charH * 0.16f)
                val handY = py - charH * 0.44f
                val collarX = worldToScreenX(catWx)
                val collarY = worldToScreenY(catWy) - 34f * scale * stage.sizeScale
                leashPath.reset()
                leashPath.moveTo(handX, handY)
                leashPath.quadTo((handX + collarX) * 0.5f, maxOf(handY, collarY) + 18f * scale, collarX, collarY)
                strokePaint.strokeWidth = 2.8f * scale
                strokePaint.color = 0xDD26A69A.toInt()
                canvas.drawPath(leashPath, strokePaint)
            }

            depthQueue.clear()
            for (ch in visibleChunks) {
                for (tr in ch.trees) depthQueue.add(DepthDrawable(tr.wy, 0, tree = tr))
                for (bu in ch.bushes) depthQueue.add(DepthDrawable(bu.wy, 1, bush = bu))
                ch.neighbor?.let { nb -> depthQueue.add(DepthDrawable(nb.baseWy, 3, neighbor = nb)) }
            }
            for (spot in visibleSpots) {
                if (spot.kind != SpotKind.LILY_POND) {
                    depthQueue.add(DepthDrawable(spot.wy, 2, spot = spot))
                }
                if (spot.kind == SpotKind.CAFE_CART) {
                    depthQueue.add(DepthDrawable(spot.wy - 10f, 7, spot = spot))
                }
                if (spot.kind == SpotKind.STRAY_SHELTER) {
                    depthQueue.add(DepthDrawable(spot.wy + 6f, 4, spot = spot))
                }
            }
            for (w in parkWalkers) {
                val angle = npcSimTimeMs * w.speed + w.phase
                val nWy = w.centerWy + sin(angle).toFloat() * w.ry
                val catAngle = angle - 0.36
                val ncWy = w.centerWy + sin(catAngle).toFloat() * w.ry + 12f
                depthQueue.add(DepthDrawable(nWy, 8, npc = w))
                depthQueue.add(DepthDrawable(ncWy, 9, npc = w))
            }
            depthQueue.add(DepthDrawable(playerWy, 5))
            depthQueue.add(DepthDrawable(if (carriedLift > 0f) playerWy + 0.5f else catWy, 6))
            depthQueue.sortBy { it.sortY }

            val stray = strayProvider()
            for (item in depthQueue) {
                when (item.kind) {
                    0 -> item.tree?.let { tr ->
                        val tx = worldToScreenX(tr.wx)
                        val ty = worldToScreenY(tr.wy)
                        if (tx in -260f..(width + 260f) && ty in -260f..(height + 320f)) {
                            val bmp = if (tr.isMaple) treeMapleBmp else treeOakBmp
                            val tw = 265f * scale * tr.scale
                            drawFeatheredShadow(canvas, tx + 10f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchoredSprite(canvas, bmp, tx, ty, tw, footRatioY = 0.92f, flipped = tr.flipped)
                        }
                    }
                    1 -> item.bush?.let { bu ->
                        val bx = worldToScreenX(bu.wx)
                        val by = worldToScreenY(bu.wy)
                        if (bx in -160f..(width + 160f) && by in -160f..(height + 160f)) {
                            val bw = 112f * scale * bu.scale
                            drawFeatheredShadow(canvas, bx, by + 2f * scale, bw * 0.46f, bw * 0.19f)
                            drawAnchoredSprite(canvas, bushFlowersBmp, bx, by, bw, footRatioY = 0.86f, flipped = bu.flipped)
                        }
                    }
                    2 -> item.spot?.let { sp ->
                        val sx = worldToScreenX(sp.wx)
                        val sy = worldToScreenY(sp.wy)
                        if (sx in -260f..(width + 260f) && sy in -260f..(height + 260f)) {
                            when (sp.kind) {
                                SpotKind.BENCH -> {
                                    drawFeatheredShadow(canvas, sx, sy + 4f * scale, 78f * scale, 26f * scale)
                                    drawAnchoredSprite(canvas, benchBmp, sx, sy, 148f * scale, footRatioY = 0.84f)
                                }
                                SpotKind.CAFE_CART -> {
                                    drawFeatheredShadow(canvas, sx, sy + 8f * scale, 96f * scale, 34f * scale)
                                    drawAnchoredSprite(canvas, cafeCartBmp, sx, sy, 185f * scale, footRatioY = 0.88f)
                                }
                                SpotKind.STRAY_SHELTER -> {
                                    drawFeatheredShadow(canvas, sx, sy + 8f * scale, 118f * scale, 42f * scale)
                                    drawAnchoredSprite(canvas, strayShelterBmp, sx, sy, 232f * scale, footRatioY = 0.85f)
                                }
                                else -> {}
                            }
                        }
                    }
                    3 -> item.neighbor?.let { nb ->
                        val nWx = nb.baseWx + sin(now / 2400.0 + nb.baseWx).toFloat() * 28f
                        val nWy = nb.baseWy
                        if (strollMode != StrollMode.CARRIED && greetingCooldownSec <= 0f &&
                            hypot(catWx - nWx, catWy - nWy) < 62f
                        ) {
                            greetingCooldownSec = 18f
                            companionCat.happiness = (companionCat.happiness + 5).coerceAtMost(100)
                            notice("👃 ${companionCat.name} vừa cụng mũi làm quen với ${nb.label}!")
                        }
                        val nbPack = CatBreedSprites.getPack(context.assets, nb.breed)
                        drawWorldCat(
                            canvas = canvas,
                            bmp = nbPack.relax[(now / 650L).toInt() % nbPack.relax.size],
                            wx = nWx,
                            wy = nWy,
                            sizeWorld = 78f,
                            breed = nb.breed,
                            fur = nb.fur,
                            tag = nb.label,
                            scale = scale,
                            isDedicatedBreedSprite = true
                        )
                    }
                    4 -> item.spot?.let { sp ->
                        val bob = sin(now / 420.0).toFloat() * 2.5f
                        val strayPack = CatBreedSprites.getPack(context.assets, stray.breed)
                        drawWorldCat(
                            canvas = canvas,
                            bmp = strayPack.sit[(now / 900L).toInt() % strayPack.sit.size],
                            wx = sp.wx - 12f,
                            wy = sp.wy + 28f + bob,
                            sizeWorld = 88f * CatLifeStage.BABY_KITTEN.sizeScale * stray.breed.sizeMultiplier,
                            breed = stray.breed,
                            fur = stray.furColor,
                            tag = if (stray.isReadyToAdopt) "💖 Đón em về!" else "${stray.breed.flag} ${stray.suggestedName} (${stray.trust}%)",
                            scale = scale,
                            timeSec = now / 1000f,
                            isDedicatedBreedSprite = true
                        )
                    }
                    5 -> {
                        drawFeatheredShadow(canvas, px, py + 2f * scale, 34f * scale, 12f * scale)
                        val movedWorld = hypot(playerWx - prevWx, playerWy - prevWy)
                        val pettingNow = (now < catHappyUntilMs && !catMoving && carriedLift == 0f) ||
                            (now < interactUntilMs && !playerMovedThisFrame && !sitting)
                        if (pettingNow) {
                            val faceTargetRight = if (now < catHappyUntilMs && !catMoving) (catWx >= playerWx) else facingRight
                            motion.drawPetting(canvas, px, py, charH, faceTargetRight, now / 135f)
                        } else {
                            motion.advance(if (sitting) 0f else (movedWorld * scale) / charH)
                            motion.draw(canvas, px, py, charH, facingRight, carriedLift, false)
                        }
                    }
                    6 -> {
                        val drawWx = if (carriedLift > 0f) playerWx + (if (facingRight) 12f else -12f) else catWx
                        val drawWy = if (carriedLift > 0f) playerWy else catWy
                        val liftY = if (carriedLift > 0f) charH * 0.42f else 0f

                        val compPack = CatBreedSprites.getPack(context.assets, companionCat.breed)
                        val poseState: CatState
                        val visualPose: CatVisualPose
                        val bmp: Bitmap
                        when {
                            sitting -> {
                                poseState = CatState.RELAXING
                                val groomingNow = ((now / 2600L) % 2L) == 0L
                                visualPose = if (groomingNow) CatVisualPose.GROOM else CatVisualPose.RELAX
                                bmp = if (groomingNow) compPack.groom
                                    else compPack.relax[(now / 700L).toInt() % compPack.relax.size]
                            }
                            now < catHappyUntilMs && !catMoving && carriedLift == 0f -> {
                                poseState = CatState.RELAXING
                                visualPose = CatVisualPose.PET
                                bmp = compPack.pet[((now / 280L).toInt()) % compPack.pet.size]
                            }
                            carriedLift > 0f -> {
                                poseState = CatState.IDLE
                                visualPose = CatVisualPose.SIT
                                bmp = compPack.sit[0]
                            }
                            catMoving -> {
                                poseState = CatState.MOVING
                                visualPose = if (catFacingLeft) CatVisualPose.WALK_LEFT else CatVisualPose.WALK_RIGHT
                                val arr = if (catFacingLeft) compPack.walkLeft else compPack.walkRight
                                bmp = arr[(catWalkPhase.toInt().coerceAtLeast(0)) % arr.size]
                            }
                            strollMode == StrollMode.FREE_LAWN -> {
                                poseState = CatState.PLAYING
                                visualPose = CatVisualPose.PLAY
                                bmp = compPack.pounce[(now / 300L).toInt() % compPack.pounce.size]
                            }
                            else -> {
                                poseState = CatState.IDLE
                                visualPose = CatVisualPose.SIT
                                bmp = compPack.sit[(now / 900L).toInt() % compPack.sit.size]
                            }
                        }

                        val heldFactor = if (carriedLift > 0f) min(stage.sizeScale, 0.64f) else stage.sizeScale
                        val cSize = 88f * scale * heldFactor * companionCat.breed.sizeMultiplier
                        val cx = worldToScreenX(drawWx)
                        val cy = worldToScreenY(drawWy) - liftY
                        if (carriedLift == 0f) {
                            drawFeatheredShadow(canvas, cx, cy + 2f * scale, cSize * 0.36f, cSize * 0.13f)
                        }
                        dest.set(cx - cSize * 0.5f, cy - cSize * 0.90f, cx + cSize * 0.5f, cy + cSize * 0.10f)

                        CatAnimationEngine.drawAnimatedCat(
                            canvas = canvas,
                            bmp = bmp,
                            bounds = dest,
                            state = poseState,
                            facingLeft = catFacingLeft,
                            breed = companionCat.breed,
                            furColor = companionCat.furColor,
                            timeSec = now / 1000f,
                            seedOffset = companionCat.id * 1.13f,
                            walkPhase = catWalkPhase,
                            happy = sitting || now < catHappyUntilMs,
                            backOutfit = companionCat.equippedBack,
                            neckOutfit = companionCat.equippedNeck,
                            glassesOutfit = companionCat.equippedGlasses,
                            hatOutfit = companionCat.equippedHat,
                            drawAmbientFx = true,
                            isDedicatedBreedSprite = true,
                            visualPose = visualPose
                        )
                        if (now < catHappyUntilMs && !catMoving && carriedLift == 0f) {
                            val strokeWave = sin(now / 135.0).toFloat()
                            val handSize = 54f * scale * (0.82f + 0.18f * stage.sizeScale)
                            val fromRight = !facingRight
                            val handCx = cx + (if (fromRight) 1f else -1f) * handSize * 0.16f + strokeWave * handSize * 0.22f
                            val handCy = dest.top + handSize * 0.04f + abs(strokeWave) * handSize * 0.10f
                            canvas.save()
                            canvas.translate(handCx, handCy)
                            if (!fromRight) canvas.scale(-1f, 1f)
                            canvas.rotate(strokeWave * 9f - 4f)
                            tempRect.set(-handSize * 0.56f, -handSize * 0.44f, handSize * 0.56f, handSize * 0.44f)
                            canvas.drawBitmap(pettingHandBmp, null, tempRect, spritePaint)
                            canvas.restore()
                        }
                        if (sitting || now < catHappyUntilMs) {
                            textPaint.color = Color.WHITE
                            textPaint.textSize = 18f * scale
                            canvas.drawText(if (sitting) "♪ Rừ rừ~ 💕" else "💕 Rừ rừ~", cx, dest.top - 12f * scale, textPaint)
                        }
                    }
                    7 -> item.spot?.let { sp ->
                        // Friendly Food & Warm Milk Vendor NPC in Sakura Pastel outfit behind Cafe Cart
                        val vx = worldToScreenX(sp.wx - 48f)
                        val vy = worldToScreenY(sp.wy - 8f)
                        if (vx in -160f..(width + 160f) && vy in -160f..(height + 160f)) {
                            val vh = charH * 0.94f
                            drawFeatheredShadow(canvas, vx, vy + 2f * scale, 28f * scale, 10f * scale)
                            vendorAnimator.drawWalkStep(canvas, vx, vy, vh, true, -1)
                            drawNamePill(canvas, vx, vy - vh - 9f * scale, "👩‍🍳 Cô Bán Sữa & Bánh", scale, warm = true)
                        }
                    }
                    8 -> item.npc?.let { w ->
                        // Strolling Park Visitor NPC in stylish outfit with REAL 4-frame walking cycle!
                        val angle = npcSimTimeMs * w.speed + w.phase
                        val nWx = w.centerWx + cos(angle).toFloat() * w.rx
                        val nWy = w.centerWy + sin(angle).toFloat() * w.ry
                        val nx = worldToScreenX(nWx)
                        val ny = worldToScreenY(nWy)
                        if (nx in -160f..(width + 160f) && ny in -160f..(height + 160f)) {
                            val paused = isPanelOpen || subtitleBar != null
                            val dirRight = if (paused) (playerWx >= nWx) else (-sin(angle) >= 0.0)
                            val nh = charH * 0.92f
                            drawFeatheredShadow(canvas, nx, ny + 2f * scale, 28f * scale, 10f * scale)
                            val walkStep = if (paused) -1 else ((npcSimTimeMs / 195L + w.id).toInt()) % 4
                            walkerAnimators[w.id]?.drawWalkStep(canvas, nx, ny, nh, dirRight, walkStep)
                            drawNamePill(canvas, nx, ny - nh - 8f * scale, "${w.name} • ${w.catBreed.flag} 💬", scale)
                        }
                    }
                    9 -> item.npc?.let { w ->
                        // NPC's World-Breed leashed cat using its OWN dedicated 35-frame breed pack!
                        val angle = npcSimTimeMs * w.speed + w.phase
                        val nWx = w.centerWx + cos(angle).toFloat() * w.rx
                        val nWy = w.centerWy + sin(angle).toFloat() * w.ry
                        val catAngle = angle - 0.36
                        val cWx = w.centerWx + cos(catAngle).toFloat() * w.rx
                        val cWy = w.centerWy + sin(catAngle).toFloat() * w.ry + 12f
                        val cx = worldToScreenX(cWx)
                        val cy = worldToScreenY(cWy)
                        if (cx in -140f..(width + 140f) && cy in -140f..(height + 140f)) {
                            val paused = isPanelOpen || subtitleBar != null
                            val dirLeft = -sin(catAngle) < 0.0
                            val nx = worldToScreenX(nWx)
                            val ny = worldToScreenY(nWy) - charH * 0.40f
                            leashPath.reset()
                            leashPath.moveTo(nx, ny)
                            leashPath.quadTo((nx + cx) * 0.5f, maxOf(ny, cy - 26f * scale) + 12f * scale, cx, cy - 26f * scale)
                            strokePaint.strokeWidth = 2.2f * scale
                            strokePaint.color = 0xCC8D6E63.toInt()
                            canvas.drawPath(leashPath, strokePaint)

                            val npcCatPack = CatBreedSprites.getPack(context.assets, w.catBreed)
                            val arr = if (dirLeft) npcCatPack.walkLeft else npcCatPack.walkRight
                            val phaseVal = (npcSimTimeMs / 120f) + w.id * 2f
                            val frameBmp = if (paused) npcCatPack.sit[0] else arr[(phaseVal.toInt()) % arr.size]
                            val cSize = 74f * scale * w.catBreed.sizeMultiplier
                            drawFeatheredShadow(canvas, cx, cy + 2f * scale, cSize * 0.35f, cSize * 0.13f)
                            dest.set(cx - cSize * 0.5f, cy - cSize * 0.90f, cx + cSize * 0.5f, cy + cSize * 0.10f)
                            CatAnimationEngine.drawAnimatedCat(
                                canvas = canvas,
                                bmp = frameBmp,
                                bounds = dest,
                                state = if (paused) CatState.IDLE else CatState.MOVING,
                                facingLeft = dirLeft,
                                breed = w.catBreed,
                                furColor = w.catBreed.defaultFur,
                                timeSec = now / 1000f,
                                seedOffset = w.id * 1.9f,
                                walkPhase = phaseVal,
                                neckOutfit = if (w.id % 2 == 0) CatOutfit.GOLD_BELL else CatOutfit.RED_BOW,
                                drawAmbientFx = false,
                                isDedicatedBreedSprite = true,
                                visualPose = when {
                                    paused -> CatVisualPose.SIT
                                    dirLeft -> CatVisualPose.WALK_LEFT
                                    else -> CatVisualPose.WALK_RIGHT
                                }
                            )
                        }
                    }
                }
            }

            // Front South Perimeter Wooden Fence (drawn cleanly in front of actors)
            drawFenceRail(canvas, fMinX, fMaxY, fMaxX, fMaxY, scale)

            // World-space flower butterflies fluttering over actual flower beds (never pinned to screen!)
            for (bf in parkButterflies) {
                WorldNatureRenderer.drawWorldButterfly(
                    canvas, bf, ::worldToScreenX, ::worldToScreenY, width, height, scale, now
                )
            }

            // Warm cozy lanterns during Golden Hour & Evening + dynamic weather & time grading
            if (AtmosphereEngine.currentTimeAtmosphere().warmLanterns) {
                for (sp in visibleSpots) {
                    if (sp.kind == SpotKind.CAFE_CART || sp.kind == SpotKind.STRAY_SHELTER) {
                        AtmosphereEngine.drawWarmLanternHalo(
                            canvas,
                            worldToScreenX(sp.wx),
                            worldToScreenY(sp.wy) - 48f * scale,
                            110f * scale,
                            now
                        )
                    }
                }
            }
            AtmosphereEngine.drawOutdoorAtmosphere(canvas, width, height, scale, now)

            // Subtle floating golden sun-motes
            groundPaint.color = 0x48FFF9C4
            for (m in 0..4) {
                val mx = ((m * 237f + now * 0.015f) % width.coerceAtLeast(1))
                val my = ((m * 173f + sin(now / 900.0 + m).toFloat() * 18f) % height.coerceAtLeast(1))
                canvas.drawCircle(mx, my, (2.4f + m % 2) * scale, groundPaint)
            }

            updateActionUi()
            val moving = steering ||
                hypot(targetWx - playerWx, targetWy - playerWy) > 2f ||
                hypot(playerWx - camWx, playerWy - camWy) > 1.5f ||
                strollMode == StrollMode.FREE_LAWN ||
                catMoving ||
                now < interactUntilMs ||
                now < catHappyUntilMs
            if (moving) {
                postInvalidateOnAnimation()
            } else {
                postInvalidateDelayed(33L)
            }
        }

        private fun drawWorldCat(
            canvas: Canvas,
            bmp: Bitmap,
            wx: Float,
            wy: Float,
            sizeWorld: Float,
            fur: CatFurColor,
            tag: String,
            scale: Float,
            breed: CatBreed = CatBreed.VIETNAMESE_TABBY,
            timeSec: Float = 0f,
            isDedicatedBreedSprite: Boolean = false
        ) {
            val cx = worldToScreenX(wx)
            val cy = worldToScreenY(wy)
            if (cx < -120f || cx > width + 120f || cy < -120f || cy > height + 120f) return
            val sizePx = sizeWorld * scale
            drawFeatheredShadow(canvas, cx, cy + 2f * scale, sizePx * 0.36f, sizePx * 0.13f)
            dest.set(cx - sizePx * 0.5f, cy - sizePx * 0.90f, cx + sizePx * 0.5f, cy + sizePx * 0.10f)
            CatAnimationEngine.drawAnimatedCat(
                canvas = canvas,
                bmp = bmp,
                bounds = dest,
                state = CatState.IDLE,
                facingLeft = false,
                breed = breed,
                furColor = fur,
                timeSec = timeSec,
                seedOffset = wx * 0.03f,
                drawAmbientFx = false,
                isDedicatedBreedSprite = isDedicatedBreedSprite
            )

            textPaint.textSize = 13f * scale
            val hw = textPaint.measureText(tag) * 0.5f + 8f * scale
            val hh = 11f * scale
            val ty = dest.top - 8f * scale
            groundPaint.color = Color.WHITE
            canvas.drawRoundRect(cx - hw - 2f, ty - hh - 2f, cx + hw + 2f, ty + hh + 2f, hh, hh, groundPaint)
            groundPaint.color = 0xFFEAFBF5.toInt()
            canvas.drawRoundRect(cx - hw, ty - hh, cx + hw, ty + hh, hh, hh, groundPaint)
            textPaint.color = MintUi.TEXT_PRIMARY
            canvas.drawText(tag, cx, ty - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
        }
    }
}
