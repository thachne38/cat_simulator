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
    private lateinit var btnExitBathroom: View
    private lateinit var btnBag: TextView
    private lateinit var btnWardrobe: TextView
    private lateinit var btnEditRoom: TextView
    private lateinit var btnToggleBorder: TextView
    private lateinit var btnZoomReset: TextView
    private lateinit var layoutPlacementBar: LinearLayout

    // Bottom Action Progress Bar Views
    private lateinit var layoutActionProgress: View
    private lateinit var tvActionProgressIcon: TextView
    private lateinit var pbActionProgress: ProgressBar
    private lateinit var tvActionProgressPct: TextView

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

    private var goldCount = 600
    private val bagInventory = LinkedHashMap<GameItemType, Int>()
    private val unlockedCosmetics = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        btnExitBathroom = findViewById(R.id.btnExitBathroom)
        btnBag = findViewById(R.id.btnBag)
        btnWardrobe = findViewById(R.id.btnWardrobe)
        btnEditRoom = findViewById(R.id.btnEditRoom)
        btnToggleBorder = findViewById(R.id.btnToggleBorder)
        btnZoomReset = findViewById(R.id.btnZoomReset)
        layoutPlacementBar = findViewById(R.id.layoutPlacementBar)

        // Bottom Action Progress Bar bindings
        layoutActionProgress = findViewById(R.id.layoutActionProgress)
        tvActionProgressIcon = findViewById(R.id.tvActionProgressIcon)
        pbActionProgress = findViewById(R.id.pbActionProgress)
        tvActionProgressPct = findViewById(R.id.tvActionProgressPct)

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

        // Connect 360-degree virtual joystick
        joystick360.listener = object : Joystick360View.OnJoystickMoveListener {
            override fun onMove(dx: Float, dy: Float, strength: Float, angleDegrees: Float) {
                gameView.setJoystickInput(dx, dy, strength)
                if (strength <= 0.05f) {
                    savePlayerStateToDatabase()
                }
            }
        }

        // Top Gold pill (tap for bonus gold)
        findViewById<View>(R.id.btnGoldPill).setOnClickListener {
            addGold(50)
        }

        // Top Cat Status pill (tap to open Cat Info panel)
        findViewById<View>(R.id.btnCatStatusPill).setOnClickListener {
            showCatInfoCard(focusCamera = true)
        }

        // Exit Bathroom button -> returns to Living Room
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

        // Right border icon button: Shopping (🛒)
        findViewById<View>(R.id.btnShop).setOnClickListener {
            openVisualShopModal(ShopCategory.CAT_TOYS)
        }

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
        dbHelper.savePlayerState(
            SavedPlayerState(
                gold = goldCount,
                currentRoom = gameView.currentRoom,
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

    // ---- 1) Visual Icon-Only Shopping Modal (🛒) ----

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
    }

    private fun updateCatStatusUi(
        state: CatState,
        dirtiness: Int,
        health: Int,
        hungerLevel: Int
    ) {
        tvCatStatus.text = "${gameView.currentRoom.icon} ${state.icon}"
        updateCatInfoCardUi(dirtiness, health, hungerLevel)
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
        val isBath = newRoom == RoomType.BATH_ROOM
        btnExitBathroom.visibility = if (isBath) View.VISIBLE else View.GONE
        savePlayerStateToDatabase()
    }

    override fun onActionProgressUpdated(isActive: Boolean, icon: String, progressPercent: Int) {
        if (isActive) {
            layoutActionProgress.visibility = View.VISIBLE
            tvActionProgressIcon.text = icon
            pbActionProgress.progress = progressPercent
            tvActionProgressPct.text = "$progressPercent%"
        } else {
            layoutActionProgress.visibility = View.GONE
        }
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
        layoutPlacementBar.visibility = if (isEditMode) View.VISIBLE else View.GONE
        btnEditRoom.text = if (isEditMode) "✅" else "🪑"
    }

    override fun onItemPlacedInRoom(item: PlacedItem) {
        val insertedId = dbHelper.insertPlacedItem(item.room, item.type, item.u, item.v, item.flipped)
        item.uid = insertedId
        savePlayerStateToDatabase()
    }

    override fun onItemMovedInRoom(item: PlacedItem) {
        if (item.uid > 0L) {
            dbHelper.updatePlacedItemPosition(item.uid, item.u, item.v, item.flipped)
        }
    }

    override fun onItemReturnedToBag(item: PlacedItem) {
        if (item.uid > 0L) {
            dbHelper.deletePlacedItem(item.uid)
        }
        val newQty = (bagInventory[item.type] ?: 0) + 1
        bagInventory[item.type] = newQty
        dbHelper.saveBagItemQuantity(item.type, newQty)
    }
}
