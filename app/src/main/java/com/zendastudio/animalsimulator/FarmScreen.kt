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
import kotlin.math.*

class FarmScreen(
    context: Context,
    private val avatarRes: Int,
    private val state: FarmState,
    private val gold: () -> Int,
    private val spendGold: (Int) -> Boolean,
    private val placedItemsProvider: () -> List<PlacedItem>,
    private val onPlant: (Int, FarmCrop) -> Boolean,
    private val onRewardGold: (Int) -> Unit,
    private val onClaimChapterReward: (ChapterRewardClaim) -> Unit,
    private val onOpenVillage: () -> Unit,
    private val onChanged: () -> Unit,
    private val onExit: () -> Unit
) : FrameLayout(context) {

    private lateinit var scene: Field
    private lateinit var hint: TextView
    private lateinit var action: Button
    private lateinit var skipCheckpoint: Button

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private var panel: View? = null
    private var parentPanel: (() -> Unit)? = null
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f

    init {
        state.ensureOrdersFilled()
        scene = Field(context)
        addView(scene)
        hint = TextView(context).apply {
            setTextColor(MintUi.TEXT_PRIMARY)
            background = MintUi.cardDrawable(context, 0xF2ECFCF8.toInt(), Color.WHITE, 18f, 2f)
            gravity = Gravity.CENTER
            setPadding(MintUi.dp(context, 16f), MintUi.dp(context, 6f), MintUi.dp(context, 16f), MintUi.dp(context, 6f))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            visibility = View.GONE
        }
        addView(hint, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (context.resources.displayMetrics.density * 4).toInt()
        })
        stick.contentDescription = "Điều khiển nhân vật 360 độ"
        stick.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                stickX = if (panel == null) dx else 0f
                stickY = if (panel == null) dy else 0f
                scene.stopMovement()
                scene.invalidate()
            }
        }
        addView(stick)
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        action = button("") { scene.interact() }
        actions.addView(action, LinearLayout.LayoutParams(-2, -2, 1f))
        skipCheckpoint = button("Bỏ qua", MintUi.MINT_SECONDARY) { scene.skipCheckpoint() }
        actions.addView(skipCheckpoint, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        addView(actions, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(74)
            marginStart = dp(12)
            marginEnd = dp(12)
        })
        notice("Chạm luống đất, Giếng 🪣, Ao cá 🎣, Chuồng nuôi 🐔 hoặc sang Làng Mèo 🗺️!")
        scene.updateAction()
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

    private fun notice(message: String) {
        hint.text = message
        hint.visibility = View.VISIBLE
        hint.removeCallbacks(clearHint)
        hint.postDelayed(clearHint, 3800)
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

    private fun surface(fill: Int, radiusDp: Int = 20, strokeColor: Int = Color.WHITE) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(2), strokeColor)
    }

    private fun button(
        label: String,
        tint: Int = MintUi.MINT_PRIMARY,
        textColor: Int = if (tint == MintUi.MINT_PRIMARY) Color.WHITE else MintUi.TEXT_PRIMARY,
        click: () -> Unit
    ) = Button(context).apply {
        text = label
        isAllCaps = false
        setTypeface(null, Typeface.BOLD)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        setTextColor(ColorStateList(states, intArrayOf(0xff7d9e97.toInt(), textColor)))
        backgroundTintList = null
        val colors = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), surface(0xffd9eae5.toInt(), 18))
            addState(intArrayOf(), surface(tint, 18))
        }
        background = RippleDrawable(ColorStateList.valueOf(0x3314423a), colors, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(42)
        minimumHeight = dp(42)
        setPadding(dp(12), dp(8), dp(12), dp(9))
        setOnClickListener { click() }
    }

    private fun line(value: String, sizeSp: Float = 14.5f, bold: Boolean = false, secondary: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = sizeSp
            if (bold) setTypeface(null, Typeface.BOLD)
            setTextColor(if (secondary) MintUi.TEXT_SECONDARY else MintUi.TEXT_PRIMARY)
            setLineSpacing(0f, 1.18f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

    fun back() {
        val parent = parentPanel
        when {
            parent != null -> parent()
            panel != null -> closePanel()
            else -> onExit()
        }
    }

    private fun closePanel() {
        panel?.let { removeView(it) }
        panel = null
        parentPanel = null
        scene.updateAction()
    }

    private fun sheet(title: String, wide: Boolean = false, parent: (() -> Unit)? = null): LinearLayout {
        closePanel()
        parentPanel = parent
        stickX = 0f
        stickY = 0f
        scene.stopMovement()
        hint.removeCallbacks(clearHint)
        hint.visibility = View.GONE
        val shade = FrameLayout(context).apply {
            setBackgroundColor(0x780F2C27)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { closePanel() }
        }
        val maxW = if (wide) dp(530) else dp(450)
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
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(
            line(title, 18.5f, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        heading.addView(
            button(if (parent == null) "✕" else "❮", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { back() }.apply {
                contentDescription = if (parent == null) "Đóng" else "Quay lại"
                setPadding(0, 0, 0, 0)
            },
            LinearLayout.LayoutParams(dp(42), dp(42))
        )
        card.addView(heading)
        card.addView(View(context).apply { setBackgroundColor(0x99FFFFFF.toInt()) }, LinearLayout.LayoutParams(-1, dp(2)).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })
        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(10))
        }
        MintUi.addScrollableBody(card, rows)
        shade.addView(card, LayoutParams(-1, -2, Gravity.CENTER))
        panel = shade
        scene.updateAction()
        addView(shade, LayoutParams(-1, -1))
        card.alpha = 0f
        card.scaleX = 0.91f
        card.scaleY = 0.91f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170L).start()
        return rows
    }

    private data class Tile(val icon: String, val name: String, val detail: String, val tint: Int = MintUi.CARD_WHITE, val open: () -> Unit)

    private fun grid(rows: LinearLayout, tiles: List<Tile>) {
        val gap = dp(4)
        tiles.chunked(3).forEach { group ->
            val row = LinearLayout(context).apply { isBaselineAligned = false }
            group.forEach { tile ->
                val cell = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    background = RippleDrawable(ColorStateList.valueOf(0x3314423A), surface(tile.tint, 18), null)
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                    isFocusable = true
                    setOnClickListener { tile.open() }
                }
                cell.addView(TextView(context).apply {
                    text = tile.icon
                    textSize = 22f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(-1, dp(30)))
                cell.addView(TextView(context).apply {
                    text = tile.name
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_PRIMARY)
                    gravity = Gravity.CENTER
                    setLines(2)
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, -2))
                cell.addView(TextView(context).apply {
                    text = tile.detail
                    textSize = 12f
                    setTextColor(MintUi.TEXT_SECONDARY)
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(-1, -2))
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

    private fun seeds(index: Int? = null) {
        val rows = sheet(if (index == null) "🌱 Hạt Giống (Cấp ${state.level})" else "🌱 Chọn Hạt Để Gieo")
        rows.addView(MintUi.infoBox(context, "Lên cấp Gắn kết để mở thêm các giống cây quý như Cà chua, Khoai lang, Dâu tây và Bạc hà hoàng gia!"))
        grid(rows, FarmCrop.entries.map { crop ->
            val unlocked = crop.minLevel <= state.level
            val price = if (unlocked) "🪙 ${crop.seedPrice}" else "🔒 Lv.${crop.minLevel}"
            Tile(crop.icon, crop.title, price, if (unlocked) MintUi.CARD_WHITE else MintUi.CARD_MUTED) {
                val detail = sheet("${crop.icon} ${crop.title}") { seeds(index) }
                val seasonBonus = if (crop.bestSeason == state.currentSeason) "\n🌟 Đang đúng vụ ${crop.bestSeason.icon} ${crop.bestSeason.title} (+4 XP thưởng thêm)!" else "\n🗓️ Mùa hợp nhất: ${crop.bestSeason.icon} ${crop.bestSeason.title}"
                detail.addView(MintUi.infoBox(context, "Giá hạt giống: ${crop.seedPrice} 🪙\nThời gian lớn: ${crop.growSeconds} giây  •  Sản lượng: ${state.currentHarvestYield()} cây/luống  •  +${crop.xpReward} XP$seasonBonus"))
                if (!unlocked) {
                    detail.addView(line("🔒 Cần đạt Cấp độ Gắn kết Lv.${crop.minLevel} (Hiện tại: Lv.${state.level})", bold = true))
                } else {
                    detail.addView(button(if (index == null) "🌱 Chọn hạt giống này" else "🌱 Gieo hạt ngay") {
                        closePanel()
                        if (index == null) {
                            scene.queuedSeed = crop
                            notice("Đã chọn ${crop.title}. Đến luống đất đã cuốc để gieo!")
                        } else {
                            notice(if (onPlant(index, crop)) "Đã gieo ${crop.title}! Nhớ tưới nước 💧 để nhanh lớn." else "Không đủ vàng để mua hạt.")
                            scene.updateAction()
                        }
                    }.apply {
                        isEnabled = gold() >= crop.seedPrice
                        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                    })
                }
            }
        })
    }

    private fun inventory() {
        val rows = sheet("🎒 Kho Nông Trại", wide = true)
        rows.addView(
            MintUi.infoBox(
                context,
                "⭐ Cấp ${state.level} (${state.xp}/${state.xpForNextLevel()} XP)   •   🪣 Nước: ${state.waterCharges}/${state.maxWaterCapacity()}   •   🪙 ${gold()}\n${state.currentSeason.icon} ${state.currentSeason.title}  •  ${state.currentWeather.icon} ${state.currentWeather.title}: ${state.currentWeather.effectSummary}"
            )
        )
        val cropTiles = FarmCrop.entries.map { crop ->
            val qty = state.produce[crop] ?: 0
            Tile(crop.icon, crop.title, "×$qty") {
                sheet("${crop.icon} ${crop.title}", parent = ::inventory)
                    .addView(MintUi.infoBox(context, "Đang có trong kho: $qty\nĐã thu hoạch tổng cộng: ${state.harvestedByCrop[crop] ?: 0}\nMùa vụ tốt nhất: ${crop.bestSeason.icon} ${crop.bestSeason.title}"))
            }
        }
        val goodTiles = AnimalProduct.entries.map { g ->
            val qty = state.goods[g] ?: 0
            Tile(g.icon, g.title, "×$qty", 0xFFFFF8E1.toInt()) {
                sheet("${g.icon} ${g.title}", parent = ::inventory)
                    .addView(MintUi.infoBox(context, "Đang có trong kho: $qty\nNguồn thu: ${g.sourceHint}"))
            }
        }
        val fishTiles = PondFish.entries.map { f ->
            val qty = state.fish[f] ?: 0
            Tile(f.icon, f.title, "×$qty", 0xFFE3F7F3.toInt()) {
                sheet("${f.icon} ${f.title}", parent = ::inventory)
                    .addView(MintUi.infoBox(context, "Đang có trong kho: $qty\nCâu tại Cầu gỗ Ao Cá (Mở từ Lv.${f.minLevel})"))
            }
        }
        val mealTiles = FarmMeal.entries.map { meal ->
            val qty = state.meals[meal] ?: 0
            Tile(meal.icon, meal.title, "×$qty", MintUi.HONEY_BG) {
                recipe(meal, parent = ::inventory)
            }
        }
        rows.addView(line("🌾 Nông sản thu hoạch:", 14f, bold = true))
        grid(rows, cropTiles)
        rows.addView(line("🥚🥛🍄🦀 Đặc sản Chăn nuôi • Rừng • Biển:", 14f, bold = true))
        grid(rows, goodTiles)
        rows.addView(line("🐟 Thủy sản câu ở Ao Cá:", 14f, bold = true))
        grid(rows, fishTiles)
        rows.addView(line("🍲 Món ăn đã chế biến:", 14f, bold = true))
        grid(rows, mealTiles)
    }

    private fun kitchen() {
        val rows = sheet("🍲 Nhà Bếp Nông Trại", wide = true)
        rows.addView(MintUi.infoBox(context, "Kết hợp nông sản & cá tươi để nấu bữa ngon cho mèo cưng hoặc giao Đơn hàng Làng Mèo!"))
        grid(rows, FarmMeal.entries.map { meal ->
            val unlocked = meal.minLevel <= state.level
            val ready = state.canCook(meal)
            val label = if (!unlocked) "🔒 Lv.${meal.minLevel}" else "Kho: ×${state.meals[meal] ?: 0}"
            val tint = when {
                !unlocked -> MintUi.CARD_MUTED
                ready -> MintUi.CARD_READY
                else -> MintUi.CARD_WHITE
            }
            Tile(meal.icon, meal.title, label, tint) { recipe(meal) }
        })
    }

    private fun recipe(meal: FarmMeal, feedback: String? = null, parent: () -> Unit = ::kitchen) {
        val rows = sheet("${meal.icon} ${meal.title}", parent = parent)
        val reqParts = mutableListOf<String>()
        meal.ingredients.forEach { (crop, count) ->
            reqParts.add("${crop.icon} ${crop.title}: ${state.produce[crop] ?: 0}/$count")
        }
        meal.fishIngredients.forEach { (f, count) ->
            reqParts.add("${f.icon} ${f.title}: ${state.fish[f] ?: 0}/$count")
        }
        meal.specialIngredients.forEach { (s, count) ->
            reqParts.add("${s.icon} ${s.title}: ${state.goods[s] ?: 0}/$count")
        }
        rows.addView(
            MintUi.infoBox(
                context,
                "Nguyên liệu cần:  ${reqParts.joinToString("   •   ")}\nDinh dưỡng: -${meal.nutrition} đói  •  +${meal.energy} năng lượng  •  +${meal.happiness} vui vẻ"
            )
        )
        if (meal.minLevel > state.level) {
            rows.addView(line("🔒 Mở khóa công thức này khi đạt Cấp độ Gắn kết Lv.${meal.minLevel}.", 13.5f, bold = true))
        }
        rows.addView(line(feedback ?: "Đang có trong kho: ${state.meals[meal] ?: 0} phần", 14f, bold = feedback != null))
        rows.addView(button("🍳 Nấu 1 phần ngay") {
            if (state.cook(meal)) {
                onChanged()
                recipe(meal, "✅ Đã nấu xong 1 ${meal.title}! Về nhà chạm vào bát để cho mèo ăn nhé.", parent)
            }
        }.apply {
            isEnabled = state.canCook(meal)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        })
    }

    private fun openOrdersBoard(feedback: String? = null) {
        state.ensureOrdersFilled()
        val rows = sheet("📋 Bảng Đơn Hàng Làng Mèo", wide = true)
        rows.addView(MintUi.infoBox(context, "Đã giao: ${state.ordersCompleted} đơn   •   🪙 ${gold()} vàng   •   ⭐ Cấp ${state.level} (${state.xp}/${state.xpForNextLevel()} XP)"))
        if (feedback != null) {
            rows.addView(line(feedback, 13.5f, bold = true))
        }
        state.activeOrders.forEachIndexed { idx, order ->
            val ready = order.canFulfill(state)
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = MintUi.cardDrawable(
                    context,
                    if (ready) MintUi.CARD_READY else MintUi.CARD_WHITE,
                    if (ready) MintUi.MINT_PRIMARY else Color.WHITE,
                    18f,
                    2f
                )
            }
            box.addView(line("${order.npcIcon} ${order.npcName}   •   Thưởng: +${order.rewardGold} 🪙  +${order.rewardXp} XP", 14.5f, bold = true))
            box.addView(line("“${order.note}”", 12.5f, secondary = true))
            box.addView(line("Cần: ${order.summaryRequirements(state)}", 13.5f, bold = true))
            val btnRow = LinearLayout(context).apply { gravity = Gravity.END }
            btnRow.addView(button("🔄 Đổi đơn", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                StoryProgression.refreshOrder(state, idx)
                onChanged()
                openOrdersBoard("Đã đổi sang đơn hàng mới #${idx + 1}.")
            })
            btnRow.addView(Space(context), LinearLayout.LayoutParams(dp(8), 1))
            btnRow.addView(button("🚚 Giao hàng") {
                val res = StoryProgression.deliverOrder(state, idx)
                if (res != null) {
                    onRewardGold(res.goldEarned)
                    onChanged()
                    val lvlMsg = if (res.levelsGained > 0) " 🎉 Lên Cấp ${state.level}!" else ""
                    openOrdersBoard("✅ Đã giao cho ${res.order.npcName}: +${res.goldEarned} 🪙, +${res.xpEarned} XP!$lvlMsg")
                }
            }.apply { isEnabled = ready })
            box.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            rows.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        }
    }

    private fun openStoryJournal(feedback: String? = null) {
        val rows = sheet("📖 Nhật Ký Làng Mèo • Cấp ${state.level}", wide = true)
        if (feedback != null) {
            rows.addView(line(feedback, 14f, bold = true))
        }
        val placed = placedItemsProvider()
        val chapter = StoryProgression.currentChapter(state)
        if (chapter != null) {
            rows.addView(line("${chapter.icon} ${chapter.title}", 16.5f, bold = true))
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
                MintUi.infoBox(context, "🎁 Phần thưởng chương: ${chapter.rewardLabel}").apply {
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_GOLD)
                    background = MintUi.cardDrawable(context, MintUi.HONEY_BG, Color.WHITE, 16f, 1.8f)
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
                }
            )
            val claimable = goals.all { it.completed }
            rows.addView(button(if (claimable) "🎉 Nhận Thưởng Chương ${chapter.number}!" else "Đang thực hiện nhiệm vụ...") {
                val claimed = StoryProgression.claimCurrentChapter(state, placed)
                if (claimed != null) {
                    onClaimChapterReward(claimed)
                    openStoryJournal("🎊 Chúc mừng hoàn thành ${claimed.chapterTitle}! Nhận ${claimed.summaryText}")
                }
            }.apply {
                isEnabled = claimable
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        } else {
            val target = StoryProgression.nextPrestigeTarget(state)
            val canClaim = StoryProgression.canClaimPrestigeChest(state)
            rows.addView(line("👑 Danh hiệu: Chủ Trang Trại Huyền Thoại!", 16f, bold = true))
            rows.addView(MintUi.infoBox(context, "Bạn đã hoàn thành trọn vẹn 10 Chương Cốt Truyện! Giao đủ mỗi 5 Đơn hàng Làng Mèo để mở Rương Mùa Vụ."))
            MintUi.addActionRowCard(
                context = context,
                parent = rows,
                iconText = "🎁",
                titleText = "Tiến độ Rương Mùa Vụ tiếp theo",
                trailingBadge = "${state.ordersCompleted}/$target đơn",
                highlighted = canClaim
            )
            rows.addView(button("🎁 Mở Rương Mùa Vụ (+420 🪙 +140 XP)") {
                val claimed = StoryProgression.claimPrestigeChest(state)
                if (claimed != null) {
                    onClaimChapterReward(claimed)
                    openStoryJournal("🎉 Đã nhận Rương Mùa Vụ: ${claimed.summaryText}!")
                }
            }.apply {
                isEnabled = canClaim
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        }
    }

    private fun openRanchBarnSheet(feedback: String? = null) {
        val now = System.currentTimeMillis()
        val rows = sheet("🐔🐄 Chuồng Chăn Nuôi Trang Trại", wide = true)
        rows.addView(
            MintUi.infoBox(
                context,
                "Kho hiện có:  🥚 Trứng gà tươi ×${state.goods[AnimalProduct.EGG] ?: 0}   •   🥛 Sữa bò non ×${state.goods[AnimalProduct.MILK] ?: 0}\nDùng nấu Bánh flan, Bánh kếp, Súp kem nấm hoặc tặng Cô Thỏ & Bé Sóc!"
            )
        )
        if (feedback != null) {
            rows.addView(line(feedback, 14f, bold = true))
        }

        // 1. Chicken Coop Card
        val chickRem = state.chickenRemainingSeconds(now)
        val chickFeedOk = listOf(FarmCrop.OATS, FarmCrop.CORN, FarmCrop.CARROT).any { (state.produce[it] ?: 0) > 0 }
        val chickSubtitle = when {
            !state.chickenUnlocked -> "Nuôi gà mơ đẻ 2 🥚 Trứng gà tươi mỗi ${FarmState.CHICKEN_PRODUCE_SEC}s (Mở miễn phí ở Chương 6 hoặc mua ngay)"
            chickRem == 0L -> "🎉 Đàn gà đã đẻ xong 2 🥚 Trứng gà tươi ấm nóng!"
            chickRem > 0L -> "⏳ Đàn gà đang ấp trứng, còn ${chickRem}s..."
            else -> "Cho ăn 1 Yến mạch 🌾, Bắp 🌽 hoặc Cà rốt 🥕 để gà đẻ 2 🥚 Trứng (${FarmState.CHICKEN_PRODUCE_SEC}s)"
        }
        val chickBadge = when {
            !state.chickenUnlocked -> "🪙 ${FarmState.CHICKEN_UNLOCK_COST}"
            chickRem == 0L -> "Nhặt 2 🥚"
            chickRem > 0L -> "⏳ ${chickRem}s"
            chickFeedOk -> "Cho ăn"
            else -> "Thiếu thóc"
        }
        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🐔",
            titleText = "Chuồng Gà Mơ",
            subtitleText = chickSubtitle,
            trailingBadge = chickBadge,
            highlighted = (!state.chickenUnlocked && gold() >= FarmState.CHICKEN_UNLOCK_COST) || chickRem == 0L || (state.chickenUnlocked && chickRem < 0L && chickFeedOk)
        ) {
            val curNow = System.currentTimeMillis()
            when {
                !state.chickenUnlocked -> {
                    if (gold() >= FarmState.CHICKEN_UNLOCK_COST && spendGold(FarmState.CHICKEN_UNLOCK_COST)) {
                        state.unlockChickenCoop(FarmState.CHICKEN_UNLOCK_COST)
                        onChanged()
                        openRanchBarnSheet("🎉 Đã xây xong Chuồng Gà Mơ! Hãy cho gà ăn để lấy trứng nhé.")
                    } else {
                        openRanchBarnSheet("Chưa đủ ${FarmState.CHICKEN_UNLOCK_COST} 🪙 để mở Chuồng Gà!")
                    }
                }
                state.chickenRemainingSeconds(curNow) == 0L -> {
                    val got = state.collectEggs(curNow)
                    onChanged()
                    openRanchBarnSheet("✅ Đã thu hoạch $got 🥚 Trứng gà tươi (+${got * AnimalProduct.EGG.xpReward} XP)!")
                }
                state.chickenRemainingSeconds(curNow) < 0L -> {
                    if (state.feedChicken(curNow)) {
                        onChanged()
                        openRanchBarnSheet("🌾 Đã cho đàn gà ăn no! Chờ ${FarmState.CHICKEN_PRODUCE_SEC}s để nhặt trứng.")
                    } else {
                        openRanchBarnSheet("Cần ít nhất 1 Yến mạch, Bắp hoặc Cà rốt trong kho để cho gà ăn!")
                    }
                }
                else -> openRanchBarnSheet("⏳ Gà đang đẻ trứng, còn ${state.chickenRemainingSeconds(curNow)}s nữa!")
            }
        }

        // 2. Cow Pasture Card
        val cowRem = state.cowRemainingSeconds(now)
        val cowFeedOk = listOf(FarmCrop.CAT_GRASS, FarmCrop.CARROT, FarmCrop.CORN).any { (state.produce[it] ?: 0) > 0 }
        val cowSubtitle = when {
            !state.cowUnlocked -> "Nuôi bò sữa thu 2 🥛 Sữa bò non mỗi ${FarmState.COW_PRODUCE_SEC}s để làm bánh & súp kem"
            cowRem == 0L -> "🎉 Đã có 2 bình 🥛 Sữa bò non thơm béo sẵn sàng!"
            cowRem > 0L -> "⏳ Bò sữa đang nhai cỏ non, còn ${cowRem}s..."
            else -> "Cho ăn 1 Cỏ mèo 🌿, Cà rốt 🥕 hoặc Bắp 🌽 để vắt 2 🥛 Sữa (${FarmState.COW_PRODUCE_SEC}s)"
        }
        val cowBadge = when {
            !state.cowUnlocked -> "🪙 ${FarmState.COW_UNLOCK_COST}"
            cowRem == 0L -> "Thu 2 🥛"
            cowRem > 0L -> "⏳ ${cowRem}s"
            cowFeedOk -> "Cho ăn"
            else -> "Thiếu cỏ"
        }
        MintUi.addActionRowCard(
            context = context,
            parent = rows,
            iconText = "🐄",
            titleText = "Đồng Cỏ Bò Sữa",
            subtitleText = cowSubtitle,
            trailingBadge = cowBadge,
            highlighted = (!state.cowUnlocked && gold() >= FarmState.COW_UNLOCK_COST) || cowRem == 0L || (state.cowUnlocked && cowRem < 0L && cowFeedOk)
        ) {
            val curNow = System.currentTimeMillis()
            when {
                !state.cowUnlocked -> {
                    if (gold() >= FarmState.COW_UNLOCK_COST && spendGold(FarmState.COW_UNLOCK_COST)) {
                        state.unlockCowPasture(FarmState.COW_UNLOCK_COST)
                        onChanged()
                        openRanchBarnSheet("🎉 Đã mở Đồng Cỏ Bò Sữa! Cho bò ăn cỏ để thu sữa non nhé.")
                    } else {
                        openRanchBarnSheet("Chưa đủ ${FarmState.COW_UNLOCK_COST} 🪙 để mở Đồng Cỏ Bò Sữa!")
                    }
                }
                state.cowRemainingSeconds(curNow) == 0L -> {
                    val got = state.collectMilk(curNow)
                    onChanged()
                    openRanchBarnSheet("✅ Đã vắt được $got 🥛 Sữa bò non (+${got * AnimalProduct.MILK.xpReward} XP)!")
                }
                state.cowRemainingSeconds(curNow) < 0L -> {
                    if (state.feedCow(curNow)) {
                        onChanged()
                        openRanchBarnSheet("🌿 Bò sữa đang ăn ngon lành! Chờ ${FarmState.COW_PRODUCE_SEC}s để vắt sữa.")
                    } else {
                        openRanchBarnSheet("Cần ít nhất 1 Cỏ mèo, Cà rốt hoặc Bắp trong kho để cho bò ăn!")
                    }
                }
                else -> openRanchBarnSheet("⏳ Chờ thêm ${state.cowRemainingSeconds(curNow)}s để thu sữa bò nhé!")
            }
        }
    }

    private fun openSeasonWeatherInfoSheet() {
        val rows = sheet("${state.currentSeason.icon} Mùa Vụ & Thời Tiết")
        rows.addView(
            MintUi.infoBox(
                context,
                "• Mùa hiện tại: ${state.currentSeason.icon} ${state.currentSeason.title}\n  ${state.currentSeason.bonusHint}\n\n• Thời tiết hôm nay: ${state.currentWeather.icon} ${state.currentWeather.title}\n  ${state.currentWeather.effectSummary}\n\n• Nông cụ hiện tại:\n  🪣 Bình tưới Lv.${state.wateringCanLevel} (${state.maxWaterCapacity()} gàu, -${state.currentWaterSpeedupPercent()}% TG)  •  🎣 Cần câu Lv.${state.fishingRodLevel}  •  🌱 Đất màu Lv.${state.soilCharmLevel} (${state.currentHarvestYield()} cây/vụ)"
            )
        )
        rows.addView(button("🗺️ Đi Quảng Trường Làng & Tiệm Rèn") {
            closePanel()
            onChanged()
            onOpenVillage()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        })
    }

    private enum class Checkpoint(val label: String, val mapX: Float, val mapY: Float) {
        KITCHEN("🍲 Vào Nhà Bếp", FarmMap.KITCHEN_X, FarmMap.KITCHEN_Y),
        ORDERS("📋 Xem Đơn Hàng", FarmMap.ORDER_X, FarmMap.ORDER_Y),
        RANCH("🐔🐄 Chuồng Chăn Nuôi", FarmMap.RANCH_X, FarmMap.RANCH_Y)
    }

    private inner class Field(context: Context) : View(context) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fieldArt = BitmapFactory.decodeResource(resources, R.drawable.farm_landscape)
        val uiArt = BitmapFactory.decodeResource(resources, R.drawable.farm_interface)
        val farmer = BitmapFactory.decodeResource(resources, avatarRes, BitmapFactory.Options().apply { inSampleSize = 4 })
        private val toolbar = BitmapFactory.decodeResource(
            resources,
            R.drawable.farm_toolbar,
            BitmapFactory.Options().apply { inSampleSize = 2 }
        )
        private val toolbarCenters = intArrayOf(920, 1080, 1240, 1400, 1560)
        private val toolbarNames = listOf("Kho đồ", "Hạt giống", "Đơn hàng", "Nhà Bếp", "Cốt truyện")
        private val motion = FarmerAnimator(resources, avatarRes, farmer)
        val beds = listOf(
            .36f to .46f, .235f to .545f, .466f to .535f,
            .345f to .635f, .584f to .62f, .463f to .727f
        )

        var queuedSeed: FarmCrop? = null
        var facingRight = false
        val waypoints = ArrayDeque<Pair<Float, Float>>()

        var farmerX = 1030f / FarmMap.WIDTH
        var farmerY = 716f / FarmMap.HEIGHT
        var tx = farmerX
        var ty = farmerY
        var last = 0L
        var swingEnd = 0L
        var workingPlot = -1
        var fishingUntil = 0L
        var lastLabel = ""
        private var skippedCheckpoint: Checkpoint? = null

        fun stopMovement() {
            waypoints.clear()
            tx = farmerX
            ty = farmerY
        }

        fun navigateTo(mapX: Float, mapY: Float, message: String? = null) {
            stopMovement()
            val path = FarmMap.findPath(farmerX * FarmMap.WIDTH, farmerY * FarmMap.HEIGHT, mapX, mapY)
            for (pt in path) {
                waypoints.addLast((pt.x / FarmMap.WIDTH) to (pt.y / FarmMap.HEIGHT))
            }
            advanceWaypointIfNeeded()
            if (message != null) notice(message)
            invalidate()
        }

        private fun advanceWaypointIfNeeded() {
            while (waypoints.isNotEmpty()) {
                val next = waypoints.first()
                if (distance(next.first, next.second) <= maxOf(6f, min(width, height) * 0.015f) && waypoints.size > 1) {
                    waypoints.removeFirst()
                } else {
                    tx = next.first
                    ty = next.second
                    return
                }
            }
        }

        fun walkToPlot(i: Int) {
            val point = beds[i]
            navigateTo(point.first * FarmMap.WIDTH, point.second * FarmMap.HEIGHT)
        }

        fun hudTap(u: Float, v: Float): Boolean {
            if (v < .12f && u > .89f) {
                onExit()
                return true
            }
            // Top-right Village Map button (1308..1486 / 1672)
            if (v < .12f && u in .77f.. .89f) {
                onChanged()
                onOpenVillage()
                return true
            }
            // Top Season & Weather pill (775..1285 / 1672)
            if (v < .12f && u in .46f.. .76f) {
                openSeasonWeatherInfoSheet()
                return true
            }
            // Tap on Quest Wooden Board top-left -> Story Journal
            if (u < .24f && v in .17f.. .34f) {
                openStoryJournal()
                return true
            }
            // Bottom-right 5-button toolbar (centers at 920, 1080, 1240, 1400, 1560 / 1672)
            if (v > .80f && u >= .49f) {
                val tapMapX = u * 1672f
                val hitIdx = toolbarCenters.indices.minByOrNull { abs(tapMapX - toolbarCenters[it]) } ?: -1
                if (hitIdx >= 0 && abs(tapMapX - toolbarCenters[hitIdx]) <= 86f) {
                    when (hitIdx) {
                        0 -> inventory()
                        1 -> seeds()
                        2 -> openOrdersBoard()
                        3 -> {
                            if (nearLandmark(FarmMap.KITCHEN_X, FarmMap.KITCHEN_Y, 1.8f)) kitchen()
                            else navigateTo(FarmMap.KITCHEN_X, FarmMap.KITCHEN_Y, "Đang đi qua cổng tới Nhà Bếp...")
                        }
                        4 -> openStoryJournal()
                    }
                    return true
                }
            }
            // Direct tap on landmarks on the map
            if (u in .83f.. .94f && v in .52f.. .67f) {
                if (nearLandmark(FarmMap.RANCH_X, FarmMap.RANCH_Y, 1.8f)) openRanchBarnSheet()
                else navigateTo(FarmMap.RANCH_X, FarmMap.RANCH_Y, "Đang sang Chuồng Chăn Nuôi Gà & Bò 🐔🐄...")
                return true
            }
            if (u in .75f.. .83f && v in .46f.. .60f) {
                navigateTo(FarmMap.ORDER_X, FarmMap.ORDER_Y, "Đang đến Bảng Đơn Hàng Làng Mèo...")
                return true
            }
            if (u in .61f.. .82f && v in .12f.. .48f) {
                navigateTo(FarmMap.KITCHEN_X, FarmMap.KITCHEN_Y, "Đang đi đến Nhà Bếp...")
                return true
            }
            if (u in .43f.. .61f && v in .14f.. .34f) {
                navigateTo(FarmMap.POND_X, FarmMap.POND_Y, "Đang ra bờ Ao Cá 🎣...")
                return true
            }
            if (u in .24f.. .38f && v in .20f.. .38f) {
                navigateTo(FarmMap.WELL_X, FarmMap.WELL_Y, "Đang đến Giếng đá múc nước 🪣...")
                return true
            }
            return false
        }

        fun distance(a: Float, b: Float) = hypot((a - farmerX) * width, (b - farmerY) * height)

        private fun nearLandmark(mx: Float, my: Float, mult: Float = 1.45f): Boolean {
            val r = FarmMap.RADIUS * mult * min(width / FarmMap.WIDTH, height / FarmMap.HEIGHT)
            return distance(mx / FarmMap.WIDTH, my / FarmMap.HEIGHT) <= r
        }

        private fun nearbyCheckpoint(): Checkpoint? =
            Checkpoint.entries.firstOrNull { nearLandmark(it.mapX, it.mapY) }

        fun skipCheckpoint() {
            skippedCheckpoint = nearbyCheckpoint()
            updateAction()
        }

        fun nearestPlot(): Int {
            val i = beds.indices.minByOrNull { distance(beds[it].first, beds[it].second) } ?: return -1
            return if (distance(beds[i].first, beds[i].second) < min(width, height) * .115f) i else -1
        }

        fun updateAction() {
            val checkpoint = nearbyCheckpoint()
            if (checkpoint != skippedCheckpoint) skippedCheckpoint = null
            val showChoice = panel == null && workingPlot < 0 && fishingUntil == 0L &&
                checkpoint != null && checkpoint != skippedCheckpoint
            val skipVisibility = if (showChoice) View.VISIBLE else View.GONE
            if (skipCheckpoint.visibility != skipVisibility) skipCheckpoint.visibility = skipVisibility
            if (panel != null) {
                if (action.visibility != View.GONE) action.visibility = View.GONE
                return
            }

            val i = nearestPlot()
            val nearWell = nearLandmark(FarmMap.WELL_X, FarmMap.WELL_Y)
            val nearPond = nearLandmark(FarmMap.POND_X, FarmMap.POND_Y)

            var enabled = true
            val nowMs = System.currentTimeMillis()
            val label = when {
                workingPlot >= 0 -> {
                    enabled = false
                    "⛏️ Đang cuốc đất…"
                }
                fishingUntil > 0L -> {
                    enabled = false
                    "🎣 Đang chờ cá cắn câu…"
                }
                nearWell -> {
                    val cap = state.maxWaterCapacity()
                    enabled = state.waterCharges < cap
                    if (enabled) "🪣 Múc nước giếng (${state.waterCharges}/$cap)"
                    else "🪣 Bình tưới đã đầy ($cap/$cap)"
                }
                nearPond -> "🎣 Thả câu canh lực (Ao Làng)"
                checkpoint != null -> if (showChoice) checkpoint.label else ""
                i >= 0 -> {
                    val plot = state.plots[i]
                    when {
                        plot != null -> {
                            val sec = plot.remainingSeconds(nowMs)
                            when {
                                sec == 0L -> "🌾 Thu hoạch ${plot.crop.title}"
                                !plot.watered && state.waterCharges > 0 ->
                                    "💧 Tưới nước (${sec}s • còn ${state.waterCharges}🪣)"
                                !plot.watered -> {
                                    enabled = false
                                    "🌱 Còn ${sec}s (Ra Giếng 🪣 lấy nước tưới)"
                                }
                                else -> {
                                    enabled = false
                                    "🌿 Đã tưới • còn ${sec}s"
                                }
                            }
                        }
                        i in state.tilled -> "🌱 Gieo hạt"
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
            if (panel != null || workingPlot >= 0 || fishingUntil > 0L) return
            stopMovement()

            if (nearLandmark(FarmMap.WELL_X, FarmMap.WELL_Y)) {
                if (state.refillWater()) {
                    onChanged()
                    notice("🪣 Đã múc đầy ${state.maxWaterCapacity()} gàu nước mát! Hãy quay lại tưới cây.")
                }
                updateAction()
                invalidate()
                return
            }
            if (nearLandmark(FarmMap.POND_X, FarmMap.POND_Y)) {
                MiniGames.showFishingTimingGame(
                    context = context,
                    farm = state,
                    spot = MiniGames.FishingSpot.FARM_POND,
                    onRewardGold = { bonus ->
                        onRewardGold(bonus)
                        invalidate()
                    },
                    onFinished = { summary ->
                        onChanged()
                        notice(summary)
                        updateAction()
                        invalidate()
                    }
                )
                return
            }
            val checkpoint = nearbyCheckpoint()
            if (checkpoint != null) {
                if (checkpoint != skippedCheckpoint) {
                    when (checkpoint) {
                        Checkpoint.KITCHEN -> kitchen()
                        Checkpoint.ORDERS -> openOrdersBoard()
                        Checkpoint.RANCH -> openRanchBarnSheet()
                    }
                }
                return
            }

            val i = nearestPlot()
            if (i < 0) return
            val nowMs = System.currentTimeMillis()
            val plot = state.plots[i]
            when {
                plot != null -> {
                    if (plot.remainingSeconds(nowMs) == 0L) {
                        state.harvest(i, nowMs)?.let { crop ->
                            val weatherShifted = state.tickWeatherCycle()
                            onChanged()
                            val shiftMsg = if (weatherShifted) " • Thời tiết chuyển sang ${state.currentWeather.icon} ${state.currentWeather.title}!" else ""
                            notice("🌾 Thu được ${state.currentHarvestYield()} ${crop.title} (+${crop.xpReward} XP)!$shiftMsg")
                        }
                    } else if (!plot.watered && state.waterCharges > 0) {
                        if (state.waterPlot(i, nowMs)) {
                            onChanged()
                            val newSec = state.plots[i]?.remainingSeconds(nowMs) ?: 0L
                            notice("💧 Đã tưới mát! Cây lớn nhanh hơn, chỉ còn ${newSec}s (+6 XP).")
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
                    }
                }
                else -> {
                    workingPlot = i
                    swingEnd = SystemClock.uptimeMillis() + 650
                }
            }
            updateAction()
            invalidate()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_UP && workingPlot < 0 && fishingUntil == 0L) {
                performClick()
                val u = e.x / width
                val v = e.y / height
                if (hudTap(u, v)) return true
                val targetU = u.coerceIn(.06f, .94f)
                val targetV = v.coerceIn(.28f, .94f)
                navigateTo(targetU * FarmMap.WIDTH, targetV * FarmMap.HEIGHT)
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        private fun drawLandmarkRing(c: Canvas, mapX: Float, mapY: Float, iconStr: String, fillColor: Int) {
            val rx = mapX * width / FarmMap.WIDTH
            val ry = mapY * height / FarmMap.HEIGHT
            val r = FarmMap.RADIUS * min(width / FarmMap.WIDTH, height / FarmMap.HEIGHT)
            paint.style = Paint.Style.FILL
            paint.color = fillColor
            c.drawCircle(rx, ry, r, paint)
            paint.style = Paint.Style.STROKE
            paint.color = 0xffffedab.toInt()
            paint.strokeWidth = r * .12f
            c.drawCircle(rx, ry, r, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = r * 1.15f
            c.drawText(iconStr, rx, ry - (paint.ascent() + paint.descent()) / 2f, paint)
        }

        private fun drawHud(c: Canvas) {
            c.save()
            c.scale(width / 1672f, height / 941f)
            fun art(l: Int, t: Int, r: Int, b: Int) {
                paint.color = Color.WHITE
                c.drawBitmap(
                    uiArt,
                    Rect(l * uiArt.width / 1672, t * uiArt.height / 941, r * uiArt.width / 1672, b * uiArt.height / 941),
                    RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()),
                    paint
                )
            }
            fun pill(l: Float, t: Float, r: Float, b: Float, color: Int) {
                paint.color = color
                c.drawRoundRect(RectF(l, t, r, b), 20f, 20f, paint)
            }
            fun caption(value: String, x: Float, y: Float, size: Float, color: Int) {
                paint.color = color
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = size
                c.drawText(value, x, y, paint)
            }

            val ink = 0xff55341e.toInt()
            val cream = 0xffffedca.toInt()
            pill(50f, 29f, 462f, 116f, ink)
            pill(52f, 26f, 459f, 111f, cream)
            pill(31f, 19f, 162f, 148f, cream)
            paint.color = Color.WHITE
            c.drawBitmap(farmer, Rect(0, 0, farmer.width, farmer.height / 2), RectF(43f, 21f, 152f, 145f), paint)
            caption("⭐ Cấp ${state.level}", 180f, 68f, 33f, ink)
            caption("🪣 ${state.waterCharges}/${state.maxWaterCapacity()}  •  ${state.xp}/${state.xpForNextLevel()} XP", 180f, 99f, 22f, ink)

            pill(496f, 31f, 755f, 81f, 0xe24e3828.toInt())
            art(477, 21, 540, 86)
            caption(gold().toString(), 565f, 69f, 37f, Color.WHITE)

            // Season & Weather Pill
            pill(776f, 25f, 1278f, 91f, ink)
            pill(778f, 23f, 1276f, 86f, 0xFFF2FBF8.toInt())
            caption("${state.currentSeason.icon} ${state.currentSeason.title} • ${state.currentWeather.icon} ${state.currentWeather.title}", 796f, 64f, 24f, MintUi.TEXT_PRIMARY)

            // Village World Map Shortcut Button
            pill(1296f, 25f, 1484f, 95f, ink)
            pill(1298f, 23f, 1482f, 89f, 0xFFD9F6EC.toInt())
            caption("🗺️ Làng Mèo", 1310f, 67f, 26f, MintUi.TEXT_PRIMARY)

            pill(1498f, 25f, 1652f, 95f, ink)
            pill(1500f, 23f, 1650f, 89f, cream)
            caption("🏠 Về nhà", 1514f, 67f, 29f, ink)

            // Story Chapter Wooden Sign
            art(27, 174, 392, 318)
            pill(96f, 232f, 345f, 304f, cream)
            val chapter = StoryProgression.currentChapter(state)
            if (chapter != null) {
                val goals = chapter.evaluateGoals(state, placedItemsProvider())
                val doneCount = goals.count { it.completed }
                val readyMark = if (doneCount == goals.size) "🎁 " else ""
                caption("${readyMark}Chương ${chapter.number}/${StoryProgression.chapters.size}", 104f, 261f, 24f, ink)
                caption("Mục tiêu: $doneCount/${goals.size} (Chạm xem)", 104f, 292f, 20f, ink)
            } else {
                caption("👑 Huyền Thoại", 104f, 261f, 24f, ink)
                caption("Đơn làng: ${state.ordersCompleted}", 104f, 292f, 21f, ink)
            }

            toolbarCenters.forEachIndexed { i, center ->
                val src = Rect(
                    toolbar.width * i / 5,
                    toolbar.height * 198 / 724,
                    toolbar.width * (i + 1) / 5,
                    toolbar.height * 515 / 724
                )
                val dst = RectF(center - 80f, 770f, center + 80f, 887f)
                paint.color = Color.WHITE
                c.drawBitmap(toolbar, src, dst, paint)
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSize = 27f
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = ink
                c.drawText(toolbarNames[i], center.toFloat(), 910f, paint)
                paint.style = Paint.Style.FILL
                paint.color = cream
                c.drawText(toolbarNames[i], center.toFloat(), 910f, paint)
            }
            c.restore()
        }

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis()
            val dtSec = if (last == 0L) 0f else ((now - last).coerceIn(0L, 50L) / 1000f)
            val step = dtSec * FarmerAnimator.UNIFIED_SCREEN_SPEED * min(width, height)
            last = now

            if (waypoints.isNotEmpty()) {
                advanceWaypointIfNeeded()
            }
            val d = distance(tx, ty)
            val busy = workingPlot >= 0 || fishingUntil > 0L
            val steering = panel == null && !busy && (stickX != 0f || stickY != 0f)
            val ratio = if (!busy && d > 1f) min(1f, step / d) else 0f
            val nextX = if (steering) farmerX + stickX * step / width else farmerX + (tx - farmerX) * ratio
            val nextY = if (steering) farmerY + stickY * step / height else farmerY + (ty - farmerY) * ratio
            val requested = nextX != farmerX || nextY != farmerY
            val previousX = farmerX
            val previousY = farmerY

            if (requested) {
                val result = FarmMap.move(
                    farmerX * FarmMap.WIDTH,
                    farmerY * FarmMap.HEIGHT,
                    (nextX - farmerX) * FarmMap.WIDTH,
                    (nextY - farmerY) * FarmMap.HEIGHT,
                    steering || waypoints.isNotEmpty()
                )
                val resolvedX = result.x / FarmMap.WIDTH
                val resolvedY = result.y / FarmMap.HEIGHT
                if (abs(resolvedX - farmerX) > .0001f) facingRight = resolvedX > farmerX
                farmerX = resolvedX
                farmerY = resolvedY
                if (waypoints.isNotEmpty() && distance(tx, ty) <= maxOf(5f, min(width, height) * 0.012f)) {
                    waypoints.removeFirst()
                    if (waypoints.isNotEmpty()) {
                        tx = waypoints.first().first
                        ty = waypoints.first().second
                    } else {
                        tx = farmerX
                        ty = farmerY
                    }
                } else if (steering || (waypoints.isEmpty() && abs(nextX - farmerX) + abs(nextY - farmerY) > .000001f)) {
                    tx = farmerX
                    ty = farmerY
                }
            }

            if (workingPlot >= 0 && now >= swingEnd) {
                state.tilled.add(workingPlot)
                workingPlot = -1
                onChanged()
                notice("⛏️ Đất đã tơi xốp! Chọn Gieo hạt để trồng cây.")
            }
            if (fishingUntil > 0L && now >= fishingUntil) {
                fishingUntil = 0L
                val caught = state.catchFish()
                onChanged()
                notice("🎣 Câu được 1 ${caught.icon} ${caught.title} (+${caught.xpReward} XP)!")
            }

            val unit = min(width, height).toFloat()
            fun icon(s: String, a: Float, b: Float, size: Float) {
                paint.color = Color.WHITE
                paint.textSize = unit * size
                paint.textAlign = Paint.Align.CENTER
                c.drawText(s, a * width, b * height, paint)
            }

            paint.color = Color.WHITE
            val viewport = RectF(0f, 0f, width.toFloat(), height.toFloat())
            c.drawBitmap(fieldArt, null, viewport, paint)

            // Draw interactive landmark rings (Kitchen, Order Board, Ranch Barn, Fishing Pond, Stone Well)
            drawLandmarkRing(c, FarmMap.KITCHEN_X, FarmMap.KITCHEN_Y, "🍲", 0xaa579d6a.toInt())
            drawLandmarkRing(c, FarmMap.ORDER_X, FarmMap.ORDER_Y, "📋", 0xaac87d32.toInt())
            drawLandmarkRing(c, FarmMap.RANCH_X, FarmMap.RANCH_Y, "🐔", 0xaad87a3b.toInt())
            drawLandmarkRing(c, FarmMap.POND_X, FarmMap.POND_Y, "🎣", 0xaa3689b5.toInt())
            drawLandmarkRing(c, FarmMap.WELL_X, FarmMap.WELL_Y, "🪣", 0xaa4a7ac2.toInt())

            // Draw cute grazing Chicken & Cow sprites when unlocked
            val nowReal = System.currentTimeMillis()
            if (state.chickenUnlocked) {
                icon("🐔", 0.895f, 0.56f, 0.044f)
                if (state.chickenRemainingSeconds(nowReal) == 0L) icon("🥚", 0.895f, 0.515f, 0.032f)
            }
            if (state.cowUnlocked) {
                icon("🐄", 0.915f, 0.635f, 0.050f)
                if (state.cowRemainingSeconds(nowReal) == 0L) icon("🥛", 0.915f, 0.585f, 0.032f)
            }

            // Ambient Season & Weather Particles
            val weatherEmoji = if (state.currentWeather == FarmWeather.RAINY) "💧" else state.currentSeason.particle
            for (pIdx in 0 until 6) {
                val px = ((pIdx * 0.17f + (now % 9000L) / 9000f * 0.18f) % 0.92f) + 0.04f
                val py = ((pIdx * 0.21f + (now % 6500L) / 6500f) % 0.78f) + 0.14f
                icon(weatherEmoji, px, py, 0.025f)
            }

            for ((i, pos) in beds.withIndex()) {
                val (a, b) = pos
                val plot = state.plots[i]
                if (plot != null) {
                    val left = plot.remainingSeconds(System.currentTimeMillis())
                    val symbol = when {
                        left == 0L -> plot.crop.icon
                        left < plot.crop.growSeconds / 2 -> "🌿"
                        else -> "🌱"
                    }
                    for ((dx, dy) in listOf(-.035f to 0f, .032f to 0f, 0f to -.019f, 0f to .024f)) {
                        icon(symbol, a + dx, b + dy, .041f)
                    }
                    if (plot.watered && left > 0L) {
                        icon("💧", a, b - .036f, .028f)
                    }
                } else if (i in state.tilled) {
                    paint.color = 0xaa674122.toInt()
                    paint.strokeWidth = unit * .006f
                    for (j in -1..1) {
                        c.drawLine(
                            (a - .038f) * width, (b + .016f + j * .016f) * height,
                            (a + .038f) * width, (b - .016f + j * .016f) * height, paint
                        )
                    }
                }
            }

            paint.style = Paint.Style.FILL
            paint.color = 0x47704430
            c.drawOval(
                farmerX * width - unit * .045f, farmerY * height - unit * .013f,
                farmerX * width + unit * .045f, farmerY * height + unit * .012f, paint
            )
            val feet = farmerY * height
            val h = unit * .18f
            motion.advance(hypot((farmerX - previousX) * width, (farmerY - previousY) * height) / h)
            motion.draw(c, farmerX * width, feet, h, facingRight)

            if (workingPlot >= 0) {
                c.save()
                c.rotate((sin(now / 66.0) * 38).toFloat(), farmerX * width, farmerY * height - unit * .05f)
                icon("⛏️", farmerX + .05f, farmerY - .02f, .08f)
                c.restore()
            } else if (fishingUntil > 0L) {
                c.save()
                c.rotate((sin(now / 90.0) * 18).toFloat(), farmerX * width, farmerY * height - unit * .06f)
                icon("🎣", farmerX + .04f, farmerY - .05f, .085f)
                c.restore()
            }

            drawHud(c)
            updateAction()
            val activeAnim = steering || waypoints.isNotEmpty() || distance(tx, ty) > 1f || workingPlot >= 0 || fishingUntil > 0L
            postInvalidateDelayed(if (activeAnim) 16L else 250L)
        }
    }
}
