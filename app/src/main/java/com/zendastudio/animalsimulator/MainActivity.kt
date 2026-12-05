package com.zendastudio.animalsimulator

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    private lateinit var ivCatInfoAvatar: ImageView
    private lateinit var tvCatInfoColorName: TextView
    private lateinit var tvInfoDirtiness: TextView
    private lateinit var tvInfoHealth: TextView
    private lateinit var tvInfoHunger: TextView
    private lateinit var pbDirtiness: ProgressBar
    private lateinit var pbHealth: ProgressBar
    private lateinit var pbHunger: ProgressBar

    // Tabbed Grid Modal Views
    private lateinit var cardShopModal: View
    private lateinit var tvShopModalTitle: TextView
    private lateinit var tvShopModalGold: TextView
    private lateinit var layoutShopTabs: View
    private lateinit var tabCatToys: TextView
    private lateinit var tabPlants: TextView
    private lateinit var tabElectronics: TextView
    private lateinit var tabHousehold: TextView
    private lateinit var gridShopItems: GridView

    // Welcome Splash Views
    private lateinit var splashOverlay: View
    private lateinit var splashContentGroup: View

    private var modalMode = ModalMode.SHOP
    private var currentShopCategory = ShopCategory.CAT_TOYS
    private var currentWardrobeTabIndex = 0

    private var avatarRes = R.drawable.farm_farmer
    private var goldCount = 600
    private var farmState = FarmState()
    private var farmScreen: FarmScreen? = null
    private val farmBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            farmScreen?.back()
        }
    }
    private val bagInventory = LinkedHashMap<GameItemType, Int>()
    private val unlockedCosmetics = mutableSetOf<String>()

    companion object {
        private var splashShownThisProcess = false
    }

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

        cardCatInfo = findViewById(R.id.cardCatInfo)
        ivCatInfoAvatar = findViewById(R.id.ivCatInfoAvatar)
        tvCatInfoColorName = findViewById(R.id.tvCatInfoColorName)
        tvInfoDirtiness = findViewById(R.id.tvInfoDirtiness)
        tvInfoHealth = findViewById(R.id.tvInfoHealth)
        tvInfoHunger = findViewById(R.id.tvInfoHunger)
        pbDirtiness = findViewById(R.id.pbDirtiness)
        pbHealth = findViewById(R.id.pbHealth)
        pbHunger = findViewById(R.id.pbHunger)

        cardShopModal = findViewById(R.id.cardShopModal)
        tvShopModalTitle = findViewById(R.id.tvShopModalTitle)
        tvShopModalGold = findViewById(R.id.tvShopModalGold)
        layoutShopTabs = findViewById(R.id.layoutShopTabs)
        tabCatToys = findViewById(R.id.tabCatToys)
        tabPlants = findViewById(R.id.tabPlants)
        tabElectronics = findViewById(R.id.tabElectronics)
        tabHousehold = findViewById(R.id.tabHousehold)
        gridShopItems = findViewById(R.id.gridShopItems)

        splashOverlay = findViewById(R.id.splashOverlay)
        splashContentGroup = findViewById(R.id.splashContentGroup)

        gameView.eventListener = this

        // Load persisted data from SQLite Database
        loadAllStateFromDatabase()

        val preferences = getSharedPreferences("avatar", MODE_PRIVATE)
        applyAvatarChoice(preferences.getBoolean("female", false))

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
        findViewById<View>(R.id.btnGoldPill).setOnClickListener { openStoryAndVillageHub() }
        findViewById<View>(R.id.btnQuestPill).setOnClickListener { openStoryAndVillageHub() }
        findViewById<View>(R.id.btnCatStatusPill).setOnClickListener { showCatInfoCard(focusCamera = true) }

        btnExitBathroom.setOnClickListener {
            gameView.switchToRoom(RoomType.LIVING_ROOM, 0.50f, 0.62f, false)
            savePlayerStateToDatabase()
        }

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

        findViewById<View>(R.id.btnRotateScreen).setOnClickListener {
            val currentOrientation = resources.configuration.orientation
            requestedOrientation = if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }

        btnBag.setOnClickListener { openVisualBagModal() }
        btnWardrobe.setOnClickListener { openVisualWardrobeModal(0) }
        btnEditRoom.setOnClickListener { gameView.toggleEditMode() }
        btnToggleBorder.setOnClickListener { gameView.toggleFloorBorder() }

        findViewById<View>(R.id.btnShop).setOnClickListener { openShopMenuDialog() }
        findViewById<View>(R.id.btnFarm).setOnClickListener { openFarm() }
        findViewById<View>(R.id.btnStoryHud).setOnClickListener { openStoryAndVillageHub() }

        findViewById<View>(R.id.btnCloseCatInfo).setOnClickListener { cardCatInfo.visibility = View.GONE }
        findViewById<View>(R.id.btnInfoOpenWardrobe).setOnClickListener {
            cardCatInfo.visibility = View.GONE
            openVisualWardrobeModal(0)
        }
        findViewById<View>(R.id.btnInfoGoBathRoom).setOnClickListener {
            cardCatInfo.visibility = View.GONE
            gameView.switchToRoom(RoomType.BATH_ROOM, 0.48f, 0.68f, false)
            savePlayerStateToDatabase()
        }

        findViewById<View>(R.id.btnCloseShopModal).setOnClickListener { cardShopModal.visibility = View.GONE }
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

        findViewById<View>(R.id.btnItemSmaller).setOnClickListener { gameView.resizeSelectedItem(-PlacedItem.SIZE_STEP) }
        findViewById<View>(R.id.btnItemLarger).setOnClickListener { gameView.resizeSelectedItem(PlacedItem.SIZE_STEP) }
        findViewById<View>(R.id.btnRotateItem).setOnClickListener { gameView.rotateSelectedPlacedItem() }
        findViewById<View>(R.id.btnStoreItem).setOnClickListener { gameView.removeSelectedPlacedItemToBag() }
        findViewById<View>(R.id.btnDoneEdit).setOnClickListener { gameView.toggleEditMode(false) }

        updateGoldUi()
        updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
        applyJoystickMarginsForOrientation(resources.configuration)

        // Play Welcome Splash on fresh cold start, then show First-Time Onboarding if brand new install
        if (savedInstanceState == null && !splashShownThisProcess) {
            splashShownThisProcess = true
            playWelcomeSplash {
                maybeShowFirstInstallOnboarding()
            }
        } else {
            splashOverlay.visibility = View.GONE
            maybeShowFirstInstallOnboarding()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyJoystickMarginsForOrientation(newConfig)
    }

    private fun applyJoystickMarginsForOrientation(config: Configuration) {
        val isLand = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val lp = joystick360.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams ?: return
        val sizePx = MintUi.dp(this, FarmerAnimator.JOYSTICK_SIZE_DP.toFloat())
        lp.width = sizePx
        lp.height = sizePx
        lp.marginStart = MintUi.dp(
            this,
            (if (isLand) FarmerAnimator.JOYSTICK_MARGIN_LEFT_LAND_DP else FarmerAnimator.JOYSTICK_MARGIN_LEFT_PORT_DP).toFloat()
        )
        lp.bottomMargin = MintUi.dp(
            this,
            (if (isLand) FarmerAnimator.JOYSTICK_MARGIN_BOTTOM_LAND_DP else FarmerAnimator.JOYSTICK_MARGIN_BOTTOM_PORT_DP).toFloat()
        )
        joystick360.layoutParams = lp
    }

    private fun applyAvatarChoice(female: Boolean) {
        avatarRes = if (female) R.drawable.farmer_female else R.drawable.farm_farmer
        gameView.chooseAvatar(avatarRes)
        getSharedPreferences("avatar", MODE_PRIVATE).edit().putBoolean("female", female).apply()
    }

    private fun playWelcomeSplash(onFinished: () -> Unit) {
        splashOverlay.alpha = 1f
        splashOverlay.visibility = View.VISIBLE
        splashContentGroup.alpha = 0f
        splashContentGroup.scaleX = 0.86f
        splashContentGroup.scaleY = 0.86f

        splashContentGroup.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(420L)
            .start()

        splashOverlay.postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(680L)
                .withEndAction {
                    splashOverlay.visibility = View.GONE
                    onFinished()
                }
                .start()
        }, 1450L)
    }

    /**
     * Shown ONLY on newly installed devices (`onboarding_completed == false`).
     * Allows picking Character (Nam / Nữ) AND Cat Fur Color with a live color-changing cat illustration!
     */
    private fun maybeShowFirstInstallOnboarding() {
        val prefs = getSharedPreferences("avatar", MODE_PRIVATE)
        if (prefs.getBoolean("onboarding_completed", false)) return

        var selectedFemale = prefs.getBoolean("female", false)
        var selectedFur = gameView.furColor

        val handle = MintUi.createDialog(
            context = this,
            title = "🐾 Chào Mừng Tới Cat Home Simulator",
            subtitleBadge = "Thiết lập mới",
            maxWidthDp = 580f,
            cancelable = false
        )

        handle.body.addView(
            MintUi.infoBox(
                this,
                "Hãy chọn nhân vật đại diện và màu bộ lông cho người bạn mèo đầu tiên của bạn nhé!"
            )
        )

        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val columns = LinearLayout(this).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        }

        // ---- Column 1: Character Picker ----
        val charBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = MintUi.cardDrawable(this@MainActivity, MintUi.CARD_WHITE, Color.WHITE, 20f, 2f)
            setPadding(MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 12f))
        }
        charBox.addView(MintUi.sectionLabel(this, "👤 1. Chọn Nhân Vật"))

        val charRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val charCards = mutableListOf<Pair<Boolean, LinearLayout>>()
        val charBadges = mutableListOf<Pair<Boolean, TextView>>()

        fun refreshCharacterCards() {
            charCards.forEach { (isFem, cardView) ->
                val active = isFem == selectedFemale
                cardView.background = MintUi.cardDrawable(
                    this,
                    if (active) MintUi.CARD_READY else 0xFFF2FAF7.toInt(),
                    if (active) MintUi.MINT_PRIMARY else Color.WHITE,
                    16f,
                    if (active) 2.5f else 1.5f
                )
            }
            charBadges.forEach { (isFem, badgeTv) ->
                val active = isFem == selectedFemale
                badgeTv.text = if (active) "✓ Đã chọn" else "Chọn"
                badgeTv.setTextColor(if (active) Color.WHITE else MintUi.TEXT_PRIMARY)
                badgeTv.background = MintUi.cardDrawable(
                    this,
                    if (active) MintUi.MINT_PRIMARY else MintUi.MINT_SECONDARY,
                    Color.WHITE,
                    12f,
                    1.5f
                )
            }
        }

        for (femaleOpt in listOf(false, true)) {
            val label = if (femaleOpt) "Nhân vật Nữ" else "Nhân vật Nam"
            val itemCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f))
                setOnClickListener {
                    selectedFemale = femaleOpt
                    applyAvatarChoice(selectedFemale)
                    refreshCharacterCards()
                }
            }
            val portrait = ImageView(this).apply {
                setImageResource(if (femaleOpt) R.drawable.farmer_female else R.drawable.farm_farmer)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            itemCard.addView(portrait, LinearLayout.LayoutParams(MintUi.dp(this, 78f), MintUi.dp(this, 90f)))
            itemCard.addView(TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(MintUi.TEXT_PRIMARY)
                gravity = Gravity.CENTER
            }.apply { setPadding(0, MintUi.dp(this@MainActivity, 4f), 0, MintUi.dp(this@MainActivity, 4f)) })

            val statusTv = TextView(this).apply {
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 3f), MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 3f))
            }
            itemCard.addView(statusTv)
            charCards.add(femaleOpt to itemCard)
            charBadges.add(femaleOpt to statusTv)
            charRow.addView(itemCard, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = if (femaleOpt) MintUi.dp(this@MainActivity, 5f) else 0
                marginEnd = if (!femaleOpt) MintUi.dp(this@MainActivity, 5f) else 0
            })
        }
        charBox.addView(charRow)

        // ---- Column 2: Live Illustrated Cat Fur Picker ----
        val catBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = MintUi.cardDrawable(this@MainActivity, MintUi.CARD_WHITE, Color.WHITE, 20f, 2f)
            setPadding(MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 12f))
        }
        catBox.addView(MintUi.sectionLabel(this, "🐱 2. Chọn Màu Lông Mèo").apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        // Live Cat Illustration Pedestal + Color Name
        val previewHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = MintUi.cardDrawable(this@MainActivity, 0xFFEAFBF5.toInt(), Color.WHITE, 16f, 1.8f)
            setPadding(MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 6f), MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 6f))
        }
        val ivLiveCat = ImageView(this).apply {
            setImageResource(R.drawable.cat_sits_still)
            scaleType = ImageView.ScaleType.FIT_CENTER
            colorFilter = selectedFur.colorFilter
        }
        previewHeader.addView(ivLiveCat, LinearLayout.LayoutParams(MintUi.dp(this, 78f), MintUi.dp(this, 78f)))

        val catNameCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MintUi.dp(this@MainActivity, 10f), 0, 0, 0)
        }
        val tvSelectedCatTitle = TextView(this).apply {
            text = "${selectedFur.icon} ${selectedFur.title}"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
        }
        val tvSelectedCatHint = TextView(this).apply {
            text = "Chạm bảng màu bên dưới để xem mèo đổi màu trực tiếp!"
            textSize = 11.5f
            setTextColor(MintUi.TEXT_SECONDARY)
        }
        catNameCol.addView(tvSelectedCatTitle)
        catNameCol.addView(tvSelectedCatHint)
        previewHeader.addView(catNameCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        catBox.addView(previewHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Color Swatch Chips (2 tidy rows of swatches)
        val swatchViews = mutableListOf<Pair<CatFurColor, LinearLayout>>()
        fun refreshFurSwatches(animateCat: Boolean) {
            ivLiveCat.colorFilter = selectedFur.colorFilter
            tvSelectedCatTitle.text = "${selectedFur.icon} ${selectedFur.title}"
            if (animateCat) {
                ivLiveCat.scaleX = 0.86f
                ivLiveCat.scaleY = 0.86f
                ivLiveCat.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
            }
            swatchViews.forEach { (fur, chip) ->
                val active = fur == selectedFur
                chip.background = MintUi.cardDrawable(
                    this,
                    Color.parseColor(fur.previewHex),
                    if (active) MintUi.TEXT_PRIMARY else Color.WHITE,
                    16f,
                    if (active) 3f else 2f
                )
                chip.scaleX = if (active) 1.08f else 1f
                chip.scaleY = if (active) 1.08f else 1f
            }
        }

        val swatchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        CatFurColor.entries.forEach { fur ->
            val chip = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                val size = MintUi.dp(this@MainActivity, 34f)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    setMargins(MintUi.dp(this@MainActivity, 3f), MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 3f), MintUi.dp(this@MainActivity, 2f))
                }
                addView(TextView(this@MainActivity).apply {
                    text = fur.icon
                    textSize = 13f
                    gravity = Gravity.CENTER
                })
                setOnClickListener {
                    selectedFur = fur
                    gameView.applyCatFurColor(fur)
                    refreshFurSwatches(animateCat = true)
                }
            }
            swatchViews.add(fur to chip)
            swatchRow.addView(chip)
        }
        catBox.addView(swatchRow)

        refreshCharacterCards()
        refreshFurSwatches(animateCat = false)

        if (isLandscape) {
            columns.addView(charBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                marginEnd = MintUi.dp(this@MainActivity, 8f)
            })
            columns.addView(catBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f))
        } else {
            columns.addView(charBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            columns.addView(catBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = MintUi.dp(this@MainActivity, 8f)
            })
        }
        handle.body.addView(columns, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = MintUi.dp(this@MainActivity, 8f)
        })

        handle.footer.visibility = View.VISIBLE
        handle.footer.gravity = Gravity.CENTER
        handle.footer.addView(
            MintUi.pillButton(
                context = this,
                label = "🏡 Bắt Đầu Vào Nhà Cùng Mèo Cưng!",
                fillColor = MintUi.MINT_PRIMARY,
                textColor = Color.WHITE,
                radiusDp = 20f,
                textSizeSp = 15f
            ) {
                applyAvatarChoice(selectedFemale)
                unlockedCosmetics.add(selectedFur.id)
                dbHelper.unlockCosmetic(selectedFur.id)
                gameView.applyCatFurColor(selectedFur)
                prefs.edit().putBoolean("onboarding_completed", true).apply()
                savePlayerStateToDatabase()
                handle.dismiss()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        handle.show()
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
        WindowCompat.getInsetsController(window, window.decorView)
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
            findViewById<ViewGroup>(android.R.id.content).addView(screen, ViewGroup.LayoutParams(-1, -1))
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            farmBack.isEnabled = true
        }
    }

    // ---- Mint Styled Popups & Dialogs ----

    private fun openShopMenuDialog() {
        val handle = MintUi.createDialog(
            context = this,
            title = "🛒 Trung Tâm Mua Sắm",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 440f
        )
        handle.body.addView(
            MintUi.infoBox(this, "Chọn danh mục bạn muốn ghé thăm cho ngôi nhà và mèo cưng:")
        )
        MintUi.addActionRowCard(
            context = this,
            parent = handle.body,
            iconText = "🛋️",
            titleText = "Nội thất & Đồ chơi mèo",
            subtitleText = "Mua sofa, bàn ghế, cây xanh, bể cá, đồ chơi",
            trailingBadge = "Mở ❯",
            highlighted = true
        ) {
            handle.dismiss()
            openVisualShopModal(ShopCategory.CAT_TOYS)
        }
        MintUi.addActionRowCard(
            context = this,
            parent = handle.body,
            iconText = "🥣",
            titleText = "Tiệm Thức Ăn Cho Mèo",
            subtitleText = "Mua nhanh các phần ăn bổ dưỡng chế biến sẵn",
            trailingBadge = "Mua ❯"
        ) {
            handle.dismiss()
            buyFood()
        }
        MintUi.addActionRowCard(
            context = this,
            parent = handle.body,
            iconText = "🗺️",
            titleText = "Sơ Đồ & Mở Rộng Phòng",
            subtitleText = "Di chuyển nhanh hoặc mở khóa Phòng Ăn, Sân Nắng",
            trailingBadge = "Xem ❯"
        ) {
            handle.dismiss()
            openRoomTravelDialog()
        }
        handle.show()
    }

    private fun buyFood() {
        val handle = MintUi.createDialog(
            context = this,
            title = "🥣 Tiệm Thức Ăn Mèo",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 480f
        )
        handle.body.addView(
            MintUi.infoBox(this, "Chạm vào món ăn để mua thêm vào kho (hoặc tự nấu miễn phí tại Nhà Bếp Nông trại 🌾):")
        )
        val meals = FarmMeal.entries.filter { it.minLevel <= farmState.level }
        meals.forEach { meal ->
            val stock = farmState.meals[meal] ?: 0
            val canAfford = goldCount >= meal.price
            MintUi.addActionRowCard(
                context = this,
                parent = handle.body,
                iconText = meal.icon,
                titleText = "${meal.title}  (Kho: $stock)",
                subtitleText = "Giảm ${meal.nutrition} đói  •  +${meal.energy} năng lượng  •  +${meal.happiness} vui vẻ",
                trailingBadge = "🪙 ${meal.price}",
                highlighted = canAfford
            ) {
                if (goldCount >= meal.price) {
                    goldCount -= meal.price
                    farmState.meals[meal] = (farmState.meals[meal] ?: 0) + 1
                    updateGoldUi()
                    savePlayerStateToDatabase()
                    Toast.makeText(this, "✅ Đã mua 1 ${meal.title} vào kho!", Toast.LENGTH_SHORT).show()
                    handle.dismiss()
                    buyFood()
                } else {
                    Toast.makeText(this, "Chưa đủ vàng! Hãy giao đơn hàng ở Nông trại nhé.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(this, "🌾 Ra Nông Trại Nấu Ăn", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                handle.dismiss()
                openFarm()
            }
        )
        handle.show()
    }

    private fun fillFoodBowl(bowl: PlacedItem) {
        val available = FarmMeal.entries.filter { (farmState.meals[it] ?: 0) > 0 }
        val handle = MintUi.createDialog(
            context = this,
            title = "🍲 Đổ Thức Ăn Vào Bát",
            subtitleBadge = "Kho: ${available.sumOf { farmState.meals[it] ?: 0 }} món",
            maxWidthDp = 460f
        )
        if (available.isEmpty()) {
            handle.body.addView(
                MintUi.infoBox(
                    this,
                    "Kho thức ăn hiện đang trống! Bạn có thể ra Nhà Bếp ở Nông trại để nấu từ nông sản thu hoạch, hoặc mua nhanh trong Tiệm Thức Ăn."
                )
            )
            handle.footer.visibility = View.VISIBLE
            handle.footer.addView(
                MintUi.pillButton(this, "🌾 Ra Nông Trại", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                    handle.dismiss()
                    openFarm()
                }
            )
            handle.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))
            handle.footer.addView(
                MintUi.pillButton(this, "🥣 Mua Thức Ăn", MintUi.MINT_PRIMARY, Color.WHITE) {
                    handle.dismiss()
                    buyFood()
                }
            )
        } else {
            handle.body.addView(MintUi.infoBox(this, "Chọn món ngon để bày ra bát cho bé mèo thưởng thức:"))
            available.forEach { meal ->
                val qty = farmState.meals[meal] ?: 0
                MintUi.addActionRowCard(
                    context = this,
                    parent = handle.body,
                    iconText = meal.icon,
                    titleText = meal.title,
                    subtitleText = "Dinh dưỡng: -${meal.nutrition} đói  •  +${meal.happiness} vui",
                    trailingBadge = "Đang có ×$qty",
                    highlighted = true
                ) {
                    if (bowl in gameView.allPlacedItems && farmState.fillBowl(bowl.uid, meal)) {
                        updateQuestHudUi()
                        savePlayerStateToDatabase()
                        gameView.invalidate()
                    }
                    handle.dismiss()
                }
            }
        }
        handle.show()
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
        val canClaimChapter = StoryProgression.canClaimCurrentChapter(farmState, placed)
        val canClaimPrestige = StoryProgression.canClaimPrestigeChest(farmState)

        val handle = MintUi.createDialog(
            context = this,
            title = "📖 Nhật Ký Làng Mèo",
            subtitleBadge = "⭐ Lv.${farmState.level} (${farmState.xp}/${farmState.xpForNextLevel()} XP)",
            maxWidthDp = 520f
        )

        if (chapter != null) {
            handle.body.addView(MintUi.sectionLabel(this, "${chapter.icon} ${chapter.title}"))
            handle.body.addView(MintUi.infoBox(this, "${chapter.narrator}: “${chapter.storyText}”"))
            chapter.evaluateGoals(farmState, placed).forEach { goal ->
                MintUi.addActionRowCard(
                    context = this,
                    parent = handle.body,
                    iconText = goal.icon,
                    titleText = goal.description,
                    subtitleText = if (goal.completed) "Đã hoàn thành mục tiêu!" else "Đang thực hiện...",
                    trailingBadge = if (goal.completed) "✅ ${goal.current}/${goal.target}" else "${goal.current}/${goal.target}",
                    highlighted = goal.completed
                )
            }
            handle.body.addView(
                MintUi.infoBox(this, "🎁 Phần thưởng chương: ${chapter.rewardLabel}").apply {
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(MintUi.TEXT_GOLD)
                    background = MintUi.cardDrawable(this@MainActivity, MintUi.HONEY_BG, Color.WHITE, 16f, 1.8f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = MintUi.dp(this@MainActivity, 8f)
                    }
                }
            )
        } else {
            val nextTarget = StoryProgression.nextPrestigeTarget(farmState)
            handle.body.addView(MintUi.sectionLabel(this, "👑 Danh Hiệu: Chủ Trang Trại Huyền Thoại"))
            handle.body.addView(
                MintUi.infoBox(
                    this,
                    "Bạn đã hoàn thành trọn vẹn 5 Chương Cốt Truyện! Hãy tiếp tục giao Đơn hàng Làng Mèo để mở Rương Mùa Vụ định kỳ."
                )
            )
            MintUi.addActionRowCard(
                context = this,
                parent = handle.body,
                iconText = "🎁",
                titleText = "Rương Mùa Vụ Huyền Thoại",
                subtitleText = "Thưởng định kỳ mỗi 5 đơn hàng hoàn thành (+350 🪙 +120 XP)",
                trailingBadge = "${farmState.ordersCompleted}/$nextTarget đơn",
                highlighted = canClaimPrestige
            )
        }

        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(this, "🗺️ Các Phòng", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
                handle.dismiss()
                openRoomTravelDialog()
            }
        )
        handle.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 6f), 1))
        handle.footer.addView(
            MintUi.pillButton(this, "🌾 Nông Trại", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
                handle.dismiss()
                openFarm()
            }
        )
        handle.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 6f), 1))

        if (canClaimChapter) {
            handle.footer.addView(
                MintUi.pillButton(this, "🎉 Nhận Thưởng!", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13.5f) {
                    val claimed = StoryProgression.claimCurrentChapter(farmState, placed)
                    handle.dismiss()
                    if (claimed != null) {
                        applyChapterRewardClaim(claimed)
                        Toast.makeText(this, "🎊 Hoàn thành ${claimed.chapterTitle}! ${claimed.summaryText}", Toast.LENGTH_LONG).show()
                        openStoryAndVillageHub()
                    }
                }
            )
        } else if (canClaimPrestige) {
            handle.footer.addView(
                MintUi.pillButton(this, "🎁 Mở Rương!", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13.5f) {
                    val claimed = StoryProgression.claimPrestigeChest(farmState)
                    handle.dismiss()
                    if (claimed != null) {
                        applyChapterRewardClaim(claimed)
                        Toast.makeText(this, "🎉 Đã nhận Rương Mùa Vụ (+350 🪙)!", Toast.LENGTH_SHORT).show()
                        openStoryAndVillageHub()
                    }
                }
            )
        } else {
            handle.footer.addView(
                MintUi.pillButton(this, "📋 Đơn Hàng", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13.5f) {
                    handle.dismiss()
                    openHouseOrdersDialog()
                }
            )
        }

        handle.show()
    }

    private fun openHouseOrdersDialog() {
        farmState.ensureOrdersFilled()
        val handle = MintUi.createDialog(
            context = this,
            title = "📋 Đơn Hàng Làng Mèo",
            subtitleBadge = "Đã giao: ${farmState.ordersCompleted}",
            maxWidthDp = 520f
        )
        handle.body.addView(
            MintUi.infoBox(this, "Giao nông sản, thủy sản hoặc món ăn để nhận Vàng 🪙 và Kinh nghiệm ⭐:")
        )

        farmState.activeOrders.forEachIndexed { idx, order ->
            val ready = order.canFulfill(farmState)
            MintUi.addActionRowCard(
                context = this,
                parent = handle.body,
                iconText = order.npcIcon,
                titleText = "${order.npcName}  •  +${order.rewardGold} 🪙  +${order.rewardXp} XP",
                subtitleText = "“${order.note}”\nCần: ${order.summaryRequirements(farmState)}",
                trailingBadge = if (ready) "🚚 Giao ngay" else "⏳ Chưa đủ",
                highlighted = ready
            ) {
                if (ready) {
                    val res = StoryProgression.deliverOrder(farmState, idx)
                    if (res != null) {
                        addGold(res.goldEarned)
                        updateQuestHudUi()
                        savePlayerStateToDatabase()
                        val lvlUp = if (res.levelsGained > 0) " 🎉 Lên Cấp ${farmState.level}!" else ""
                        Toast.makeText(
                            this,
                            "🚚 Giao thành công cho ${res.order.npcName}: +${res.goldEarned}🪙 +${res.xpEarned}XP!$lvlUp",
                            Toast.LENGTH_LONG
                        ).show()
                        handle.dismiss()
                        openHouseOrdersDialog()
                    }
                } else {
                    Toast.makeText(
                        this,
                        "Chưa đủ nguyên liệu! Hãy ra Nông trại 🌾 thu hoạch, câu cá hoặc nấu ăn nhé.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(this, "📖 Nhật Ký", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                handle.dismiss()
                openStoryAndVillageHub()
            }
        )
        handle.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))
        handle.footer.addView(
            MintUi.pillButton(this, "🌾 Ra Nông Trại", MintUi.MINT_PRIMARY, Color.WHITE) {
                handle.dismiss()
                openFarm()
            }
        )
        handle.show()
    }

    private fun openRoomTravelDialog() {
        val handle = MintUi.createDialog(
            context = this,
            title = "🗺️ Sơ Đồ Biệt Thự Mèo",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 460f
        )
        handle.body.addView(MintUi.infoBox(this, "Chạm vào phòng bất kỳ để di chuyển nhanh hoặc mở khóa phòng mới:"))

        RoomType.entries.forEach { room ->
            val unlocked = farmState.isRoomUnlocked(room)
            val isHere = gameView.currentRoom == room
            val sub = when {
                isHere -> "Bạn đang ở trong căn phòng này"
                unlocked -> "Đã mở khóa — Chạm để bước vào ngay"
                else -> "Mở miễn phí khi xong Chương ${room.unlockChapterHint} hoặc mở sớm với ${room.unlockGoldCost} 🪙"
            }
            val badge = when {
                isHere -> "📍 Hiện tại"
                unlocked -> "Vào phòng ❯"
                else -> "🔒 ${room.unlockGoldCost} 🪙"
            }
            MintUi.addActionRowCard(
                context = this,
                parent = handle.body,
                iconText = room.icon,
                titleText = room.title,
                subtitleText = sub,
                trailingBadge = badge,
                highlighted = unlocked && !isHere
            ) {
                handle.dismiss()
                if (unlocked) {
                    gameView.switchToRoom(room, 0.50f, 0.62f, false)
                    updateQuestHudUi()
                    savePlayerStateToDatabase()
                } else {
                    onLockedRoomTapped(room)
                }
            }
        }
        handle.show()
    }

    override fun onLockedRoomTapped(room: RoomType) {
        val handle = MintUi.createDialog(
            context = this,
            title = "🔒 ${room.icon} ${room.title}",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 440f
        )
        val msg = if (room.unlockChapterHint > 0) {
            "Căn phòng này đang khóa! Bạn có thể hoàn thành Chương ${room.unlockChapterHint} trong Nhật Ký Làng Mèo để nhận chìa khóa mở miễn phí, hoặc dùng ${room.unlockGoldCost} 🪙 để mở ngay bây giờ."
        } else {
            "Mở khóa căn phòng mới này với ${room.unlockGoldCost} 🪙."
        }
        handle.body.addView(MintUi.infoBox(this, msg))

        handle.footer.visibility = View.VISIBLE
        handle.footer.addView(
            MintUi.pillButton(this, "📖 Xem Cốt Truyện", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY) {
                handle.dismiss()
                openStoryAndVillageHub()
            }
        )
        handle.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))

        if (goldCount >= room.unlockGoldCost) {
            handle.footer.addView(
                MintUi.pillButton(this, "🔓 Mở Ngay (${room.unlockGoldCost} 🪙)", MintUi.MINT_PRIMARY, Color.WHITE) {
                    val spent = farmState.unlockRoomWithGold(room, goldCount)
                    handle.dismiss()
                    if (spent != null) {
                        goldCount -= spent
                        updateGoldUi()
                        gameView.switchToRoom(room, 0.50f, 0.62f, false)
                        updateQuestHudUi()
                        savePlayerStateToDatabase()
                        Toast.makeText(this, "🎉 Đã mở khóa ${room.icon} ${room.title}!", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        } else {
            handle.footer.addView(
                MintUi.pillButton(this, "🌾 Kiếm Vàng", MintUi.MINT_PRIMARY, Color.WHITE) {
                    handle.dismiss()
                    openFarm()
                }
            )
        }
        handle.show()
    }

    // ---- Grid Modals (Shop / Bag / Cat Wardrobe) ----

    private fun styleModalTabs(selectedIndex: Int) {
        val tabViews = listOf(tabCatToys, tabPlants, tabElectronics, tabHousehold)
        tabViews.forEachIndexed { idx, tv ->
            val selected = idx == selectedIndex
            tv.setBackgroundResource(if (selected) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected)
            tv.setTextColor(if (selected) Color.WHITE else MintUi.TEXT_PRIMARY)
        }
    }

    private fun openVisualShopModal(category: ShopCategory) {
        modalMode = ModalMode.SHOP
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "🛒 Cửa Hàng Nội Thất"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.VISIBLE
        tabCatToys.text = "🐾 Đồ mèo"
        tabPlants.text = "🪴 Cây xanh"
        tabElectronics.text = "📺 Điện tử"
        tabHousehold.text = "🛋️ Gia dụng"
        selectShopCategoryTab(category)
    }

    private fun selectShopCategoryTab(category: ShopCategory) {
        currentShopCategory = category
        val idx = when (category) {
            ShopCategory.CAT_TOYS -> 0
            ShopCategory.PLANTS -> 1
            ShopCategory.ELECTRONICS -> 2
            ShopCategory.HOUSEHOLD -> 3
        }
        styleModalTabs(idx)
        val itemsInCategory = GameItemType.entries.filter { it.category == category }
        gridShopItems.adapter = ShopGridAdapter(itemsInCategory)
    }

    private fun openVisualBagModal() {
        modalMode = ModalMode.BAG
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "🎒 Túi Đồ Trang Trí"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.GONE

        val ownedItems = bagInventory.entries.filter { it.value > 0 }.map { it.key }
        gridShopItems.adapter = BagGridAdapter(ownedItems)
    }

    private fun openVisualWardrobeModal(tabIndex: Int) {
        modalMode = ModalMode.WARDROBE
        cardCatInfo.visibility = View.GONE
        cardShopModal.visibility = View.VISIBLE
        tvShopModalTitle.text = "👕 Tủ Đồ & Màu Lông Mèo"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.VISIBLE
        tabCatToys.text = "🎨 Màu lông"
        tabPlants.text = "👑 Mũ đội"
        tabElectronics.text = "🕶️ Mắt kính"
        tabHousehold.text = "🎀 Cổ & Lưng"
        selectWardrobeTab(tabIndex)
    }

    private fun selectWardrobeTab(tabIndex: Int) {
        currentWardrobeTabIndex = tabIndex
        styleModalTabs(tabIndex)

        if (tabIndex == 0) {
            gridShopItems.adapter = FurColorGridAdapter(CatFurColor.entries)
        } else {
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

            when {
                isEquipped -> {
                    btnAction.text = "✅ Đang dùng"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_selected)
                    btnAction.setTextColor(Color.WHITE)
                }
                isUnlocked -> {
                    btnAction.text = "🎨 Đổi màu"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_unselected)
                    btnAction.setTextColor(MintUi.TEXT_PRIMARY)
                }
                else -> {
                    btnAction.text = "🪙 ${color.price}"
                    btnAction.setBackgroundResource(R.drawable.bg_mint_gold_pill)
                    btnAction.setTextColor(MintUi.TEXT_GOLD)
                }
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
                } else {
                    Toast.makeText(this@MainActivity, "Chưa đủ vàng!", Toast.LENGTH_SHORT).show()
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

            when {
                isEquipped -> {
                    btnAction.text = "✅ Đang mặc"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_selected)
                    btnAction.setTextColor(Color.WHITE)
                }
                isUnlocked -> {
                    btnAction.text = "👕 Mặc vào"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_unselected)
                    btnAction.setTextColor(MintUi.TEXT_PRIMARY)
                }
                else -> {
                    btnAction.text = "🪙 ${outfit.price}"
                    btnAction.setBackgroundResource(R.drawable.bg_mint_gold_pill)
                    btnAction.setTextColor(MintUi.TEXT_GOLD)
                }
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
                } else {
                    Toast.makeText(this@MainActivity, "Chưa đủ vàng!", Toast.LENGTH_SHORT).show()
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
            val affordable = goldCount >= item.price
            btnAction.setBackgroundResource(if (affordable) R.drawable.bg_tab_selected else R.drawable.bg_mint_gold_pill)
            btnAction.setTextColor(if (affordable) Color.WHITE else MintUi.TEXT_GOLD)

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
            btnAction.text = "🪑 Đặt ×$qty"
            btnAction.setBackgroundResource(R.drawable.bg_tab_selected)
            btnAction.setTextColor(Color.WHITE)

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
        if (goldCount < itemType.price) {
            Toast.makeText(this, "Chưa đủ vàng để mua món này!", Toast.LENGTH_SHORT).show()
            return
        }

        goldCount -= itemType.price
        updateGoldUi()
        savePlayerStateToDatabase()

        cardShopModal.visibility = View.GONE
        gameView.placeNewItemInRoom(itemType)
    }

    private fun showCatInfoCard(focusCamera: Boolean) {
        cardShopModal.visibility = View.GONE
        ivCatInfoAvatar.colorFilter = gameView.furColor.colorFilter
        tvCatInfoColorName.text = "${gameView.furColor.icon} ${gameView.furColor.title}"
        updateCatInfoCardUi(gameView.dirtiness, gameView.health, gameView.hungerLevel)
        if (cardCatInfo.visibility != View.VISIBLE) {
            cardCatInfo.alpha = 0f
            cardCatInfo.scaleX = 0.88f
            cardCatInfo.scaleY = 0.88f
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

    private fun updateCatInfoCardUi(dirtiness: Int, health: Int, hungerLevel: Int) {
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

    private fun updateCatStatusUi(state: CatState, dirtiness: Int, health: Int, hungerLevel: Int) {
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
        updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
    }

    override fun onPlacementSelectionChanged(selectedItem: PlacedItem?, isEditMode: Boolean) {
        val size = selectedItem?.sizePercent
        findViewById<TextView>(R.id.itemSizeLabel).text = size?.let { "$it%" } ?: "—"
        for ((id, enabled) in listOf(
            R.id.btnItemSmaller to (size != null && size > PlacedItem.MIN_SIZE),
            R.id.btnItemLarger to (size != null && size < PlacedItem.MAX_SIZE)
        )) {
            findViewById<View>(id).apply {
                isEnabled = enabled
                alpha = if (enabled) 1f else .45f
            }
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
