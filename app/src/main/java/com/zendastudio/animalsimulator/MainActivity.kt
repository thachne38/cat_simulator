package com.zendastudio.animalsimulator

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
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
import com.zendastudio.animalsimulator.data.AdMobGatewayImpl
import com.zendastudio.animalsimulator.domain.AdGateway
import com.zendastudio.animalsimulator.domain.DailyRetentionGateway
import com.zendastudio.animalsimulator.domain.FoodShopGateway
import com.zendastudio.animalsimulator.domain.GoldHubGateway
import com.zendastudio.animalsimulator.domain.GoldPack
import com.zendastudio.animalsimulator.domain.InterstitialPlacement
import com.zendastudio.animalsimulator.domain.RewardedPlacement
import com.zendastudio.animalsimulator.domain.SettingsGateway
import com.zendastudio.animalsimulator.domain.StoryJournalGateway
import com.zendastudio.animalsimulator.presentation.DailyRetentionViewModel
import com.zendastudio.animalsimulator.presentation.FoodShopViewModel
import com.zendastudio.animalsimulator.presentation.GoldHubTab
import com.zendastudio.animalsimulator.presentation.GoldHubViewModel
import com.zendastudio.animalsimulator.presentation.SettingsViewModel
import com.zendastudio.animalsimulator.presentation.StoryJournalViewModel
import java.util.Calendar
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
    private lateinit var btnBag: TextView
    private lateinit var btnWardrobe: TextView
    private lateinit var btnEditRoom: TextView
    private lateinit var btnToggleBorder: TextView
    private lateinit var btnZoomReset: TextView
    private lateinit var layoutPlacementBar: LinearLayout

    // Cat Info Card Popup Views
    private lateinit var cardCatInfo: View
    private lateinit var ivCatInfoAvatar: ImageView
    private lateinit var tvCatInfoName: TextView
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

    private lateinit var btnDailyRewards: TextView
    private lateinit var btnWandPlay: TextView
    private lateinit var btnSnapPhoto: TextView
    private lateinit var btnSettings: TextView

    private var avatarRes = R.drawable.farm_farmer
    private var playerStyle = PlayerStyle.CLASSIC_COZY
    private var goldCount = 220
    private var farmState = FarmState()
    private lateinit var dailyRetention: DailyRetentionState
    private lateinit var adGateway: AdGateway
    private lateinit var strayKitten: StrayKittenState
    private val unlockedMoments = linkedSetOf<CatMoment>()
    private var pendingAwaySummary: OfflineCatDiary.AwaySummary? = null

    private var farmScreen: FarmScreen? = null
    private var parkScreen: ParkScreen? = null
    private val farmBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            farmScreen?.back()
        }
    }
    private val parkBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            parkScreen?.back()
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
        onBackPressedDispatcher.addCallback(this, parkBack)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContentView(R.layout.activity_main)

        // True Edge-to-Edge fullscreen: let the room canvas bleed behind system bar/cutout edges
        // and keep system bars hidden cleanly at Home, Farm & Park!
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            v.setPadding(0, 0, 0, 0)
            insets
        }
        applyImmersiveEdgeToEdge()

        dbHelper = GameDatabaseHelper(this)

        gameView = findViewById(R.id.gameView)
        joystick360 = findViewById(R.id.joystick360)
        tvGold = findViewById(R.id.tvGold)
        tvCatStatus = findViewById(R.id.tvCatStatus)
        tvLevelQuest = findViewById(R.id.tvLevelQuest)
        btnBag = findViewById(R.id.btnBag)
        btnWardrobe = findViewById(R.id.btnWardrobe)
        btnEditRoom = findViewById(R.id.btnEditRoom)
        btnToggleBorder = findViewById(R.id.btnToggleBorder)
        btnZoomReset = findViewById(R.id.btnZoomReset)
        layoutPlacementBar = findViewById(R.id.layoutPlacementBar)

        cardCatInfo = findViewById(R.id.cardCatInfo)
        ivCatInfoAvatar = findViewById(R.id.ivCatInfoAvatar)
        tvCatInfoName = findViewById(R.id.tvCatInfoName)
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
        btnDailyRewards = findViewById(R.id.btnDailyRewards)
        btnWandPlay = findViewById(R.id.btnWandPlay)
        btnSnapPhoto = findViewById(R.id.btnSnapPhoto)
        btnSettings = findViewById(R.id.btnSettings)

        SoundManager.init(this)
        dailyRetention = DailyRetentionState.load(this)
        adGateway = AdMobGatewayImpl(this)
        val weatherId = getSharedPreferences("cat_home_audio", MODE_PRIVATE).getString("weather_pref", CozyWeather.AUTO.id)
        AtmosphereEngine.weatherPreference = CozyWeather.fromId(weatherId)

        gameView.eventListener = this
        gameView.onCatCareDailyHook = {
            dailyRetention.recordTaskProgress(DailyTaskKind.CARE_CAT, DailyRetentionState.todayDayKey())
            dailyRetention.save(this)
            updateDailyBadgeUi()
        }

        // Load persisted household, farm, stray & album state from SQLite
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

        // Top HUD pills
        findViewById<View>(R.id.btnGoldPill).setOnClickListener { SoundManager.playPop(); openGoldHubDialog() }
        findViewById<View>(R.id.btnQuestPill).setOnClickListener { SoundManager.playPop(); openStoryAndVillageHub() }
        findViewById<View>(R.id.btnCatStatusPill).setOnClickListener { SoundManager.playPop(); showCatInfoCard(focusCamera = true) }
        btnDailyRewards.setOnClickListener { SoundManager.playPop(); openDailyRetentionDialog() }

        btnWandPlay.setOnClickListener {
            SoundManager.playPop()
            val active = gameView.toggleWandPlayMode()
            btnWandPlay.setBackgroundResource(if (active) R.drawable.bg_tab_selected else R.drawable.bg_hud_pill)
            Toast.makeText(
                this,
                if (active) "🪶 Đang bật Cần Câu Lông Vũ! Di chuyển ngón tay trên sàn để chơi cùng mèo!"
                else "Đã cất cần câu lông vũ.",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnSnapPhoto.setOnClickListener {
            SoundManager.playCamera()
            val cat = gameView.activeCat
            val file = PhotoAlbumManager.capturePolaroid(this, gameView, "${gameView.currentRoom.icon} ${cat.name}")
            Toast.makeText(
                this,
                if (file != null) "📷 Đã chụp & lưu ảnh Polaroid vào Album Kỷ Niệm!" else "Không thể chụp ảnh lúc này.",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnSettings.setOnClickListener {
            SoundManager.playPop()
            openSettingsDialog()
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
            SoundManager.playPop()
            if (gameView.currentZoom < 1.15f) {
                gameView.focusOnCatWithZoom(1.38f)
            } else {
                gameView.resetZoom()
            }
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
        findViewById<View>(R.id.btnPark).setOnClickListener { openPark(gameView.activeCatId) }
        findViewById<View>(R.id.btnStoryHud).setOnClickListener { openCatHouseholdJournal(0) }

        findViewById<View>(R.id.btnCloseCatInfo).setOnClickListener { cardCatInfo.visibility = View.GONE }
        findViewById<View>(R.id.btnOpenCatJournal).setOnClickListener {
            cardCatInfo.visibility = View.GONE
            openCatHouseholdJournal(0)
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
        updateDailyBadgeUi()
        updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
        applyJoystickMarginsForOrientation(resources.configuration)

        if (savedInstanceState == null && !splashShownThisProcess) {
            splashShownThisProcess = true
            playWelcomeSplash {
                onPostSplashReady()
            }
        } else {
            splashOverlay.visibility = View.GONE
            onPostSplashReady()
        }
    }

    private fun onPostSplashReady() {
        val prefs = getSharedPreferences("avatar", MODE_PRIVATE)
        if (!prefs.getBoolean("onboarding_completed", false)) {
            maybeShowFirstInstallOnboarding()
        } else {
            pendingAwaySummary?.let { summary ->
                pendingAwaySummary = null
                CatJournalDialogs.showAwayWelcomeBackDialog(this, summary)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyJoystickMarginsForOrientation(newConfig)
    }

    private fun applyJoystickMarginsForOrientation(config: Configuration) {
        val mainView = findViewById<View>(R.id.main)
        val w = mainView?.width ?: 0
        val h = mainView?.height ?: 0
        if (w > 0 && h > 0) {
            FarmerAnimator.applyUnifiedJoystickLayout(joystick360, w, h)
        } else {
            val isLand = config.orientation == Configuration.ORIENTATION_LANDSCAPE
            FarmerAnimator.applyUnifiedJoystickLayout(joystick360, if (isLand) 1920 else 1080, if (isLand) 1080 else 1920)
        }
    }

    private fun applyAvatarChoice(female: Boolean) {
        avatarRes = if (female) R.drawable.farmer_female else R.drawable.farm_farmer
        gameView.chooseAvatar(avatarRes, playerStyle)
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
     * Shown on newly installed devices (`onboarding_completed == false`).
     * Picks Character, Baby Kitten Name, and Fur Color — starting as a Day-1 Baby Kitten (0.6 kg)!
     */
    private fun maybeShowFirstInstallOnboarding() {
        val prefs = getSharedPreferences("avatar", MODE_PRIVATE)
        if (prefs.getBoolean("onboarding_completed", false)) return

        var selectedFemale = prefs.getBoolean("female", false)
        var selectedFur = gameView.furColor
        var selectedBreed = gameView.activeCat.breed

        val handle = MintUi.createDialog(
            context = this,
            title = "🍼 Đón Bé Mèo Con Đầu Tiên Về Nhà",
            subtitleBadge = "Ngày 1 • 0.6 kg",
            maxWidthDp = 590f,
            cancelable = false
        )

        handle.body.addView(
            MintUi.infoBox(
                this,
                "Hãy chọn nhân vật của bạn, đặt tên và chọn màu lông cho bé mèo con mới sinh nhé! Bé sẽ lớn dần lên theo từng ngày gắn bó cùng bạn."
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
            itemCard.addView(portrait, LinearLayout.LayoutParams(MintUi.dp(this, 74f), MintUi.dp(this, 86f)))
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

        // ---- Column 2: Baby Kitten Name + Live Fur Picker ----
        val catBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = MintUi.cardDrawable(this@MainActivity, MintUi.CARD_WHITE, Color.WHITE, 20f, 2f)
            setPadding(MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 12f))
        }
        catBox.addView(MintUi.sectionLabel(this, "🍼 2. Đặt Tên & Màu Lông Mèo Con").apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        val nameInput = EditText(this).apply {
            setText(gameView.activeCat.name)
            hint = "Đặt tên bé mèo con (VD: Mochi, Cam...)"
            textSize = 14f
            setTextColor(MintUi.TEXT_PRIMARY)
            filters = arrayOf(InputFilter.LengthFilter(18))
            background = MintUi.cardDrawable(this@MainActivity, 0xFFF2FBF8.toInt(), MintUi.MINT_PRIMARY, 14f, 1.8f)
            setPadding(MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 7f), MintUi.dp(this@MainActivity, 12f), MintUi.dp(this@MainActivity, 7f))
        }
        catBox.addView(nameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = MintUi.dp(this@MainActivity, 6f)
        })

        val previewHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = MintUi.cardDrawable(this@MainActivity, 0xFFEAFBF5.toInt(), Color.WHITE, 16f, 1.8f)
            setPadding(MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 6f), MintUi.dp(this@MainActivity, 10f), MintUi.dp(this@MainActivity, 6f))
        }
        val ivLiveCat = ImageView(this).apply {
            setImageResource(R.drawable.cat_sits_still)
            scaleType = ImageView.ScaleType.FIT_CENTER
            colorFilter = selectedFur.colorFilter
            setPadding(MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f), MintUi.dp(this@MainActivity, 8f))
        }
        previewHeader.addView(ivLiveCat, LinearLayout.LayoutParams(MintUi.dp(this, 68f), MintUi.dp(this, 68f)))

        val catNameCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MintUi.dp(this@MainActivity, 10f), 0, 0, 0)
        }
        val tvSelectedCatTitle = TextView(this).apply {
            text = "${selectedFur.icon} ${selectedFur.title}"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
        }
        val tvSelectedCatHint = TextView(this).apply {
            text = "🍼 Giai đoạn: Mèo Con Sữa (Ngày 1)\nTặng kèm 2 bình Sữa Ấm Mèo Con trong túi!"
            textSize = 11.5f
            setTextColor(MintUi.TEXT_SECONDARY)
        }
        catNameCol.addView(tvSelectedCatTitle)
        catNameCol.addView(tvSelectedCatHint)
        previewHeader.addView(catNameCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        catBox.addView(previewHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val swatchViews = mutableListOf<Pair<CatFurColor, TextView>>()
        fun refreshFurSwatches(animateCat: Boolean) {
            ivLiveCat.setImageBitmap(CatBreedSprites.getPortraitBitmap(assets, selectedBreed))
            ivLiveCat.colorFilter = CatBreedRenderer.resolveColorFilter(selectedBreed, selectedFur, isDedicatedBreedSprite = true)
            tvSelectedCatTitle.text = "${selectedBreed.flag} ${selectedBreed.title} • ${selectedFur.icon} ${selectedFur.title}"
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
                chip.isSelected = active
            }
        }

        val swatchSize = MintUi.dp(this, 34f)
        val swatchGap = MintUi.dp(this, 3f)
        CatFurColor.entries.chunked(4).forEach { colors ->
            val swatchRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            colors.forEach { fur ->
                val chip = TextView(this).apply {
                    text = fur.icon
                    textSize = 13f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    contentDescription = fur.title
                    setOnClickListener {
                        selectedFur = fur
                        gameView.applyCatFurColor(fur)
                        refreshFurSwatches(animateCat = true)
                    }
                }
                swatchViews.add(fur to chip)
                swatchRow.addView(chip, LinearLayout.LayoutParams(swatchSize, swatchSize).apply {
                    setMargins(swatchGap, 0, swatchGap, 0)
                })
            }
            catBox.addView(swatchRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = MintUi.dp(this@MainActivity, 6f)
            })
        }

        val breedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val starterBreeds = listOf(CatBreed.VIETNAMESE_TABBY, CatBreed.BRITISH_SHORTHAIR, CatBreed.JAPANESE_CALICO)
        val breedChips = mutableListOf<Pair<CatBreed, TextView>>()
        fun refreshBreedChips() {
            breedChips.forEach { (b, tv) ->
                val active = b == selectedBreed
                tv.setTextColor(if (active) Color.WHITE else MintUi.TEXT_PRIMARY)
                tv.background = MintUi.cardDrawable(
                    this,
                    if (active) MintUi.MINT_PRIMARY else 0xFFF2FAF7.toInt(),
                    if (active) MintUi.MINT_PRIMARY else 0xFFD2ECE5.toInt(),
                    11f,
                    1.2f
                )
            }
        }
        starterBreeds.forEach { b ->
            val chip = TextView(this).apply {
                text = "${b.flag} ${b.title}"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(MintUi.dp(this@MainActivity, 6f), MintUi.dp(this@MainActivity, 5f), MintUi.dp(this@MainActivity, 6f), MintUi.dp(this@MainActivity, 5f))
                setOnClickListener {
                    selectedBreed = b
                    selectedFur = b.defaultFur
                    gameView.activeCat.breed = b
                    gameView.applyCatFurColor(b.defaultFur)
                    refreshBreedChips()
                    refreshFurSwatches(animateCat = true)
                }
            }
            breedChips.add(b to chip)
            breedRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(MintUi.dp(this@MainActivity, 2f), 0, MintUi.dp(this@MainActivity, 2f), 0)
            })
        }
        catBox.addView(breedRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = MintUi.dp(this@MainActivity, 6f)
        })

        refreshCharacterCards()
        refreshBreedChips()
        refreshFurSwatches(animateCat = false)

        if (isLandscape) {
            columns.addView(charBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                marginEnd = MintUi.dp(this@MainActivity, 8f)
            })
            columns.addView(catBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.18f))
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
                label = "🏡 Đón Bé Mèo Con Vào Tổ Ấm!",
                fillColor = MintUi.MINT_PRIMARY,
                textColor = Color.WHITE,
                radiusDp = 20f,
                textSizeSp = 15f
            ) {
                applyAvatarChoice(selectedFemale)
                val chosenName = nameInput.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: "Bé Cam"
                val starter = gameView.activeCat
                starter.name = chosenName
                starter.breed = selectedBreed
                starter.adoptedAtMs = System.currentTimeMillis()
                starter.carePoints = 0
                starter.equippedHat = null
                starter.equippedNeck = CatOutfit.RED_BOW
                unlockedCosmetics.add(selectedFur.id)
                dbHelper.unlockCosmetic(selectedFur.id)
                gameView.applyCatFurColor(selectedFur)
                unlockMoment(CatMoment.FIRST_DAY_HOME)
                if ((farmState.meals[FarmMeal.WARM_KITTEN_MILK] ?: 0) < 2) {
                    farmState.meals[FarmMeal.WARM_KITTEN_MILK] = 2
                }
                prefs.edit().putBoolean("onboarding_completed", true).apply()
                updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
                savePlayerStateToDatabase()
                handle.dismiss()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        handle.show()
    }

    private fun loadAllStateFromDatabase() {
        val savedPlayer = dbHelper.loadPlayerState()
        val savedCats = dbHelper.loadHouseholdCats()
        farmState = dbHelper.loadFarmState()
        strayKitten = dbHelper.loadStrayKitten(savedCats.map { it.furColor }.toSet())
        unlockedMoments.clear()
        unlockedMoments.addAll(dbHelper.loadUnlockedMoments())
        unlockedMoments.add(CatMoment.FIRST_DAY_HOME)

        val now = System.currentTimeMillis()
        val awaySummary = OfflineCatDiary.applyOfflineReturn(
            cats = savedCats,
            lastSeenMs = savedPlayer.lastSeenMs,
            nowMs = now,
            hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        )
        if (awaySummary?.unlockedCuddleMoment == true) {
            unlockedMoments.add(CatMoment.CUDDLE_PUDDLE)
            dbHelper.saveUnlockedMoment(CatMoment.CUDDLE_PUDDLE)
        }
        pendingAwaySummary = awaySummary

        // Check if real calendar days advanced any cat's stage while offline!
        savedCats.forEach { cat ->
            val st = cat.lifeStage(now)
            if (st >= CatLifeStage.TEEN_KITTEN) unlockedMoments.add(CatMoment.GROWN_TO_TEEN)
            if (st == CatLifeStage.ADULT) unlockedMoments.add(CatMoment.GROWN_TO_ADULT)
        }

        gameView.foodStock = farmState
        gameView.onBowlTapped = ::fillFoodBowl
        val savedBag = dbHelper.loadBagInventory()
        val savedPlaced = dbHelper.loadPlacedItems()
        val savedCosmetics = dbHelper.loadUnlockedCosmetics()

        goldCount = savedPlayer.gold
        playerStyle = savedPlayer.playerStyle
        gameView.chooseAvatar(avatarRes, playerStyle)
        bagInventory.clear()
        bagInventory.putAll(savedBag)
        unlockedCosmetics.clear()
        unlockedCosmetics.addAll(savedCosmetics)
        gameView.loadHouseholdState(savedPlayer, savedCats, savedPlaced, savedPlayer.litterWaste)
    }

    private fun savePlayerStateToDatabase() {
        dbHelper.saveAllHouseholdAndFarm(
            farm = farmState,
            player = SavedPlayerState(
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
                equippedBack = gameView.equippedBack,
                activeCatId = gameView.activeCatId,
                lastSeenMs = System.currentTimeMillis(),
                litterWaste = gameView.litterBox.wasteLevel,
                playerStyle = playerStyle
            ),
            cats = gameView.cats,
            stray = strayKitten
        )
    }

    private fun applyImmersiveEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveEdgeToEdge()
        SoundManager.startBgm()
        updateDailyBadgeUi()
    }

    override fun onPause() {
        super.onPause()
        SoundManager.pauseBgm()
        dailyRetention.save(this)
        savePlayerStateToDatabase()
    }

    private fun updateDailyBadgeUi() {
        if (!::btnDailyRewards.isInitialized || !::dailyRetention.isInitialized) return
        val hasGift = dailyRetention.hasUnclaimedRewards(DailyRetentionState.todayDayKey())
        btnDailyRewards.text = if (hasGift) "🎁 Ngày •!" else "🎁 Ngày"
    }

    private fun openDailyRetentionDialog() {
        val viewModel = DailyRetentionViewModel(
            gateway = object : DailyRetentionGateway {
                override val retentionState: DailyRetentionState get() = dailyRetention
                override val farmState: FarmState get() = this@MainActivity.farmState
                override fun todayDayKey(): Int = DailyRetentionState.todayDayKey()
                override fun grantGold(amount: Int) = addGold(amount)
                override fun onCheckInClaimedSound() = SoundManager.playCoin()
                override fun persistAndRefresh() {
                    dailyRetention.save(this@MainActivity)
                    savePlayerStateToDatabase()
                    updateQuestHudUi()
                    updateDailyBadgeUi()
                }
            },
            adGateway = adGateway
        )

        val handle = MintUi.createDialog(
            context = this,
            title = "🎁 Điểm Danh & Nhiệm Vụ Ngày",
            subtitleBadge = "Chuỗi ${viewModel.uiState.value.checkInStreak}/7 ngày",
            maxWidthDp = 500f
        )

        val unsubscribe = viewModel.uiState.observe { state ->
            handle.setBadge("Chuỗi ${state.checkInStreak}/7 ngày")
            handle.renderInPlace(preserveScroll = true) { body, _ ->
                if (!state.feedback.isNullOrBlank()) {
                    body.addView(MintUi.infoBox(this, state.feedback).apply {
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(MintUi.TEXT_PRIMARY)
                    })
                }

                // 1. 7-Day Cozy Check-in Section
                body.addView(MintUi.sectionLabel(this, "📅 Điểm Danh 7 Ngày Ấm Áp"))
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = state.nextReward.icon,
                    titleText = "Quà Ngày ${state.nextCheckInDay}: ${state.nextReward.label}",
                    subtitleText = if (state.canCheckInToday) "Bấm để nhận quà điểm danh hôm nay!" else "Bạn đã điểm danh hôm nay rồi. Hẹn gặp lại ngày mai nhé!",
                    trailingBadge = if (state.canCheckInToday) "🎁 Nhận ngay" else "✅ Đã nhận",
                    highlighted = state.canCheckInToday
                ) {
                    viewModel.onClaimCheckIn()
                }

                if (state.canDoubleCheckInWithAd) {
                    MintUi.addActionRowCard(
                        context = this,
                        parent = body,
                        iconText = "🎬",
                        titleText = "Xem QC nhận x2 Quà Điểm Danh hôm nay!",
                        subtitleText = "Tự nguyện xem 1 quảng cáo ngắn để nhận gấp đôi quà hôm nay (1 lần/ngày)",
                        trailingBadge = "🎬 x2 Quà",
                        highlighted = true
                    ) {
                        viewModel.onDoubleCheckInWithAd()
                    }
                }

                // Compact 7-day strip summary
                val stripText = DailyRetentionState.CHECK_IN_REWARDS.joinToString("  •  ") { r ->
                    val mark = if (r.dayNumber <= state.checkInStreak) "✅" else "N${r.dayNumber}"
                    "$mark ${r.icon}"
                }
                body.addView(MintUi.infoBox(this, stripText, 11.5f).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 6f) }
                })

                // 2. 3 Auto-Resetting Daily Tasks
                body.addView(MintUi.sectionLabel(this, "✨ 3 Nhiệm Vụ Nhẹ Nhàng Hôm Nay"))
                state.tasks.forEach { taskUi ->
                    val task = taskUi.kind
                    MintUi.addActionRowCard(
                        context = this,
                        parent = body,
                        iconText = task.icon,
                        titleText = task.title,
                        subtitleText = "Thưởng: +${task.rewardGold} 🪙  •  +${task.rewardXp} XP",
                        trailingBadge = when {
                            taskUi.claimed -> "✅ Xong"
                            taskUi.ready -> "🎁 Nhận"
                            else -> "${taskUi.progress}/${task.target}"
                        },
                        highlighted = taskUi.ready
                    ) {
                        viewModel.onClaimTask(task)
                    }
                }
            }
        }
        handle.addOnDismissListener(unsubscribe)
        handle.show()
    }

    private fun openSettingsDialog() {
        val viewModel = SettingsViewModel(
            gateway = object : SettingsGateway {
                override fun isMusicEnabled(): Boolean = SoundManager.musicEnabled
                override fun setMusicEnabled(enabled: Boolean) = SoundManager.setMusicEnabled(enabled)
                override fun isSfxEnabled(): Boolean = SoundManager.sfxEnabled
                override fun setSfxEnabled(enabled: Boolean) = SoundManager.setSfxEnabled(enabled)
                override fun currentWeather(): CozyWeather = AtmosphereEngine.weatherPreference
                override fun setWeather(weather: CozyWeather) {
                    AtmosphereEngine.weatherPreference = weather
                    getSharedPreferences("cat_home_audio", MODE_PRIVATE).edit().putString("weather_pref", weather.id).apply()
                }
                override fun currentTimeLabel(): String = AtmosphereEngine.currentTimeAtmosphere().label
                override fun currentPlayerStyle(): PlayerStyle = playerStyle
                override fun isFemaleAvatar(): Boolean = getSharedPreferences("avatar", MODE_PRIVATE).getBoolean("female", false)
                override fun setFemaleAvatar(female: Boolean) = applyAvatarChoice(female)
                override fun playClickSound() = SoundManager.playPop()
            }
        )

        val handle = MintUi.createDialog(
            context = this,
            title = "⚙️ Cài Đặt & Tiện Ích",
            subtitleBadge = "v1.0",
            maxWidthDp = 460f
        )

        val unsubscribe = viewModel.uiState.observe { state ->
            handle.renderInPlace(preserveScroll = true) { body, _ ->
                if (!state.feedback.isNullOrBlank()) {
                    body.addView(MintUi.infoBox(this, state.feedback, 12f).apply {
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(MintUi.TEXT_PRIMARY)
                    })
                }

                body.addView(MintUi.sectionLabel(this, "🎵 Âm Thanh & Nhạc Nền"))
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = if (state.musicEnabled) "🎵" else "🔇",
                    titleText = "Nhạc nền chill (Acoustic / Kalimba)",
                    subtitleText = "Nhạc nền êm dịu khi chăm sóc đàn mèo",
                    trailingBadge = if (state.musicEnabled) "Đang Bật" else "Đang Tắt",
                    highlighted = state.musicEnabled
                ) {
                    viewModel.onToggleMusic()
                }
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = if (state.sfxEnabled) "🔊" else "🔈",
                    titleText = "Hiệu ứng âm thanh (Meo, rừ rừ, nước, xu)",
                    subtitleText = "Âm thanh phản hồi khi tương tác trong game",
                    trailingBadge = if (state.sfxEnabled) "Đang Bật" else "Đang Tắt",
                    highlighted = state.sfxEnabled
                ) {
                    viewModel.onToggleSfx()
                }

                body.addView(MintUi.sectionLabel(this, "🌤️ Thời Tiết Ngoài Trời (Vườn & Công Viên)"))
                val weatherRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                CozyWeather.entries.forEach { w ->
                    val selected = state.selectedWeather == w
                    val btn = MintUi.pillButton(
                        context = this,
                        label = w.icon,
                        fillColor = if (selected) MintUi.MINT_PRIMARY else Color.WHITE,
                        textColor = if (selected) Color.WHITE else MintUi.TEXT_PRIMARY,
                        radiusDp = 12f,
                        textSizeSp = 15f
                    ) {
                        viewModel.onSelectWeather(w)
                    }
                    weatherRow.addView(btn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(MintUi.dp(this@MainActivity, 2f), 0, MintUi.dp(this@MainActivity, 2f), 0)
                    })
                }
                body.addView(weatherRow)
                body.addView(
                    MintUi.infoBox(this, "Đang chọn: ${state.selectedWeather.icon} ${state.selectedWeather.title}  •  Khung giờ hiện tại: ${state.timeAtmosphereLabel}", 12f)
                        .apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 6f) } }
                )

                body.addView(MintUi.sectionLabel(this, "👔 Thời Trang & Nhân Vật"))
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = state.playerStyle.icon,
                    titleText = "Đổi trang phục cá nhân (${state.playerStyle.title})",
                    subtitleText = "8 bộ thời trang phong cách: Hoodie, Paris, Haori, Biển, Vest, Áo len, Hoàng gia",
                    trailingBadge = "👔 Thay đồ",
                    highlighted = true
                ) {
                    SoundManager.playPop()
                    handle.dismiss()
                    openVisualWardrobeModal(2)
                }
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = if (state.isFemaleAvatar) "👧" else "👦",
                    titleText = "Giới tính nhân vật: ${if (state.isFemaleAvatar) "Nữ" else "Nam"}",
                    subtitleText = "Chạm để chuyển nhanh (giữ nguyên trang phục đã mặc)",
                    trailingBadge = "🔄 Đổi",
                    highlighted = false
                ) {
                    viewModel.onSwitchGender()
                }
                val isLandscapeNow = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = "📱",
                    titleText = "Hướng màn hình: ${if (isLandscapeNow) "Ngang (Landscape)" else "Dọc (Portrait)"}",
                    subtitleText = "Chạm để xoay nhanh giữa chế độ ngang và dọc",
                    trailingBadge = "🔄 Xoay",
                    highlighted = false
                ) {
                    SoundManager.playPop()
                    requestedOrientation = if (isLandscapeNow) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }
                body.addView(
                    MintUi.infoBox(
                        this,
                        "💡 Mẹo chơi nhanh:\n• Dùng Joystick góc dưới trái để di chuyển ở Nhà, Nông Trại & Công Viên.\n• Bấm 🪶 để vẫy cần lông vũ chơi đuổi bắt với mèo.\n• Bấm 📷 để chụp ảnh Polaroid lưu vào Album Kỷ Niệm (📖).\n• Trồng 🌻🌷🌹 ở Nông Trại để cắm bình hoa trang trí nhà hoặc tặng Cô Bán Sữa ở Công Viên!",
                        11.8f
                    ).apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 6f) } }
                )
            }
        }
        handle.addOnDismissListener(unsubscribe)
        handle.show()
    }

    private fun unlockMoment(moment: CatMoment) {
        if (unlockedMoments.add(moment)) {
            dbHelper.saveUnlockedMoment(moment)
            Toast.makeText(this, "📸 Khoảnh khắc mới: ${moment.icon} ${moment.title}!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openCatHouseholdJournal(initialTab: Int = 0) {
        cardShopModal.visibility = View.GONE
        cardCatInfo.visibility = View.GONE
        CatJournalDialogs.showHouseholdAndAlbumDialog(
            context = this,
            cats = gameView.cats,
            activeCatId = gameView.activeCatId,
            unlockedMoments = unlockedMoments,
            initialTab = initialTab,
            onSelectCat = { cat ->
                gameView.selectActiveCat(cat.id, focusCamera = true)
                updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
                savePlayerStateToDatabase()
            },
            onRenameCat = { cat, newName ->
                cat.name = newName
                updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
                savePlayerStateToDatabase()
            },
            onGoParkWithCat = { cat ->
                gameView.selectActiveCat(cat.id, focusCamera = false)
                openPark(cat.id)
            }
        )
    }

    private fun closeFarm() {
        val screen = farmScreen ?: return
        (screen.parent as? ViewGroup)?.removeView(screen)
        farmScreen = null
        farmBack.isEnabled = false
        if (parkScreen == null) {
            findViewById<View>(R.id.main).visibility = View.VISIBLE
            applyImmersiveEdgeToEdge()
        }
    }

    private fun openFarm() {
        if (farmScreen != null) return
        adGateway.maybeShowInterstitial(
            placement = InterstitialPlacement.SCENE_TRANSITION_FARM,
            completedChapters = farmState.currentChapterIndex
        ) {
            launchFarmNow()
        }
    }

    private fun launchFarmNow() {
        if (farmScreen != null) return
        closePark()
        cardShopModal.visibility = View.GONE
        cardCatInfo.visibility = View.GONE
        gameView.setJoystickInput(0f, 0f, 0f)
        farmScreen = FarmScreen(
            context = this,
            avatarRes = avatarRes,
            playerStyle = playerStyle,
            state = farmState,
            adGateway = adGateway,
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
            onUnlockPlotZone = { zone ->
                val spent = farmState.unlockZone(zone, goldCount)
                if (spent != null) {
                    goldCount -= spent
                    updateGoldUi()
                    updateQuestHudUi()
                    savePlayerStateToDatabase()
                    true
                } else {
                    false
                }
            },
            onCraftBouquetItem = { decorItem ->
                val newQty = (bagInventory[decorItem] ?: 0) + 1
                bagInventory[decorItem] = newQty
                dbHelper.saveBagItemQuantity(decorItem, newQty)
            },
            onDailyFarmProgress = { taskKind ->
                dailyRetention.recordTaskProgress(taskKind, DailyRetentionState.todayDayKey())
                dailyRetention.save(this)
                updateDailyBadgeUi()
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

    private fun closePark() {
        val screen = parkScreen ?: return
        (screen.parent as? ViewGroup)?.removeView(screen)
        parkScreen = null
        parkBack.isEnabled = false
        if (farmScreen == null) {
            findViewById<View>(R.id.main).visibility = View.VISIBLE
            applyImmersiveEdgeToEdge()
        }
    }

    private fun openPark(companionCatId: Long = gameView.activeCatId) {
        if (parkScreen != null) return
        adGateway.maybeShowInterstitial(
            placement = InterstitialPlacement.SCENE_TRANSITION_PARK,
            completedChapters = farmState.currentChapterIndex
        ) {
            launchParkNow(companionCatId)
        }
    }

    private fun launchParkNow(companionCatId: Long) {
        if (parkScreen != null) return
        closeFarm()
        cardShopModal.visibility = View.GONE
        cardCatInfo.visibility = View.GONE
        gameView.setJoystickInput(0f, 0f, 0f)

        parkScreen = ParkScreen(
            context = this,
            avatarRes = avatarRes,
            playerStyle = playerStyle,
            householdCats = gameView.cats,
            initialCompanionId = companionCatId,
            farmState = farmState,
            dailyState = dailyRetention,
            adGateway = adGateway,
            strayProvider = { strayKitten },
            onAdoptStrayKitten = { chosenName, rescued ->
                val nextId = (gameView.cats.maxOfOrNull { it.id } ?: 0L) + 1L
                val newKitten = CatProfile(
                    id = nextId,
                    name = chosenName,
                    adoptedAtMs = System.currentTimeMillis(),
                    carePoints = 0,
                    personality = rescued.personality,
                    favoriteMeal = rescued.favoriteMeal,
                    furColor = rescued.furColor,
                    breed = rescued.breed,
                    equippedHat = null,
                    equippedNeck = CatOutfit.RED_BOW,
                    room = gameView.currentRoom,
                    u = 0.48f,
                    v = 0.64f,
                    dirtiness = 15,
                    health = 96,
                    hunger = 20,
                    happiness = 95,
                    energy = 90
                )
                unlockedCosmetics.add(rescued.furColor.id)
                unlockedCosmetics.add("breed_${rescued.breed.id}")
                dbHelper.unlockCosmetic(rescued.furColor.id)
                dbHelper.unlockCosmetic("breed_${rescued.breed.id}")
                gameView.addAdoptedCat(newKitten)
                strayKitten = StrayKittenState.createNext(
                    rescued.seedIndex + 1,
                    gameView.cats.map { it.furColor }.toSet()
                )
                savePlayerStateToDatabase()
                newKitten
            },
            gold = { goldCount },
            spendGold = { cost ->
                if (goldCount >= cost) {
                    goldCount -= cost
                    updateGoldUi()
                    savePlayerStateToDatabase()
                    true
                } else {
                    false
                }
            },
            onMomentUnlocked = { moment, _ ->
                unlockMoment(moment)
            },
            onStageGrown = { cat, stage ->
                CatJournalDialogs.showGrowthCelebrationDialog(this, cat, stage)
            },
            onParkDailyProgress = { taskKind ->
                dailyRetention.recordTaskProgress(taskKind, DailyRetentionState.todayDayKey())
                dailyRetention.save(this)
                updateDailyBadgeUi()
            },
            onGoFarm = {
                closePark()
                openFarm()
            },
            onChanged = {
                updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
                savePlayerStateToDatabase()
            },
            onExitHome = {
                updateGoldUi()
                updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
                gameView.invalidate()
                closePark()
            }
        ).also { screen ->
            findViewById<View>(R.id.main).visibility = View.GONE
            findViewById<ViewGroup>(android.R.id.content).addView(screen, ViewGroup.LayoutParams(-1, -1))
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            parkBack.isEnabled = true
        }
    }

    // ---- Mint Styled Popups & Dialogs ----

    private fun openGoldHubDialog(initialTab: GoldHubTab = GoldHubTab.SPIN_WHEEL) {
        val viewModel = GoldHubViewModel(
            gateway = object : GoldHubGateway {
                override fun currentGold(): Int = goldCount
                override fun grantGold(amount: Int) = addGold(amount)
                override fun onWinSound(isJackpot: Boolean) {
                    SoundManager.playCoin()
                    if (isJackpot) SoundManager.playHappyChirp()
                }
                override fun onClickSound() = SoundManager.playPop()
                override fun purchaseGoldPack(pack: GoldPack, onResult: (Boolean, String) -> Unit) {
                    showGoldPackCheckoutConfirm(pack, onResult)
                }
            },
            adGateway = adGateway
        )
        if (initialTab != GoldHubTab.SPIN_WHEEL) {
            viewModel.onSelectTab(initialTab)
        }

        val handle = MintUi.createDialog(
            context = this,
            title = "🪙 Kho Vàng & Vòng Quay",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 500f
        )

        // Persistent mounted views so GoldSpinWheelView animates smoothly without ever recreating!
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        lateinit var btnTabSpin: android.widget.Button
        lateinit var btnTabBuy: android.widget.Button

        btnTabSpin = MintUi.pillButton(this, "🎡 Vòng Quay QC", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13f) {
            viewModel.onSelectTab(GoldHubTab.SPIN_WHEEL)
        }
        btnTabBuy = MintUi.pillButton(this, "💎 Mua Vàng", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
            viewModel.onSelectTab(GoldHubTab.BUY_GOLD)
        }
        tabRow.addView(btnTabSpin, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        tabRow.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))
        tabRow.addView(btnTabBuy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        handle.body.addView(tabRow)

        val feedbackBanner = MintUi.infoBox(this, "", 12.2f).apply {
            setTypeface(null, Typeface.BOLD)
            setTextColor(MintUi.TEXT_PRIMARY)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 8f) }
        }
        handle.body.addView(feedbackBanner)

        // ---- Tab 1: Lucky Gold Spin Wheel (10 Rewarded Ads / Day) ----
        val spinSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 8f) }
        }
        val spinSubInfo = MintUi.infoBox(
            this,
            "Xem 1 quảng cáo thưởng để quay 1 lượt (10 – 500 🪙). Mỗi ngày tối đa 10 lượt quay giúp bạn kiếm thêm vàng mà không lo lạm phát!",
            11.8f
        )
        spinSection.addView(spinSubInfo, LinearLayout.LayoutParams(-1, -2))

        val wheelView = GoldSpinWheelView(this)
        spinSection.addView(
            wheelView,
            LinearLayout.LayoutParams(MintUi.dp(this, 236f), MintUi.dp(this, 236f)).apply {
                topMargin = MintUi.dp(this@MainActivity, 8f)
                bottomMargin = MintUi.dp(this@MainActivity, 6f)
            }
        )

        val btnSpinAction = MintUi.pillButton(
            context = this,
            label = "🎬 Xem QC & Quay Vàng!",
            fillColor = MintUi.MINT_PRIMARY,
            textColor = Color.WHITE,
            radiusDp = 16f,
            textSizeSp = 14f
        ) {
            viewModel.onWatchAdAndSpin()
        }
        spinSection.addView(
            btnSpinAction,
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 4f) }
        )
        handle.body.addView(spinSection)

        // ---- Tab 2: Balanced Gold Shop (Pure Gold Packs) ----
        val buySection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 8f) }
        }
        buySection.addView(
            MintUi.infoBox(
                this,
                "Chọn gói vàng bạn muốn mua để cộng trực tiếp vào số dư vàng của bạn:",
                11.8f
            )
        )
        GoldPack.entries.forEach { pack ->
            val tagPrefix = pack.highlightTag?.let { "[$it] " } ?: ""
            MintUi.addActionRowCard(
                context = this,
                parent = buySection,
                iconText = pack.icon,
                titleText = "${pack.title} • ${pack.totalGold} 🪙",
                subtitleText = "$tagPrefix${pack.description}",
                trailingBadge = pack.priceVndLabel,
                highlighted = pack.highlightTag != null
            ) {
                viewModel.onBuyGoldPack(pack)
            }
        }
        handle.body.addView(buySection)

        var handledSpinToken = 0L

        val unsubscribe = viewModel.uiState.observe { state ->
            handle.setBadge("🪙 ${state.currentGold}")

            val spinSelected = state.selectedTab == GoldHubTab.SPIN_WHEEL
            btnTabSpin.text = "🎡 Vòng Quay (${state.remainingSpinsToday}/${state.maxSpinsPerDay})"
            btnTabSpin.background = MintUi.cardDrawable(
                this,
                if (spinSelected) MintUi.MINT_PRIMARY else MintUi.MINT_SECONDARY,
                Color.WHITE,
                14f,
                1.3f
            )
            btnTabSpin.setTextColor(if (spinSelected) Color.WHITE else MintUi.TEXT_PRIMARY)

            btnTabBuy.background = MintUi.cardDrawable(
                this,
                if (!spinSelected) MintUi.MINT_PRIMARY else MintUi.MINT_SECONDARY,
                Color.WHITE,
                14f,
                1.3f
            )
            btnTabBuy.setTextColor(if (!spinSelected) Color.WHITE else MintUi.TEXT_PRIMARY)

            spinSection.visibility = if (spinSelected) View.VISIBLE else View.GONE
            buySection.visibility = if (!spinSelected) View.VISIBLE else View.GONE

            if (state.feedback.isNullOrBlank()) {
                feedbackBanner.visibility = View.GONE
            } else {
                feedbackBanner.text = state.feedback
                feedbackBanner.visibility = View.VISIBLE
            }

            btnSpinAction.isEnabled = !state.isSpinning && state.remainingSpinsToday > 0
            btnSpinAction.text = when {
                state.isSpinning -> "🎡 Đang quay..."
                state.remainingSpinsToday > 0 -> "🎬 Xem QC & Quay Vàng (còn ${state.remainingSpinsToday}/${state.maxSpinsPerDay})"
                else -> "⏳ Đã hết 10 lượt hôm nay (Hẹn mai nhé!)"
            }

            // Trigger smooth animated wheel rotation exactly once per spin token
            val sliceToSpin = state.activeSpinSlice
            if (state.isSpinning && sliceToSpin != null && state.activeSpinToken != handledSpinToken) {
                handledSpinToken = state.activeSpinToken
                wheelView.spinToSlice(
                    sliceIndex = sliceToSpin.index,
                    onTick = { SoundManager.playPop() },
                    onFinished = { viewModel.onSpinAnimationFinished(sliceToSpin) }
                )
            }
        }

        handle.addOnDismissListener {
            wheelView.cancelSpin()
            unsubscribe()
        }
        handle.show()
    }

    private fun showGoldPackCheckoutConfirm(
        pack: GoldPack,
        onResult: (Boolean, String) -> Unit
    ) {
        val confirm = MintUi.createDialog(
            context = this,
            title = "${pack.icon} Xác Nhận Mua Vàng",
            subtitleBadge = pack.priceVndLabel,
            maxWidthDp = 420f
        )
        val bonusLine = if (pack.bonusGold > 0) " (gồm ${pack.baseGold} + ${pack.bonusGold} 🪙 thưởng)" else ""
        confirm.body.addView(
            MintUi.infoBox(
                this,
                "Gói: ${pack.title}\n" +
                    "Nhận ngay: ${pack.totalGold} 🪙$bonusLine\n" +
                    "Giá niêm yết: ${pack.priceVndLabel}\n" +
                    "Mã SKU Google Play: ${pack.productId}\n\n" +
                    "🧪 Đang ở bản thử nghiệm (Test Billing): bấm Xác Nhận để cộng vàng kiểm thử trực tiếp. Khi xuất bản lên Google Play chỉ cần nối BillingClient vào SKU trên.",
                12f
            )
        )
        confirm.footer.visibility = View.VISIBLE
        confirm.footer.addView(
            MintUi.pillButton(this, "Hủy", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
                SoundManager.playPop()
                confirm.dismiss()
            }
        )
        confirm.footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))
        confirm.footer.addView(
            MintUi.pillButton(this, "✅ Xác Nhận (${pack.priceVndLabel})", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13f) {
                confirm.dismiss()
                onResult(true, "🎉 Đã nhận +${pack.totalGold} 🪙 từ gói ${pack.title}!")
            }
        )
        confirm.show()
    }

    private fun openShopMenuDialog() {
        val handle = MintUi.createDialog(
            context = this,
            title = "🛒 Trung Tâm Mua Sắm",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 480f
        )
        var foodShopUnsubscribe: (() -> Unit)? = null

        lateinit var renderMenu: () -> Unit
        fun renderFoodShopInPlace() {
            foodShopUnsubscribe?.invoke()
            handle.setTitle("🍼 Tiệm Thức Ăn & Sữa Mèo Con")
            foodShopUnsubscribe = bindFoodShopToHandle(handle, onBackToMenu = {
                foodShopUnsubscribe?.invoke()
                foodShopUnsubscribe = null
                renderMenu()
            })
        }

        renderMenu = {
            handle.setTitle("🛒 Trung Tâm Mua Sắm")
            handle.setBadge("🪙 $goldCount")
            handle.renderInPlace(preserveScroll = false) { body, _ ->
                body.addView(
                    MintUi.infoBox(this, "Chọn danh mục bạn muốn mua sắm cho tổ ấm và đàn mèo cưng:")
                )
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = "🛋️",
                    titleText = "Nội thất, Khay cát & Đồ chơi mèo",
                    subtitleText = "Mua khay cát vệ sinh, trụ cào móng, sofa, bàn ghế, cây xanh",
                    trailingBadge = "Mở ❯",
                    highlighted = true
                ) {
                    handle.dismiss()
                    openVisualShopModal(ShopCategory.CAT_TOYS)
                }
                MintUi.addActionRowCard(
                    context = this,
                    parent = body,
                    iconText = "🍼",
                    titleText = "Tiệm Sữa Ấm & Thức Ăn Mèo",
                    subtitleText = "Mua Sữa ấm cho mèo con hoặc đồ ăn chế biến sẵn",
                    trailingBadge = "Mua ❯"
                ) {
                    SoundManager.playPop()
                    renderFoodShopInPlace()
                }
            }
        }

        handle.addOnDismissListener {
            foodShopUnsubscribe?.invoke()
            foodShopUnsubscribe = null
        }
        renderMenu()
        handle.show()
    }

    private fun bindFoodShopToHandle(
        handle: MintUi.MintDialogHandle,
        onBackToMenu: (() -> Unit)? = null
    ): () -> Unit {
        val viewModel = FoodShopViewModel(
            gateway = object : FoodShopGateway {
                override val farmState: FarmState get() = this@MainActivity.farmState
                override fun currentGold(): Int = goldCount
                override fun spendGold(amount: Int): Boolean {
                    if (goldCount < amount) return false
                    goldCount -= amount
                    return true
                }
                override fun onPurchasedSound() = SoundManager.playCoin()
                override fun persistAndRefresh() {
                    updateGoldUi()
                    savePlayerStateToDatabase()
                }
            }
        )
        var firstRender = true
        return viewModel.uiState.observe { state ->
            val keepScroll = !firstRender
            firstRender = false
            handle.setBadge("🪙 ${state.gold}")
            handle.renderInPlace(preserveScroll = keepScroll) { body, footer ->
                body.addView(
                    MintUi.infoBox(this, "Chạm vào món ăn để mua thêm vào kho (hoặc tự nấu miễn phí tại Nhà Bếp Nông trại 🌾):")
                )
                if (!state.feedback.isNullOrBlank()) {
                    body.addView(
                        MintUi.infoBox(this, state.feedback, 12.2f).apply {
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(MintUi.TEXT_PRIMARY)
                            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = MintUi.dp(this@MainActivity, 6f) }
                        }
                    )
                }
                state.meals.forEach { row ->
                    val meal = row.meal
                    val kittenTag = if (CatGrowth.isKittenSoftMeal(meal)) "  •  🍼 Mềm cho mèo con" else ""
                    MintUi.addActionRowCard(
                        context = this,
                        parent = body,
                        iconText = meal.icon,
                        titleText = "${meal.title}  (Kho: ${row.stock})",
                        subtitleText = "Giảm ${meal.nutrition} đói  •  +${meal.happiness} vui vẻ$kittenTag",
                        trailingBadge = "🪙 ${meal.price}",
                        highlighted = row.canAfford
                    ) {
                        viewModel.onBuyMeal(meal)
                    }
                }
                if (onBackToMenu != null) {
                    footer.visibility = View.VISIBLE
                    footer.addView(
                        MintUi.pillButton(this, "❮ Quay lại", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
                            SoundManager.playPop()
                            onBackToMenu()
                        }
                    )
                }
            }
        }
    }

    private fun buyFood() {
        val handle = MintUi.createDialog(
            context = this,
            title = "🍼 Tiệm Thức Ăn & Sữa Mèo Con",
            subtitleBadge = "🪙 $goldCount",
            maxWidthDp = 480f
        )
        val unsubscribe = bindFoodShopToHandle(handle)
        handle.addOnDismissListener(unsubscribe)
        handle.show()
    }

    private fun fillFoodBowl(bowl: PlacedItem) {
        val available = FarmMeal.entries.filter { (farmState.meals[it] ?: 0) > 0 }
        val active = gameView.activeCat
        val handle = MintUi.createDialog(
            context = this,
            title = "🍲 Đổ Thức Ăn Vào Bát",
            subtitleBadge = "Kho: ${available.sumOf { farmState.meals[it] ?: 0 }} món",
            maxWidthDp = 470f
        )
        if (available.isEmpty()) {
            handle.body.addView(
                MintUi.infoBox(
                    this,
                    "Kho thức ăn hiện đang trống! Bạn có thể ra Nhà Bếp ở Nông trại để nấu từ nông sản thu hoạch, hoặc mua Sữa ấm trong Tiệm Thức Ăn."
                )
            )
        } else {
            handle.body.addView(
                MintUi.infoBox(
                    this,
                    "Món khoái khẩu của ${active.name}: ${active.favoriteMeal.icon} ${active.favoriteMeal.title}${if (active.lifeStage() == CatLifeStage.BABY_KITTEN) "\n🍼 Mèo con rất thích Sữa ấm, Cháo bắp & Cà rốt nghiền!" else ""}"
                )
            )
            available.forEach { meal ->
                val qty = farmState.meals[meal] ?: 0
                val isFav = meal == active.favoriteMeal
                MintUi.addActionRowCard(
                    context = this,
                    parent = handle.body,
                    iconText = meal.icon,
                    titleText = meal.title + if (isFav) " 🌟" else "",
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
        val viewModel = StoryJournalViewModel(
            gateway = object : StoryJournalGateway {
                override val farmState: FarmState get() = this@MainActivity.farmState
                override fun placedItems(): List<PlacedItem> = gameView.allPlacedItems
                override fun applyChapterReward(claim: ChapterRewardClaim) {
                    SoundManager.playCoin()
                    applyChapterRewardClaim(claim)
                }
            }
        )

        val init = viewModel.uiState.value
        val handle = MintUi.createDialog(
            context = this,
            title = "📖 Nhật Ký Tổ Ấm & Nông Trại",
            subtitleBadge = "⭐ Lv.${init.level} (${init.xp}/${init.xpForNextLevel} XP)",
            maxWidthDp = 520f
        )

        val unsubscribe = viewModel.uiState.observe { state ->
            handle.setBadge("⭐ Lv.${state.level} (${state.xp}/${state.xpForNextLevel} XP)")
            handle.renderInPlace(preserveScroll = true) { body, footer ->
                if (!state.feedback.isNullOrBlank()) {
                    body.addView(
                        MintUi.infoBox(this, state.feedback).apply {
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(MintUi.TEXT_PRIMARY)
                        }
                    )
                }

                val chapter = state.chapter
                if (chapter != null) {
                    body.addView(MintUi.sectionLabel(this, "${chapter.icon} ${chapter.title}"))
                    body.addView(MintUi.infoBox(this, "${chapter.narrator}: “${chapter.storyText}”"))
                    state.goals.forEach { goal ->
                        MintUi.addActionRowCard(
                            context = this,
                            parent = body,
                            iconText = goal.icon,
                            titleText = goal.description,
                            subtitleText = if (goal.completed) "Đã hoàn thành mục tiêu!" else "Đang thực hiện...",
                            trailingBadge = if (goal.completed) "✅ ${goal.current}/${goal.target}" else "${goal.current}/${goal.target}",
                            highlighted = goal.completed
                        )
                    }
                    body.addView(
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
                    body.addView(MintUi.sectionLabel(this, "👑 Danh Hiệu: Chủ Tổ Ấm Huyền Thoại"))
                    body.addView(
                        MintUi.infoBox(
                            this,
                            "Bạn đã hoàn thành trọn vẹn các Chương Cốt Truyện! Hãy tiếp tục chăm sóc đàn mèo và giao Đơn hàng để mở Rương Mùa Vụ định kỳ."
                        )
                    )
                    MintUi.addActionRowCard(
                        context = this,
                        parent = body,
                        iconText = "🎁",
                        titleText = "Rương Mùa Vụ Huyền Thoại",
                        subtitleText = "Thưởng định kỳ theo mốc đơn hàng tăng dần (+180 🪙 +100 XP)",
                        trailingBadge = "${state.ordersCompleted}/${state.nextPrestigeTarget} đơn",
                        highlighted = state.canClaimPrestige
                    )
                }

                footer.visibility = View.VISIBLE
                footer.addView(
                    MintUi.pillButton(this, "🐾 Đàn Mèo (${gameView.cats.size})", MintUi.MINT_SECONDARY, MintUi.TEXT_PRIMARY, textSizeSp = 13f) {
                        handle.dismiss()
                        openCatHouseholdJournal(0)
                    }
                )
                footer.addView(Space(this), LinearLayout.LayoutParams(MintUi.dp(this, 8f), 1))
                when {
                    state.canClaimChapter -> {
                        footer.addView(
                            MintUi.pillButton(this, "🎉 Nhận Thưởng!", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13.5f) {
                                viewModel.onClaimChapter()
                            }
                        )
                    }
                    state.canClaimPrestige -> {
                        footer.addView(
                            MintUi.pillButton(this, "🎁 Mở Rương!", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13.5f) {
                                viewModel.onClaimPrestigeChest()
                            }
                        )
                    }
                    else -> {
                        footer.addView(
                            MintUi.pillButton(this, "🌳 Đi Công Viên", MintUi.MINT_PRIMARY, Color.WHITE, textSizeSp = 13f) {
                                handle.dismiss()
                                openPark(gameView.activeCatId)
                            }
                        )
                    }
                }
            }
        }

        handle.addOnDismissListener(unsubscribe)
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
            "Căn phòng này đang khóa! Bạn có thể hoàn thành Chương ${room.unlockChapterHint} trong Nhật Ký để nhận chìa khóa mở miễn phí, hoặc dùng ${room.unlockGoldCost} 🪙 để mở ngay bây giờ."
        } else {
            "Mở khóa căn phòng mới này với ${room.unlockGoldCost} 🪙."
        }
        handle.body.addView(MintUi.infoBox(this, msg))

        if (goldCount >= room.unlockGoldCost) {
            handle.footer.visibility = View.VISIBLE
            handle.footer.addView(
                MintUi.pillButton(this, "🔓 Mở Ngay (${room.unlockGoldCost} 🪙)", MintUi.MINT_PRIMARY, Color.WHITE) {
                    val spent = farmState.unlockRoomWithGold(room, goldCount)
                    handle.dismiss()
                    if (spent != null) {
                        goldCount -= spent
                        updateGoldUi()
                        gameView.enterUnlockedDoor(room)
                        updateQuestHudUi()
                        savePlayerStateToDatabase()
                        Toast.makeText(this, "🎉 Đã mở khóa ${room.icon} ${room.title}!", Toast.LENGTH_SHORT).show()
                    }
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
        val c = gameView.activeCat
        tvShopModalTitle.text = "👕 Tủ Đồ: ${c.breed.flag} ${c.name}"
        tvShopModalGold.text = "🪙 $goldCount"
        layoutShopTabs.visibility = View.VISIBLE
        tabCatToys.text = "🌍 Loài mèo"
        tabPlants.text = "🎨 Màu lông"
        tabElectronics.text = "👔 Đồ chủ"
        tabHousehold.text = "🎀 Phụ kiện"
        selectWardrobeTab(tabIndex)
    }

    private fun selectWardrobeTab(tabIndex: Int) {
        currentWardrobeTabIndex = tabIndex
        styleModalTabs(tabIndex)

        val c = gameView.activeCat
        tvShopModalTitle.text = if (tabIndex == 2) {
            "👔 Thời Trang Chủ: ${playerStyle.icon} ${playerStyle.title}"
        } else {
            "👕 Tủ Đồ: ${c.breed.flag} ${c.name}"
        }

        when (tabIndex) {
            0 -> gridShopItems.adapter = CatBreedGridAdapter(CatBreed.entries)
            1 -> gridShopItems.adapter = FurColorGridAdapter(CatFurColor.entries)
            2 -> gridShopItems.adapter = PlayerStyleGridAdapter(PlayerStyle.entries)
            else -> gridShopItems.adapter = OutfitGridAdapter(CatOutfit.entries)
        }
    }

    private inner class CatBreedGridAdapter(private val breeds: List<CatBreed>) : BaseAdapter() {
        override fun getCount(): Int = breeds.size
        override fun getItem(position: Int): CatBreed = breeds[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_fashion_grid_card, parent, false)
            val breed = breeds[position]
            val preview = view.findViewById<FashionPreviewView>(R.id.fashionPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnFashionAction)

            preview.outfit = null
            preview.furColor = null
            preview.playerStyle = null
            preview.breed = breed

            val key = "breed_${breed.id}"
            val isUnlocked = breed.price == 0 || unlockedCosmetics.contains(key)
            val isEquipped = gameView.activeCat.breed == breed

            when {
                isEquipped -> {
                    btnAction.text = "✅ ${breed.flag}"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_selected)
                    btnAction.setTextColor(Color.WHITE)
                }
                isUnlocked -> {
                    btnAction.text = "${breed.flag} ${breed.title}"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_unselected)
                    btnAction.setTextColor(MintUi.TEXT_PRIMARY)
                }
                else -> {
                    btnAction.text = "${breed.flag} 🪙 ${breed.price}"
                    btnAction.setBackgroundResource(R.drawable.bg_mint_gold_pill)
                    btnAction.setTextColor(MintUi.TEXT_GOLD)
                }
            }

            val clickListener = View.OnClickListener {
                if (isUnlocked) {
                    gameView.activeCat.breed = breed
                    gameView.applyCatFurColor(breed.defaultFur)
                    tvShopModalTitle.text = "👕 Tủ Đồ: ${breed.flag} ${gameView.activeCat.name}"
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                    Toast.makeText(this@MainActivity, "${breed.flag} ${breed.title} (${breed.origin})", Toast.LENGTH_SHORT).show()
                } else if (goldCount >= breed.price) {
                    goldCount -= breed.price
                    updateGoldUi()
                    unlockedCosmetics.add(key)
                    dbHelper.unlockCosmetic(key)
                    gameView.activeCat.breed = breed
                    gameView.applyCatFurColor(breed.defaultFur)
                    tvShopModalTitle.text = "👕 Tủ Đồ: ${breed.flag} ${gameView.activeCat.name}"
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                    Toast.makeText(this@MainActivity, "🎉 Đã mở khóa giống ${breed.flag} ${breed.title}!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Cần ${breed.price} 🪙 để mở khóa ${breed.title}!", Toast.LENGTH_SHORT).show()
                }
            }
            view.setOnClickListener(clickListener)
            btnAction.setOnClickListener(clickListener)
            return view
        }
    }

    private inner class PlayerStyleGridAdapter(private val styles: List<PlayerStyle>) : BaseAdapter() {
        override fun getCount(): Int = styles.size
        override fun getItem(position: Int): PlayerStyle = styles[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_fashion_grid_card, parent, false)
            val style = styles[position]
            val preview = view.findViewById<FashionPreviewView>(R.id.fashionPreviewView)
            val btnAction = view.findViewById<TextView>(R.id.btnFashionAction)

            preview.outfit = null
            preview.furColor = null
            preview.breed = null
            preview.previewFemale = (avatarRes == R.drawable.farmer_female)
            preview.playerStyle = style

            val isUnlocked = style.price == 0 || unlockedCosmetics.contains(style.cosmeticKey)
            val isEquipped = playerStyle == style

            when {
                isEquipped -> {
                    btnAction.text = "✅ ${style.icon} Đang mặc"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_selected)
                    btnAction.setTextColor(Color.WHITE)
                }
                isUnlocked -> {
                    btnAction.text = "${style.icon} ${style.title}"
                    btnAction.setBackgroundResource(R.drawable.bg_tab_unselected)
                    btnAction.setTextColor(MintUi.TEXT_PRIMARY)
                }
                else -> {
                    btnAction.text = "${style.icon} 🪙 ${style.price}"
                    btnAction.setBackgroundResource(R.drawable.bg_mint_gold_pill)
                    btnAction.setTextColor(MintUi.TEXT_GOLD)
                }
            }

            val clickListener = View.OnClickListener {
                if (isUnlocked) {
                    playerStyle = style
                    gameView.setPlayerStyle(style)
                    tvShopModalTitle.text = "👔 Thời Trang Chủ: ${style.icon} ${style.title}"
                    SoundManager.playPop()
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                    Toast.makeText(this@MainActivity, "${style.icon} ${style.title}: ${style.description}", Toast.LENGTH_SHORT).show()
                } else if (goldCount >= style.price) {
                    goldCount -= style.price
                    updateGoldUi()
                    unlockedCosmetics.add(style.cosmeticKey)
                    dbHelper.unlockCosmetic(style.cosmeticKey)
                    playerStyle = style
                    gameView.setPlayerStyle(style)
                    tvShopModalTitle.text = "👔 Thời Trang Chủ: ${style.icon} ${style.title}"
                    SoundManager.playCoin()
                    savePlayerStateToDatabase()
                    notifyDataSetChanged()
                    Toast.makeText(this@MainActivity, "🎉 Đã mua & mặc ${style.icon} ${style.title}!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Cần ${style.price} 🪙 để mua ${style.title}!", Toast.LENGTH_SHORT).show()
                }
            }
            view.setOnClickListener(clickListener)
            btnAction.setOnClickListener(clickListener)
            return view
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
            preview.breed = null
            preview.playerStyle = null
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
            preview.breed = null
            preview.playerStyle = null
            preview.previewCatBreed = gameView.activeCat.breed
            preview.previewCatFur = gameView.activeCat.furColor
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
            if (item.isRewardedAdItem) {
                val prog = adGateway.policy.getItemAdProgress(item.id)
                btnAction.text = if (item.rewardedAdsRequired <= 1) "🎬 Miễn phí" else "🎬 $prog/${item.rewardedAdsRequired}"
                btnAction.setBackgroundResource(R.drawable.bg_mint_gold_pill)
                btnAction.setTextColor(MintUi.TEXT_GOLD)
            } else {
                btnAction.text = "🪙 ${item.price}"
                val affordable = goldCount >= item.price
                btnAction.setBackgroundResource(if (affordable) R.drawable.bg_tab_selected else R.drawable.bg_mint_gold_pill)
                btnAction.setTextColor(if (affordable) Color.WHITE else MintUi.TEXT_GOLD)
            }

            val buyClickListener = View.OnClickListener {
                onBuyShopItemClicked(item) { notifyDataSetChanged() }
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

    private fun onBuyShopItemClicked(itemType: GameItemType, onInPlaceRefresh: () -> Unit = {}) {
        if (itemType.isRewardedAdItem) {
            if (!adGateway.isRewardedAvailable(RewardedPlacement.SHOP_EXCLUSIVE_ITEM)) {
                Toast.makeText(
                    this,
                    "Bạn đã dùng hết 6 lượt QC nhận nội thất đẹp hôm nay rồi, hẹn ngày mai nhé!",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            adGateway.showRewarded(
                placement = RewardedPlacement.SHOP_EXCLUSIVE_ITEM,
                onRewardEarned = {
                    val (progress, earned) = adGateway.policy.recordItemAdProgress(itemType.id, itemType.rewardedAdsRequired)
                    if (earned) {
                        SoundManager.playCoin()
                        cardShopModal.visibility = View.GONE
                        gameView.placeNewItemInRoom(itemType)
                        Toast.makeText(this, "🎉 Đã nhận miễn phí ${itemType.icon} từ Quà Quảng Cáo!", Toast.LENGTH_SHORT).show()
                    } else {
                        SoundManager.playPop()
                        onInPlaceRefresh()
                        Toast.makeText(this, "🎬 Đã tích $progress/${itemType.rewardedAdsRequired} lượt xem QC cho ${itemType.icon}!", Toast.LENGTH_SHORT).show()
                    }
                },
                onClosedWithoutReward = {
                    Toast.makeText(this, "ℹ️ Hãy xem hết quảng cáo để tích lượt nhận ${itemType.icon} nhé!", Toast.LENGTH_SHORT).show()
                }
            )
            return
        }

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
        val cat = gameView.activeCat
        val stage = cat.lifeStage()
        val days = cat.ageDays()
        val weight = CatGrowth.formatWeight(days, cat.personality == CatPersonality.FOODIE)

        val catBaseBmp = CatBreedSprites.getPortraitBitmap(assets, cat.breed)
        ivCatInfoAvatar.setImageBitmap(
            CatFashionRenderer.renderEquippedPortrait(
                baseBmp = catBaseBmp,
                breed = cat.breed,
                furColor = cat.furColor,
                backOutfit = cat.equippedBack,
                neckOutfit = cat.equippedNeck,
                glassesOutfit = cat.equippedGlasses,
                hatOutfit = cat.equippedHat
            )
        )
        ivCatInfoAvatar.colorFilter = null
        tvCatInfoName.text = "${stage.icon} ${cat.name} • Ngày $days"
        tvCatInfoColorName.text = "${cat.breed.flag} ${cat.breed.title} • ${stage.title} ($weight)"
        updateCatInfoCardUi(cat.dirtiness, cat.health, cat.hunger)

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
            gameView.focusOnCatWithZoom(1.42f)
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
        val cat = gameView.activeCat
        val stageIcon = cat.lifeStage().icon
        val countTag = if (gameView.cats.size > 1) " (${gameView.cats.size}🐱)" else ""
        tvCatStatus.text = "${gameView.currentRoom.icon} $stageIcon ${cat.name}$countTag"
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

    override fun onActiveCatSelected(cat: CatProfile) {
        updateCatStatusUi(cat.state, cat.dirtiness, cat.health, cat.hunger)
    }

    override fun onMomentUnlocked(moment: CatMoment, cat: CatProfile) {
        unlockMoment(moment)
    }

    override fun onStageGrown(cat: CatProfile, newStage: CatLifeStage) {
        updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
        savePlayerStateToDatabase()
        CatJournalDialogs.showGrowthCelebrationDialog(this, cat, newStage)
    }

    override fun onCatTapped(dirtiness: Int, health: Int, hungerLevel: Int) {
        showCatInfoCard(focusCamera = true)
    }

    override fun onRoomChanged(newRoom: RoomType) {
        updateCatStatusUi(gameView.catState, gameView.dirtiness, gameView.health, gameView.hungerLevel)
        savePlayerStateToDatabase()
    }

    override fun onZoomChanged(zoomScale: Float) {
        btnZoomReset.text = "🔍 ${(zoomScale * 100).roundToInt()}%"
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
