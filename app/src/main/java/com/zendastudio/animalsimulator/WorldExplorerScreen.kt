package com.zendastudio.animalsimulator

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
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
import android.widget.Space
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class CatBeautySnapshot(
    val furColor: CatFurColor,
    val hat: CatOutfit?,
    val glasses: CatOutfit?,
    val neck: CatOutfit?,
    val back: CatOutfit?,
    val dirtiness: Int,
    val happiness: Int
)

/**
 * Playable 2D World Exploration Screen:
 * Connects Mushroom Forest (Left) — Cat Village Plaza, Adoption & Blacksmith (Center) — Sunny Ocean Beach (Right).
 */
class WorldExplorerScreen(
    context: Context,
    private val avatarRes: Int,
    private val state: FarmState,
    private val gold: () -> Int,
    private val spendGold: (Int) -> Boolean,
    private val onRewardGold: (Int) -> Unit,
    private val onClaimMilestone: (ChapterRewardClaim) -> Unit,
    private val catBeautyContext: () -> CatBeautySnapshot,
    private val onOpenWardrobeFromVillage: () -> Unit,
    private val onGoFarm: () -> Unit,
    private val onChanged: () -> Unit,
    private val onExitHome: () -> Unit
) : FrameLayout(context) {

    private enum class Landmark(
        val icon: String,
        val actionLabel: String,
        val u: Float,
        val v: Float,
        val ringColor: Int
    ) {
        FOREST("🍄", "🍄 Khám Phá Rừng Nấm & Bắt Bướm", 0.17f, 0.50f, 0xAA2E7D32.toInt()),
        ADOPTION_STAGE("🐾", "🐾 Nhận Nuôi Mèo & Thi Mèo Đẹp", 0.40f, 0.44f, 0xAAEC407A.toInt()),
        VILLAGERS("🏘️", "🏘️ Trò Chuyện & Tặng Quà Dân Làng", 0.52f, 0.60f, 0xAA26A69A.toInt()),
        BLACKSMITH("⚒️", "⚒️ Tiệm Rèn Nâng Cấp Nông Cụ", 0.67f, 0.48f, 0xAA8D6E63.toInt()),
        OCEAN_PIER("🏖️", "🏖️ Câu Kho Báu Bờ Biển Xanh", 0.84f, 0.63f, 0xAA0288D1.toInt()),
        FARM_GATE("🌾", "🌾 Đi Tới Nông Trại", 0.58f, 0.34f, 0xAA7CB342.toInt())
    }

    private lateinit var worldCanvas: WorldView
    private lateinit var hint: TextView
    private lateinit var actionBtn: Button
    private lateinit var skipBtn: Button

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f
    private var panel: View? = null
    private var parentPanel: (() -> Unit)? = null

    init {
        worldCanvas = WorldView(context)
        addView(worldCanvas, LayoutParams(-1, -1))

        // Top HUD Bar (Soft-Mint + Crisp White Border)
        val topLeft = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val statusBadge = TextView(context).apply {
            id = View.generateViewId()
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
            background = MintUi.cardDrawable(context, 0xF2ECFCF8.toInt(), Color.WHITE, 18f, 2f)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        worldCanvas.statusHudView = statusBadge
        topLeft.addView(statusBadge)
        addView(topLeft, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(10)
            marginStart = dp(12)
        })

        val topRight = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRight.addView(button("🌾 Nông trại", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
            onChanged()
            onGoFarm()
        })
        topRight.addView(Space(context), LinearLayout.LayoutParams(dp(8), 1))
        topRight.addView(button("🏠 Về nhà", MintUi.MINT_PRIMARY, Color.WHITE) {
            onChanged()
            onExitHome()
        })
        addView(topRight, LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(10)
            marginEnd = dp(12)
        })

        // Bottom-right quick shortcut bar
        val quickBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = MintUi.cardDrawable(context, 0xDFECFCF8.toInt(), Color.WHITE, 20f, 2f)
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        val shortcuts = listOf(
            "🍄 Rừng" to { openMushroomForestSheet() },
            "🏘️ Dân làng" to { openVillagersSheet() },
            "🐾 Đàn mèo" to { openAdoptionAndStageSheet() },
            "⚒️ Tiệm rèn" to { openBlacksmithSheet() },
            "🏖️ Biển" to { openOceanBeachSheet() }
        )
        shortcuts.forEachIndexed { idx, (label, openFn) ->
            if (idx > 0) quickBar.addView(Space(context), LinearLayout.LayoutParams(dp(4), 1))
            quickBar.addView(
                Button(context).apply {
                    text = label
                    isAllCaps = false
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_PRIMARY)
                    background = MintUi.cardDrawable(context, MintUi.CARD_WHITE, Color.WHITE, 14f, 1.5f)
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = dp(36)
                    minimumHeight = dp(36)
                    setPadding(dp(9), dp(4), dp(9), dp(4))
                    setOnClickListener { openFn() }
                }
            )
        }
        addView(quickBar, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = dp(12)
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

        // Unified 360 Joystick
        stick.contentDescription = "Điều khiển nhân vật dạo Làng Mèo"
        stick.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                stickX = if (panel == null) dx else 0f
                stickY = if (panel == null) dy else 0f
                worldCanvas.stopAutoWalk()
                worldCanvas.invalidate()
            }
        }
        addView(stick)

        // Contextual Action + Skip Row
        val actionBar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        actionBtn = button("") { worldCanvas.interactNearby() }
        actionBar.addView(actionBtn)
        skipBtn = button("Bỏ qua", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { worldCanvas.skipNearby() }
        actionBar.addView(skipBtn, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        addView(actionBar, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(64)
        })

        notice("🗺️ Chào mừng đến Làng Mèo! Dạo qua Rừng Nấm 🍄, Quảng Trường 🏘️ hoặc Bờ Biển 🏖️ nhé!")
        worldCanvas.refreshHudText()
        worldCanvas.updateActionUi()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val isLandscape = w >= h
        val side = dp(FarmerAnimator.JOYSTICK_SIZE_DP)
        (stick.layoutParams as LayoutParams).apply {
            width = side
            height = side
            gravity = Gravity.BOTTOM or Gravity.START
            marginStart = dp(if (isLandscape) FarmerAnimator.JOYSTICK_MARGIN_LEFT_LAND_DP else FarmerAnimator.JOYSTICK_MARGIN_LEFT_PORT_DP)
            bottomMargin = dp(if (isLandscape) FarmerAnimator.JOYSTICK_MARGIN_BOTTOM_LAND_DP else FarmerAnimator.JOYSTICK_MARGIN_BOTTOM_PORT_DP)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).roundToInt()

    private fun surface(fill: Int, radiusDp: Int = 18): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(2), Color.WHITE)
    }

    private fun button(
        label: String,
        tint: Int = MintUi.MINT_PRIMARY,
        textColor: Int = if (tint == MintUi.MINT_PRIMARY) Color.WHITE else MintUi.TEXT_PRIMARY,
        click: () -> Unit
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTypeface(null, Typeface.BOLD)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        setTextColor(ColorStateList(states, intArrayOf(0xFF7D9E97.toInt(), textColor)))
        backgroundTintList = null
        val bgStates = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), surface(0xFFD9EAE5.toInt(), 18))
            addState(intArrayOf(), surface(tint, 18))
        }
        background = RippleDrawable(ColorStateList.valueOf(0x3314423A), bgStates, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(42)
        minimumHeight = dp(42)
        setPadding(dp(13), dp(8), dp(13), dp(9))
        setOnClickListener { click() }
    }

    private fun notice(msg: String) {
        hint.text = msg
        hint.visibility = View.VISIBLE
        hint.removeCallbacks(clearHint)
        hint.postDelayed(clearHint, 3800L)
    }

    fun back() {
        val p = parentPanel
        when {
            p != null -> p()
            panel != null -> closePanel()
            else -> {
                onChanged()
                onExitHome()
            }
        }
    }

    private fun closePanel() {
        panel?.let { removeView(it) }
        panel = null
        parentPanel = null
        worldCanvas.refreshHudText()
        worldCanvas.updateActionUi()
    }

    private fun sheet(title: String, badge: String? = null, parent: (() -> Unit)? = null): LinearLayout {
        closePanel()
        parentPanel = parent
        stickX = 0f
        stickY = 0f
        worldCanvas.stopAutoWalk()

        val shade = FrameLayout(context).apply {
            setBackgroundColor(0x780F2C27)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { closePanel() }
        }
        val maxW = dp(530)
        val card = object : LinearLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = minOf(MeasureSpec.getSize(widthMeasureSpec), maxW)
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            elevation = dp(12).toFloat()
            setPadding(dp(16), dp(12), dp(16), dp(16))
            background = MintUi.popupDrawable(context, 26f)
            clipToOutline = true
        }

        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(
            TextView(context).apply {
                text = title
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(MintUi.TEXT_PRIMARY)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        if (badge != null) {
            header.addView(
                MintUi.badgeView(context, badge),
                LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
            )
        }
        header.addView(
            button(if (parent == null) "✕" else "❮", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { back() }.apply {
                setPadding(0, 0, 0, 0)
            },
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        card.addView(header)
        card.addView(
            View(context).apply { setBackgroundColor(0x99FFFFFF.toInt()) },
            LinearLayout.LayoutParams(-1, dp(2)).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        )

        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
        }
        MintUi.addScrollableBody(card, rows)
        shade.addView(card, LayoutParams(-1, -2, Gravity.CENTER))
        panel = shade
        worldCanvas.updateActionUi()
        addView(shade, LayoutParams(-1, -1))
        card.alpha = 0f
        card.scaleX = 0.92f
        card.scaleY = 0.92f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(165L).start()
        return rows
    }

    // ---- 1) Mushroom Forest & Butterfly Mini-game ----
    private fun openMushroomForestSheet(feedback: String? = null) {
        val now = System.currentTimeMillis()
        val cdSec = state.forageCooldownRemainingSec(now)
        val mushQty = state.goods[AnimalProduct.FOREST_MUSHROOM] ?: 0
        val honeyQty = state.goods[AnimalProduct.WILD_HONEY] ?: 0

        val rows = sheet("🍄 Rừng Nấm Tinh Linh", "🦋 Đã bắt: ${state.totalButterfliesCaught}")
        rows.addView(
            MintUi.infoBox(
                context,
                "Kho lộc rừng hiện có:  🍄 Nấm phát sáng ×$mushQty   •   🍯 Mật ong rừng ×$honeyQty\nDùng nấu Súp kem nấm, Bánh kếp mật ong hoặc tặng Ông Cú & Bác Gấu!"
            )
        )
        if (feedback != null) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🍄",
            titleText = if (cdSec == 0L) "Hái Nấm Sáng & Mật Ong Rừng" else "Rừng đang hồi lộc (${cdSec}s)",
            subtitleText = "Nhận ngẫu nhiên 🍄 Nấm phát sáng hoặc 🍯 Mật ong rừng (+15~20 XP)",
            trailingBadge = if (cdSec == 0L) "Hái ngay" else "⏳ ${cdSec}s",
            highlighted = cdSec == 0L
        ) {
            val found = state.forageForest(System.currentTimeMillis())
            if (found != null) {
                state.tickWeatherCycle()
                onChanged()
                worldCanvas.refreshHudText()
                openMushroomForestSheet("✨ Tuyệt vời! Hái được 1 ${found.icon} ${found.title} (+${found.xpReward} XP)!")
            } else {
                openMushroomForestSheet("⏳ Khóm nấm đang mọc lại, chờ thêm ${state.forageCooldownRemainingSec(System.currentTimeMillis())}s hoặc chơi Bắt Bướm nhé!")
            }
        }

        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🦋",
            titleText = "Mini-game: Săn Bướm & Đom Đóm (12 giây)",
            subtitleText = "Chạm nhanh bắt 🦋 bướm rừng nhận Vàng, XP & thưởng thêm 🍯 Mật ong!",
            trailingBadge = "Chơi ❯",
            highlighted = true
        ) {
            closePanel()
            MiniGames.showButterflyCatchGame(
                context = context,
                farm = state,
                onRewardGold = { earned ->
                    onRewardGold(earned)
                    worldCanvas.refreshHudText()
                },
                onFinished = { summary ->
                    onChanged()
                    worldCanvas.refreshHudText()
                    notice(summary)
                }
            )
        }
    }

    // ---- 2) Pet Adoption & Cat Fashion Show Gazebo ----
    private fun openAdoptionAndStageSheet(feedback: String? = null) {
        val rows = sheet("🐾 Trạm Nhận Nuôi & Sân Khấu", "🪙 ${gold()}")
        if (feedback != null) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🏆",
            titleText = "Cuộc Thi Mèo Đẹp Làng Mèo (Cúp: ${state.fashionShowWins})",
            subtitleText = "Đưa mèo cưng lên thảm đỏ chấm điểm Trang phục, Độ sạch & Độ vui vẻ!",
            trailingBadge = "Dự thi ❯",
            highlighted = true
        ) {
            closePanel()
            val snap = catBeautyContext()
            MiniGames.showCatFashionShowDialog(
                context = context,
                farm = state,
                furColor = snap.furColor,
                hat = snap.hat,
                glasses = snap.glasses,
                neck = snap.neck,
                back = snap.back,
                dirtiness = snap.dirtiness,
                happiness = snap.happiness,
                onRewardGold = { prize ->
                    onRewardGold(prize)
                    worldCanvas.refreshHudText()
                },
                onOpenWardrobe = {
                    onChanged()
                    onOpenWardrobeFromVillage()
                },
                onFinished = { summary ->
                    onChanged()
                    worldCanvas.refreshHudText()
                    notice(summary)
                }
            )
        }

        rows.addView(MintUi.sectionLabel(context, "🐱 Nhận Nuôi Đàn Mèo Đồng Hành (${state.adoptedCompanions.size}/${CompanionCatSpec.entries.size})"))
        rows.addView(
            MintUi.infoBox(
                context,
                "Mỗi bé mèo đồng hành sẽ tự do chạy nhảy trong các phòng ở nhà, tặng Vàng khi vuốt ve và mang lại kỹ năng nội tại riêng!"
            )
        )

        CompanionCatSpec.entries.forEach { spec ->
            val adopted = spec in state.adoptedCompanions
            val displayName = state.companionCustomNames[spec] ?: spec.defaultName
            val chapterReady = (state.currentChapterIndex + 1) >= spec.unlockChapterReq || spec == CompanionCatSpec.MOCHI_CREAM

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = MintUi.cardDrawable(
                    context,
                    if (adopted) MintUi.CARD_READY else MintUi.CARD_WHITE,
                    if (adopted) MintUi.MINT_PRIMARY else Color.WHITE,
                    18f,
                    2f
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }

            val iv = ImageView(context).apply {
                setImageResource(R.drawable.cat_sits_still)
                scaleType = ImageView.ScaleType.FIT_CENTER
                colorFilter = spec.furColor.colorFilter
                background = MintUi.cardDrawable(context, 0xFFEAFBF5.toInt(), Color.WHITE, 14f, 1.5f)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            card.addView(iv, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(10) })

            val infoCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            infoCol.addView(TextView(context).apply {
                text = "$displayName  •  ${spec.personality.icon} ${spec.personality.title}"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(MintUi.TEXT_PRIMARY)
            })
            infoCol.addView(TextView(context).apply {
                text = "${spec.bio}\n✨ Kỹ năng: ${spec.personality.perkDescription}"
                textSize = 12f
                setTextColor(MintUi.TEXT_SECONDARY)
                setLineSpacing(0f, 1.15f)
            })
            card.addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))

            val actionBtnView = when {
                adopted -> button("✏️ Đặt tên", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                    showRenameCompanionDialog(spec)
                }
                !chapterReady -> button("🔒 Chương ${spec.unlockChapterReq}", MintUi.CARD_MUTED, MintUi.TEXT_SECONDARY) {}.apply {
                    isEnabled = false
                }
                else -> button("🪙 ${spec.adoptCostGold}") {
                    if (gold() >= spec.adoptCostGold && spendGold(spec.adoptCostGold)) {
                        state.adoptCompanion(spec, spec.adoptCostGold, freeByChapter = true)
                        onChanged()
                        worldCanvas.refreshHudText()
                        openAdoptionAndStageSheet("🎉 Đã đón $displayName về nhà! Về phòng khách vuốt ve bé nhé!")
                    } else {
                        openAdoptionAndStageSheet("Chưa đủ ${spec.adoptCostGold} 🪙 để đón $displayName!")
                    }
                }.apply {
                    isEnabled = gold() >= spec.adoptCostGold
                }
            }
            card.addView(actionBtnView, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
            rows.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        }
    }

    private fun showRenameCompanionDialog(spec: CompanionCatSpec) {
        val current = state.companionCustomNames[spec] ?: spec.defaultName
        val handle = MintUi.createDialog(
            context = context,
            title = "✏️ Đặt Tên Cho Mèo Cưng",
            subtitleBadge = spec.personality.icon,
            maxWidthDp = 400f
        )
        val input = EditText(context).apply {
            setText(current)
            hint = spec.defaultName
            textSize = 15f
            setTextColor(MintUi.TEXT_PRIMARY)
            filters = arrayOf(InputFilter.LengthFilter(18))
            background = MintUi.cardDrawable(context, MintUi.CARD_WHITE, MintUi.MINT_PRIMARY, 14f, 2f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        handle.body.addView(MintUi.infoBox(context, "Nhập tên gọi đáng yêu mới cho ${spec.defaultName} (tối đa 18 ký tự):"))
        handle.body.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(context, "💾 Lưu Tên Mới", MintUi.MINT_PRIMARY, Color.WHITE) {
                val clean = input.text?.toString()?.trim().orEmpty()
                if (clean.isEmpty()) {
                    state.companionCustomNames.remove(spec)
                } else {
                    state.companionCustomNames[spec] = clean
                }
                onChanged()
                handle.dismiss()
                openAdoptionAndStageSheet("✅ Đã cập nhật tên mới cho bé mèo!")
            }
        )
        handle.show()
    }

    // ---- 3) Villager Friendship & Gifting Plaza ----
    private fun openVillagersSheet(feedback: String? = null) {
        val totalHearts = VillagerNpc.entries.sumOf { state.heartsFor(it) }
        val rows = sheet("🏘️ Quảng Trường Dân Làng", "💞 $totalHearts/25 ❤️")
        rows.addView(
            MintUi.infoBox(
                context,
                "Tặng quà nông sản, đặc sản hoặc món ăn để tăng Tim Thân Thiết (tối đa 5 ❤️/người).\nMỗi ❤️ giúp đơn hàng của người đó thưởng thêm +10% Vàng & mở Quà Kỷ Vật ở mốc 3❤️ và 5❤️!"
            )
        )
        if (feedback != null) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        VillagerNpc.entries.forEach { npc ->
            val hearts = state.heartsFor(npc)
            val pts = state.pointsFor(npc)
            val maxPts = VillagerNpc.maxPointsForHeart(hearts)
            val heartBar = "❤️".repeat(hearts) + "🤍".repeat(5 - hearts)
            val progressStr = if (hearts >= 5) "Tri kỷ tối đa!" else "$pts/$maxPts điểm"
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = npc.icon,
                titleText = "${npc.displayName}  •  $heartBar",
                subtitleText = "${npc.roleTitle} ($progressStr)\nƯa thích: ${npc.favoriteCrop.icon} ${npc.favoriteCrop.title}  •  ${npc.favoriteSpecial.icon} ${npc.favoriteSpecial.title}",
                trailingBadge = if (hearts >= 5) "5❤️ Tối đa" else "Tặng quà ❯",
                highlighted = hearts >= 3
            ) {
                openVillagerDetailSheet(npc)
            }
        }
    }

    private fun openVillagerDetailSheet(npc: VillagerNpc, feedback: String? = null) {
        val hearts = state.heartsFor(npc)
        val pts = state.pointsFor(npc)
        val maxPts = VillagerNpc.maxPointsForHeart(hearts)
        val heartBar = "❤️".repeat(hearts) + "🤍".repeat(5 - hearts)

        val rows = sheet("${npc.icon} ${npc.displayName}", heartBar, parent = { openVillagersSheet() })
        rows.addView(
            MintUi.infoBox(
                context,
                "“${npc.greetingQuote}”\n• Tiến độ tim: ${if (hearts >= 5) "Đã đạt 5❤️ Tri kỷ" else "$pts / $maxPts điểm thân thiết (+${hearts * 10}% vàng đơn hàng)"}\n• ${npc.heart3RewardTitle}\n• ${npc.heart5RewardTitle}"
            )
        )
        if (feedback != null) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        if (hearts >= 5) {
            rows.addView(MintUi.sectionLabel(context, "💖 Bạn và ${npc.displayName} đã trở thành tri kỷ thân thiết nhất làng!"))
            return
        }

        fun handleGiftResult(res: VillagerGiftResult?, itemTitle: String) {
            if (res == null) return
            res.milestoneClaim?.let { claim ->
                onClaimMilestone(claim)
            }
            onChanged()
            worldCanvas.refreshHudText()
            val milestoneText = res.milestoneClaim?.let { "\n🎁 MỞ KHÓA KỶ VẬT: ${it.summaryText}!" } ?: ""
            val heartUpText = if (res.heartUp) " 🎉 Tăng lên ${res.newHearts} ❤️!" else ""
            openVillagerDetailSheet(
                npc,
                "💝 Đã tặng $itemTitle (+${res.pointsGained} điểm thân thiết)!$heartUpText$milestoneText"
            )
        }

        // Favorite & available Special Goods
        val availableGoods = AnimalProduct.entries.filter { (state.goods[it] ?: 0) > 0 }
        if (availableGoods.isNotEmpty()) {
            rows.addView(MintUi.sectionLabel(context, "🥚🍄🦀 Tặng Đặc Sản Chăn Nuôi • Rừng • Biển:"))
            availableGoods.forEach { g ->
                val isFav = g == npc.favoriteSpecial
                val qty = state.goods[g] ?: 0
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = g.icon,
                    titleText = "${g.title} (Kho: ×$qty)",
                    subtitleText = if (isFav) "🌟 Món cực kỳ yêu thích! (+28 điểm ❤️)" else "Quà đặc sản quý (+15 điểm ❤️)",
                    trailingBadge = "Tặng 1",
                    highlighted = isFav
                ) {
                    handleGiftResult(StoryProgression.giveSpecialGift(state, npc, g), g.title)
                }
            }
        }

        // Cooked Meals
        val availableMeals = FarmMeal.entries.filter { (state.meals[it] ?: 0) > 0 }
        if (availableMeals.isNotEmpty()) {
            rows.addView(MintUi.sectionLabel(context, "🍲 Tặng Món Ngon Bếp Nhà (+22 điểm ❤️):"))
            availableMeals.forEach { m ->
                val qty = state.meals[m] ?: 0
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = m.icon,
                    titleText = "${m.title} (Kho: ×$qty)",
                    subtitleText = "Món ăn ấm nóng tự tay chế biến (+22 điểm ❤️)",
                    trailingBadge = "Tặng 1",
                    highlighted = true
                ) {
                    handleGiftResult(StoryProgression.giveMealGift(state, npc, m), m.title)
                }
            }
        }

        // Harvested Crops
        val availableCrops = FarmCrop.entries.filter { (state.produce[it] ?: 0) > 0 }
        rows.addView(MintUi.sectionLabel(context, "🌾 Tặng Nông Sản Vườn Nhà:"))
        if (availableCrops.isEmpty() && availableGoods.isEmpty() && availableMeals.isEmpty()) {
            rows.addView(MintUi.infoBox(context, "Túi nông sản & quà tặng đang trống! Hãy ghé Nông trại thu hoạch hoặc vào Rừng Nấm hái lộc nhé."))
        } else {
            availableCrops.forEach { c ->
                val isFav = c == npc.favoriteCrop
                val qty = state.produce[c] ?: 0
                MintUi.addActionRowCard(
                    context = context,
                    parent = rows,
                    iconText = c.icon,
                    titleText = "${c.title} (Kho: ×$qty)",
                    subtitleText = if (isFav) "🌟 Nông sản yêu thích! (+18 điểm ❤️)" else "Nông sản tươi sạch (+9 điểm ❤️)",
                    trailingBadge = "Tặng 1",
                    highlighted = isFav
                ) {
                    handleGiftResult(StoryProgression.giveCropGift(state, npc, c), c.title)
                }
            }
        }
    }

    // ---- 4) Blacksmith Tool Upgrades ----
    private fun openBlacksmithSheet(feedback: String? = null) {
        val rows = sheet("⚒️ Tiệm Rèn Nông Cụ Làng Mèo", "🪙 ${gold()}")
        rows.addView(
            MintUi.infoBox(
                context,
                "Nâng cấp Bình tưới, Cần câu và Đất màu lên Cấp 2 (Bạc) & Cấp 3 (Vàng) để làm nông, câu kho báu nhanh gấp bội!"
            )
        )
        if (feedback != null) {
            rows.addView(MintUi.sectionLabel(context, feedback))
        }

        FarmToolType.entries.forEach { tool ->
            val lvl = state.toolLevel(tool)
            val cost = state.toolUpgradeCost(tool)
            val currentDesc = tool.levelDescriptions[(lvl - 1).coerceIn(0, 2)]
            val nextDesc = if (lvl < 3) "\n⬆️ Cấp tiếp: ${tool.levelDescriptions[lvl]}" else "\n👑 Đã đạt cấp độ Hoàng Kim tối đa!"

            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = tool.icon,
                titleText = "${tool.title} (Hiện tại: Lv.$lvl/3)",
                subtitleText = "$currentDesc$nextDesc",
                trailingBadge = if (cost == null) "✅ Tối đa" else "🪙 $cost",
                highlighted = cost != null && gold() >= cost
            ) {
                if (cost == null) {
                    openBlacksmithSheet("👑 ${tool.title} đã đạt cấp tối đa!")
                } else if (gold() >= cost && spendGold(cost)) {
                    state.upgradeTool(tool, cost)
                    onChanged()
                    worldCanvas.refreshHudText()
                    openBlacksmithSheet("⚒️ Nâng cấp thành công ${tool.title} lên Cấp ${state.toolLevel(tool)} (+25 XP)!")
                } else {
                    openBlacksmithSheet("Chưa đủ $cost 🪙 để rèn nâng cấp ${tool.title}!")
                }
            }
        }
    }

    // ---- 5) Sunny Coast Ocean Beach ----
    private fun openOceanBeachSheet() {
        val crabQty = state.goods[AnimalProduct.SEA_CRAB] ?: 0
        val pearlQty = state.goods[AnimalProduct.SEA_PEARL] ?: 0
        val rows = sheet("🏖️ Cầu Tàu Bờ Biển Xanh", "🎣 Cần câu Lv.${state.fishingRodLevel}")
        rows.addView(
            MintUi.infoBox(
                context,
                "Chiến lợi phẩm đại dương hiện có:  🦀 Cua hoàng đế ×$crabQty   •   🦪 Ngọc trai biển ×$pearlQty\nCanh phao câu trúng tâm Vàng để nhân đôi Cua biển hoặc săn Ngọc trai quý hiếm!"
            )
        )
        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🎣",
            titleText = "Thả Câu Kho Báu Đại Dương",
            subtitleText = "Canh thanh lực bắt 🦀 Cua hoàng đế & 🦪 Ngọc trai biển (+24~38 XP)",
            trailingBadge = "Thả câu ❯",
            highlighted = true
        ) {
            closePanel()
            MiniGames.showFishingTimingGame(
                context = context,
                farm = state,
                spot = MiniGames.FishingSpot.OCEAN_BEACH,
                onRewardGold = { bonus ->
                    onRewardGold(bonus)
                    worldCanvas.refreshHudText()
                },
                onFinished = { summary ->
                    onChanged()
                    worldCanvas.refreshHudText()
                    notice(summary)
                }
            )
        }
    }

    // ---- Interactive World Map Canvas ----
    private inner class WorldView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val mapArt = BitmapFactory.decodeResource(resources, R.drawable.village_world_map)
        private val farmerIdle = BitmapFactory.decodeResource(
            resources,
            avatarRes,
            BitmapFactory.Options().apply { inSampleSize = 4 }
        )
        private val motion = FarmerAnimator(resources, avatarRes, farmerIdle)

        var statusHudView: TextView? = null
        var playerU = 0.52f
        var playerV = 0.66f
        var targetU = playerU
        var targetV = playerV
        var facingRight = false
        private var lastTick = 0L
        private var skippedLandmark: Landmark? = null
        private var lastActionLabel = ""

        fun refreshHudText() {
            val hearts = VillagerNpc.entries.sumOf { state.heartsFor(it) }
            statusHudView?.text = "🗺️ Làng Mèo  •  ⭐ Lv.${state.level}  •  🪙 ${gold()}  •  💞 $hearts❤️"
        }

        fun stopAutoWalk() {
            targetU = playerU
            targetV = playerV
        }

        private fun clampWalkable(u: Float, v: Float): Pair<Float, Float> {
            val cu = u.coerceIn(0.08f, 0.91f)
            val minV = when {
                cu < 0.30f -> 0.40f // Forest canopy top
                cu > 0.74f -> 0.46f // Ocean shoreline top
                else -> 0.32f       // North road to farm
            }
            val maxV = if (cu > 0.78f) 0.78f else 0.86f
            return cu to v.coerceIn(minV, maxV)
        }

        private fun distancePx(u: Float, v: Float): Float =
            hypot((u - playerU) * width, (v - playerV) * height)

        private fun nearbyLandmark(): Landmark? {
            if (width <= 0 || height <= 0) return null
            val triggerPx = min(width, height) * 0.11f
            return Landmark.entries
                .filter { distancePx(it.u, it.v) <= triggerPx }
                .minByOrNull { distancePx(it.u, it.v) }
        }

        fun skipNearby() {
            skippedLandmark = nearbyLandmark()
            updateActionUi()
        }

        fun interactNearby() {
            if (panel != null) return
            val lm = nearbyLandmark() ?: return
            stopAutoWalk()
            when (lm) {
                Landmark.FOREST -> openMushroomForestSheet()
                Landmark.ADOPTION_STAGE -> openAdoptionAndStageSheet()
                Landmark.VILLAGERS -> openVillagersSheet()
                Landmark.BLACKSMITH -> openBlacksmithSheet()
                Landmark.OCEAN_PIER -> openOceanBeachSheet()
                Landmark.FARM_GATE -> {
                    onChanged()
                    onGoFarm()
                }
            }
        }

        fun updateActionUi() {
            val near = nearbyLandmark()
            if (near != skippedLandmark) skippedLandmark = null
            val visible = panel == null && near != null && near != skippedLandmark
            val newSkipVis = if (visible) View.VISIBLE else View.GONE
            if (skipBtn.visibility != newSkipVis) skipBtn.visibility = newSkipVis

            val label = if (visible && near != null) near.actionLabel else ""
            if (lastActionLabel != label || (actionBtn.visibility == View.VISIBLE) != visible) {
                actionBtn.text = label
                actionBtn.visibility = if (visible) View.VISIBLE else View.GONE
                lastActionLabel = label
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (panel != null) return false
            if (event.actionMasked == MotionEvent.ACTION_UP && width > 0 && height > 0) {
                performClick()
                val u = event.x / width
                val v = event.y / height
                val hitLandmark = Landmark.entries.firstOrNull {
                    hypot((u - it.u) * width, (v - it.v) * height) <= min(width, height) * 0.085f
                }
                if (hitLandmark != null) {
                    skippedLandmark = null
                    if (distancePx(hitLandmark.u, hitLandmark.v) <= min(width, height) * 0.11f) {
                        interactNearby()
                    } else {
                        targetU = hitLandmark.u
                        targetV = hitLandmark.v
                        notice("Đang đi tới ${hitLandmark.actionLabel}...")
                        invalidate()
                    }
                    return true
                }
                val (cu, cv) = clampWalkable(u, v)
                targetU = cu
                targetV = cv
                invalidate()
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = SystemClock.uptimeMillis()
            val dt = if (lastTick == 0L) 0f else ((now - lastTick).coerceIn(0L, 50L) / 1000f)
            lastTick = now

            val unit = min(width, height).toFloat()
            val stepPx = dt * FarmerAnimator.UNIFIED_SCREEN_SPEED * unit
            val steering = panel == null && (stickX != 0f || stickY != 0f)
            val prevU = playerU
            val prevV = playerV

            if (steering) {
                val (nu, nv) = clampWalkable(playerU + stickX * stepPx / width, playerV + stickY * stepPx / height)
                if (abs(nu - playerU) > 0.0001f) facingRight = nu > playerU
                playerU = nu
                playerV = nv
                targetU = playerU
                targetV = playerV
            } else {
                val dist = distancePx(targetU, targetV)
                if (dist > 2f) {
                    val ratio = min(1f, stepPx / dist)
                    val (nu, nv) = clampWalkable(
                        playerU + (targetU - playerU) * ratio,
                        playerV + (targetV - playerV) * ratio
                    )
                    if (abs(nu - playerU) > 0.0001f) facingRight = nu > playerU
                    playerU = nu
                    playerV = nv
                }
            }

            // 1. World Map Illustration
            paint.color = Color.WHITE
            canvas.drawBitmap(mapArt, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)

            // 2. Ambient Forest Fireflies & Ocean Sparkles
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = unit * 0.032f
            val wave = sin(now / 520.0).toFloat()
            canvas.drawText("✨", width * 0.14f, height * (0.38f + wave * 0.012f), paint)
            canvas.drawText("🦋", width * (0.21f + wave * 0.01f), height * 0.56f, paint)
            canvas.drawText("🐚", width * 0.80f, height * 0.74f, paint)
            canvas.drawText("🌊", width * 0.90f, height * (0.54f - wave * 0.008f), paint)

            // 3. Interactive Landmark Rings
            val ringR = unit * 0.038f
            for (lm in Landmark.entries) {
                val cx = lm.u * width
                val cy = lm.v * height
                val pulse = 1f + sin(now / 360.0 + lm.ordinal).toFloat() * 0.05f
                paint.style = Paint.Style.FILL
                paint.color = lm.ringColor
                canvas.drawCircle(cx, cy, ringR * pulse, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = ringR * 0.12f
                paint.color = Color.WHITE
                canvas.drawCircle(cx, cy, ringR * pulse, paint)

                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.textSize = ringR * 1.12f
                canvas.drawText(lm.icon, cx, cy - (paint.ascent() + paint.descent()) / 2f, paint)
            }

            // 4. Villager Icons gathered around the Cat-Paw Fountain
            paint.textSize = unit * 0.042f
            canvas.drawText("🐻", width * 0.485f, height * 0.56f, paint)
            canvas.drawText("🐰", width * 0.555f, height * 0.56f, paint)
            canvas.drawText("🐱", width * 0.520f, height * 0.52f, paint)

            // 5. Player Character with Unified Walk Cycle
            val px = playerU * width
            val py = playerV * height
            paint.style = Paint.Style.FILL
            paint.color = 0x47704430
            canvas.drawOval(
                px - unit * 0.045f, py - unit * 0.013f,
                px + unit * 0.045f, py + unit * 0.012f,
                paint
            )
            val charH = unit * 0.175f
            val movedPx = hypot((playerU - prevU) * width, (playerV - prevV) * height)
            motion.advance(movedPx / charH)
            motion.draw(canvas, px, py, charH, facingRight)

            updateActionUi()
            val moving = steering || distancePx(targetU, targetV) > 2f
            postInvalidateDelayed(if (moving) 16L else 120L)
        }
    }
}
