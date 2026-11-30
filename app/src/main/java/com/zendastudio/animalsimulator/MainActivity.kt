package com.zendastudio.animalsimulator

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), LivingRoomGameView.GameEventListener {

    private enum class ModalMode {
        SHOP,
        BAG,
        WARDROBE
    }

    private lateinit var dbHelper: GameDatabaseHelper
    private lateinit var gameView: LivingRoomGameView
    private lateinit var joystick360: Joystick360View
    private lateinit var tvGold: TextView
    private lateinit var tvCatStatus: TextView
    private lateinit var tvLevelQuest: TextView
    private lateinit var btnExitBathroom: View
    private lateinit var btnBag: TextView
    private lateinit var btnWardrobe: TextView
    private lateinit var btnEditRoom: TextView
    private lateinit var btnToggleBorder: TextView
    private lateinit var btnZoomReset: TextView
    private lateinit var layoutPlacementBar: LinearLayout


    // Cat Info Card Popup Views
    private lateinit var cardCatInfo: View
    private lateinit var tvInfoDirtiness: TextView
    private lateinit var tvInfoHealth: TextView
    private lateinit var tvInfoHunger: TextView
    private lateinit var pbDirtiness: ProgressBar
    private lateinit var pbHealth: ProgressBar
    private lateinit var pbHunger: ProgressBar

    // Visual Icon-Only Tabbed Grid Modal Views
    private lateinit var cardShopModal: View
    private lateinit var tvShopModalTitle: TextView
    private lateinit var tvShopModalGold: TextView
    private lateinit var layoutShopTabs: View
    private lateinit var tabCatToys: TextView
    private lateinit var tabPlants: TextView
    private lateinit var tabElectronics: TextView
    private lateinit var tabHousehold: TextView
    private lateinit var gridShopItems: GridView

    private var modalMode = ModalMode.SHOP
    private var currentShopCategory = ShopCategory.CAT_TOYS
    private var currentWardrobeTabIndex = 0 // 0=Fur Color (🎨), 1=Hats (👑), 2=Glasses (🕶️), 3=Neck/Back (🎀)

    private var avatarRes = R.drawable.farm_farmer
    private var goldCount = 600
    private var farmState = FarmState()
    private var farmScreen: FarmScreen? = null
    private val farmBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { farmScreen?.back() }
    }
    private val bagInventory = LinkedHashMap<GameItemType, Int>()
    private val unlockedCosmetics = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, farmBack)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        dbHelper = GameDatabaseHelper(this)

        gameView = findViewById(R.id.gameView)
        joystick360 = findViewById(R.id.joystick360)
        tvGold = findViewById(R.id.tvGold)
        tvCatStatus = findViewById(R.id.tvCatStatus)
        tvLevelQuest = findViewById(R.id.tvLevelQuest)
        btnExitBathroom = findViewById(R.id.btnExitBathroom)
        btnBag = findViewById(R.id.btnBag)
        btnWardrobe = findViewById(R.id.btnWardrobe)
        btnEditRoom = findViewById(R.id.btnEditRoom)
        btnToggleBorder = findViewById(R.id.btnToggleBorder)
        btnZoomReset = findViewById(R.id.btnZoomReset)
        layoutPlacementBar = findViewById(R.id.layoutPlacementBar)


        // Cat Info Panel bindings
        cardCatInfo = findViewById(R.id.cardCatInfo)
        tvInfoDirtiness = findViewById(R.id.tvInfoDirtiness)
        tvInfoHealth = findViewById(R.id.tvInfoHealth)
        tvInfoHunger = findViewById(R.id.tvInfoHunger)
        pbDirtiness = findViewById(R.id.pbDirtiness)
        pbHealth = findViewById(R.id.pbHealth)
        pbHunger = findViewById(R.id.pbHunger)

        // Shop & Bag & Wardrobe Visual Grid Modal bindings
        cardShopModal = findViewById(R.id.cardShopModal)
        tvShopModalTitle = findViewById(R.id.tvShopModalTitle)
        tvShopModalGold = findViewById(R.id.tvShopModalGold)
        layoutShopTabs = findViewById(R.id.layoutShopTabs)
        tabCatToys = findViewById(R.id.tabCatToys)
        tabPlants = findViewById(R.id.tabPlants)
        tabElectronics = findViewById(R.id.tabElectronics)
        tabHousehold = findViewById(R.id.tabHousehold)
        gridShopItems = findViewById(R.id.gridShopItems)

        gameView.eventListener = this

        // Load persisted data from SQLite Database
        loadAllStateFromDatabase()
        val preferences = getSharedPreferences("avatar", MODE_PRIVATE)
        fun choose(female: Boolean) {
            avatarRes = if (female) R.drawable.farmer_female else R.drawable.farm_farmer
            gameView.chooseAvatar(avatarRes)
            preferences.edit().putBoolean("female", female).apply()
        }
        choose(preferences.getBoolean("female", false))
        if (savedInstanceState == null) {
            val choices = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER }
            val picker = androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Chọn nhân vật của bạn").setView(choices).setCancelable(false).create()
            for (female in listOf(false,true)) {
                val label = if (female) "Nữ" else "Nam"
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
                    setOnClickListener { choose(female); picker.dismiss() }
                    isFocusable = true; contentDescription = label
                }
                val portrait = android.widget.ImageView(this).apply {
                    setImageResource(if (female) R.drawable.farmer_female else R.drawable.farm_farmer)
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                }
                card.addView(portrait,LinearLayout.LayoutParams(-1,(resources.displayMetrics.density*124).toInt()))
                card.addView(TextView(this).apply { text = label; textSize = 20f })
                choices.addView(card,LinearLayout.LayoutParams(0,-2,1f))
            }
            picker.show()
        }

        // Connect 360-degree virtual joystick
        joystick360.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                gameView.setJoystickInput(dx, dy, strength)
                if (strength <= 0.05f) {
                    savePlayerStateToDatabase()
                }
            }
        }

        // Top Gold pill & Story/Level pill -> open Story Journal & Orders Hub
        findViewById<View>(R.id.btnGoldPill).setOnClickListener {
            openStoryAndVillageHub()
        }
        findViewById<View>(R.id.btnQuestPill).setOnClickListener {
            openStoryAndVillageHub()
        }

        // Top Cat Status pill (tap to open Cat Info panel)
        findViewById<View>(R.id.btnCatStatusPill).setOnClickListener {
            showCatInfoCard(focusCamera = true)
        }

        // Exit Sub-Room button -> returns to Living Room
        btnExitBathroom.setOnClickListener {
            gameView.switchToRoom(RoomType.LIVING_ROOM, 0.50f, 0.62f, false)
            savePlayerStateToDatabase()
        }

        // Zoom In / Zoom Out / Reset buttons
        findViewById<View>(R.id.btnZoomIn).setOnClickListener {
            gameView.zoomIn()
            savePlayerStateToDatabase()
        }
        findViewById<View>(R.id.btnZoomOut).setOnClickListener {
            gameView.zoomOut()
            savePlayerStateToDatabase()
        }
        btnZoomReset.setOnClickListener {
            gameView.resetZoom()
            savePlayerStateToDatabase()
        }

        // Rotate screen button
        findViewById<View>(R.id.btnRotateScreen).setOnClickListener {
            val currentOrientation = resources.configuration.orientation
            requestedOrientation = if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }

        // Left border icon buttons: Bag (🎒), Cat Wardrobe (👕), Edit Room (🪑), Floor Border (📐)
        btnBag.setOnClickListener { openVisualBagModal() }
        btnWardrobe.setOnClickListener { openVisualWardrobeModal(0) }
        btnEditRoom.setOnClickListener { gameView.toggleEditMode() }
        btnToggleBorder.setOnClickListener {
            gameView.toggleFloorBorder()
        }

        // Right border icon buttons: Shopping (🛒), Farm (🌾), Story & Rooms (📖)
        findViewById<View>(R.id.btnShop).setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Cửa hàng")
                .setItems(arrayOf("🛋️  Nội thất", "🥣  Thức ăn cho mèo", "🗺️  Mở rộng & Đi tới Phòng")) { _, i ->
                    when (i) {
                        0 -> openVisualShopModal(ShopCategory.CAT_TOYS)
                        1 -> buyFood()
                        else -> openRoomTravelDialog()
                    }
                }.show()
        }
        findViewById<View>(R.id.btnFarm).setOnClickListener { openFarm() }
        findViewById<View>(R.id.btnStoryHud).setOnClickListener { openStoryAndVillageHub() }

        // Cat Info Panel buttons
        findViewById<View>(R.id.btnCloseCatInfo).setOnClickListener {
            cardCatInfo.visibility = View.GONE
        }
        findViewById<View>(R.id.btnInfoOpenWardrobe).setOnClickListener {
            cardCatInfo.visibility = View.GONE
            openVisualWardrobeModal(0)
        }
        findViewById<View>(R.id.btnInfoGoBathRoom).setOnClickListener {
            cardCatInfo.visibility = View.GONE
            gameView.switchToRoom(RoomType.BATH_ROOM, 0.48f, 0.68f, false)
            savePlayerStateToDatabase()
        }

        // Modal Tabs & Close button
        findViewById<View>(R.id.btnCloseShopModal).setOnClickListener {
            cardShopModal.visibility = View.GONE
        }
        tabCatToys.setOnClickListener {
            if (modalMode == ModalMode.WARDROBE) selectWardrobeTab(0)
            else selectShopCategoryTab(ShopCategory.CAT_TOYS)
        }
        tabPlants.setOnClickListener {
            if (modalMode == ModalMode.WARDROBE) selectWardrobeTab(1)
            else selectShopCategoryTab(ShopCategory.PLANTS)
        }
        tabElectronics.setOnClickListener {
            if (modalMode == ModalMode.WARDROBE) selectWardrobeTab(2)
            else selectShopCategoryTab(ShopCategory.ELECTRONICS)
        }
        tabHousehold.setOnClickListener {
            if (modalMode == ModalMode.WARDROBE) selectWardrobeTab(3)
            else selectShopCategoryTab(ShopCategory.HOUSEHOLD)
        }

        // Placement toolbar icon buttons
        findViewById<View>(R.id.btnItemSmaller).setOnClickListener { gameView.resizeSelectedItem(-PlacedItem.SIZE_STEP) }
        findViewById<View>(R.id.btnItemLarger).setOnClickListener { gameView.resizeSelectedItem(PlacedItem.SIZE_STEP) }
        findViewById<View>(R.id.btnRotateItem).setOnClickListener {
            gameView.rotateSelectedPlacedItem()
        }
        findViewById<View>(R.id.btnStoreItem).setOnClickListener {
            gameView.removeSelectedPlacedItemToBag()
        }
        findViewById<View>(R.id.btnDoneEdit).setOnClickListener {
            gameView.toggleEditMode(false)
        }

        updateGoldUi()
        updateCatStatusUi(
            gameView.catState,
            gameView.dirtiness,
            gameView.health,
            gameView.hungerLevel
        )
    }

    private fun loadAllStateFromDatabase() {
        val savedPlayer = dbHelper.loadPlayerState()
        farmState = dbHelper.loadFarmState()
        gameView.foodStock = farmState
        gameView.onBowlTapped = ::fillFoodBowl
        val savedBag = dbHelper.loadBagInventory()
        val savedPlaced = dbHelper.loadPlacedItems()
        val savedCosmetics = dbHelper.loadUnlockedCosmetics()

        goldCount = savedPlayer.gold
        bagInventory.clear()
        bagInventory.putAll(savedBag)
        unlockedCosmetics.clear()
        unlockedCosmetics.addAll(savedCosmetics)
        gameView.loadFromSavedState(savedPlayer, savedPlaced)
    }

    private fun savePlayerStateToDatabase() {
        dbHelper.saveFarmAndPlayer(
            farmState,
            SavedPlayerState(
                gold = goldCount,
                currentRoom = gameView.currentRoom,
                catRoom = gameView.catRoom,
                playerU = gameView.playerU,
                playerV = gameView.playerV,
                carried = gameView.carried,
                catU = gameView.catU,
                catV = gameView.catV,
                facingLeft = gameView.facingLeft,
                dirtiness = gameView.dirtiness,
                health = gameView.health,
                hungerLevel = gameView.hungerLevel,
                happiness = gameView.happiness,
                energy = gameView.energy,
                zoomScale = gameView.currentZoom,
                furColor = gameView.furColor,
                equippedHat = gameView.equippedHat,
                equippedGlasses = gameView.equippedGlasses,
                equippedNeck = gameView.equippedNeck,
                equippedBack = gameView.equippedBack
            )
        )
    }

    override fun onPause() {
        super.onPause()
        savePlayerStateToDatabase()
    }

    private fun closeFarm() {
        val screen = farmScreen ?: return
        (screen.parent as? ViewGroup)?.removeView(screen)
        findViewById<View>(R.id.main).visibility = View.VISIBLE
        androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        farmScreen = null
        farmBack.isEnabled = false
    }

    private fun openFarm() {
        if (farmScreen != null) return
        cardShopModal.visibility = View.GONE
        cardCatInfo.visibility = View.GONE
        gameView.setJoystickInput(0f, 0f, 0f)
        farmScreen = FarmScreen(
            context = this,
            avatarRes = avatarRes,
            state = farmState,
            gold = { goldCount },
            placedItemsProvider = { gameView.allPlacedItems },
            onPlant = { index, crop ->
                val planted = farmState.plant(index, crop, goldCount, System.currentTimeMillis())
                if (planted) {
                    goldCount -= crop.seedPrice
                    updateGoldUi()
                    savePlayerStateToDatabase()
                }
                planted
            },
            onRewardGold = { earned ->
                goldCount += earned
                updateGoldUi()
            },
            onClaimChapterReward = { claim ->
                applyChapterRewardClaim(claim)
            },
            onChanged = {
                updateQuestHudUi()
                savePlayerStateToDatabase()
            },
            onExit = {
                updateGoldUi()
                updateQuestHudUi()
                gameView.invalidate()
                closeFarm()
            }
        ).also { screen ->
            findViewById<View>(R.id.main).visibility = View.GONE
            findViewById<ViewGroup>(android.R.id.content).addView(screen, ViewGroup.LayoutParams(-1,-1))
            androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            farmBack.isEnabled = true
        }
    }

    // ---- 1) Visual Icon-Only Shopping Modal (🛒) ----

    private fun buyFood() {
        val meals = FarmMeal.entries.filter { it.minLevel <= farmState.level }
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Thức ăn • 🪙 $goldCount")
            .setItems(meals.map { "${it.icon} ${it.title} (-${it.nutrition} đói) • ${it.price} vàng" }.toTypedArray()) { _, i ->
                val meal = meals[i]
                val message = if (goldCount >= meal.price) {
                    goldCount -= meal.price
                    farmState.meals[meal] = (farmState.meals[meal] ?: 0) + 1
                    updateGoldUi()
                    savePlayerStateToDatabase()
                    "Đã thêm ${meal.title} vào kho."
                } else "Không đủ vàng."
                android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Đóng",null).show()
    }

    private fun fillFoodBowl(bowl: PlacedItem) {
        val available = FarmMeal.entries.filter { (farmState.meals[it] ?: 0) > 0 }
        val menu = androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Thêm thức ăn vào bát")
        if (available.isEmpty()) {
            menu.setMessage("Kho hết thức ăn. Nấu ở nông trại hoặc mua trong cửa hàng.")
                .setPositiveButton("Mua thức ăn") { _, _ -> buyFood() }
                .setNeutralButton("🌾 Ra Nông trại") { _, _ -> openFarm() }
        } else {
            menu.setItems(available.map { "${it.icon} ${it.title} ×${farmState.meals[it]}" }.toTypedArray()) { _, i ->
                if (bowl in gameView.allPlacedItems && farmState.fillBowl(bowl.uid,available[i])) {
                    updateQuestHudUi()
                    savePlayerStateToDatabase()
                    gameView.invalidate()
                }
            }
        }
        menu.setNegativeButton("Đóng",null).show()
    }

    private fun applyChapterRewardClaim(claim: ChapterRewardClaim) {
        goldCount += claim.goldEarned
        claim.bonusItems.forEach { (itemType, qty) ->
            val newQty = (bagInventory[itemType] ?: 0) + qty
            bagInventory[itemType] = newQty
            dbHelper.saveBagItemQuantity(itemType, newQty)
        }
        claim.unlockedCosmetics.forEach { cid ->
            unlockedCosmetics.add(cid)
            dbHelper.unlockCosmetic(cid)
        }
        updateGoldUi()
        updateQuestHudUi()
        savePlayerStateToDatabase()
        gameView.invalidate()
    }

    private fun openStoryAndVillageHub() {
        farmState.ensureOrdersFilled()
        val placed = gameView.allPlacedItems
        val chapter = StoryProgression.currentChapter(farmState)
        val sb = StringBuilder()
        sb.append("⭐ Cấp độ Gắn kết: Lv.${farmState.level} (${farmState.xp}/${farmState.xpForNextLevel()} XP)\n")
        sb.append("🪙 Vàng hiện có: $goldCount   •   📦 Đơn đã giao: ${farmState.ordersCompleted}\n\n")

        val canClaimChapter = StoryProgression.canClaimCurrentChapter(farmState, placed)
        val canClaimPrestige = StoryProgression.canClaimPrestigeChest(farmState)

        if (chapter != null) {
            sb.append("${chapter.icon} ${chapter.title}\n")
            sb.append("${chapter.narrator}: “${chapter.storyText}”\n\n")
            chapter.evaluateGoals(farmState, placed).forEach { g ->
                val mark = if (g.completed) "✅" else "⬜"
                sb.append("$mark ${g.icon} ${g.description}: ${g.current}/${g.target}\n")
            }
            sb.append("\n🎁 Thưởng chương: ${chapter.rewardLabel}")
        } else {
            val nextTarget = StoryProgression.nextPrestigeTarget(farmState)
            sb.append("👑 Danh hiệu: Chủ Trang Trại Huyền Thoại!\n")
            sb.append("Bạn đã hoàn tất 5 Chương truyện. Hoàn thành mỗi 5 Đơn hàng Làng Mèo để nhận Rương Mùa Vụ!\n")
            sb.append("📦 Tiến độ Rương tiếp theo: ${farmState.ordersCompleted}/$nextTarget đơn")
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("📖 Nhật Ký Làng Mèo")
            .setMessage(sb.toString())

        if (canClaimChapter) {
            dialog.setPositiveButton("🎉 Nhận thưởng Chương!") { _, _ ->
                val claimed = StoryProgression.claimCurrentChapter(farmState, placed)
                if (claimed != null) {
                    applyChapterRewardClaim(claimed)
                    android.widget.Toast.makeText(
                        this,
                        "🎊 Hoàn thành ${claimed.chapterTitle}! ${claimed.summaryText}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    openStoryAndVillageHub()
                }
            }
        } else if (canClaimPrestige) {
            dialog.setPositiveButton("🎁 Mở Rương (+350🪙)") { _, _ ->
                val claimed = StoryProgression.claimPrestigeChest(farmState)
                if (claimed != null) {
                    applyChapterRewardClaim(claimed)
                    android.widget.Toast.makeText(this, "🎉 Đã nhận Rương Mùa Vụ!", android.widget.Toast.LENGTH_SHORT).show()
                    openStoryAndVillageHub()
                }
            }
        } else {
            dialog.setPositiveButton("📋 Đơn hàng Làng") { _, _ ->
                openHouseOrdersDialog()
            }
        }

        dialog.setNeutralButton("🗺️ Các Phòng") { _, _ ->
            openRoomTravelDialog()
        }
        dialog.setNegativeButton("🌾 Ra Nông Trại") { _, _ ->
            openFarm()
        }
        dialog.show()
    }

    private fun openHouseOrdersDialog() {
        farmState.ensureOrdersFilled()
        val labels = farmState.activeOrders.map { order ->
            val status = if (order.canFulfill(farmState)) "✅ Giao ngay" else "⏳ Chưa đủ"
            "${order.npcIcon} ${order.npcName} (+${order.rewardGold}🪙 +${order.rewardXp}XP)\nCần: ${order.summaryRequirements(farmState)} [$status]"
        }.toTypedArray()

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("📋 Đơn Hàng Làng Mèo • Đã giao ${farmState.ordersCompleted}")
            .setItems(labels) { _, idx ->
                val order = farmState.activeOrders.getOrNull(idx) ?: return@setItems
                if (order.canFulfill(farmState)) {
                    val res = StoryProgression.deliverOrder(farmState, idx)
                    if (res != null) {
                        addGold(res.goldEarned)
                        updateQuestHudUi()
                        savePlayerStateToDatabase()
                        val lvlUp = if (res.levelsGained > 0) " 🎉 Lên Cấp ${farmState.level}!" else ""
                        android.widget.Toast.makeText(
                            this,
                            "🚚 Đã giao đơn cho ${res.order.npcName}: +${res.goldEarned}🪙 +${res.xpEarned}XP!$lvlUp",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    android.widget.Toast.makeText(
                        this,
                        "Chưa đủ nguyên liệu! Hãy ra Nông trại 🌾 trồng cây, câu cá hoặc nấu món ăn nhé.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setPositiveButton("🌾 Ra Nông Trại") { _, _ -> openFarm() }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun openRoomTravelDialog() {
        val rooms = RoomType.entries
        val items = rooms.map { room ->
            val currentTag = if (gameView.currentRoom == room) " (Đang ở đây)" else ""
            if (farmState.isRoomUnlocked(room)) {
                "${room.icon}  ${room.title}$currentTag"
            } else {
                "🔒 ${room.icon}  ${room.title} — Mở miễn phí ở Chương ${room.unlockChapterHint} hoặc ${room.unlockGoldCost} 🪙"
            }
        }.toTypedArray()

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("🗺️ Sơ Đồ Biệt Thự Mèo")
            .setItems(items) { _, idx ->
                val chosen = rooms[idx]
                if (farmState.isRoomUnlocked(chosen)) {
                    gameView.switchToRoom(chosen, 0.50f, 0.62f, false)
                    updateQuestHudUi()
                    savePlayerStateToDatabase()
                } else {
                    onLockedRoomTapped(chosen)
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    override fun onLockedRoomTapped(room: RoomType) {
        val chapterMsg = if (room.unlockChapterHint > 0) {
            "Bạn có thể mở miễn phí khi hoàn thành Chương ${room.unlockChapterHint} trong Nhật ký Làng Mèo, hoặc mở khóa sớm ngay bây giờ bằng ${room.unlockGoldCost} 🪙."
        } else {
            "Mở khóa phòng này với ${room.unlockGoldCost} 🪙."
        }
        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("🔒 ${room.icon} ${room.title} đang khóa")
            .setMessage("$chapterMsg\n\nSố vàng hiện có: 🪙 $goldCount")
            .setNeutralButton("📖 Xem Cốt truyện") { _, _ -> openStoryAndVillageHub() }
            .setNegativeButton("Để sau", null)

        if (goldCount >= room.unlockGoldCost) {
            builder.setPositiveButton("🔓 Mở ngay (${room.unlockGoldCost} 🪙)") { _, _ ->
                val spent = farmState.unlockRoomWithGold(room, goldCount)
                if (spent != null) {
                    goldCount -= spent
                    updateGoldUi()
                    gameView.switchToRoom(room, 0.50f, 0.62f, false)
                    updateQuestHudUi()
                    savePlayerStateToDatabase()
                    android.widget.Toast.makeText(
                        this,
                        "🎉 Đã mở khóa ${room.icon} ${room.title}!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            builder.setPositiveButton("🌾 Kiếm vàng ở Nông trại") { _, _ -> openFarm() }
        }
        builder.show()
    }

    private fun openVisualShopModal(category: ShopCategory) {
        modalMode = ModalMode.SHOP
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "🛒"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.VISIBLE
        tabCatToys.text = "🐾"
        tabPlants.text = "🪴"
        tabElectronics.text = "📺"
        tabHousehold.text = "🛋️"
        selectShopCategoryTab(category)
    }

    private fun selectShopCategoryTab(category: ShopCategory) {
        currentShopCategory = category
        val tabs = mapOf(
            ShopCategory.CAT_TOYS to tabCatToys,
            ShopCategory.PLANTS to tabPlants,
            ShopCategory.ELECTRONICS to tabElectronics,
            ShopCategory.HOUSEHOLD to tabHousehold
        )
        for ((cat, tabView) in tabs) {
            tabView.setBackgroundResource(
                if (cat == category) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected
            )
        }
        val itemsInCategory = GameItemType.entries.filter { it.category == category }
        gridShopItems.adapter = ShopGridAdapter(itemsInCategory)
    }

    // ---- 2) Visual Icon-Only Bag Modal (🎒) ----

    private fun openVisualBagModal() {
        modalMode = ModalMode.BAG
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "🎒"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.GONE

        val ownedItems = bagInventory.entries.filter { it.value > 0 }.map { it.key }
        gridShopItems.adapter = BagGridAdapter(ownedItems)
    }

    // ---- 3) Visual Icon-Only Cat Fashion & Fur Color Wardrobe Modal (👕) ----

    private fun openVisualWardrobeModal(tabIndex: Int) {
        modalMode = ModalMode.WARDROBE
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "👕"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.VISIBLE
        tabCatToys.text = "🎨"
        tabPlants.text = "👑"
        tabElectronics.text = "🕶️"
        tabHousehold.text = "🎀"
        selectWardrobeTab(tabIndex)
    }

    private fun selectWardrobeTab(tabIndex: Int) {
        currentWardrobeTabIndex = tabIndex
        val tabViews = listOf(tabCatToys, tabPlants, tabElectronics, tabHousehold)
        tabViews.forEachIndexed { idx, tv ->
            tv.setBackgroundResource(
                if (idx == tabIndex) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected
            )
        }

        if (tabIndex == 0) {
            // Fur colors tab (🎨)
            gridShopItems.adapter = FurColorGridAdapter(CatFurColor.entries)
        } else {
            // Outfits tab: 1=Hats (👑), 2=Glasses (🕶️), 3=Neck & Back (🎀)
            val outfits = when (tabIndex) {
                1 -> CatOutfit.entries.filter { it.slot == OutfitSlot.HAT }
                2 -> CatOutfit.entries.filter { it.slot == OutfitSlot.GLASSES }
                else -> CatOutfit.entries.filter { it.slot == OutfitSlot.NECK || it.slot == OutfitSlot.BACK }
            }
            gridShopItems.adapter = OutfitGridAdapter(outfits)
        }
    }

    private inner class FurColorGridAdapter(private val colors: List<CatFurColor>) : BaseAdapter() {
        override fun getCount(): Int = colors.size
        override fun getItem(position: Int): CatFurColor = colors[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_fashion_grid_card, parent, false)

            val color = colors[position]
            val preview = view.findViewById<FashionPreviewView>(R.id.fashionPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnFashionAction)

            preview.outfit = null
            preview.furColor = color

            val isUnlocked = color.price == 0 || unlockedCosmetics.contains(color.id)
            val isEquipped = gameView.furColor == color

            btnAction.text = when {
                isEquipped -> "✅"
                isUnlocked -> "🎨"
                else -> "🪙 ${color.price}"
            }

            val clickListener = View.OnClickListener {
                if (isUnlocked) {
                    gameView.applyCatFurColor(color)
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                } else if (goldCount >= color.price) {
                    goldCount -= color.price
                    updateGoldUi()
                    unlockedCosmetics.add(color.id)
                    dbHelper.unlockCosmetic(color.id)
                    gameView.applyCatFurColor(color)
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                }
            }
            view.setOnClickListener(clickListener)
            btnAction.setOnClickListener(clickListener)
            return view
        }
    }

    private inner class OutfitGridAdapter(private val outfits: List<CatOutfit>) : BaseAdapter() {
        override fun getCount(): Int = outfits.size
        override fun getItem(position: Int): CatOutfit = outfits[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_fashion_grid_card, parent, false)

            val outfit = outfits[position]
            val preview = view.findViewById<FashionPreviewView>(R.id.fashionPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnFashionAction)

            preview.furColor = null
            preview.outfit = outfit

            val isUnlocked = unlockedCosmetics.contains(outfit.id)
            val isEquipped = gameView.isOutfitEquipped(outfit)

            btnAction.text = when {
                isEquipped -> "✅"
                isUnlocked -> "👕"
                else -> "🪙 ${outfit.price}"
            }

            val clickListener = View.OnClickListener {
                if (isUnlocked) {
                    gameView.toggleEquipOutfit(outfit)
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                } else if (goldCount >= outfit.price) {
                    goldCount -= outfit.price
                    updateGoldUi()
                    unlockedCosmetics.add(outfit.id)
                    dbHelper.unlockCosmetic(outfit.id)
                    gameView.toggleEquipOutfit(outfit)
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                }
            }
            view.setOnClickListener(clickListener)
            btnAction.setOnClickListener(clickListener)
            return view
        }
    }

    private inner class ShopGridAdapter(private val items: List<GameItemType>) : BaseAdapter() {
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): GameItemType = items[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_shop_grid_card, parent, false)

            val item = items[position]
            val preview = view.findViewById<ItemPreviewView>(R.id.itemPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnItemAction)

            preview.itemType = item
            btnAction.text = "🪙 ${item.price}"

            val buyClickListener = View.OnClickListener {
                onBuyShopItemClicked(item)
            }
            view.setOnClickListener(buyClickListener)
            btnAction.setOnClickListener(buyClickListener)

            return view
        }
    }

    private inner class BagGridAdapter(private val items: List<GameItemType>) : BaseAdapter() {
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): GameItemType = items[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_shop_grid_card, parent, false)

            val item = items[position]
            val qty = bagInventory[item] ?: 0
            val preview = view.findViewById<ItemPreviewView>(R.id.itemPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnItemAction)

            preview.itemType = item
            btnAction.text = "🪑 x$qty"

            val placeClickListener = View.OnClickListener {
                val currentQty = bagInventory[item] ?: 0
                if (currentQty > 0) {
                    val newQty = currentQty - 1
                    bagInventory[item] = newQty
                    dbHelper.saveBagItemQuantity(item, newQty)
                    cardShopModal.visibility = View.GONE
                    gameView.placeNewItemInRoom(item)
                }
            }
            view.setOnClickListener(placeClickListener)
            btnAction.setOnClickListener(placeClickListener)

            return view
        }
    }

    private fun onBuyShopItemClicked(itemType: GameItemType) {
        if (goldCount < itemType.price) return

        goldCount -= itemType.price
        updateGoldUi()
        savePlayerStateToDatabase()

        cardShopModal.visibility = View.GONE
        gameView.placeNewItemInRoom(itemType)
    }

    private fun showCatInfoCard(focusCamera: Boolean) {
        cardShopModal.visibility = View.GONE
        updateCatInfoCardUi(
            gameView.dirtiness,
            gameView.health,
            gameView.hungerLevel
        )
        if (cardCatInfo.visibility != View.VISIBLE) {
            cardCatInfo.alpha = 0f
            cardCatInfo.scaleX = 0.85f
            cardCatInfo.scaleY = 0.85f
            cardCatInfo.visibility = View.VISIBLE
            cardCatInfo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .start()
        }
        if (focusCamera && gameView.currentZoom < 1.25f) {
            gameView.focusOnCatWithZoom(1.35f)
        }
    }

    private fun updateCatInfoCardUi(
        dirtiness: Int,
        health: Int,
        hungerLevel: Int
    ) {
        tvInfoDirtiness.text = "$dirtiness%"
        pbDirtiness.progress = dirtiness

        tvInfoHealth.text = "$health%"
        pbHealth.progress = health

        tvInfoHunger.text = "$hungerLevel%"
        pbHunger.progress = hungerLevel
    }

    private fun addGold(amount: Int) {
        goldCount += amount
        updateGoldUi()
        savePlayerStateToDatabase()
    }

    private fun updateGoldUi() {
        tvGold.text = "🪙 $goldCount"
        if (::tvShopModalGold.isInitialized) {
            tvShopModalGold.text = "🪙 $goldCount"
        }
        updateQuestHudUi()
    }

    private fun updateQuestHudUi() {
        if (!::tvLevelQuest.isInitialized) return
        val placed = gameView.allPlacedItems
        val chapter = StoryProgression.currentChapter(farmState)
        val badge = when {
            StoryProgression.canClaimCurrentChapter(farmState, placed) ||
                StoryProgression.canClaimPrestigeChest(farmState) -> "🎁 Nhận!"
            chapter != null -> {
                val goals = chapter.evaluateGoals(farmState, placed)
                val done = goals.count { it.completed }
                "📖 C${chapter.number} ($done/${goals.size})"
            }
            else -> "👑 Đỉnh cao"
        }
        tvLevelQuest.text = "⭐ Lv.${farmState.level} • $badge"
    }

    private fun updateCatStatusUi(
        state: CatState,
        dirtiness: Int,
        health: Int,
        hungerLevel: Int
    ) {
        tvCatStatus.text = "${gameView.currentRoom.icon} ${state.icon}"
        updateCatInfoCardUi(dirtiness, health, hungerLevel)
        updateQuestHudUi()
    }

    override fun onCatStateChanged(
        state: CatState,
        dirtiness: Int,
        health: Int,
        hungerLevel: Int,
        happiness: Int,
        energy: Int
    ) {
        updateCatStatusUi(state, dirtiness, health, hungerLevel)
        savePlayerStateToDatabase()
    }

    override fun onCatTapped(dirtiness: Int, health: Int, hungerLevel: Int) {
        showCatInfoCard(focusCamera = true)
    }

    override fun onRoomChanged(newRoom: RoomType) {
        tvCatStatus.text = "${newRoom.icon} ${gameView.catState.icon}"
        val isSubRoom = newRoom != RoomType.LIVING_ROOM
        btnExitBathroom.visibility = if (isSubRoom) View.VISIBLE else View.GONE
        updateQuestHudUi()
        savePlayerStateToDatabase()
    }

    override fun onZoomChanged(zoomScale: Float) {
        btnZoomReset.text = "${(zoomScale * 100).roundToInt()}%"
    }

    override fun onGoldEarned(amount: Int) {
        addGold(amount)
        updateCatStatusUi(
            gameView.catState,
            gameView.dirtiness,
            gameView.health,
            gameView.hungerLevel
        )
    }

    override fun onPlacementSelectionChanged(selectedItem: PlacedItem?, isEditMode: Boolean) {
        val size = selectedItem?.sizePercent
        findViewById<TextView>(R.id.itemSizeLabel).text = size?.let { "$it%" } ?: "—"
        for ((id, enabled) in listOf(R.id.btnItemSmaller to (size != null && size > PlacedItem.MIN_SIZE),
            R.id.btnItemLarger to (size != null && size < PlacedItem.MAX_SIZE))) {
            findViewById<View>(id).apply { isEnabled = enabled; alpha = if (enabled) 1f else .45f }
        }
        layoutPlacementBar.visibility = if (isEditMode) View.VISIBLE else View.GONE
        btnEditRoom.text = if (isEditMode) "✅" else "🪑"
    }

    override fun onItemPlacedInRoom(item: PlacedItem) {
        val insertedId = dbHelper.insertPlacedItem(item.room, item.type, item.u, item.v, item.flipped, item.sizePercent)
        item.uid = insertedId
        updateQuestHudUi()
        savePlayerStateToDatabase()
    }

    override fun onItemMovedInRoom(item: PlacedItem) {
        if (item.uid > 0L) {
            dbHelper.updatePlacedItemPosition(item.uid, item.u, item.v, item.flipped, item.sizePercent)
        }
    }

    override fun onItemReturnedToBag(item: PlacedItem) {
        if (item.uid > 0L) {
            farmState.returnBowlFood(item.uid)
            savePlayerStateToDatabase()
            dbHelper.deletePlacedItem(item.uid)
        }
        val newQty = (bagInventory[item.type] ?: 0) + 1
        bagInventory[item.type] = newQty
        dbHelper.saveBagItemQuantity(item.type, newQty)
        updateQuestHudUi()
    }
}
