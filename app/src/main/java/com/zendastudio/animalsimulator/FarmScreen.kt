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
import kotlin.random.Random

class FarmScreen(
    context: Context,
    private val avatarRes: Int,
    private val playerStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY,
    private val state: FarmState,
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

    private val clearHint = Runnable { hint.visibility = View.GONE }
    private var panel: View? = null
    private var subtitleBar: NpcSubtitleDialogueBar? = null
    private var parentPanel: (() -> Unit)? = null
    private val stick = Joystick360View(context)
    private var stickX = 0f
    private var stickY = 0f

    private data class ZoneAnchor(val zone: FarmPlotZone, val cx: Float, val cy: Float)

    private data class PlotBed(val index: Int, val zone: FarmPlotZone, val wx: Float, val wy: Float)

    // kind: 0=oak, 1=maple, 2=bush, 3=kitchenCottage, 4=orderBoard, 5=stoneWell, 6=player, 7=merchantNpc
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
        WELL("🪣", "🪣 Múc nước giếng", -350f, -120f, 95f),
        POND("🎣", "🎣 Thả câu bắt cá", 0f, -155f, 105f),
        KITCHEN("🍲", "🍲 Nhà Bếp", 375f, -110f, 105f),
        ORDERS("📋", "📋 Bảng Đơn Hàng", 545f, -40f, 88f),
        MERCHANT("💬", "💬 Nói chuyện với Anh Khôi", 675f, -42f, 92f)
    }

    init {
        state.ensureOrdersFilled()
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
                stickX = if (panel == null) dx else 0f
                stickY = if (panel == null) dy else 0f
                scene.stopMovement()
                scene.postInvalidateOnAnimation()
            }
        }
        addView(stick)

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

        // Bottom-Center Contextual Action Button
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        action = button("") { scene.interact() }
        actions.addView(action)
        skipCheckpoint = button("Bỏ qua", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { scene.skipCheckpoint() }
        actions.addView(skipCheckpoint, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        addView(actions, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(60)
        })

        refreshHud()
        notice("Dùng joystick góc dưới trái để di chuyển, trồng trọt và mở rộng khu vườn!")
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
        val parent = parentPanel
        when {
            subtitleBar != null -> closeSubtitleBar()
            parent != null -> parent()
            panel != null -> closePanel()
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
        panel?.let { removeView(it) }
        panel = null
        parentPanel = null
        refreshHud()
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
            setBackgroundColor(0x700F2C27)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { closePanel() }
        }
        val maxW = if (wide) dp(500) else dp(420)
        val card = object : LinearLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = minOf(MeasureSpec.getSize(widthMeasureSpec), maxW)
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            elevation = dp(10).toFloat()
            setPadding(dp(16), dp(12), dp(16), dp(14))
            background = MintUi.popupDrawable(context, 22f)
            clipToOutline = true
        }
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(
            line(title, 16.5f, bold = true).apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        heading.addView(
            button(if (parent == null) "✕" else "❮", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) { back() }.apply {
                contentDescription = if (parent == null) "Đóng" else "Quay lại"
                setPadding(0, 0, 0, 0)
            },
            LinearLayout.LayoutParams(dp(34), dp(34))
        )
        card.addView(heading)
        card.addView(View(context).apply { setBackgroundColor(0x88CBE8DF.toInt()) }, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })
        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(2), dp(1), dp(8))
        }
        MintUi.addScrollableBody(card, rows)
        shade.addView(card, LayoutParams(-1, -2, Gravity.CENTER))
        panel = shade
        scene.updateAction()
        addView(shade, LayoutParams(-1, -1))
        card.alpha = 0f
        card.scaleX = 0.92f
        card.scaleY = 0.92f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(155L).start()
        return rows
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
        val rows = sheet("🔓 Mở Khóa ${zone.title}")
        rows.addView(
            MintUi.infoBox(
                context,
                "Mở rộng thêm 6 ô đất mới xếp gọn thành hình chữ nhật ngay cạnh vườn hiện tại (+30 XP khi mở khóa).\n\n" +
                    "Chi phí: ${zone.unlockCost} 🪙   •   Đang có: ${gold()} 🪙"
            )
        )
        val affordable = gold() >= zone.unlockCost
        rows.addView(button(if (affordable) "🔓 Mở Khóa Ngay (${zone.unlockCost} 🪙)" else "Cần thêm ${zone.unlockCost - gold()} 🪙") {
            if (onUnlockPlotZone(zone)) {
                SoundManager.playCoin()
                closePanel()
                refreshHud()
                notice("🎉 Đã mở khóa ${zone.title} (+6 ô đất mới)!")
                scene.postInvalidateOnAnimation()
            } else {
                notice("Chưa đủ vàng để mở khóa ${zone.title}.")
            }
        }.apply {
            isEnabled = affordable
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        })
    }

    private fun seeds(index: Int? = null) {
        val rows = sheet(if (index == null) "🌱 Hạt Giống (Lv.${state.level})" else "🌱 Chọn Hạt Gieo")
        rows.addView(MintUi.infoBox(context, "Chọn giống cây phù hợp cấp độ. Chạm từng ô để xem thời gian lớn & sản lượng."))
        grid(rows, FarmCrop.entries.map { crop ->
            val unlocked = crop.minLevel <= state.level
            val price = if (unlocked) "🪙 ${crop.seedPrice}" else "🔒 Lv.${crop.minLevel}"
            Tile(crop.icon, crop.title, price, if (unlocked) Color.WHITE else MintUi.CARD_MUTED) {
                val detail = sheet("${crop.icon} ${crop.title}") { seeds(index) }
                detail.addView(
                    MintUi.infoBox(
                        context,
                        "Giá giống: ${crop.seedPrice} 🪙   •   Sản lượng: ${crop.harvestYield} quả\n" +
                            "Thời gian lớn: ${crop.growSeconds}s   •   Kinh nghiệm: +${crop.xpReward} XP"
                    )
                )
                if (!unlocked) {
                    detail.addView(line("🔒 Cần Cấp độ Gắn kết Lv.${crop.minLevel} (hiện Lv.${state.level})", 12.5f, bold = true))
                } else {
                    detail.addView(button(if (index == null) "🌱 Chọn hạt này" else "🌱 Gieo hạt ngay") {
                        closePanel()
                        if (index == null) {
                            scene.queuedSeed = crop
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
        })
    }

    private fun inventory() {
        val rows = sheet("🎒 Kho Nông Trại", wide = true)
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
                sheet("${crop.icon} ${crop.title}", parent = ::inventory)
                    .addView(MintUi.infoBox(context, "Trong kho: $qty\nTổng đã thu hoạch: ${state.harvestedByCrop[crop] ?: 0}"))
            }
        })
        rows.addView(MintUi.sectionLabel(context, "🐟 Thủy sản Ao Cá"))
        grid(rows, PondFish.entries.map { f ->
            val qty = state.fish[f] ?: 0
            Tile(f.icon, f.title, "×$qty", 0xFFEAF9F5.toInt()) {
                sheet("${f.icon} ${f.title}", parent = ::inventory)
                    .addView(MintUi.infoBox(context, "Trong kho: $qty\nCâu tại Ao Cá (Mở từ Lv.${f.minLevel})"))
            }
        })
        rows.addView(MintUi.sectionLabel(context, "🍲 Món ăn đã nấu"))
        grid(rows, FarmMeal.entries.map { meal ->
            val qty = state.meals[meal] ?: 0
            Tile(meal.icon, meal.title, "×$qty", MintUi.HONEY_BG) {
                recipe(meal, parent = ::inventory)
            }
        })
    }

    private fun kitchen(feedback: String? = null) {
        val rows = sheet("🍲 Nhà Bếp & Cắm Hoa", wide = true)
        rows.addView(MintUi.infoBox(context, "Nấu bữa ngon cho mèo cưng, giao Đơn hàng Làng Mèo hoặc cắm hoa vừa trồng thành đồ trang trí nhà cửa!"))
        if (feedback != null) {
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
            Tile(meal.icon, meal.title, label, tint) { recipe(meal) }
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
                val crafted = state.craftBouquet(rec)
                if (crafted != null) {
                    SoundManager.playHarvest()
                    onCraftBouquetItem(crafted)
                    onChanged()
                    refreshHud()
                    kitchen("✅ Đã cắm xong ${rec.icon} ${rec.title} và cất vào Túi Đồ Trang Trí ở nhà!")
                } else {
                    kitchen("Hãy gieo trồng & thu hoạch đủ hoa (${req}) rồi quay lại cắm nhé!")
                }
            }
        }
    }

    private fun recipe(meal: FarmMeal, feedback: String? = null, parent: () -> Unit = ::kitchen) {
        val rows = sheet("${meal.icon} ${meal.title}", parent = parent)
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
            if (state.cook(meal)) {
                onChanged()
                refreshHud()
                recipe(meal, "✅ Đã nấu xong 1 ${meal.title}!", parent)
            }
        }.apply {
            isEnabled = state.canCook(meal)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        })
    }

    private fun openOrdersBoard(feedback: String? = null) {
        state.ensureOrdersFilled()
        val rows = sheet("📋 Đơn Hàng Làng Mèo", wide = true)
        rows.addView(MintUi.infoBox(context, "Đã giao: ${state.ordersCompleted} đơn   •   🪙 ${gold()}   •   ⭐ Lv.${state.level}"))
        if (feedback != null) {
            rows.addView(line(feedback, 12.5f, bold = true))
        }
        state.activeOrders.forEachIndexed { idx, order ->
            val ready = order.canFulfill(state)
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11), dp(9), dp(11), dp(9))
                background = MintUi.cardDrawable(
                    context,
                    if (ready) MintUi.CARD_READY else Color.WHITE,
                    if (ready) MintUi.MINT_PRIMARY else 0xFFD5ECE6.toInt(),
                    14f,
                    if (ready) 1.5f else 1f
                )
            }
            box.addView(line("${order.npcIcon} ${order.npcName}   •   +${order.rewardGold} 🪙  +${order.rewardXp} XP", 13.5f, bold = true))
            box.addView(line("Cần: ${order.summaryRequirements(state)}", 12.5f, secondary = true))
            val btnRow = LinearLayout(context).apply { gravity = Gravity.END }
            btnRow.addView(button("🔄 Đổi", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                StoryProgression.refreshOrder(state, idx)
                onChanged()
                openOrdersBoard("Đã đổi đơn hàng #${idx + 1}.")
            })
            btnRow.addView(Space(context), LinearLayout.LayoutParams(dp(6), 1))
            btnRow.addView(button("🚚 Giao hàng") {
                val res = StoryProgression.deliverOrder(state, idx)
                if (res != null) {
                    SoundManager.playCoin()
                    onRewardGold(res.goldEarned)
                    onChanged()
                    refreshHud()
                    val lvlMsg = if (res.levelsGained > 0) " 🎉 Lên Lv.${state.level}!" else ""
                    openOrdersBoard("✅ Giao xong: +${res.goldEarned} 🪙, +${res.xpEarned} XP!$lvlMsg")
                }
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
                            subtitle = "“Cứ cuốc đất trắng xám lên nâu, gieo cây ngắn ngày rồi tưới nước giếng để rút ngắn thời gian thu hoạch. Giao đều Đơn Hàng Làng Mèo là mở sạch Khu Tây, Đông, Nam ngay!”",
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

    private fun openStoryJournal(feedback: String? = null) {
        val rows = sheet("📖 Nhật Ký • Lv.${state.level}", wide = true)
        if (feedback != null) {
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
                val claimed = StoryProgression.claimCurrentChapter(state, placed)
                if (claimed != null) {
                    onClaimChapterReward(claimed)
                    refreshHud()
                    openStoryJournal("🎊 Hoàn thành ${claimed.chapterTitle}! Nhận ${claimed.summaryText}")
                }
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
                val claimed = StoryProgression.claimPrestigeChest(state)
                if (claimed != null) {
                    onClaimChapterReward(claimed)
                    refreshHud()
                    openStoryJournal("🎉 Đã nhận Rương Mùa Vụ: ${claimed.summaryText}!")
                }
            }.apply {
                isEnabled = canClaim
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            })
        }
    }

    /**
     * Spacious Camera-Following 2.5D Farm Canvas:
     * - Smoothly follows the player across an open countryside (no fences, no clutter!).
     * - Rectangular 3x2 garden bed grids snugly aligned side-by-side.
     * - 3 Unlockable expansion zones (West, East, South) purchasable directly with Gold.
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
        private val shaderMatrix = Matrix()
        private val pathShape = Path()

        private fun decodeNoDpi(resId: Int, maxDim: Int = 512): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, resId, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
            }
            return BitmapFactory.decodeResource(resources, resId, opts)
        }

        private val farmer = decodeNoDpi(avatarRes, 512)
        private val merchantRawBmp = decodeNoDpi(R.drawable.farm_farmer, 320)
        private val merchantAnimator = FarmerAnimator(resources, R.drawable.farm_farmer, merchantRawBmp, PlayerStyle.AUTUMN_LATTE)
        private val grassTile = decodeNoDpi(R.drawable.park_grass_tile, 512)
        private val pathTile = decodeNoDpi(R.drawable.park_path_tile, 384)
        private val kitchenHouseBmp = decodeNoDpi(R.drawable.farm_kitchen_house, 512)
        private val orderBoardBmp = decodeNoDpi(R.drawable.farm_order_board, 360)
        private val stoneWellBmp = decodeNoDpi(R.drawable.farm_stone_well, 360)
        private val pondBmp = decodeNoDpi(R.drawable.park_pond, 512)
        private val oakTreeBmp = decodeNoDpi(R.drawable.park_tree_oak, 448)
        private val mapleTreeBmp = decodeNoDpi(R.drawable.park_tree_maple, 448)
        private val bushFlowersBmp = decodeNoDpi(R.drawable.park_bush_flowers, 280)

        private val grassShader = BitmapShader(grassTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        private val grassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = grassShader }
        private val pathShader = BitmapShader(pathTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = pathShader
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val pathBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4C755736
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val contactShadowShader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x521E2D14, 0x241E2D14, 0x001E2D14),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        private val lockedZoneDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xAA8D6E63.toInt()
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }

        private val motion = FarmerAnimator(resources, avatarRes, farmer, playerStyle)

        // Spacious Countryside Bounds
        private val worldMinX = -960f
        private val worldMaxX = 960f
        private val worldMinY = -560f
        private val worldMaxY = 620f

        // 4 Neat 3x2 Straight Rectangular Plot Zones (edge-to-edge flush grid, 1 free + 3 gold-unlockable!)
        private val bedStepX = 112f
        private val bedStepY = 74f
        private val zoneAnchors = listOf(
            ZoneAnchor(FarmPlotZone.CENTER, 0f, 120f),
            ZoneAnchor(FarmPlotZone.WEST, -415f, 120f),
            ZoneAnchor(FarmPlotZone.EAST, 415f, 120f),
            ZoneAnchor(FarmPlotZone.SOUTH, 0f, 332f)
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

        // Scientific Landscape Architecture: 6 asymmetric botanical groves (tall anchor + staggered companion + hugging bushes)
        private val staticProps = listOf(
            // Interactive Farm Landmarks (upper meadow, generous breathing room)
            FarmDepthItem(-195f, 5, -350f, -195f, 152f, false),   // Stone Well (hand-painted)
            FarmDepthItem(-185f, 3, 385f, -185f, 320f, false),    // Farm Kitchen Cottage
            FarmDepthItem(-85f, 4, 595f, -85f, 132f, false),      // Village Order Board
            FarmDepthItem(-78f, 7, 675f, -78f, 122f, false),      // Friendly Village Merchant NPC

            // Grove 1 (NW Stone Well Shade — staggered diagonal pair + tucked flowering bushes)
            FarmDepthItem(-455f, 1, -565f, -455f, 228f, true),
            FarmDepthItem(-325f, 0, -755f, -325f, 305f, false),
            FarmDepthItem(-260f, 2, -645f, -260f, 124f, false),
            FarmDepthItem(-225f, 2, -455f, -225f, 102f, true),

            // Grove 2 (North Koi Pond Nook — asymmetric framing leaving open central sky vista)
            FarmDepthItem(-435f, 0, -230f, -435f, 265f, false),
            FarmDepthItem(-410f, 1, 210f, -410f, 218f, true),
            FarmDepthItem(-300f, 2, -170f, -300f, 112f, true),
            FarmDepthItem(-280f, 2, 185f, -280f, 108f, false),

            // Grove 3 (NE Cottage Orchard — warm maple & tall oak sheltering the kitchen cottage)
            FarmDepthItem(-380f, 0, 625f, -380f, 295f, false),
            FarmDepthItem(-240f, 1, 825f, -240f, 232f, true),
            FarmDepthItem(-145f, 2, 745f, -145f, 118f, true),
            FarmDepthItem(-135f, 2, 235f, -135f, 96f, false),

            // Grove 4 (West Meadow Edge — natural sunlit clearing around West garden expansion)
            FarmDepthItem(55f, 0, -835f, 55f, 288f, true),
            FarmDepthItem(285f, 1, -765f, 285f, 212f, false),
            FarmDepthItem(175f, 2, -720f, 175f, 116f, false),

            // Grove 5 (SW Wildflower Shade Corner — asymmetrical depth)
            FarmDepthItem(485f, 1, -610f, 485f, 262f, false),
            FarmDepthItem(560f, 0, -425f, 560f, 198f, true),
            FarmDepthItem(455f, 2, -495f, 455f, 114f, true),

            // Grove 6 (SE Sunlit Maple Corner & South Meadow Nook)
            FarmDepthItem(325f, 0, 810f, 325f, 296f, false),
            FarmDepthItem(505f, 1, 655f, 505f, 224f, true),
            FarmDepthItem(415f, 2, 705f, 415f, 120f, false),
            FarmDepthItem(540f, 2, 395f, 540f, 112f, true),
            FarmDepthItem(525f, 2, -195f, 525f, 104f, false)
        )

        // Lush ornamental flower beds planted naturally around the pond, well, cottage, paths & groves
        private val farmFlowerBeds = listOf(
            FlowerCluster(-280f, -185f, 34f, 2, 1), // Lavender by the Stone Well
            FlowerCluster(-425f, -155f, 30f, 0, 2), // Daisies west of the Well
            FlowerCluster(-135f, -230f, 36f, 3, 3), // Wildflowers on West Pond Bank
            FlowerCluster(135f, -215f, 34f, 1, 4),  // Rose & Tulip blooms on East Pond Bank
            FlowerCluster(250f, -145f, 32f, 1, 5),  // Cottage Front Rose Bed
            FlowerCluster(505f, -135f, 30f, 0, 6),  // Sunlit Marigolds by Kitchen Porch
            FlowerCluster(645f, -45f, 28f, 3, 7),   // Mixed Blooms beside Order Board
            FlowerCluster(-220f, -45f, 32f, 0, 8),  // Daisy Patch along NW Walkway
            FlowerCluster(215f, -30f, 30f, 2, 9),   // Lavender Patch along NE Walkway
            FlowerCluster(-665f, 15f, 36f, 1, 10),  // West Meadow Tulip Patch
            FlowerCluster(-555f, 390f, 38f, 3, 11), // SW Wildflower Meadow
            FlowerCluster(645f, 280f, 36f, 0, 12),  // East Meadow Golden Daisies
            FlowerCluster(345f, 445f, 34f, 1, 13),  // SE Rose & Sakura Patch
            FlowerCluster(-240f, 465f, 34f, 2, 14)  // South Lavender Border
        )

        // World-space butterflies fluttering organically between actual flower beds!
        private val farmButterflies = listOf(
            WorldButterfly(-280f, -185f, -425f, -155f, 0xFFFF9800.toInt(), 0xFFFFD54F.toInt(), 1.05f, 0.3f),
            WorldButterfly(-135f, -230f, -220f, -45f, 0xFF4FC3F7.toInt(), 0xFFB3E5FC.toInt(), 0.92f, 1.8f),
            WorldButterfly(135f, -215f, 250f, -145f, 0xFFF48FB1.toInt(), 0xFFFCE4EC.toInt(), 1.12f, 3.1f),
            WorldButterfly(505f, -135f, 645f, -45f, 0xFFFFEB3B.toInt(), 0xFFFFF59D.toInt(), 0.98f, 4.4f),
            WorldButterfly(-665f, 15f, -555f, 390f, 0xFFCE93D8.toInt(), 0xFFF3E5F5.toInt(), 0.78f, 2.5f),
            WorldButterfly(645f, 280f, 345f, 445f, 0xFFFF8A65.toInt(), 0xFFFFCC80.toInt(), 0.85f, 5.2f)
        )
        private val depthQueue = ArrayList<FarmDepthItem>(staticProps.size + 4)

        init {
            shadowPaint.shader = contactShadowShader
        }

        var queuedSeed: FarmCrop? = null
        var facingRight = true

        // World coordinates of player & smooth camera
        var playerWx = 0f
        var playerWy = -10f
        var targetWx = playerWx
        var targetWy = playerWy
        var camWx = playerWx
        var camWy = playerWy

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
            facingRight = playerWx <= 0f
            notice("🎣 Đã thả câu xuống hồ... Chờ phao động đậy nhé!")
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
            var rx = wx.coerceIn(worldMinX, worldMaxX)
            var ry = wy.coerceIn(worldMinY, worldMaxY)
            // Keep player out of the center of the Koi Pond
            val pdx = rx - 0f
            val pdy = ry - (-265f)
            val pd = hypot(pdx, pdy)
            val pondMinR = 115f
            if (pd < pondMinR && pd > 0.01f) {
                rx = (pdx / pd * pondMinR).coerceIn(worldMinX, worldMaxX)
                ry = (-265f + pdy / pd * pondMinR).coerceIn(worldMinY, worldMaxY)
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
                    abs(playerWx - it.cx) <= 195f && abs(playerWy - it.cy) <= 115f
                }

        private fun nearestUnlockedPlot(): Int {
            val best = beds
                .filter { state.isPlotUnlocked(it.index) }
                .minByOrNull { hypot(it.wx - playerWx, it.wy - playerWy) }
                ?: return -1
            return if (hypot(best.wx - playerWx, best.wy - playerWy) <= 78f) best.index else -1
        }

        fun skipCheckpoint() {
            skippedLandmark = nearbyLandmark()
            updateAction()
        }

        fun updateAction() {
            val lm = nearbyLandmark()
            if (lm != skippedLandmark) skippedLandmark = null
            val showSkip = panel == null && subtitleBar == null && workingPlot < 0 && !isFishing() &&
                (lm == Landmark.KITCHEN || lm == Landmark.ORDERS || lm == Landmark.MERCHANT) && lm != skippedLandmark
            val skipVis = if (showSkip) View.VISIBLE else View.GONE
            if (skipCheckpoint.visibility != skipVis) skipCheckpoint.visibility = skipVis

            if (panel != null || subtitleBar != null) {
                if (action.visibility != View.GONE) action.visibility = View.GONE
                return
            }

            val plotIdx = nearestUnlockedPlot()
            val lockedZone = nearbyLockedZone()
            var enabled = true
            val nowMs = System.currentTimeMillis()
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
                            when {
                                sec == 0L -> "🌾 Thu hoạch ${plot.crop.title}"
                                !plot.watered && state.waterCharges > 0 -> "💧 Tưới (${sec}s)"
                                !plot.watered -> {
                                    enabled = false
                                    "🌱 Còn ${sec}s (Cần múc nước)"
                                }
                                else -> {
                                    enabled = false
                                    "🌿 Đã tưới • ${sec}s"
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
            if (panel != null || workingPlot >= 0) return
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
                            notice("💧 Đã tưới nước! Còn ${newSec}s (+6 XP).")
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
            if (panel != null) return false
            // Instant zero-latency tap response during fishing bite timing bar!
            if (e.actionMasked == MotionEvent.ACTION_DOWN && isFishing()) {
                performClick()
                resolveFishingTap()
                return true
            }
            if (e.actionMasked == MotionEvent.ACTION_UP && workingPlot < 0 && !isFishing() && width > 0 && height > 0) {
                performClick()
                val wx = s2wx(e.x)
                val wy = s2wy(e.y)

                // Direct tap on locked expansion zone -> open unlock sheet if close, else prompt joystick
                val hitLocked = zoneAnchors.firstOrNull {
                    it.zone !in state.unlockedZones && abs(wx - it.cx) <= 185f && abs(wy - it.cy) <= 95f
                }
                if (hitLocked != null) {
                    if (hypot(hitLocked.cx - playerWx, hitLocked.cy - playerWy) <= 240f) {
                        openUnlockZoneSheet(hitLocked.zone)
                    } else {
                        notice("🕹️ Dùng joystick đi lại gần ${hitLocked.zone.title} để mở khóa!")
                    }
                    return true
                }

                // Direct tap on landmark -> interact only if already nearby (joystick-only movement!)
                val hitLm = Landmark.entries.firstOrNull { hypot(wx - it.wx, wy - it.wy) <= 115f }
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

        private fun drawPerimeterFenceRail(c: Canvas, wx1: Float, wy1: Float, wx2: Float, wy2: Float, scale: Float) {
            val x1 = w2sx(wx1); val y1 = w2sy(wy1)
            val x2 = w2sx(wx2); val y2 = w2sy(wy2)
            shapePaint.style = Paint.Style.STROKE
            shapePaint.strokeCap = Paint.Cap.ROUND
            shapePaint.color = 0x3C261A0E
            shapePaint.strokeWidth = 9f * scale
            c.drawLine(x1, y1 + 4f * scale, x2, y2 + 4f * scale, shapePaint)
            shapePaint.color = 0xFF7B4E2D.toInt()
            shapePaint.strokeWidth = 6.5f * scale
            c.drawLine(x1, y1 - 11f * scale, x2, y2 - 11f * scale, shapePaint)
            shapePaint.color = 0xFF9E6B40.toInt()
            shapePaint.strokeWidth = 6f * scale
            c.drawLine(x1, y1 - 24f * scale, x2, y2 - 24f * scale, shapePaint)

            val worldLen = hypot(wx2 - wx1, wy2 - wy1)
            val posts = (worldLen / 95f).toInt().coerceAtLeast(2)
            shapePaint.style = Paint.Style.FILL
            for (p in 0..posts) {
                val t = p.toFloat() / posts
                val px = x1 + (x2 - x1) * t
                val py = y1 + (y2 - y1) * t
                if (px < -40f || px > width + 40f || py < -60f || py > height + 60f) continue
                shapePaint.color = 0xFF5D3A1F.toInt()
                c.drawRoundRect(px - 5f * scale, py - 33f * scale, px + 5f * scale, py + 2f * scale, 2f * scale, 2f * scale, shapePaint)
                shapePaint.color = 0xFF8D5B34.toInt()
                c.drawRoundRect(px - 3.5f * scale, py - 32f * scale, px + 2f * scale, py, 2f * scale, 2f * scale, shapePaint)
            }
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val now = SystemClock.uptimeMillis()
            val dtSec = if (last == 0L) 0f else ((now - last).coerceIn(0L, 50L) / 1000f)
            last = now

            val scale = worldScale()
            val worldStep = dtSec * FarmerAnimator.UNIFIED_SCREEN_SPEED * 720f
            val busy = workingPlot >= 0 || isFishing()
            val steering = panel == null && !busy && (stickX != 0f || stickY != 0f)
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
                notice("⛏️ Đất đã tơi xốp! Chọn Gieo hạt để trồng cây.")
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

            // Auto-close NPC subtitle bar smoothly if player walks away with joystick
            if (subtitleBar != null && hypot(Landmark.MERCHANT.wx - playerWx, Landmark.MERCHANT.wy - playerWy) > 170f) {
                closeSubtitleBar()
            }

            // Smooth camera follow
            val camLerp = if (dtSec <= 0f) 1f else (dtSec * 9f).coerceIn(0.12f, 1f)
            camWx += (playerWx - camWx) * camLerp
            camWy += (playerWy - camWy) * camLerp

            // ======== 1. Seamless Hand-Painted Sunlit Grass Meadow ========
            shaderMatrix.reset()
            shaderMatrix.setScale(scale * 0.85f, scale * 0.85f)
            shaderMatrix.postTranslate(w2sx(0f), w2sy(0f))
            grassShader.setLocalMatrix(shaderMatrix)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), grassPaint)

            // ======== 2. Hand-Painted Flagstone Country Walkways ========
            shaderMatrix.reset()
            shaderMatrix.setScale(scale * 0.56f, scale * 0.56f)
            shaderMatrix.postTranslate(w2sx(0f), w2sy(0f))
            pathShader.setLocalMatrix(shaderMatrix)
            pathShape.reset()
            pathShape.moveTo(w2sx(-350f), w2sy(-115f))
            pathShape.lineTo(w2sx(0f), w2sy(-115f))
            pathShape.lineTo(w2sx(375f), w2sy(-110f))
            pathShape.lineTo(w2sx(560f), w2sy(-35f))
            pathShape.moveTo(w2sx(0f), w2sy(-160f))
            pathShape.lineTo(w2sx(0f), w2sy(25f))
            pathBorderPaint.strokeWidth = 62f * scale
            c.drawPath(pathShape, pathBorderPaint)
            pathPaint.strokeWidth = 50f * scale
            c.drawPath(pathShape, pathPaint)

            // ======== 3. Koi & Water-Lily Fishing Pond ========
            val fMinX = worldMinX - 44f
            val fMaxX = worldMaxX + 44f
            val fMinY = worldMinY - 44f
            val fMaxY = worldMaxY + 44f
            // Full Outer Perimeter Wooden Fence (Back + Left + Right)
            drawPerimeterFenceRail(c, fMinX, fMinY, fMaxX, fMinY, scale)
            drawPerimeterFenceRail(c, fMinX, fMinY, fMinX, fMaxY, scale)
            drawPerimeterFenceRail(c, fMaxX, fMinY, fMaxX, fMaxY, scale)

            val pondSx = w2sx(0f)
            val pondSy = w2sy(-265f)
            drawShadow(c, pondSx, pondSy + 8f * scale, 146f * scale, 58f * scale)
            drawAnchored(c, pondBmp, pondSx, pondSy, 320f * scale, footRatio = 0.60f)
            val glint = (sin(now / 520.0) * 0.5 + 0.5).toFloat()
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = Color.argb((75 + glint * 115).toInt(), 255, 255, 240)
            c.drawOval(pondSx - 42f * scale, pondSy - 20f * scale, pondSx - 18f * scale, pondSy - 13f * scale, shapePaint)
            c.drawOval(pondSx + 20f * scale, pondSy - 4f * scale, pondSx + 40f * scale, pondSy + 3f * scale, shapePaint)

            // ======== 3b. Lush Organic Wildflower & Garden Flower Beds ========
            for (fc in farmFlowerBeds) {
                val fx = w2sx(fc.wx)
                val fy = w2sy(fc.wy)
                if (fx in -100f..(width + 100f) && fy in -100f..(height + 100f)) {
                    WorldNatureRenderer.drawFlowerCluster(c, fc, fx, fy, scale, now)
                }
            }

            // ======== 4. Neat Flush Rectangular Plot Zones (1 Free + 3 Unlockable With Gold) ========
            val sway = sin(now / 720.0).toFloat()
            val zoneHalfW = bedStepX * 1.5f + 6f
            val zoneHalfH = bedStepY * 1.0f + 6f
            for (za in zoneAnchors) {
                val zLeft = w2sx(za.cx - zoneHalfW)
                val zTop = w2sy(za.cy - zoneHalfH)
                val zRight = w2sx(za.cx + zoneHalfW)
                val zBottom = w2sy(za.cy + zoneHalfH)
                if (zRight < -80f || zLeft > width + 80f || zBottom < -80f || zTop > height + 80f) continue

                if (za.zone in state.unlockedZones) {
                    // Clean straight garden stone edging tightly framing the 3x2 flush grid
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0x557B8D86
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 8f * scale, 8f * scale, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = 0x99CFDCD7.toInt()
                    shapePaint.strokeWidth = 2f * scale
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 8f * scale, 8f * scale, shapePaint)
                } else {
                    // Locked expansion meadow zone with straight 3x2 faint preview grid + price sign
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0x34E8EEEC
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 10f * scale, 10f * scale, shapePaint)
                    // Subtle faint grid lines previewing the 6 flush tiles waiting to be unlocked
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = 0x44FFFFFF
                    shapePaint.strokeWidth = 1.6f * scale
                    val midY = (zTop + zBottom) * 0.5f
                    c.drawLine(zLeft + 6f * scale, midY, zRight - 6f * scale, midY, shapePaint)
                    val thirdW = (zRight - zLeft) / 3f
                    c.drawLine(zLeft + thirdW, zTop + 6f * scale, zLeft + thirdW, zBottom - 6f * scale, shapePaint)
                    c.drawLine(zLeft + thirdW * 2f, zTop + 6f * scale, zLeft + thirdW * 2f, zBottom - 6f * scale, shapePaint)

                    lockedZoneDashPaint.strokeWidth = 3f * scale
                    c.drawRoundRect(zLeft, zTop, zRight, zBottom, 10f * scale, 10f * scale, lockedZoneDashPaint)

                    // Center lock sign pill
                    val scx = w2sx(za.cx)
                    val scy = w2sy(za.cy)
                    val tag = "🔒 ${za.zone.title}  •  ${za.zone.unlockCost} 🪙"
                    textPaint.textSize = 14f * scale
                    val tw = textPaint.measureText(tag) * 0.5f + 16f * scale
                    val th = 16f * scale
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = 0xECFFF9E6.toInt()
                    c.drawRoundRect(scx - tw, scy - th, scx + tw, scy + th, th, th, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = 0xFFB88746.toInt()
                    shapePaint.strokeWidth = 2f * scale
                    c.drawRoundRect(scx - tw, scy - th, scx + tw, scy + th, th, th, shapePaint)
                    textPaint.color = MintUi.TEXT_GOLD
                    c.drawText(tag, scx, scy - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint)
                }
            }

            // Draw straight edge-to-edge rectangular soil tiles:
            //   Untilled / Post-harvest = Light Gray-White (#E6ECEA)
            //   Tilled                  = Warm Plowed Brown (#8B5A34)
            //   Planted                 = Rich Fertile Brown (#7A4D2B / dark damp #533118 when watered)
            val tileHalfW = (bedStepX * 0.5f - 1.5f) * scale
            val tileHalfH = (bedStepY * 0.5f - 1.5f) * scale
            val tileRad = 3.5f * scale
            for (bed in beds) {
                if (!state.isPlotUnlocked(bed.index)) continue
                val bx = w2sx(bed.wx)
                val by = w2sy(bed.wy)
                if (bx < -140f || bx > width + 140f || by < -140f || by > height + 140f) continue

                val leftEdge = bx - tileHalfW
                val topEdge = by - tileHalfH
                val rightEdge = bx + tileHalfW
                val bottomEdge = by + tileHalfH

                val plot = state.plots[bed.index]
                val isTilled = bed.index in state.tilled

                when {
                    plot != null -> {
                        val isWet = plot.watered && plot.remainingSeconds(System.currentTimeMillis()) > 0L
                        shapePaint.style = Paint.Style.FILL
                        shapePaint.color = if (isWet) 0xFF533118.toInt() else 0xFF7B4E2C.toInt()
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                        // Subtle fertile soil ridges underneath the crops
                        shapePaint.color = if (isWet) 0xFF3E2310.toInt() else 0xFF633B1E.toInt()
                        for (rowIdx in -1..1) {
                            val ry = by + rowIdx * 16f * scale
                            c.drawRect(leftEdge + 6f * scale, ry - 2f * scale, rightEdge - 6f * scale, ry + 2f * scale, shapePaint)
                        }
                        shapePaint.style = Paint.Style.STROKE
                        shapePaint.color = if (isWet) 0xFF3A200E.toInt() else 0xFF5A361B.toInt()
                        shapePaint.strokeWidth = 2f * scale
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                    }
                    isTilled -> {
                        // Tilled warm brown earth ready for seeds
                        shapePaint.style = Paint.Style.FILL
                        shapePaint.color = 0xFF8B5A34.toInt()
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                        // Crisp horizontal plow furrows
                        shapePaint.style = Paint.Style.STROKE
                        shapePaint.strokeCap = Paint.Cap.ROUND
                        for (rowIdx in -1..1) {
                            val ry = by + rowIdx * 16f * scale
                            shapePaint.color = 0xFF5E381A.toInt()
                            shapePaint.strokeWidth = 4.2f * scale
                            c.drawLine(leftEdge + 11f * scale, ry, rightEdge - 11f * scale, ry, shapePaint)
                            shapePaint.color = 0x88BC885B.toInt()
                            shapePaint.strokeWidth = 2f * scale
                            c.drawLine(leftEdge + 12f * scale, ry - 3f * scale, rightEdge - 12f * scale, ry - 3f * scale, shapePaint)
                        }
                        shapePaint.color = 0xFF5A371B.toInt()
                        shapePaint.strokeWidth = 2f * scale
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                    }
                    else -> {
                        // Untilled or freshly harvested: crisp light gray-white resting soil tile!
                        shapePaint.style = Paint.Style.FILL
                        shapePaint.color = 0xFFE6ECEA.toInt()
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                        // Soft top bevel highlight for clean 2.5D depth
                        shapePaint.color = 0xFFF4F8F7.toInt()
                        c.drawRect(leftEdge + 2f * scale, topEdge + 2f * scale, rightEdge - 2f * scale, topEdge + 8f * scale, shapePaint)
                        // Tiny realistic pale pebbles/grain speckles
                        shapePaint.color = 0xFFC5D2CE.toInt()
                        c.drawCircle(bx - 24f * scale, by - 6f * scale, 2.4f * scale, shapePaint)
                        c.drawCircle(bx + 18f * scale, by + 11f * scale, 2.8f * scale, shapePaint)
                        c.drawCircle(bx + 6f * scale, by - 12f * scale, 2.0f * scale, shapePaint)
                        shapePaint.style = Paint.Style.STROKE
                        shapePaint.color = 0xFFB4C3BE.toInt()
                        shapePaint.strokeWidth = 2f * scale
                        c.drawRoundRect(leftEdge, topEdge, rightEdge, bottomEdge, tileRad, tileRad, shapePaint)
                    }
                }

                if (plot != null) {
                    val left = plot.remainingSeconds(System.currentTimeMillis())
                    val stage = when {
                        left == 0L -> 2
                        left < plot.crop.growSeconds / 2 -> 1
                        else -> 0
                    }
                    val offsets = listOf(-24f to -10f, 24f to -10f, -22f to 12f, 22f to 12f)
                    for ((idxC, off) in offsets.withIndex()) {
                        val cx = bx + off.first * scale
                        val cy = by + off.second * scale
                        val leafSway = sway * (if (idxC % 2 == 0) 2.2f else -2f) * scale
                        when (stage) {
                            0 -> {
                                shapePaint.style = Paint.Style.FILL
                                shapePaint.color = 0xFF4CAF50.toInt()
                                c.drawOval(cx - 7f * scale + leafSway, cy - 10f * scale, cx + 1f * scale + leafSway, cy - 2f * scale, shapePaint)
                                shapePaint.color = 0xFF81C784.toInt()
                                c.drawOval(cx - 1f * scale + leafSway, cy - 12f * scale, cx + 8f * scale + leafSway, cy - 3f * scale, shapePaint)
                            }
                            1 -> {
                                shapePaint.style = Paint.Style.FILL
                                shapePaint.color = 0xFF2E7D32.toInt()
                                c.drawCircle(cx - 6f * scale + leafSway, cy - 8f * scale, 8.5f * scale, shapePaint)
                                c.drawCircle(cx + 6f * scale + leafSway, cy - 8f * scale, 8.5f * scale, shapePaint)
                                shapePaint.color = 0xFF43A047.toInt()
                                c.drawCircle(cx + leafSway, cy - 13f * scale, 9.5f * scale, shapePaint)
                            }
                            else -> {
                                shapePaint.style = Paint.Style.FILL
                                shapePaint.color = 0xFF2E7D32.toInt()
                                c.drawCircle(cx - 7f * scale + leafSway, cy - 7f * scale, 9f * scale, shapePaint)
                                c.drawCircle(cx + 7f * scale + leafSway, cy - 7f * scale, 9f * scale, shapePaint)
                                shapePaint.color = 0xFF4CAF50.toInt()
                                c.drawCircle(cx + leafSway, cy - 11f * scale, 9.5f * scale, shapePaint)
                                textPaint.color = Color.WHITE
                                textPaint.textSize = 20f * scale
                                c.drawText(plot.crop.icon, cx + leafSway, cy - 3f * scale, textPaint)
                            }
                        }
                    }
                    if (left == 0L) {
                        val pulse = (sin(now / 300.0 + bed.index) * 0.5 + 0.5).toFloat()
                        shapePaint.style = Paint.Style.FILL
                        shapePaint.color = Color.argb((125 + pulse * 120).toInt(), 255, 241, 118)
                        c.drawCircle(bx - 16f * scale, by - 26f * scale, (2.6f + pulse * 2f) * scale, shapePaint)
                        c.drawCircle(bx + 18f * scale, by - 20f * scale, (2.2f + pulse * 1.8f) * scale, shapePaint)
                    } else if (plot.watered) {
                        textPaint.color = Color.WHITE
                        textPaint.textSize = 15f * scale
                        c.drawText("💧", bx, by - 24f * scale, textPaint)
                    }
                }
            }

            // Clean Landmark Interact Badges
            for (lm in Landmark.entries) {
                drawLandmarkBadge(c, lm, scale)
            }

            // ======== 5. Full Y-Depth Sorted Trees, Bushes, Structures & Player ========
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
                        if (tx in -260f..(width + 260f) && ty in -260f..(height + 300f)) {
                            drawShadow(c, tx + 8f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchored(c, oakTreeBmp, tx, ty, tw, 0.92f, item.flipped, sway * 0.65f)
                        }
                    }
                    1 -> {
                        val tx = w2sx(item.wx); val ty = w2sy(item.wy); val tw = item.widthWorld * scale
                        if (tx in -260f..(width + 260f) && ty in -260f..(height + 300f)) {
                            drawShadow(c, tx + 8f * scale, ty - 2f * scale, tw * 0.42f, tw * 0.16f)
                            drawAnchored(c, mapleTreeBmp, tx, ty, tw, 0.92f, item.flipped, sway * 0.8f)
                        }
                    }
                    2 -> {
                        val bx = w2sx(item.wx); val by = w2sy(item.wy); val bw = item.widthWorld * scale
                        if (bx in -150f..(width + 150f) && by in -150f..(height + 150f)) {
                            drawShadow(c, bx, by + 2f * scale, bw * 0.45f, bw * 0.19f)
                            drawAnchored(c, bushFlowersBmp, bx, by, bw, 0.86f, item.flipped, sway * 0.55f)
                        }
                    }
                    3 -> {
                        val kx = w2sx(item.wx); val ky = w2sy(item.wy); val kw = item.widthWorld * scale
                        if (kx in -320f..(width + 320f) && ky in -320f..(height + 320f)) {
                            drawShadow(c, kx, ky + 6f * scale, kw * 0.46f, kw * 0.18f)
                            drawAnchored(c, kitchenHouseBmp, kx, ky, kw, 0.88f)
                            shapePaint.style = Paint.Style.FILL
                            for (p in 0..2) {
                                val t = ((now / 2600.0 + p * 0.33) % 1.0).toFloat()
                                val smokeX = kx + kw * 0.22f + sin(t * 5f + p).toFloat() * 10f * scale
                                val smokeY = ky - kw * 0.72f - t * 65f * scale
                                shapePaint.color = Color.argb(((1f - t) * 110).toInt(), 255, 252, 245)
                                c.drawCircle(smokeX, smokeY, (7f + t * 13f) * scale, shapePaint)
                            }
                        }
                    }
                    4 -> {
                        val ox = w2sx(item.wx); val oy = w2sy(item.wy); val ow = item.widthWorld * scale
                        if (ox in -180f..(width + 180f) && oy in -180f..(height + 180f)) {
                            drawShadow(c, ox, oy + 4f * scale, ow * 0.42f, ow * 0.16f)
                            drawAnchored(c, orderBoardBmp, ox, oy, ow, 0.90f)
                        }
                    }
                    5 -> {
                        // Hand-painted 2.5D Stone Water Well
                        val wx = w2sx(item.wx); val wy = w2sy(item.wy); val ww = item.widthWorld * scale
                        if (wx in -200f..(width + 200f) && wy in -200f..(height + 200f)) {
                            drawShadow(c, wx, wy + 5f * scale, ww * 0.48f, ww * 0.18f)
                            drawAnchored(c, stoneWellBmp, wx, wy, ww, 0.90f)
                        }
                    }
                    7 -> {
                        // Stylish Preppy Village Merchant NPC (Anh Khôi) in Navy Blazer & Bowtie — interactive cat chat!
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
                        if (interactingNow) {
                            val bob = sin(now / 95.0).toFloat() * 2.5f * scale
                            motion.drawInteracting(c, px, py, charH, facingRight, bob)
                        } else {
                            motion.draw(c, px, py, charH, facingRight, 0f, isFishing())
                        }
                        if (workingPlot >= 0) {
                            c.save()
                            c.rotate((sin(now / 66.0) * 36).toFloat(), px, py - 32f * scale)
                            textPaint.color = Color.WHITE
                            textPaint.textSize = 32f * scale
                            c.drawText("⛏️", px + (if (facingRight) 28f else -28f) * scale, py - 18f * scale, textPaint)
                            c.restore()
                        } else if (isFishing()) {
                            // Draw curved wooden fishing rod held by player + fishing line + bobber in the Koi Pond!
                            val handX = px + (if (facingRight) 18f else -18f) * scale
                            val handY = py - charH * 0.44f
                            val rodFlex = if (fishPhase == FishingPhase.BITE_TIMING) sin(now / 45.0).toFloat() * 8f * scale else sin(now / 360.0).toFloat() * 2f * scale
                            val tipX = w2sx(0f) + (if (facingRight) -10f else 10f) * scale
                            val tipY = w2sy(-255f) - 72f * scale + rodFlex
                            val bobberX = w2sx(0f)
                            val bobberDip = if (fishPhase == FishingPhase.BITE_TIMING) (8f + abs(sin(now / 55.0).toFloat()) * 7f) * scale else sin(now / 300.0).toFloat() * 2.5f * scale
                            val bobberY = w2sy(-258f) + bobberDip

                            // Curved bamboo/wood fishing rod
                            pathShape.reset()
                            pathShape.moveTo(handX, handY)
                            pathShape.quadTo((handX + tipX) * 0.5f, minOf(handY, tipY) - 34f * scale, tipX, tipY)
                            shapePaint.style = Paint.Style.STROKE
                            shapePaint.strokeCap = Paint.Cap.ROUND
                            shapePaint.color = 0xFF6D4C2D.toInt()
                            shapePaint.strokeWidth = 4.2f * scale
                            c.drawPath(pathShape, shapePaint)
                            shapePaint.color = 0xFFB6834D.toInt()
                            shapePaint.strokeWidth = 2.2f * scale
                            c.drawPath(pathShape, shapePaint)

                            // Taut fishing line into the pond
                            shapePaint.color = 0xDDECF7FF.toInt()
                            shapePaint.strokeWidth = 1.6f * scale
                            c.drawLine(tipX, tipY, bobberX, bobberY, shapePaint)

                            // Expanding water ripples around bobber
                            val ripT = ((now % 900L) / 900f)
                            shapePaint.color = Color.argb(((1f - ripT) * 180).toInt(), 255, 255, 255)
                            shapePaint.strokeWidth = (if (fishPhase == FishingPhase.BITE_TIMING) 2.8f else 1.8f) * scale
                            val ripR = (8f + ripT * (if (fishPhase == FishingPhase.BITE_TIMING) 32f else 18f)) * scale
                            c.drawOval(bobberX - ripR, bobberY - ripR * 0.45f, bobberX + ripR, bobberY + ripR * 0.45f, shapePaint)

                            // Red & white fishing float bobber
                            shapePaint.style = Paint.Style.FILL
                            shapePaint.color = 0xFFE53935.toInt()
                            c.drawCircle(bobberX, bobberY - 3f * scale, 5.5f * scale, shapePaint)
                            shapePaint.color = Color.WHITE
                            c.drawCircle(bobberX, bobberY + 2f * scale, 4.5f * scale, shapePaint)
                        }
                    }
                }
            }

            // Front South Perimeter Wooden Fence (encloses entire farm boundary)
            drawPerimeterFenceRail(c, fMinX, fMaxY, fMaxX, fMaxY, scale)

            // ======== 6. Interactive Fishing Bite Timing Bar Overlay ========
            if (fishPhase == FishingPhase.BITE_TIMING) {
                val barW = 260f * scale
                val barH = 26f * scale
                val barLeft = width * 0.5f - barW * 0.5f
                val barTop = height * 0.20f
                val barRight = barLeft + barW
                val barBottom = barTop + barH

                // Prompt banner above bar
                textPaint.textSize = 15f * scale
                val prompt = "❗ CÁ CẮN CÂU! CHẠM MÀN HÌNH!"
                val pw = textPaint.measureText(prompt) * 0.5f + 16f * scale
                shapePaint.style = Paint.Style.FILL
                shapePaint.color = 0xE6EF6C57.toInt()
                c.drawRoundRect(width * 0.5f - pw, barTop - 36f * scale, width * 0.5f + pw, barTop - 8f * scale, 12f * scale, 12f * scale, shapePaint)
                textPaint.color = Color.WHITE
                c.drawText(prompt, width * 0.5f, barTop - 17f * scale, textPaint)

                // Dark track background
                shapePaint.color = 0xDD13352E.toInt()
                c.drawRoundRect(barLeft, barTop, barRight, barBottom, barH * 0.5f, barH * 0.5f, shapePaint)

                // Glowing green target sweet-spot zone
                val sweetL = barLeft + fishSweetStart * barW
                val sweetR = sweetL + fishSweetWidth * barW
                shapePaint.color = 0xFF26D07C.toInt()
                c.drawRoundRect(sweetL, barTop + 3f * scale, sweetR, barBottom - 3f * scale, 8f * scale, 8f * scale, shapePaint)
                shapePaint.color = 0x88B9F6CA.toInt()
                c.drawRoundRect(sweetL + 4f * scale, barTop + 5f * scale, sweetR - 4f * scale, barTop + barH * 0.45f, 5f * scale, 5f * scale, shapePaint)

                // Crisp white bar border
                shapePaint.style = Paint.Style.STROKE
                shapePaint.color = Color.WHITE
                shapePaint.strokeWidth = 2.6f * scale
                c.drawRoundRect(barLeft, barTop, barRight, barBottom, barH * 0.5f, barH * 0.5f, shapePaint)

                // Moving power needle cursor
                val curX = barLeft + fishCursor * barW
                shapePaint.style = Paint.Style.FILL
                shapePaint.color = 0xFFFFEB3B.toInt()
                c.drawRoundRect(curX - 4.5f * scale, barTop - 5f * scale, curX + 4.5f * scale, barBottom + 5f * scale, 4f * scale, 4f * scale, shapePaint)
                shapePaint.style = Paint.Style.STROKE
                shapePaint.color = 0xFF5D4037.toInt()
                shapePaint.strokeWidth = 2f * scale
                c.drawRoundRect(curX - 4.5f * scale, barTop - 5f * scale, curX + 4.5f * scale, barBottom + 5f * scale, 4f * scale, 4f * scale, shapePaint)
            }

            // ======== 7. World-Space Flower Butterflies, Cozy Lanterns & Dynamic Weather/Time ========
            for (bf in farmButterflies) {
                WorldNatureRenderer.drawWorldButterfly(c, bf, ::w2sx, ::w2sy, width, height, scale, now)
            }
            if (AtmosphereEngine.currentTimeAtmosphere().warmLanterns) {
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(385f), w2sy(-210f), 115f * scale, now)
                AtmosphereEngine.drawWarmLanternHalo(c, w2sx(595f), w2sy(-115f), 82f * scale, now)
            }
            AtmosphereEngine.drawOutdoorAtmosphere(c, width, height, scale, now)
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = 0x48FFF9C4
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
