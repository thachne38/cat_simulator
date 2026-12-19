package com.zendastudio.animalsimulator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.zendastudio.animalsimulator.CatRoutine.applies
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val HOME_PLAYER_HEIGHT = .165f
private const val HOME_CAT_SIZE = .115f
private const val PET_INTERACTION_DISTANCE = .082f

data class FloatingParticle(
    var u: Float,
    var v: Float,
    val text: String,
    val color: Int,
    var life: Float = 1f
)

class LivingRoomGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface GameEventListener {
        fun onCatStateChanged(
            state: CatState,
            dirtiness: Int,
            health: Int,
            hungerLevel: Int,
            happiness: Int,
            energy: Int
        )
        fun onCatTapped(dirtiness: Int, health: Int, hungerLevel: Int)
        fun onRoomChanged(newRoom: RoomType)
        fun onZoomChanged(zoomScale: Float)
        fun onGoldEarned(amount: Int)
        fun onPlacementSelectionChanged(selectedItem: PlacedItem?, isEditMode: Boolean)
        fun onItemPlacedInRoom(item: PlacedItem)
        fun onItemMovedInRoom(item: PlacedItem)
        fun onItemReturnedToBag(item: PlacedItem)
        fun onLockedRoomTapped(room: RoomType) {}
        fun onActiveCatSelected(cat: CatProfile) {}
        fun onMomentUnlocked(moment: CatMoment, cat: CatProfile) {}
        fun onStageGrown(cat: CatProfile, newStage: CatLifeStage) {}
    }

    var eventListener: GameEventListener? = null

    // Room Bitmaps
    private val livingRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.living_room, 1024) }
    private val bedRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bed_room, 1024) }
    private val bathRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bath_room, 1024) }
    private val diningRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.dining_room, 1024) }
    private val sunRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.sun_room, 1024) }

    private val pettingHandBmp: Bitmap by lazy {
        decodeSampledBitmap(R.drawable.petting_hand, 256)
    }

    // Active Room
    var currentRoom: RoomType = RoomType.LIVING_ROOM
        private set

    // Multi-Cat Household State (always contains >= 1 CatProfile)
    val cats: MutableList<CatProfile> = mutableListOf(
        CatProfile(
            id = 1L,
            name = "Bé Cam",
            adoptedAtMs = System.currentTimeMillis(),
            carePoints = 0,
            personality = CatPersonality.AFFECTIONATE,
            favoriteMeal = FarmMeal.WARM_KITTEN_MILK,
            furColor = CatFurColor.ORANGE,
            equippedHat = CatOutfit.CROWN,
            equippedNeck = CatOutfit.RED_BOW
        )
    )
    var activeCatId: Long = 1L
        private set

    val activeCat: CatProfile
        get() = cats.firstOrNull { it.id == activeCatId } ?: cats.first()

    val litterBox = LitterBoxState()

    // Delegated primary properties for seamless compatibility with HUD & Wardrobe
    val furColor: CatFurColor get() = activeCat.furColor
    val equippedHat: CatOutfit? get() = activeCat.equippedHat
    val equippedGlasses: CatOutfit? get() = activeCat.equippedGlasses
    val equippedNeck: CatOutfit? get() = activeCat.equippedNeck
    val equippedBack: CatOutfit? get() = activeCat.equippedBack
    val catU: Float get() = activeCat.u
    val catV: Float get() = activeCat.v
    val facingLeft: Boolean get() = activeCat.facingLeft
    val catState: CatState get() = activeCat.state
    val catRoom: RoomType get() = activeCat.room
    val dirtiness: Int get() = activeCat.dirtiness
    val health: Int get() = activeCat.health
    val hungerLevel: Int get() = activeCat.hunger
    val happiness: Int get() = activeCat.happiness
    val energy: Int get() = activeCat.energy

    // Floor polygons per room
    private val livingVisualPoly = arrayOf(
        PointF(0.500f, 0.382f),
        PointF(0.935f, 0.562f),
        PointF(0.500f, 0.840f),
        PointF(0.065f, 0.557f)
    )
    private val livingSafePoly = arrayOf(
        PointF(0.500f, 0.415f),
        PointF(0.875f, 0.562f),
        PointF(0.500f, 0.812f),
        PointF(0.125f, 0.557f)
    )

    private val bedVisualPoly = arrayOf(
        PointF(0.500f, 0.380f),
        PointF(0.928f, 0.612f),
        PointF(0.498f, 0.905f),
        PointF(0.070f, 0.600f)
    )
    private val bedSafePoly = arrayOf(
        PointF(0.500f, 0.418f),
        PointF(0.865f, 0.605f),
        PointF(0.498f, 0.868f),
        PointF(0.125f, 0.595f)
    )

    private val bathVisualPoly = arrayOf(
        PointF(0.500f, 0.435f),
        PointF(0.902f, 0.635f),
        PointF(0.488f, 0.885f),
        PointF(0.098f, 0.630f)
    )
    private val bathSafePoly = arrayOf(
        PointF(0.500f, 0.470f),
        PointF(0.850f, 0.632f),
        PointF(0.488f, 0.848f),
        PointF(0.150f, 0.625f)
    )

    private val diningVisualPoly = arrayOf(
        PointF(0.500f, 0.435f),
        PointF(0.902f, 0.635f),
        PointF(0.492f, 0.890f),
        PointF(0.098f, 0.630f)
    )
    private val diningSafePoly = arrayOf(
        PointF(0.500f, 0.470f),
        PointF(0.848f, 0.632f),
        PointF(0.492f, 0.850f),
        PointF(0.152f, 0.625f)
    )

    private val sunVisualPoly = arrayOf(
        PointF(0.500f, 0.390f),
        PointF(0.925f, 0.615f),
        PointF(0.498f, 0.905f),
        PointF(0.072f, 0.605f)
    )
    private val sunSafePoly = arrayOf(
        PointF(0.500f, 0.428f),
        PointF(0.862f, 0.608f),
        PointF(0.498f, 0.865f),
        PointF(0.128f, 0.598f)
    )

    private val roomRect = RectF()
    private val destRect = RectF()

    // Smooth Zoom & Camera Pan state
    var currentZoom = 1.0f
        private set
    private var targetZoom = 1.0f
    private var cameraOffsetX = 0f
    private var cameraOffsetY = 0f
    private var targetOffsetX = 0f
    private var targetOffsetY = 0f
    private val minZoom = 0.75f
    private val maxZoom = 2.60f

    private var isPinching = false
    private var lastTouchRawX = 0f
    private var lastTouchRawY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var isPanningCamera = false

    // Close-up Chin/Head Petting Gesture state
    var isWandPlayMode: Boolean = false
        private set
    private var wandActive: Boolean = false
    private var wandU: Float = 0.5f
    private var wandV: Float = 0.6f
    private var wandCatchCooldownSec: Float = 0f
    var onCatCareDailyHook: (() -> Unit)? = null

    fun toggleWandPlayMode(enable: Boolean? = null): Boolean {
        isWandPlayMode = enable ?: !isWandPlayMode
        wandActive = false
        if (isWandPlayMode && isEditMode) toggleEditMode(false)
        invalidate()
        return isWandPlayMode
    }

    private var pettingCat: CatProfile? = null
    private var petStrokeDistancePx = 0f
    // Dedicated live in-room Petting Animation (player crouches & strokes cat + cat purrs blissfully!)
    private var livePetCatId: Long = -1L
    private var livePetTimerSec: Float = 0f
    private var livePetHeartAccumSec: Float = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                setZoomLevel(targetZoom * detector.scaleFactor, immediate = true)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinching = false
            }
        }
    )

    // Player & Carry State
    var playerU = .60f
        private set
    var playerV = .66f
        private set
    private var playerLeft = true
    private var currentAvatarRes = R.drawable.farm_farmer
    var currentPlayerStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY
        private set
    private var motion: FarmerAnimator? = null
    private var lift = 0f
    private var pickupU = 0f
    private var pickupV = 0f
    var carriedCatId: Long? = null
        private set
    val carried: Boolean get() = carriedCatId != null

    private data class Door(val from: RoomType, val to: RoomType, val line: RoomDoorway, val arrival: PointF) {
        val point = line.center
    }

    private fun door(from: RoomType, to: RoomType, edge: Int, position: Float, arrival: PointF): Door {
        val floor = currentVisualPolygon(from)
        val start = floor[edge]
        val end = floor[(edge + 1) % floor.size]
        return Door(
            from,
            to,
            RoomDoorway(RoomNavigation.Point(start.x, start.y), RoomNavigation.Point(end.x, end.y), position),
            arrival
        )
    }

    private val doors = listOf(
        door(RoomType.LIVING_ROOM, RoomType.BED_ROOM, 3, .22f, PointF(.73f, .58f)),
        door(RoomType.BED_ROOM, RoomType.LIVING_ROOM, 0, .84f, PointF(.23f, .56f)),
        door(RoomType.LIVING_ROOM, RoomType.BATH_ROOM, 0, .86f, PointF(.30f, .64f)),
        door(RoomType.BATH_ROOM, RoomType.LIVING_ROOM, 3, .11f, PointF(.72f, .57f)),
        door(RoomType.LIVING_ROOM, RoomType.DINING_ROOM, 2, .57f, PointF(.72f, .63f)),
        door(RoomType.DINING_ROOM, RoomType.LIVING_ROOM, 0, .86f, PointF(.34f, .67f)),
        door(RoomType.LIVING_ROOM, RoomType.SUN_ROOM, 1, .45f, PointF(.72f, .59f)),
        door(RoomType.SUN_ROOM, RoomType.LIVING_ROOM, 0, .86f, PointF(.66f, .67f))
    )
    private var promptedDoor: Door? = null
    private val roomNavigation = mutableMapOf<RoomType, RoomNavigation>()
    var foodStock = FarmState()
    var onBowlTapped: ((PlacedItem) -> Unit)? = null

    private fun usable(item: PlacedItem) =
        item.type.triggerState != null && (item.type != GameItemType.FOOD_BOWL || item.uid in foodStock.bowls)

    private val routineRandom = kotlin.random.Random.Default
    private fun restInterval() = 4f + routineRandom.nextFloat() * 10f
    private var socialCheckCooldownSec = 6f

    private val petActions = listOf("Bế mèo", "Chơi", "Vuốt ve")
    private val actionBounds = Array(3) { RectF() }
    private var petMenuCatId: Long? = null
    private val menuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    // Cozy Cat Whims: periodic playful requests from the active cat for balanced bonus coins & bond XP!
    private enum class CatWhim(val badgeText: String, val rewardGold: Int, val careBonus: Int) {
        PET("✨ ✋ Gãi cằm (+8🪙)", 8, 3),
        PLAY("✨ 🪶 Chơi cùng (+10🪙)", 10, 3),
        CARRY("✨ 🤱 Bế mình (+8🪙)", 8, 2)
    }
    private var activeWhim: CatWhim? = null
    private var whimCatId: Long = -1L
    private var whimCooldownSec: Float = 14f
    private var whimRemainingSec: Float = 0f

    private fun fulfillWhimIfMatched(cat: CatProfile, kind: CatWhim) {
        if (activeWhim != kind || whimCatId != cat.id) return
        activeWhim = null
        whimCatId = -1L
        whimCooldownSec = 26f + routineRandom.nextFloat() * 14f
        cat.happiness = (cat.happiness + 12).coerceAtMost(100)
        awardCarePoints(cat, kind.careBonus)
        eventListener?.onGoldEarned(kind.rewardGold)
        SoundManager.playCoin()
        spawnParticle(cat.u, cat.v - 0.16f, "🌟 Đúng ý! +${kind.rewardGold}🪙", Color.parseColor("#FFB300"))
    }

    // Joystick 360 input vector
    private var joyDx = 0f
    private var joyDy = 0f
    private var joyStrength = 0f

    // Tap-to-walk target
    private val playerRoute = ArrayDeque<RoomNavigation.Point>()

    // Animation & timing
    private var lastFrameTimeNanos = System.nanoTime()
    private var animTimeSec = 0f
    private var statTickAccumSec = 0f
    private var catHighlightTimerSec = 0f

    // All placed items across all rooms
    val allPlacedItems = mutableListOf<PlacedItem>()

    // Edit / placement mode
    var isEditMode = false
        private set
    var showFloorBorder = false
        private set
    private var selectedPlacedItem: PlacedItem? = null
    private var isDraggingItem = false

    // Floating particles
    private val particles = mutableListOf<FloatingParticle>()

    // Paints
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val catBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#383E2723")
        style = Paint.Style.FILL
    }
    private val floorBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAFF9800")
        style = Paint.Style.STROKE
        strokeWidth = 4f
        pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
    }
    private val floorSafeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC4CAF50")
        style = Paint.Style.STROKE
        strokeWidth = 4f
        pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }
    private val floorSafeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#184CAF50")
        style = Paint.Style.FILL
    }
    private val selectionRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF00E676")
        style = Paint.Style.STROKE
        strokeWidth = 5f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val catFocusRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFB300")
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val doorLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val doorIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val effectPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lightingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sunbeamPath = Path()
    private val targetRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99FF9800")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val particleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val particleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.parseColor("#CC2B1E16")
    }
    private val floorPath = Path()
    private val safeFloorPath = Path()

    fun chooseAvatar(resource: Int, style: PlayerStyle = currentPlayerStyle) {
        currentAvatarRes = resource
        currentPlayerStyle = style
        motion = FarmerAnimator(resources, resource, decodeSampledBitmap(resource, 512), style)
        invalidate()
    }

    fun setPlayerStyle(style: PlayerStyle) {
        currentPlayerStyle = style
        val m = motion
        if (m != null) {
            m.setStyle(style)
        } else {
            motion = FarmerAnimator(resources, currentAvatarRes, decodeSampledBitmap(currentAvatarRes, 512), style)
        }
        invalidate()
    }

    fun selectActiveCat(catId: Long, focusCamera: Boolean = false) {
        val found = cats.firstOrNull { it.id == catId } ?: return
        activeCatId = found.id
        catHighlightTimerSec = 2.6f
        eventListener?.onActiveCatSelected(found)
        notifyStatsChanged()
        if (focusCamera) {
            if (found.room != currentRoom && foodStock.isRoomUnlocked(found.room)) {
                switchToRoom(found.room, found.u, (found.v + 0.06f).coerceAtMost(0.80f))
            }
            focusOnCatWithZoom(1.38f)
        } else {
            invalidate()
        }
    }

    fun addAdoptedCat(newCat: CatProfile) {
        val safePt = clampToPolygon(0.46f + (cats.size % 3) * 0.06f, 0.63f, currentSafePolygon(newCat.room))
        newCat.u = safePt.x
        newCat.v = safePt.y
        cats.add(newCat)
        activeCatId = newCat.id
        resolveActorPositions()
        spawnParticle(newCat.u, newCat.v - 0.12f, "🍼 ${newCat.name}!", Color.parseColor("#FF80AB"))
        eventListener?.onActiveCatSelected(newCat)
        notifyStatsChanged()
        invalidate()
    }

    private fun resetCatPlan(cat: CatProfile) {
        cat.plannedTargetRoom = null
        cat.route.clear()
        cat.plannedItem = null
        cat.socialAction = SocialAction.NONE
        cat.socialPartnerId = -1L
        cat.decisionDelaySec = restInterval()
    }

    private fun currentVisualPolygon(room: RoomType = currentRoom): Array<PointF> = when (room) {
        RoomType.LIVING_ROOM -> livingVisualPoly
        RoomType.BED_ROOM -> bedVisualPoly
        RoomType.BATH_ROOM -> bathRoomBitmap.let { bathVisualPoly }
        RoomType.DINING_ROOM -> diningVisualPoly
        RoomType.SUN_ROOM -> sunVisualPoly
    }

    private fun currentSafePolygon(room: RoomType = currentRoom): Array<PointF> = when (room) {
        RoomType.LIVING_ROOM -> livingSafePoly
        RoomType.BED_ROOM -> bedSafePoly
        RoomType.BATH_ROOM -> bathSafePoly
        RoomType.DINING_ROOM -> diningSafePoly
        RoomType.SUN_ROOM -> sunSafePoly
    }

    private fun currentRoomBitmap(): Bitmap = when (currentRoom) {
        RoomType.LIVING_ROOM -> livingRoomBitmap
        RoomType.BED_ROOM -> bedRoomBitmap
        RoomType.BATH_ROOM -> bathRoomBitmap
        RoomType.DINING_ROOM -> diningRoomBitmap
        RoomType.SUN_ROOM -> sunRoomBitmap
    }

    fun loadHouseholdState(
        savedPlayer: SavedPlayerState,
        savedCats: List<CatProfile>,
        savedItems: List<PlacedItem>,
        savedLitterWaste: Int = 0
    ) {
        currentRoom = savedPlayer.currentRoom
        val playerPt = clampToPolygon(savedPlayer.playerU, savedPlayer.playerV, currentSafePolygon())
        playerU = playerPt.x
        playerV = playerPt.y

        cats.clear()
        if (savedCats.isEmpty()) {
            cats.add(
                CatProfile(
                    id = 1L,
                    name = "Bé Cam",
                    adoptedAtMs = System.currentTimeMillis(),
                    carePoints = 0,
                    furColor = savedPlayer.furColor,
                    equippedHat = savedPlayer.equippedHat,
                    equippedGlasses = savedPlayer.equippedGlasses,
                    equippedNeck = savedPlayer.equippedNeck,
                    equippedBack = savedPlayer.equippedBack,
                    room = savedPlayer.catRoom,
                    u = savedPlayer.catU,
                    v = savedPlayer.catV,
                    facingLeft = savedPlayer.facingLeft,
                    dirtiness = savedPlayer.dirtiness.coerceIn(0, 100),
                    health = savedPlayer.health.coerceIn(0, 100),
                    hunger = savedPlayer.hungerLevel.coerceIn(0, 100),
                    happiness = savedPlayer.happiness.coerceIn(0, 100),
                    energy = savedPlayer.energy.coerceIn(0, 100)
                )
            )
        } else {
            savedCats.forEach { c ->
                val clamped = clampToPolygon(c.u, c.v, currentSafePolygon(c.room))
                c.u = clamped.x
                c.v = clamped.y
                resetCatPlan(c)
                c.bathRoutine.reset()
                c.bathingActive = false
                c.message = CatRoutine.Message.CALM
                cats.add(c)
            }
        }

        activeCatId = savedPlayer.activeCatId.takeIf { id -> cats.any { it.id == id } } ?: cats.first().id
        val carriedCandidate = if (savedPlayer.carried) activeCat else null
        carriedCatId = if (carriedCandidate != null && carriedCandidate.room == currentRoom) carriedCandidate.id else null
        lift = if (carried) 1f else 0f

        litterBox.wasteLevel = savedLitterWaste.coerceIn(0, 100)
        setZoomLevel(savedPlayer.zoomScale, immediate = true)

        allPlacedItems.clear()
        allPlacedItems.addAll(savedItems)
        roomNavigation.clear()
        petMenuCatId = null
        playerRoute.clear()
        resolveActorPositions()
        foodStock.recordRoomVisited(currentRoom)
        eventListener?.onRoomChanged(currentRoom)
        notifyStatsChanged()
        invalidate()
    }

    fun applyCatFurColor(color: CatFurColor) {
        val target = activeCat
        target.furColor = color
        spawnParticle(target.u, target.v - 0.13f, color.icon, Color.parseColor(color.previewHex))
        invalidate()
    }

    fun isOutfitEquipped(outfit: CatOutfit): Boolean {
        val target = activeCat
        return when (outfit.slot) {
            OutfitSlot.HAT -> target.equippedHat == outfit
            OutfitSlot.GLASSES -> target.equippedGlasses == outfit
            OutfitSlot.NECK -> target.equippedNeck == outfit
            OutfitSlot.BACK -> target.equippedBack == outfit
        }
    }

    fun toggleEquipOutfit(outfit: CatOutfit) {
        val target = activeCat
        when (outfit.slot) {
            OutfitSlot.HAT -> target.equippedHat = if (target.equippedHat == outfit) null else outfit
            OutfitSlot.GLASSES -> target.equippedGlasses = if (target.equippedGlasses == outfit) null else outfit
            OutfitSlot.NECK -> target.equippedNeck = if (target.equippedNeck == outfit) null else outfit
            OutfitSlot.BACK -> target.equippedBack = if (target.equippedBack == outfit) null else outfit
        }
        spawnParticle(target.u, target.v - 0.13f, outfit.icon, Color.parseColor("#FFD54F"))
        invalidate()
    }

    fun switchToRoom(newRoom: RoomType, spawnU: Float = 0.50f, spawnV: Float = 0.62f, faceLeft: Boolean = false) {
        if (!foodStock.isRoomUnlocked(newRoom)) {
            eventListener?.onLockedRoomTapped(newRoom)
            return
        }
        if (currentRoom == RoomType.BATH_ROOM && newRoom != currentRoom) {
            cats.forEach { resetBath(it) }
        }
        if (isEditMode) toggleEditMode(false)
        currentRoom = newRoom
        foodStock.recordRoomVisited(newRoom)
        val poly = currentSafePolygon()
        val clamped = clampToPolygon(spawnU, spawnV, poly)
        playerU = clamped.x
        playerV = clamped.y
        playerLeft = faceLeft
        particles.clear()

        carriedCatId?.let { cid ->
            cats.firstOrNull { it.id == cid }?.let { c ->
                c.room = newRoom
                c.u = playerU
                c.v = playerV
                c.facingLeft = faceLeft
            }
        }
        resolveActorPositions()
        playerRoute.clear()
        petMenuCatId = null
        promptedDoor = null
        isEditMode = false
        selectedPlacedItem = null
        eventListener?.onPlacementSelectionChanged(null, false)
        eventListener?.onRoomChanged(currentRoom)
        invalidate()
    }

    private fun decodeSampledBitmap(resId: Int, maxDim: Int): Bitmap {
        val opts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(resources, resId, opts)
        var sampleSize = 1
        while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeResource(resources, resId, decodeOpts)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateRoomRect(w, h)
    }

    private fun updateRoomRect(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val size = min(w * 0.96f, h * 0.96f)
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        roomRect.set(left, top, left + size, top + size)
    }

    // ---- Zoom In / Zoom Out Controls ----
    fun zoomIn() {
        setZoomLevel(targetZoom + 0.25f, immediate = false)
    }

    fun zoomOut() {
        setZoomLevel(targetZoom - 0.25f, immediate = false)
    }

    fun resetZoom() {
        targetZoom = 1.0f
        targetOffsetX = 0f
        targetOffsetY = 0f
        eventListener?.onZoomChanged(targetZoom)
        invalidate()
    }

    fun focusOnCatWithZoom(desiredZoom: Float = 1.38f) {
        val target = activeCat
        if (target.room != currentRoom) return
        targetZoom = desiredZoom.coerceIn(minZoom, maxZoom)
        val cx = width / 2f
        val cy = height / 2f
        val catWorldX = uToWorldX(target.u)
        val catWorldY = vToWorldY(target.v) - roomRect.height() * 0.055f
        targetOffsetX = (cx - catWorldX) * targetZoom
        targetOffsetY = (cy - catWorldY) * targetZoom
        clampTargetCameraOffsets()
        catHighlightTimerSec = 3.2f
        eventListener?.onZoomChanged(targetZoom)
        invalidate()
    }

    fun setZoomLevel(newZoom: Float, immediate: Boolean = false) {
        val clamped = newZoom.coerceIn(minZoom, maxZoom)
        targetZoom = clamped
        if (targetZoom <= 1.02f) {
            targetOffsetX = 0f
            targetOffsetY = 0f
        } else {
            clampTargetCameraOffsets()
        }
        if (immediate) {
            currentZoom = targetZoom
            cameraOffsetX = targetOffsetX
            cameraOffsetY = targetOffsetY
        }
        eventListener?.onZoomChanged(targetZoom)
        invalidate()
    }

    private fun clampTargetCameraOffsets() {
        val maxPanX = (roomRect.width() * targetZoom) * 0.35f
        val maxPanY = (roomRect.height() * targetZoom) * 0.35f
        targetOffsetX = targetOffsetX.coerceIn(-maxPanX, maxPanX)
        targetOffsetY = targetOffsetY.coerceIn(-maxPanY, maxPanY)
    }

    fun setJoystickInput(dx: Float, dy: Float, strength: Float) {
        joyDx = dx
        joyDy = dy
        joyStrength = strength
        if (strength > 0.05f) {
            playerRoute.clear()
        }
    }

    private fun navigation(room: RoomType): RoomNavigation = roomNavigation.getOrPut(room) {
        val footprints = allPlacedItems.filter { it.room == room }.mapNotNull { it.floorFootprint() }
        val floor = currentVisualPolygon(room)
        RoomNavigation(footprints) { isInsidePolygon(it.x, it.y, floor) }
    }

    private fun resolveActorPositions() {
        navigation(currentRoom).nearestClear(RoomNavigation.Point(playerU, playerV))?.let {
            playerU = it.x
            playerV = it.y
        }
        for (cat in cats) {
            if (carriedCatId == cat.id) {
                cat.u = playerU
                cat.v = playerV
            } else {
                navigation(cat.room).nearestClear(RoomNavigation.Point(cat.u, cat.v))?.let {
                    cat.u = it.x
                    cat.v = it.y
                }
            }
        }
    }

    private fun findActivityItem(cat: CatProfile, activity: CatState): PlacedItem? =
        allPlacedItems.filter { item ->
            item.type.triggerState == activity &&
                usable(item) &&
                foodStock.isRoomUnlocked(item.room) &&
                cats.none { other -> other.id != cat.id && other.activeInteractingItem?.uid == item.uid }
        }.minByOrNull {
            if (it.room == cat.room) hypot(it.u - cat.u, it.v - cat.v) else 2f
        }

    private fun pursue(cat: CatProfile, item: PlacedItem) {
        if (!foodStock.isRoomUnlocked(item.room)) return
        if (item.room == RoomType.BATH_ROOM && cat.room == item.room && currentRoom == item.room &&
            item.type.triggerState?.bathAction() != null
        ) {
            cat.bathingActive = true
            cat.bathFinishedUntilSec = 0f
        }
        cat.socialAction = SocialAction.NONE
        cat.plannedItem = item
        val nextDoor = if (item.room == cat.room) null else
            doors.firstOrNull { it.from == cat.room && it.to == item.room && foodStock.isRoomUnlocked(it.to) }
                ?: doors.firstOrNull { it.from == cat.room && it.to == RoomType.LIVING_ROOM }

        if (nextDoor != null) {
            cat.plannedTargetRoom = nextDoor.to
            cat.plannedDoorArrivalX = nextDoor.arrival.x
            cat.plannedDoorArrivalY = nextDoor.arrival.y
            planCatWalk(cat, nextDoor.point.x, nextDoor.point.y, nextDoor)
        } else {
            cat.plannedTargetRoom = null
            val footprint = item.floorFootprint()
            if (footprint != null) {
                cat.route.clear()
                cat.route.addAll(navigation(cat.room).pathToItem(RoomNavigation.Point(cat.u, cat.v), footprint))
                if (cat.route.isEmpty()) resetCatPlan(cat)
            } else {
                planCatWalk(cat, item.u, item.v, null)
            }
        }
    }

    private fun planCatWalk(cat: CatProfile, u: Float, v: Float, expectedDoor: Door? = null) {
        val target = clampToPolygon(u, v, currentVisualPolygon(cat.room))
        val route = navigation(cat.room).pathTo(RoomNavigation.Point(cat.u, cat.v), RoomNavigation.Point(target.x, target.y))
        cat.route.clear()
        val destination = route.lastOrNull()
        if (destination == null || (expectedDoor != null && !expectedDoor.line.contains(destination))) {
            resetCatPlan(cat)
        } else {
            cat.route.addAll(route)
        }
    }

    private fun atItem(cat: CatProfile, item: PlacedItem): Boolean {
        if (!usable(item) || item.room != cat.room || item !in allPlacedItems) return false
        return item.floorFootprint()?.contains(RoomNavigation.Point(cat.u, cat.v), 1.24f)
            ?: (hypot(item.u - cat.u, item.v - cat.v) <= .058f)
    }

    private fun startItemTimedAction(cat: CatProfile, item: PlacedItem) {
        val actionState = item.type.triggerState ?: return
        if (!atItem(cat, item)) return
        val durationSeconds = when (actionState) {
            CatState.SLEEPING -> currentCatPeriod().napSeconds.random(routineRandom).toFloat()
            CatState.EATING -> 3.2f + routineRandom.nextFloat() * 3.5f
            else -> 3.2f
        }
        startTimedAction(cat, actionState, durationSeconds, item)
    }

    private fun startTimedAction(cat: CatProfile, actionState: CatState, durationSeconds: Float, item: PlacedItem? = null) {
        cat.activeInteractingItem = item
        cat.activeActionState = actionState
        cat.actionElapsedSec = 0f
        cat.actionDurationSec = durationSeconds
        cat.decisionDelaySec = restInterval()
        setCatStateInternal(cat, actionState)
        invalidate()
    }

    private fun cancelActiveAction(cat: CatProfile) {
        if (cat.activeActionState != null) {
            cat.activeActionState = null
            cat.activeInteractingItem = null
            cat.actionElapsedSec = 0f
            cat.socialAction = SocialAction.NONE
        }
    }

    private fun awardCarePoints(cat: CatProfile, pts: Int) {
        val newStage = cat.addCareGrowth(pts)
        if (newStage != null) {
            val moment = if (newStage == CatLifeStage.TEEN_KITTEN) CatMoment.GROWN_TO_TEEN else CatMoment.GROWN_TO_ADULT
            eventListener?.onMomentUnlocked(moment, cat)
            eventListener?.onStageGrown(cat, newStage)
            if (cat.room == currentRoom) {
                spawnParticle(cat.u, cat.v - 0.14f, "${newStage.icon} Lớn thành ${newStage.title}!", Color.parseColor("#FFD54F"))
            }
        }
    }

    private fun completeActiveAction(cat: CatProfile, completedState: CatState) {
        if (completedState == CatState.EATING) cat.nextMealTimeSec = animTimeSec + 28f + routineRandom.nextFloat() * 36f
        if (completedState == CatState.SLEEPING) cat.nextSleepTimeSec = animTimeSec + 42f + routineRandom.nextFloat() * 55f
        val completedItem = cat.activeInteractingItem
        val completedSocial = cat.socialAction
        cat.activeActionState = null
        cat.activeInteractingItem = null
        cat.actionElapsedSec = 0f
        cat.socialAction = SocialAction.NONE

        when (completedState) {
            CatState.EATING -> {
                val dish = completedItem?.let { foodStock.bowls.remove(it.uid) }
                if (dish != null) {
                    val isKitten = cat.lifeStage() == CatLifeStage.BABY_KITTEN
                    val favBonus = if (dish == cat.favoriteMeal) 8 else 0
                    val softBonus = if (isKitten && CatGrowth.isKittenSoftMeal(dish)) 6 else 0
                    cat.hunger = (cat.hunger - dish.nutrition).coerceAtLeast(0)
                    cat.energy = (cat.energy + dish.energy).coerceAtMost(100)
                    cat.happiness = (cat.happiness + dish.happiness + favBonus + softBonus).coerceAtMost(100)
                    litterBox.recordMealDigested()
                    awardCarePoints(cat, if (dish == FarmMeal.WARM_KITTEN_MILK || softBonus > 0) 4 else 3)
                    if (dish == FarmMeal.WARM_KITTEN_MILK) {
                        eventListener?.onMomentUnlocked(CatMoment.WARM_MILK_MEAL, cat)
                    }
                    if (cat.room == currentRoom) {
                        val badge = if (favBonus > 0) "${dish.icon} Món tủ! 💕" else dish.icon
                        spawnParticle(cat.u, cat.v - .12f, badge, Color.parseColor("#66BB6A"))
                    }
                }
            }
            CatState.PLAYING -> {
                cat.happiness = (cat.happiness + 20).coerceAtMost(100)
                cat.health = (cat.health + 4).coerceAtMost(100)
                cat.hunger = (cat.hunger + 7).coerceAtMost(100)
                cat.dirtiness = (cat.dirtiness + 5).coerceAtMost(100)
                cat.energy = (cat.energy - 8).coerceAtLeast(10)
                foodStock.recordCatCareAction()
                awardCarePoints(cat, 2)
                if (cat.room == currentRoom) {
                    spawnParticle(cat.u, cat.v - 0.12f, "🧶 Vui quá! +4🪙", Color.parseColor("#FF8A65"))
                }
                eventListener?.onGoldEarned(4)
            }
            CatState.RELAXING -> {
                if (completedSocial == SocialAction.GROOM_FRIEND) {
                    val partner = cats.firstOrNull { it.id == cat.socialPartnerId }
                    partner?.let {
                        it.dirtiness = (it.dirtiness - 10).coerceAtLeast(0)
                        it.happiness = (it.happiness + 10).coerceAtMost(100)
                    }
                    cat.happiness = (cat.happiness + 10).coerceAtMost(100)
                    eventListener?.onMomentUnlocked(CatMoment.GROOM_BUDDIES, cat)
                    if (cat.room == currentRoom) {
                        spawnParticle(cat.u, cat.v - 0.12f, "🫧 Thương nhau 💕", Color.parseColor("#F48FB1"))
                    }
                } else if (completedItem == null) {
                    cat.energy = (cat.energy + 6).coerceAtMost(100)
                    if (isInSunbeam(cat.u, cat.v) && currentCatPeriod() == CatRoutine.Period.DAY) {
                        cat.happiness = (cat.happiness + 8).coerceAtMost(100)
                        eventListener?.onMomentUnlocked(CatMoment.SUNBEAM_NAP, cat)
                    }
                } else {
                    cat.happiness = (cat.happiness + 14).coerceAtMost(100)
                    cat.energy = (cat.energy + 12).coerceAtMost(100)
                    cat.health = (cat.health + 6).coerceAtMost(100)
                    awardCarePoints(cat, 1)
                    if (cat.room == currentRoom) {
                        spawnParticle(cat.u, cat.v - 0.12f, "😺 Thư giãn~", Color.parseColor("#F48FB1"))
                    }
                }
            }
            CatState.SLEEPING -> {
                cat.energy = (cat.energy + if (completedItem == null) 16 else 32).coerceAtMost(100)
                cat.health = (cat.health + 8).coerceAtMost(100)
                cat.hunger = (cat.hunger + 5).coerceAtMost(100)
                if (completedSocial == SocialAction.CUDDLE_NAP) {
                    cat.happiness = (cat.happiness + 12).coerceAtMost(100)
                    eventListener?.onMomentUnlocked(CatMoment.CUDDLE_PUDDLE, cat)
                }
            }
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE, CatState.BATH_DRY -> completeBathAction(cat, completedState)
            else -> {}
        }
        setCatStateInternal(cat, CatState.IDLE)
        notifyStatsChanged()
    }

    private fun CatState.bathAction(): BathRoutine.Action? = when (this) {
        CatState.BATH_TUB, CatState.BATH_RINSE -> BathRoutine.Action.WATER
        CatState.BATH_SOAP -> BathRoutine.Action.SOAP
        CatState.BATH_DRY -> BathRoutine.Action.DRY
        else -> null
    }

    private fun resetBath(cat: CatProfile) {
        cat.bathRoutine.reset()
        cat.bathingActive = false
        cat.bathFinishedUntilSec = 0f
    }

    private fun completeBathAction(cat: CatProfile, state: CatState) {
        val action = state.bathAction() ?: return
        val inBathroom = cat.room == RoomType.BATH_ROOM && currentRoom == cat.room
        val result = cat.bathRoutine.apply(action, cat.dirtiness, inBathroom)
        cat.dirtiness = result.dirtiness
        if (!result.advanced) return

        val gold = if (result.completed) 8 else 3
        when (state) {
            CatState.BATH_TUB -> cat.happiness = (cat.happiness + 10).coerceAtMost(100)
            CatState.BATH_RINSE -> cat.health = (cat.health + 8).coerceAtMost(100)
            CatState.BATH_DRY -> {
                cat.health = (cat.health + 10).coerceAtMost(100)
                cat.happiness = (cat.happiness + 15).coerceAtMost(100)
            }
            else -> Unit
        }
        if (result.completed) {
            cat.bathingActive = false
            statTickAccumSec = 0f
            cat.bathFinishedUntilSec = animTimeSec + 5f
            awardCarePoints(cat, 4)
            eventListener?.onMomentUnlocked(CatMoment.SQUEAKY_CLEAN, cat)
        }
        foodStock.recordCatCareAction()
        val icon = if (result.completed) "✨" else state.icon
        spawnParticle(cat.u, cat.v - 0.12f, "$icon +$gold🪙", Color.parseColor("#4FC3F7"))
        eventListener?.onGoldEarned(gold)
    }

    fun toggleEditMode(enable: Boolean? = null) {
        val wasEditing = isEditMode
        isEditMode = enable ?: !isEditMode
        val roomItems = getItemsInCurrentRoom()
        if (!isEditMode) {
            selectedPlacedItem = null
            if (wasEditing) {
                roomNavigation.remove(currentRoom)
                resolveActorPositions()
                playerRoute.clear()
                cats.forEach(::resetCatPlan)
            }
        } else if (selectedPlacedItem == null && roomItems.isNotEmpty()) {
            selectedPlacedItem = roomItems.last()
        }
        eventListener?.onPlacementSelectionChanged(selectedPlacedItem, isEditMode)
        invalidate()
    }

    fun toggleFloorBorder(): Boolean {
        showFloorBorder = !showFloorBorder
        invalidate()
        return showFloorBorder
    }

    fun placeNewItemInRoom(type: GameItemType): PlacedItem {
        val poly = currentSafePolygon()
        val spawnU = if (type == GameItemType.SOFA_CORNER_L) 0.50f else activeCat.u
        val spawnV = if (type == GameItemType.SOFA_CORNER_L) 0.45f else (activeCat.v + 0.04f).coerceAtMost(0.76f)
        val clamped = clampToPolygon(spawnU, spawnV, poly)
        val autoFlip = type.autoAlignWall && clamped.x > 0.52f
        val newItem = PlacedItem(0L, currentRoom, type, clamped.x, clamped.y, autoFlip)
        allPlacedItems.add(newItem)
        isEditMode = true
        selectedPlacedItem = newItem
        eventListener?.onItemPlacedInRoom(newItem)
        eventListener?.onPlacementSelectionChanged(selectedPlacedItem, isEditMode)
        spawnParticle(newItem.u, newItem.v - 0.06f, type.icon, Color.parseColor("#81C784"))
        invalidate()
        return newItem
    }

    fun resizeSelectedItem(delta: Int) {
        if (!isEditMode) return
        val item = selectedPlacedItem ?: return
        val size = (item.sizePercent + delta).coerceIn(PlacedItem.MIN_SIZE, PlacedItem.MAX_SIZE)
        if (size == item.sizePercent) return
        item.sizePercent = size
        eventListener?.onItemMovedInRoom(item)
        eventListener?.onPlacementSelectionChanged(item, true)
        invalidate()
    }

    fun rotateSelectedPlacedItem(): Boolean {
        val current = selectedPlacedItem ?: return false
        current.flipped = !current.flipped
        eventListener?.onItemMovedInRoom(current)
        invalidate()
        return true
    }

    fun removeSelectedPlacedItemToBag(): Boolean {
        val current = selectedPlacedItem ?: return false
        allPlacedItems.remove(current)
        selectedPlacedItem = getItemsInCurrentRoom().lastOrNull()
        eventListener?.onItemReturnedToBag(current)
        eventListener?.onPlacementSelectionChanged(selectedPlacedItem, isEditMode)
        invalidate()
        return true
    }

    private fun getItemsInCurrentRoom(): List<PlacedItem> =
        allPlacedItems.filter { it.room == currentRoom }

    private fun setCatStateInternal(cat: CatProfile, newState: CatState) {
        if (cat.state != newState) {
            cat.state = newState
            if (cat.id == activeCatId) notifyStatsChanged()
        }
    }

    private fun notifyStatsChanged() {
        val c = activeCat
        eventListener?.onCatStateChanged(
            c.state,
            c.dirtiness,
            c.health,
            c.hunger,
            c.happiness,
            c.energy
        )
    }

    private fun spawnParticle(u: Float, v: Float, text: String, color: Int) {
        particles.add(FloatingParticle(u, v, text, color, 1f))
    }

    private fun shouldHideItemDuringInteraction(item: PlacedItem): Boolean {
        val usingCat = cats.firstOrNull { it.room == currentRoom && it.activeInteractingItem?.uid == item.uid && it.activeActionState != null }
            ?: return false
        return when (item.type) {
            GameItemType.FOOD_BOWL -> usingCat.state == CatState.EATING
            // Only hide the standalone yarn ball (drawn inside play_1..4); keep mouse, scratching post, cat tree, aquarium & wheel visible!
            GameItemType.YARN_BALL -> usingCat.state == CatState.PLAYING
            else -> false
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = ((now - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameTimeNanos = now

        updateGame(dt)

        canvas.save()
        val cx = width / 2f
        val cy = height / 2f
        canvas.translate(cameraOffsetX, cameraOffsetY)
        canvas.scale(currentZoom, currentZoom, cx, cy)

        // 1. Draw current room background PNG
        canvas.drawBitmap(currentRoomBitmap(), null, roomRect, bitmapPaint)

        // 2. Real-time sunbeam patch during daytime
        val period = currentCatPeriod()
        if (period == CatRoutine.Period.DAY || currentRoom == RoomType.SUN_ROOM) {
            drawSunbeamOnFloor(canvas)
        }

        // 3. Draw doorway portal indicator
        drawRoomDoorPortal(canvas)

        // 4. Optionally draw floor boundary polygon
        if (isEditMode || showFloorBorder) {
            drawFloorPolygonOverlay(canvas)
        }

        // 5. Draw tap-to-walk target indicator
        val target = playerRoute.lastOrNull()
        if (target != null) {
            val sx = uToWorldX(target.x)
            val sy = vToWorldY(target.y)
            val pulse = 1f + 0.2f * sin(animTimeSec * 8f)
            canvas.drawOval(
                sx - 22f * pulse,
                sy - 11f * pulse,
                sx + 22f * pulse,
                sy + 11f * pulse,
                targetRingPaint
            )
        }

        val roomItems = getItemsInCurrentRoom()

        // 6. Draw flat floor items (rugs)
        for (item in roomItems) {
            if (item.type.isFloorFlat && !shouldHideItemDuringInteraction(item)) {
                drawPlacedItem(canvas, item)
            }
        }

        // 7. Depth-sort 3D furniture, player, and ALL cats in this room by vertical coordinate (v)
        data class RenderEntry(val sortV: Float, val kind: Int, val item: PlacedItem? = null, val cat: CatProfile? = null)
        val renderQueue = ArrayList<RenderEntry>(roomItems.size + cats.size + 1)
        roomItems.forEach { item ->
            if (!item.type.isFloorFlat && !shouldHideItemDuringInteraction(item)) {
                renderQueue.add(RenderEntry(item.v, 0, item = item))
            }
        }
        renderQueue.add(RenderEntry(playerV, 1))
        cats.forEach { cat ->
            if (cat.room == currentRoom) {
                val catSortV = if (carriedCatId == cat.id || (lift > 0f && cat.id == activeCatId)) playerV + 0.001f else cat.v
                renderQueue.add(RenderEntry(catSortV, 2, cat = cat))
            }
        }
        renderQueue.sortBy { it.sortV }

        for (entry in renderQueue) {
            when (entry.kind) {
                0 -> entry.item?.let { drawPlacedItem(canvas, it) }
                1 -> drawPlayer(canvas)
                2 -> entry.cat?.let { drawCat(canvas, it) }
            }
        }

        // 8. Ambient circadian lighting tint & warm night Floor Lamp glow
        drawCircadianAtmosphere(canvas, period, roomItems)

        // 9. Draw active action visual effects & speech bubbles around cats in this room
        val menuCat = petMenuCatId?.let { id -> cats.firstOrNull { it.id == id && it.room == currentRoom } }
        for (cat in cats) {
            if (cat.room == currentRoom) {
                drawActiveActionEffects(canvas, cat)
                drawCatMessage(canvas, cat, showPetMenu = menuCat?.id == cat.id)
            }
        }
        if (menuCat != null) {
            drawPetMenu(canvas, menuCat)
        }

        // 10. Draw Feather-Wand interactive toy & floating particles
        if (isWandPlayMode && wandActive) {
            drawFeatherWand(canvas)
        }
        if (livePetTimerSec > 0f) {
            drawLivePettingHandOverlay(canvas)
        }
        drawParticles(canvas)

        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun drawLivePettingHandOverlay(canvas: Canvas) {
        val cat = cats.firstOrNull { it.id == livePetCatId && it.room == currentRoom } ?: return
        val cx = uToWorldX(cat.u)
        val depthFraction = ((cat.v - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val perspectiveScale = 0.82f + 0.28f * depthFraction
        val catVisualScale = cat.lifeStage().sizeScale * cat.breed.sizeMultiplier * perspectiveScale
        val headY = vToWorldY(cat.v) - roomRect.width() * HOME_CAT_SIZE * catVisualScale * 0.82f

        val strokeWave = sin(animTimeSec * 7.2f)
        val handSize = roomRect.width() * 0.062f * (0.78f + 0.22f * catVisualScale)
        val fromRight = playerLeft // petting_hand.png naturally reaches from right wrist to left fingertips
        val offsetSign = if (fromRight) 1f else -1f
        val handCx = cx + offsetSign * handSize * 0.18f + strokeWave * handSize * 0.22f
        val handCy = headY - handSize * 0.14f + abs(strokeWave) * handSize * 0.11f

        // Warm cozy affection aura behind the petting hand
        effectPaint.style = Paint.Style.FILL
        effectPaint.color = 0x42FF80AB
        canvas.drawCircle(cx, headY + handSize * 0.08f, handSize * 0.62f, effectPaint)

        // Hand-painted gentle petting hand stroking back and forth over the cat's head
        canvas.save()
        canvas.translate(handCx, handCy)
        if (!fromRight) canvas.scale(-1f, 1f)
        canvas.rotate(strokeWave * 9f - 4f)
        destRect.set(-handSize * 0.56f, -handSize * 0.44f, handSize * 0.56f, handSize * 0.44f)
        canvas.drawBitmap(pettingHandBmp, null, destRect, bitmapPaint)
        canvas.restore()
    }

    private fun drawFeatherWand(canvas: Canvas) {
        val wx = uToWorldX(wandU)
        val wy = vToWorldY(wandV)
        val r = roomRect.width() * 0.014f
        val pulse = 1f + sin(animTimeSec * 14f) * 0.25f
        // Wand stick from top-right edge to feather tip
        effectPaint.style = Paint.Style.STROKE
        effectPaint.color = 0xCC8D5B34.toInt()
        effectPaint.strokeWidth = (r * 0.35f).coerceAtLeast(2f)
        canvas.drawLine(wx + r * 5.5f, wy - r * 7.0f, wx, wy - r * 1.4f, effectPaint)
        // Soft ribbon string
        effectPaint.color = 0xAAFF80AB.toInt()
        effectPaint.strokeWidth = (r * 0.22f).coerceAtLeast(1.5f)
        canvas.drawLine(wx, wy - r * 1.4f, wx, wy, effectPaint)
        // Glowing laser/feather target dot & feathers
        effectPaint.style = Paint.Style.FILL
        effectPaint.color = 0x55FF4081
        canvas.drawCircle(wx, wy, r * 1.9f * pulse, effectPaint)
        effectPaint.color = 0xFFFF5252.toInt()
        canvas.drawCircle(wx, wy, r * 0.72f * pulse, effectPaint)
        effectPaint.color = 0xFFFFD54F.toInt()
        canvas.drawOval(wx - r * 1.2f, wy - r * 1.6f, wx + r * 0.1f, wy - r * 0.4f, effectPaint)
        effectPaint.color = 0xFF4DD0E1.toInt()
        canvas.drawOval(wx - r * 0.1f, wy - r * 1.8f, wx + r * 1.2f, wy - r * 0.5f, effectPaint)
    }

    private fun isInSunbeam(u: Float, v: Float): Boolean =
        u in 0.42f..0.66f && v in 0.54f..0.72f

    private fun drawSunbeamOnFloor(canvas: Canvas) {
        val w = roomRect.width()
        val h = roomRect.height()
        val l = roomRect.left
        val t = roomRect.top
        sunbeamPath.reset()
        sunbeamPath.moveTo(l + w * 0.45f, t + h * 0.53f)
        sunbeamPath.lineTo(l + w * 0.66f, t + h * 0.58f)
        sunbeamPath.lineTo(l + w * 0.58f, t + h * 0.72f)
        sunbeamPath.lineTo(l + w * 0.38f, t + h * 0.66f)
        sunbeamPath.close()
        lightingPaint.shader = null
        lightingPaint.color = 0x26FFF59D
        canvas.drawPath(sunbeamPath, lightingPaint)
    }

    private fun drawCircadianAtmosphere(canvas: Canvas, period: CatRoutine.Period, roomItems: List<PlacedItem>) {
        // Never draw a square tint over roomRect! Clip any evening floor-lamp glow strictly to the isometric floor polygon.
        if (period != CatRoutine.Period.NIGHT && period != CatRoutine.Period.DUSK) return
        val lamps = roomItems.filter { it.type == GameItemType.FLOOR_LAMP }
        if (lamps.isEmpty()) return

        val visualPoly = currentVisualPolygon()
        floorPath.reset()
        visualPoly.forEachIndexed { index, pt ->
            val sx = uToWorldX(pt.x)
            val sy = vToWorldY(pt.y)
            if (index == 0) floorPath.moveTo(sx, sy) else floorPath.lineTo(sx, sy)
        }
        floorPath.close()

        canvas.save()
        canvas.clipPath(floorPath)
        for (item in lamps) {
            val lx = uToWorldX(item.u)
            val ly = vToWorldY(item.v)
            val radius = roomRect.width() * 0.17f
            lightingPaint.shader = RadialGradient(
                lx, ly, radius,
                intArrayOf(0x36FFE082, 0x16FFD54F, 0x00FFD54F),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(lx, ly, radius, lightingPaint)
        }
        lightingPaint.shader = null
        canvas.restore()
    }

    private fun drawRoomDoorPortal(canvas: Canvas) {
        for (door in doors) {
            if (door.from == currentRoom) {
                val unlocked = foodStock.isRoomUnlocked(door.to)
                val line = door.line
                doorLinePaint.color = if (unlocked) 0xff057d69.toInt() else 0xffbe7024.toInt()
                doorLinePaint.strokeWidth = roomRect.width() * .005f
                canvas.drawLine(
                    uToWorldX(line.start.x), vToWorldY(line.start.y),
                    uToWorldX(line.end.x), vToWorldY(line.end.y), doorLinePaint
                )

                val label = if (unlocked) door.to.icon else "🔒${door.to.icon}"
                doorIconPaint.textSize = roomRect.width() * .031f
                val textY = vToWorldY(line.icon.y) - (doorIconPaint.ascent() + doorIconPaint.descent()) / 2f
                canvas.drawText(label, uToWorldX(line.icon.x), textY, doorIconPaint)
            }
        }
    }

    private fun drawActiveActionEffects(canvas: Canvas, cat: CatProfile) {
        val action = cat.activeActionState ?: return
        val sx = uToWorldX(cat.u)
        val stageScale = cat.lifeStage().sizeScale
        val sy = vToWorldY(cat.v) - roomRect.height() * 0.065f * stageScale
        val r = roomRect.width() * 0.055f * stageScale

        when (action) {
            CatState.BATH_SOAP, CatState.BATH_TUB -> {
                effectPaint.style = Paint.Style.FILL
                for (i in 0 until 8) {
                    val angle = animTimeSec * 3.5f + i * 0.8f
                    val bx = sx + cos(angle) * r * (0.4f + (i % 3) * 0.25f)
                    val by = sy + sin(angle * 1.3f) * r * 0.5f - (animTimeSec * 24f + i * 10f) % 32f
                    val br = (8f + (i % 3) * 5f) * (roomRect.width() / 850f)
                    effectPaint.color = Color.parseColor("#CCFFFFFF")
                    canvas.drawCircle(bx, by, br, effectPaint)
                    effectPaint.color = Color.parseColor("#8881D4FA")
                    canvas.drawCircle(bx - br * 0.25f, by - br * 0.25f, br * 0.35f, effectPaint)
                }
            }
            CatState.BATH_RINSE -> {
                effectPaint.color = Color.parseColor("#CC29B6F6")
                effectPaint.strokeWidth = 4f
                for (i in -3..3) {
                    val dropX = sx + i * (r * 0.25f)
                    val offset = ((animTimeSec * 190f + i * 35f) % 72f)
                    val dropY = sy - r * 0.9f + offset
                    canvas.drawLine(dropX, dropY, dropX, dropY + 15f, effectPaint)
                }
            }
            CatState.BATH_DRY -> {
                effectPaint.color = Color.parseColor("#AAFFAB40")
                effectPaint.style = Paint.Style.STROKE
                effectPaint.strokeWidth = 4.5f
                for (i in -1..1) {
                    val waveY = sy + i * 18f
                    val shift = ((animTimeSec * 150f + i * 25f) % 64f) - 32f
                    canvas.drawLine(sx - 36f + shift, waveY, sx + 12f + shift, waveY, effectPaint)
                }
            }
            CatState.SLEEPING -> {
                val zOffset = (animTimeSec * 28f + cat.id * 11f) % 45f
                val alpha = ((1f - zOffset / 45f) * 230).toInt().coerceIn(0, 255)
                particleTextPaint.color = Color.parseColor("#90CAF9")
                particleTextPaint.alpha = alpha
                val symbol = if (cat.socialAction == SocialAction.CUDDLE_NAP) "💤💕" else "Zzz"
                canvas.drawText(symbol, sx + r * 0.65f, sy - r * 0.4f - zOffset, particleTextPaint)
            }
            CatState.EATING -> {
                effectPaint.style = Paint.Style.FILL
                effectPaint.color = Color.parseColor("#8D6E63")
                for (i in 0..2) {
                    val phase = (animTimeSec * 6f + i * 2.1f) % 1f
                    val cx = sx - r * 0.55f + (i - 1) * 14f
                    val cy = sy + r * 0.5f - sin(phase * Math.PI.toFloat()) * 16f
                    canvas.drawCircle(cx, cy, 3.5f, effectPaint)
                }
            }
            CatState.PLAYING -> {
                val pulse = abs(sin(animTimeSec * 7f))
                particleTextPaint.color = Color.parseColor("#FFD54F")
                particleTextPaint.alpha = (120 + (pulse * 135).toInt()).coerceIn(0, 255)
                canvas.drawText("✦", sx - r * 0.85f, sy - r * 0.25f - pulse * 10f, particleTextPaint)
            }
            else -> {}
        }
    }

    private fun updateGame(dt: Float) {
        animTimeSec += dt
        if (catHighlightTimerSec > 0f) catHighlightTimerSec -= dt
        if (wandCatchCooldownSec > 0f) wandCatchCooldownSec -= dt

        // Advance live crouching petting animation
        if (livePetTimerSec > 0f) {
            livePetTimerSec = (livePetTimerSec - dt).coerceAtLeast(0f)
            livePetHeartAccumSec += dt
            val petTarget = cats.firstOrNull { it.id == livePetCatId && it.room == currentRoom }
            if (petTarget != null && livePetHeartAccumSec >= 0.45f) {
                livePetHeartAccumSec = 0f
                val tag = if (sin(animTimeSec * 4f) >= 0f) "💕 Rừ rừ~" else "✨ Meo~"
                spawnParticle(petTarget.u + (sin(animTimeSec * 5f) * 0.02f), petTarget.v - 0.11f, tag, Color.parseColor("#FF80AB"))
            }
            if (livePetTimerSec <= 0f) {
                livePetCatId = -1L
            }
        }

        // Interactive Feather-Wand Chase AI: room cats excitedly chase & pounce at the player's finger!
        if (isWandPlayMode && wandActive) {
            val safePoly = currentSafePolygon()
            for (cat in cats) {
                if (cat.room != currentRoom || carriedCatId == cat.id) continue
                val dx = wandU - cat.u
                val dy = wandV - cat.v
                val d = hypot(dx, dy)
                if (d > 0.048f) {
                    val chaseSpeed = 0.22f * cat.lifeStage().walkSpeedMultiplier * dt
                    val step = min(d, chaseSpeed)
                    val targetPt = clampToPolygon(cat.u + dx / d * step, cat.v + dy / d * step, safePoly)
                    cat.facingLeft = dx < 0f
                    cat.u = targetPt.x
                    cat.v = targetPt.y
                    cat.walkCycleDist += dt * 16f
                    setCatStateInternal(cat, CatState.PLAYING)
                } else if (wandCatchCooldownSec <= 0f) {
                    wandCatchCooldownSec = 1.6f
                    cat.happiness = (cat.happiness + 8).coerceAtMost(100)
                    cat.energy = (cat.energy - 2).coerceAtLeast(10)
                    awardCarePoints(cat, 2)
                    foodStock.recordCatCareAction()
                    onCatCareDailyHook?.invoke()
                    SoundManager.playMeow(if (cat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.22f else 1.02f)
                    spawnParticle(cat.u, cat.v - 0.13f, "🪶 Bắt được rồi! 💕", Color.parseColor("#FF7043"))
                    fulfillWhimIfMatched(cat, CatWhim.PLAY)
                    notifyStatsChanged()
                }
            }
        }

        for (cat in cats) {
            val currentAction = cat.activeActionState
            if (currentAction != null && cat.activeInteractingItem?.let { !atItem(cat, it) } == true) {
                cancelActiveAction(cat)
                resetCatPlan(cat)
                setCatStateInternal(cat, CatState.IDLE)
            } else if (currentAction != null) {
                cat.actionElapsedSec += dt
                if (cat.actionElapsedSec >= cat.actionDurationSec) {
                    completeActiveAction(cat, currentAction)
                }
            }
        }

        // Advance Cozy Cat Whim timer (keeps hanging out at home lively & rewarding)
        if (activeWhim != null) {
            whimRemainingSec -= dt
            if (whimRemainingSec <= 0f) {
                activeWhim = null
                whimCatId = -1L
                whimCooldownSec = 22f + routineRandom.nextFloat() * 12f
            }
        } else {
            whimCooldownSec -= dt
            if (whimCooldownSec <= 0f) {
                val candidate = cats.firstOrNull { it.id == activeCatId && it.room == currentRoom && it.state != CatState.SLEEPING }
                    ?: cats.firstOrNull { it.room == currentRoom && it.state != CatState.SLEEPING }
                if (candidate != null) {
                    activeWhim = CatWhim.entries[routineRandom.nextInt(CatWhim.entries.size)]
                    whimCatId = candidate.id
                    whimRemainingSec = 32f
                } else {
                    whimCooldownSec = 8f
                }
            }
        }

        val lerpSpeed = (dt * 10f).coerceIn(0f, 1f)
        currentZoom += (targetZoom - currentZoom) * lerpSpeed
        cameraOffsetX += (targetOffsetX - cameraOffsetX) * lerpSpeed
        cameraOffsetY += (targetOffsetY - cameraOffsetY) * lerpSpeed

        statTickAccumSec += dt
        if (statTickAccumSec >= 14f) {
            statTickAccumSec = 0f
            val hasSiblings = cats.size >= 2
            for (cat in cats) {
                if (cat.state != CatState.SLEEPING) cat.energy = (cat.energy - 2).coerceAtLeast(0)
                val kittenHungerStep = if (cat.lifeStage() == CatLifeStage.BABY_KITTEN) 3 else 2
                cat.hunger = (cat.hunger + kittenHungerStep).coerceAtMost(100)
                cat.dirtiness = (cat.dirtiness + if (litterBox.isFull) 2 else 1).coerceAtMost(100)
                if (cat.hunger > 85 || cat.dirtiness > 85) {
                    cat.health = (cat.health - 1).coerceAtLeast(35)
                } else if (cat.hunger < 40 && cat.dirtiness < 45 && !hasSiblings) {
                    cat.health = (cat.health + 1).coerceAtMost(100)
                } else if (hasSiblings && cat.hunger < 50) {
                    cat.health = (cat.health + 1).coerceAtMost(100)
                }
            }
            notifyStatsChanged()
        }

        val beforeU = playerU
        val beforeV = playerV
        val beforeRoom = currentRoom
        lift = if (carried) (lift + dt / .5f).coerceAtMost(1f) else (lift - dt / .5f).coerceAtLeast(0f)

        if (!isEditMode) {
            updatePlayer(dt)
            updateSocialInteractions(dt)
            for (cat in cats) {
                updateSingleCatRoutine(cat, dt)
            }
        }
        updatePetMenu(beforeRoom, beforeU, beforeV)
        for (cat in cats) {
            updateCatMessage(cat, dt)
        }

        val distance = hypot((playerU - beforeU) * roomRect.width(), (playerV - beforeV) * roomRect.height())
        motion?.advance(if (currentRoom == beforeRoom && roomRect.width() > 0f) distance / (roomRect.width() * HOME_PLAYER_HEIGHT) else 0f)

        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.life -= dt * 0.75f
            p.v -= dt * 0.06f
            if (p.life <= 0f) {
                iterator.remove()
            }
        }
    }

    private fun updateSocialInteractions(dt: Float) {
        if (cats.size < 2) return
        socialCheckCooldownSec -= dt
        if (socialCheckCooldownSec > 0f) return
        socialCheckCooldownSec = 8f + routineRandom.nextFloat() * 8f

        val freeCats = cats.filter {
            it.id != carriedCatId && it.activeActionState == null && it.route.isEmpty() && !it.bathingActive
        }
        // 1. Cuddle Nap: a tired cat walks next to an already sleeping cat in the same room!
        val sleepingCat = cats.firstOrNull { it.state == CatState.SLEEPING && it.id != carriedCatId }
        if (sleepingCat != null) {
            val sleepyFriend = freeCats.firstOrNull { it.id != sleepingCat.id && it.room == sleepingCat.room && it.energy < 80 }
            if (sleepyFriend != null) {
                val targetPt = navigation(sleepingCat.room).nearestClear(
                    RoomNavigation.Point((sleepingCat.u + 0.042f).coerceAtMost(0.84f), sleepingCat.v)
                )
                if (targetPt != null) {
                    sleepyFriend.socialAction = SocialAction.CUDDLE_NAP
                    sleepyFriend.socialPartnerId = sleepingCat.id
                    planCatWalk(sleepyFriend, targetPt.x, targetPt.y)
                    return
                }
            }
        }

        // 2. Sibling Grooming: older/calm cat grooms a nearby friend in the same room
        if (freeCats.size >= 2) {
            val a = freeCats[0]
            val b = freeCats.firstOrNull { it.id != a.id && it.room == a.room && hypot(it.u - a.u, it.v - a.v) <= 0.22f }
            if (b != null) {
                a.socialAction = SocialAction.GROOM_FRIEND
                a.socialPartnerId = b.id
                a.u = (b.u - 0.036f).coerceIn(0.16f, 0.84f)
                a.v = b.v
                a.facingLeft = a.u > b.u
                startTimedAction(a, CatState.RELAXING, 4.0f)
                startTimedAction(b, CatState.RELAXING, 4.0f)
            }
        }
    }

    private fun updatePlayer(dt: Float) {
        val from = RoomNavigation.Point(playerU, playerV)
        val step = FarmerAnimator.UNIFIED_SCREEN_SPEED * min(width, height) / roomRect.width().coerceAtLeast(1f) * dt
        val nav = navigation(currentRoom)
        val point = if (joyStrength > .05f) {
            val target = clampToPolygon(playerU + joyDx * step, playerV + joyDy * step, currentVisualPolygon())
            nav.move(from, RoomNavigation.Point(target.x, target.y))
        } else {
            val goal = playerRoute.firstOrNull() ?: return
            val next = stepToward(from, goal, step)
            if (!nav.canTravel(from, next)) {
                playerRoute.clear()
                return
            }
            if (next == goal) playerRoute.removeFirst()
            next
        }
        if (point == from) return
        playerU = point.x
        playerV = point.y
        if (abs(point.x - from.x) > .0001f) playerLeft = point.x < from.x
        checkDoorwayTrigger()
    }

    private fun stepToward(from: RoomNavigation.Point, goal: RoomNavigation.Point, step: Float): RoomNavigation.Point {
        val distance = from.distanceTo(goal)
        if (distance <= step) return goal
        val ratio = step / distance
        return RoomNavigation.Point(from.x + (goal.x - from.x) * ratio, from.y + (goal.y - from.y) * ratio)
    }

    private fun currentCatPeriod(): CatRoutine.Period =
        CatRoutine.periodAt(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    private fun chooseCatActivity(cat: CatProfile) {
        val period = currentCatPeriod()
        val stage = cat.lifeStage()
        val meal = if (animTimeSec >= cat.nextMealTimeSec || cat.hunger >= 72) findActivityItem(cat, CatState.EATING) else null
        val toy = findActivityItem(cat, CatState.PLAYING)

        val chosen = CatRoutine.chooseActivity(
            period = period,
            hunger = cat.hunger,
            energy = cat.energy,
            happiness = cat.happiness,
            canEat = meal != null,
            canNap = animTimeSec >= cat.nextSleepTimeSec,
            hasToy = toy != null,
            random = routineRandom,
            playBonus = stage.playWeightBonus + cat.personality.playBonus,
            napBonus = stage.napWeightBonus + cat.personality.napBonus,
            loungeBonus = cat.personality.loungeBonus
        )
        when (chosen) {
            CatRoutine.Activity.EAT -> meal?.let { pursue(cat, it) }
            CatRoutine.Activity.PLAY -> toy?.let { pursue(cat, it) }
            CatRoutine.Activity.NAP -> {
                val bed = findActivityItem(cat, CatState.SLEEPING)
                if (bed != null) pursue(cat, bed)
                else startTimedAction(cat, CatState.SLEEPING, period.napSeconds.random(routineRandom).toFloat())
            }
            CatRoutine.Activity.LOUNGE -> {
                if (period == CatRoutine.Period.DAY && routineRandom.nextBoolean()) {
                    // Walk into the warm floor sunbeam to lounge!
                    val sunU = 0.46f + routineRandom.nextFloat() * 0.14f
                    val sunV = 0.58f + routineRandom.nextFloat() * 0.10f
                    planCatWalk(cat, sunU, sunV)
                } else {
                    val spot = findActivityItem(cat, CatState.RELAXING)?.takeIf { it.room == cat.room }
                    if (spot != null && routineRandom.nextBoolean()) pursue(cat, spot)
                    else startTimedAction(cat, CatState.RELAXING, 5f + routineRandom.nextFloat() * 7f)
                }
            }
            CatRoutine.Activity.EXPLORE -> {
                // Affectionate kittens sometimes follow the player in the same room!
                if (cat.personality == CatPersonality.AFFECTIONATE && cat.room == currentRoom && routineRandom.nextInt(100) < 40) {
                    planCatWalk(cat, (playerU + 0.05f).coerceIn(0.20f, 0.80f), (playerV + 0.02f).coerceIn(0.45f, 0.80f))
                    return
                }
                val door = if (routineRandom.nextInt(100) < period.roomChangeChance) {
                    doors.filter { it.from == cat.room && foodStock.isRoomUnlocked(it.to) }.randomOrNull(routineRandom)
                } else null
                if (door != null) {
                    cat.plannedTargetRoom = door.to
                    cat.plannedDoorArrivalX = door.arrival.x
                    cat.plannedDoorArrivalY = door.arrival.y
                    planCatWalk(cat, door.point.x, door.point.y, door)
                } else {
                    cat.plannedTargetRoom = null
                    planCatWalk(cat, .24f + routineRandom.nextFloat() * .50f, .46f + routineRandom.nextFloat() * .30f)
                }
            }
        }
    }

    private fun updateSingleCatRoutine(cat: CatProfile, dt: Float) {
        if (carriedCatId == cat.id) {
            cat.u = playerU
            cat.v = playerV
            cat.facingLeft = playerLeft
            return
        }
        if (cat.activeActionState != null) return
        val goal = cat.route.firstOrNull()
        if (goal == null) {
            cat.decisionDelaySec -= dt
            if (cat.decisionDelaySec > 0f) return
            if (cat.bathingActive) {
                cat.decisionDelaySec = restInterval()
                setCatStateInternal(cat, CatState.IDLE)
                return
            }
            chooseCatActivity(cat)
            return
        }

        val from = RoomNavigation.Point(cat.u, cat.v)
        val walkSpeed = .075f * cat.lifeStage().walkSpeedMultiplier
        val next = stepToward(from, goal, walkSpeed * dt)
        if (!navigation(cat.room).canTravel(from, next)) {
            resetCatPlan(cat)
            setCatStateInternal(cat, CatState.IDLE)
            return
        }
        cat.u = next.x
        cat.v = next.y
        if (next == goal) cat.route.removeFirst()

        if (cat.route.isEmpty()) {
            val destRoom = cat.plannedTargetRoom
            if (destRoom != null) {
                val arrival = clampToPolygon(cat.plannedDoorArrivalX, cat.plannedDoorArrivalY, currentSafePolygon(destRoom))
                val clear = navigation(destRoom).nearestClear(RoomNavigation.Point(arrival.x, arrival.y))
                if (clear != null) {
                    cat.room = destRoom
                    cat.u = clear.x
                    cat.v = clear.y
                }
                cat.plannedTargetRoom = null
                val target = cat.plannedItem
                if (clear != null && target != null && target in allPlacedItems) pursue(cat, target) else resetCatPlan(cat)
                setCatStateInternal(cat, CatState.IDLE)
                return
            }
            if (cat.socialAction == SocialAction.CUDDLE_NAP) {
                startTimedAction(cat, CatState.SLEEPING, 16f)
                return
            }
            val item = cat.plannedItem
            if (item != null && atItem(cat, item)) {
                cat.plannedItem = null
                startItemTimedAction(cat, item)
            } else if (isInSunbeam(cat.u, cat.v) && currentCatPeriod() == CatRoutine.Period.DAY) {
                startTimedAction(cat, CatState.RELAXING, 8f)
            } else {
                resetCatPlan(cat)
                setCatStateInternal(cat, CatState.IDLE)
            }
            return
        }
        if (abs(goal.x - from.x) > .005f) cat.facingLeft = goal.x < from.x
        cat.walkCycleDist += dt * 14f * cat.lifeStage().walkSpeedMultiplier
        setCatStateInternal(cat, CatState.MOVING)
    }

    private fun checkDoorwayTrigger(): Boolean {
        if (isEditMode) return false
        val position = RoomNavigation.Point(playerU, playerV)
        val door = doors.firstOrNull { it.from == currentRoom && it.line.contains(position) }
        if (door == null) {
            promptedDoor = null
            return false
        }
        if (foodStock.isRoomUnlocked(door.to)) {
            switchToRoom(door.to, door.arrival.x, door.arrival.y)
        } else if (promptedDoor != door) {
            promptedDoor = door
            playerRoute.clear()
            eventListener?.onLockedRoomTapped(door.to)
        }
        return true
    }

    fun enterUnlockedDoor(room: RoomType) {
        val position = RoomNavigation.Point(playerU, playerV)
        val door = doors.firstOrNull { it.from == currentRoom && it.to == room && it.line.contains(position) } ?: return
        if (foodStock.isRoomUnlocked(room)) switchToRoom(room, door.arrival.x, door.arrival.y)
    }

    private fun walkPlayerTo(target: RoomNavigation.Point) {
        playerRoute.clear()
        playerRoute.addAll(navigation(currentRoom).pathTo(RoomNavigation.Point(playerU, playerV), target))
    }

    private fun drawFloorPolygonOverlay(canvas: Canvas) {
        val visualPoly = currentVisualPolygon()
        floorPath.reset()
        visualPoly.forEachIndexed { index, pt ->
            val sx = uToWorldX(pt.x)
            val sy = vToWorldY(pt.y)
            if (index == 0) floorPath.moveTo(sx, sy) else floorPath.lineTo(sx, sy)
        }
        floorPath.close()
        canvas.drawPath(floorPath, floorBorderPaint)

        val safePoly = currentSafePolygon()
        safeFloorPath.reset()
        safePoly.forEachIndexed { index, pt ->
            val sx = uToWorldX(pt.x)
            val sy = vToWorldY(pt.y)
            if (index == 0) safeFloorPath.moveTo(sx, sy) else safeFloorPath.lineTo(sx, sy)
        }
        safeFloorPath.close()
        canvas.drawPath(safeFloorPath, floorSafeFillPaint)
        canvas.drawPath(safeFloorPath, floorSafeBorderPaint)
    }

    private fun selectAnimatedCatBitmap(cat: CatProfile): Bitmap {
        val pack = CatBreedSprites.getPack(context.assets, cat.breed)
        return when (cat.state) {
            CatState.IDLE -> {
                val cycle = (animTimeSec + cat.id * 0.7f) % 2.4f
                pack.sit[if (cycle > 1.95f) 1 else 0]
            }
            CatState.MOVING -> {
                val frames = if (cat.facingLeft) pack.walkLeft else pack.walkRight
                val idx = (cat.walkCycleDist.toInt().coerceAtLeast(0)) % frames.size
                frames[idx]
            }
            CatState.EATING -> pack.eat[((animTimeSec * 4.8f).toInt()) % pack.eat.size]
            CatState.PLAYING -> when (cat.activeInteractingItem?.type) {
                GameItemType.YARN_BALL -> pack.play[((animTimeSec * 5.2f).toInt()) % pack.play.size]
                GameItemType.SCRATCHING_POST, GameItemType.CAT_TREE ->
                    pack.scratch[((animTimeSec * 6.2f).toInt()) % pack.scratch.size]
                GameItemType.FISH_AQUARIUM ->
                    pack.watch[((animTimeSec * 2.8f).toInt()) % pack.watch.size]
                GameItemType.CAT_WHEEL -> {
                    val frames = if (cat.facingLeft) pack.walkLeft else pack.walkRight
                    frames[((animTimeSec * 12f).toInt()) % frames.size]
                }
                else -> pack.pounce[((animTimeSec * 5.4f).toInt()) % pack.pounce.size]
            }
            CatState.RELAXING -> {
                if (cat.socialAction == SocialAction.GROOM_FRIEND) pack.groom
                else pack.relax[((animTimeSec * 2.0f).toInt()) % pack.relax.size]
            }
            CatState.SLEEPING -> pack.sleep[((animTimeSec * 1.6f).toInt()) % pack.sleep.size]
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE ->
                pack.bath[((animTimeSec * 3.5f).toInt()) % pack.bath.size]
            CatState.BATH_DRY -> pack.relax[((animTimeSec * 6.0f).toInt()) % pack.relax.size]
        }
    }

    private fun drawPlayer(canvas: Canvas) {
        val px = uToWorldX(playerU)
        val py = vToWorldY(playerV)
        val ph = roomRect.width() * HOME_PLAYER_HEIGHT
        if (livePetTimerSec > 0f && !carried) {
            motion?.drawPetting(canvas, px, py, ph, !playerLeft, animTimeSec * 7.2f)
        } else {
            motion?.draw(
                canvas,
                px,
                py,
                ph,
                !playerLeft,
                lift,
                carried && lift < 1f || !carried && lift > 0f
            )
        }
    }

    private fun nearestInteractableCat(): CatProfile? {
        if (isEditMode) return null
        carriedCatId?.let { cid -> cats.firstOrNull { it.id == cid }?.let { return it } }
        return cats.filter { cat ->
            cat.room == currentRoom &&
                hypot(playerU - cat.u, playerV - cat.v) <= PET_INTERACTION_DISTANCE &&
                navigation(currentRoom).canTravel(RoomNavigation.Point(playerU, playerV), RoomNavigation.Point(cat.u, cat.v))
        }.minByOrNull { hypot(playerU - it.u, playerV - it.v) }
    }

    private fun updatePetMenu(beforeRoom: RoomType, beforeU: Float, beforeV: Float) {
        val near = nearestInteractableCat()
        if (near == null) {
            petMenuCatId = null
        } else if (carried || (beforeRoom == currentRoom &&
                hypot(playerU - near.u, playerV - near.v) < hypot(beforeU - near.u, beforeV - near.v))
        ) {
            petMenuCatId = near.id
            if (activeCatId != near.id) {
                activeCatId = near.id
                eventListener?.onActiveCatSelected(near)
                notifyStatsChanged()
            }
        }
    }

    private fun updateCatMessage(cat: CatProfile, dt: Float) {
        cat.messageSeconds -= dt
        val emptyBowls = foodStock.bowls.isEmpty()
        val canAskToPlay = carriedCatId != cat.id && cat.activeActionState == null && cat.energy >= 20
        if (cat.messageSeconds > 0f && cat.message.applies(cat.hunger, cat.dirtiness, emptyBowls, canAskToPlay)) return
        cat.message = CatRoutine.nextMessage(cat.message, cat.hunger, cat.dirtiness, emptyBowls, canAskToPlay, routineRandom)
        cat.messageSeconds = 5f + routineRandom.nextFloat() * 3.5f
    }

    private fun drawCatMessage(canvas: Canvas, cat: CatProfile, showPetMenu: Boolean) {
        val unit = roomRect.width()
        val y = cat.headScreenY - unit * (if (showPetMenu) .112f else .024f)
        val stage = cat.lifeStage()
        val hasGoldenWhim = activeWhim != null && whimCatId == cat.id
        val text = when {
            currentRoom == RoomType.BATH_ROOM && animTimeSec < cat.bathFinishedUntilSec -> "✨ Em sạch thơm rồi!"
            currentRoom == RoomType.BATH_ROOM && cat.id == activeCatId && (cat.bathingActive || cat.dirtiness > 0) ->
                cat.bathRoutine.step.hint
            hasGoldenWhim -> activeWhim!!.badgeText
            litterBox.isFull && cat.message == CatRoutine.Message.DIRTY -> "🪣 Khay cát đầy rồi!"
            cat.message == CatRoutine.Message.CALM && cats.size > 1 -> "${stage.icon} ${cat.name}"
            cat.message == CatRoutine.Message.CALM && stage != CatLifeStage.ADULT -> "${stage.icon} ${cat.name}"
            else -> cat.message.text
        }
        menuPaint.isFakeBoldText = true
        menuPaint.textSize = unit * .019f
        val halfWidth = menuPaint.measureText(text) / 2f + unit * .012f
        val halfHeight = (menuPaint.descent() - menuPaint.ascent()) / 2f + unit * .006f
        val border = unit * .003f

        menuPaint.color = if (hasGoldenWhim) 0xFFFFD54F.toInt() else Color.WHITE
        canvas.drawRoundRect(
            cat.headScreenX - halfWidth - border, y - halfHeight - border,
            cat.headScreenX + halfWidth + border, y + halfHeight + border, halfHeight, halfHeight, menuPaint
        )
        menuPaint.color = when {
            hasGoldenWhim -> 0xFFFFF8DC.toInt()
            cat.id == activeCatId -> 0xffd9f6ec.toInt()
            else -> 0xfff2fbf8.toInt()
        }
        canvas.drawRoundRect(
            cat.headScreenX - halfWidth, y - halfHeight, cat.headScreenX + halfWidth, y + halfHeight,
            halfHeight, halfHeight, menuPaint
        )
        menuPaint.color = if (hasGoldenWhim) 0xFF8A520F.toInt() else 0xff14423a.toInt()
        canvas.drawText(text, cat.headScreenX, y - (menuPaint.ascent() + menuPaint.descent()) / 2f, menuPaint)
    }

    private fun drawPetMenu(canvas: Canvas, cat: CatProfile) {
        val unit = roomRect.width()
        val w = unit * .098f
        val h = unit * .044f
        menuPaint.isFakeBoldText = true
        for (i in petActions.indices) {
            val cx = cat.headScreenX + (i - 1) * unit * .108f
            val cy = cat.headScreenY - unit * (if (i == 1) .053f else .015f)
            val bounds = actionBounds[i]
            bounds.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            menuPaint.color = Color.WHITE
            canvas.drawRoundRect(bounds, h / 2, h / 2, menuPaint)
            bounds.inset(unit * .003f, unit * .003f)
            menuPaint.color = 0xffdff7f0.toInt()
            canvas.drawRoundRect(bounds, h / 2, h / 2, menuPaint)
            menuPaint.color = 0xff14423a.toInt()
            menuPaint.textSize = unit * .018f
            val label = if (carriedCatId == cat.id && i == 0) "Thả mèo" else petActions[i]
            canvas.drawText(label, cx, cy - menuPaint.ascent() / 2 - menuPaint.descent() / 2, menuPaint)
        }
    }

    private fun usePetAction(cat: CatProfile, index: Int) {
        activeCatId = cat.id
        eventListener?.onActiveCatSelected(cat)
        if (index == 2) {
            // Play live crouching petting animation (person + 2-frame happy cat + hand-painted stroking hand + meow/purr)
            // instead of opening the info popup!
            if (carriedCatId == cat.id) carriedCatId = null
            cancelActiveAction(cat)
            resetCatPlan(cat)
            petMenuCatId = null
            val side = if (playerU >= cat.u) 1f else -1f
            val desiredSpot = clampToPolygon(cat.u + side * 0.044f, cat.v + 0.004f, currentVisualPolygon())
            navigation(currentRoom).nearestClear(RoomNavigation.Point(desiredSpot.x, desiredSpot.y))?.let { clear ->
                if (hypot(clear.x - cat.u, clear.y - cat.v) <= PET_INTERACTION_DISTANCE) {
                    playerU = clear.x
                    playerV = clear.y
                }
            }
            playerLeft = cat.u < playerU
            cat.facingLeft = playerU < cat.u
            livePetCatId = cat.id
            livePetTimerSec = 2.6f
            livePetHeartAccumSec = 0.45f
            startTimedAction(cat, CatState.RELAXING, 2.8f)
            cat.happiness = (cat.happiness + 10).coerceAtMost(100)
            cat.health = (cat.health + 2).coerceAtMost(100)
            awardCarePoints(cat, 2)
            foodStock.recordCatCareAction()
            onCatCareDailyHook?.invoke()
            eventListener?.onMomentUnlocked(CatMoment.PURR_THERAPY, cat)
            SoundManager.playMeow(if (cat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
            SoundManager.playPurr()
            fulfillWhimIfMatched(cat, CatWhim.PET)
            notifyStatsChanged()
            invalidate()
            return
        }
        cancelActiveAction(cat)
        resetCatPlan(cat)
        if (index == 0) {
            SoundManager.playHappyChirp()
            if (carriedCatId == cat.id) {
                carriedCatId = null
                cat.u = playerU
                cat.v = playerV
                val item = getItemsInCurrentRoom().filter { usable(it) }
                    .minByOrNull { hypot(it.u - cat.u, it.v - cat.v) }
                if (item != null && hypot(item.u - cat.u, item.v - cat.v) <= .12f) {
                    pursue(cat, item)
                }
            } else {
                pickupU = cat.u
                pickupV = cat.v
                carriedCatId = cat.id
                cat.u = playerU
                cat.v = playerV
                fulfillWhimIfMatched(cat, CatWhim.CARRY)
            }
            setCatStateInternal(cat, CatState.IDLE)
        } else {
            val toy = findActivityItem(cat, CatState.PLAYING)
            if (toy == null) {
                android.widget.Toast.makeText(context, "Hãy đặt đồ chơi trong nhà trước.", android.widget.Toast.LENGTH_SHORT).show()
                setCatStateInternal(cat, CatState.IDLE)
                return
            }
            if (carriedCatId == cat.id) carriedCatId = null
            fulfillWhimIfMatched(cat, CatWhim.PLAY)
            pursue(cat, toy)
        }
    }

    private fun drawCat(canvas: Canvas, cat: CatProfile) {
        val isCarriedThis = carriedCatId == cat.id || (!carried && lift > 0f && cat.id == activeCatId)
        val blend = if (isCarriedThis) lift * lift * (3f - 2f * lift) else 0f
        val u = if (carriedCatId == cat.id && lift < 1f) pickupU + (playerU - pickupU) * blend else cat.u
        val v = if (carriedCatId == cat.id && lift < 1f) pickupV + (playerV - pickupV) * blend else cat.v
        val sx = uToWorldX(u) + roomRect.width() * (if (playerLeft) -.016f else .016f) * blend
        val sy = vToWorldY(v) - roomRect.width() * .068f * blend

        val depthFraction = ((cat.v - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val perspectiveScale = 0.82f + 0.28f * depthFraction
        val stageScale = cat.lifeStage().sizeScale
        val heldScale = min(stageScale, 0.62f)
        val effectiveScale = stageScale + (heldScale - stageScale) * blend
        val baseCatSize = roomRect.width() * HOME_CAT_SIZE * effectiveScale * perspectiveScale * cat.breed.sizeMultiplier

        val shadowW = baseCatSize * 0.72f
        val shadowH = baseCatSize * 0.24f
        canvas.drawOval(
            sx - shadowW / 2f,
            sy - shadowH / 2f,
            sx + shadowW / 2f,
            sy + shadowH / 2f,
            shadowPaint
        )

        if (cat.id == activeCatId && (catHighlightTimerSec > 0f || cats.size > 1)) {
            val pulse = 1f + 0.06f * sin(animTimeSec * 8f)
            val rw = shadowW * 0.72f * pulse
            val rh = shadowH * 0.82f * pulse
            catFocusRingPaint.alpha = if (catHighlightTimerSec > 0f) 240 else 135
            canvas.drawOval(sx - rw, sy - rh, sx + rw, sy + rh, catFocusRingPaint)
        }

        val pack = CatBreedSprites.getPack(context.assets, cat.breed)
        val isBeingPetted = livePetTimerSec > 0f && livePetCatId == cat.id
        val bmp = if (isBeingPetted) {
            pack.pet[((animTimeSec * 3.4f).toInt()) % pack.pet.size]
        } else {
            selectAnimatedCatBitmap(cat)
        }
        val halfW = baseCatSize / 2f
        val footOffset = baseCatSize * 0.10f
        destRect.set(
            sx - halfW,
            sy - baseCatSize + footOffset,
            sx + halfW,
            sy + footOffset
        )
        cat.headScreenX = sx
        cat.headScreenY = destRect.top + baseCatSize * 0.08f

        val playItemType = cat.activeInteractingItem?.type
        val visualPose = when {
            isBeingPetted -> CatVisualPose.PET
            cat.state == CatState.RELAXING && cat.socialAction == SocialAction.GROOM_FRIEND -> CatVisualPose.GROOM
            cat.state == CatState.PLAYING -> when (playItemType) {
                GameItemType.SCRATCHING_POST, GameItemType.CAT_TREE -> CatVisualPose.SCRATCH
                GameItemType.FISH_AQUARIUM -> CatVisualPose.WATCH
                GameItemType.CAT_WHEEL -> if (cat.facingLeft) CatVisualPose.WALK_LEFT else CatVisualPose.WALK_RIGHT
                else -> CatVisualPose.PLAY
            }
            else -> CatPoseAnchorRegistry.resolveVisualPose(cat.state, cat.facingLeft)
        }
        val animState = when {
            isBeingPetted -> CatState.RELAXING
            cat.state == CatState.PLAYING && playItemType == GameItemType.CAT_WHEEL -> CatState.MOVING
            cat.state == CatState.PLAYING && playItemType == GameItemType.FISH_AQUARIUM -> CatState.IDLE
            else -> cat.state
        }

        CatAnimationEngine.drawAnimatedCat(
            canvas = canvas,
            bmp = bmp,
            bounds = destRect,
            state = animState,
            facingLeft = cat.facingLeft,
            breed = cat.breed,
            furColor = cat.furColor,
            timeSec = animTimeSec,
            seedOffset = cat.id * 1.17f,
            walkPhase = if (playItemType == GameItemType.CAT_WHEEL && cat.state == CatState.PLAYING) animTimeSec * 9f else cat.walkCycleDist,
            happy = isBeingPetted || (cat.happiness >= 90 && cat.state == CatState.IDLE),
            backOutfit = cat.equippedBack,
            neckOutfit = cat.equippedNeck,
            glassesOutfit = cat.equippedGlasses,
            hatOutfit = cat.equippedHat,
            drawAmbientFx = true,
            isDedicatedBreedSprite = true,
            visualPose = visualPose
        )

        // Crisp scratch-swipe arcs & tiny sisal puffs when clawing Scratching Post or Cat Tree!
        if (cat.state == CatState.PLAYING &&
            (playItemType == GameItemType.SCRATCHING_POST || playItemType == GameItemType.CAT_TREE)
        ) {
            val swipePhase = (animTimeSec * 4.5f) % 1f
            val alpha = ((1f - swipePhase) * 210).toInt().coerceIn(0, 255)
            val swX = destRect.left + destRect.width() * 0.14f
            val swY = destRect.top + destRect.height() * (0.34f + swipePhase * 0.24f)
            catFocusRingPaint.color = Color.argb(alpha, 255, 245, 224)
            catFocusRingPaint.strokeWidth = (baseCatSize * 0.022f).coerceAtLeast(1.8f)
            for (k in -1..1) {
                val off = k * baseCatSize * 0.045f
                canvas.drawLine(swX + off, swY - baseCatSize * 0.06f, swX + off - baseCatSize * 0.04f, swY + baseCatSize * 0.05f, catFocusRingPaint)
            }
            catFocusRingPaint.color = Color.parseColor("#26A69A")
        }
    }

    private fun drawPlacedItem(canvas: Canvas, item: PlacedItem) {
        val sx = uToWorldX(item.u)
        val sy = vToWorldY(item.v)
        val scale = roomRect.width() * item.roomScale()

        if (isEditMode && selectedPlacedItem?.uid == item.uid) {
            val r = 56f * scale
            canvas.drawOval(sx - r, sy - r * 0.55f, sx + r, sy + r * 0.55f, selectionRingPaint)
        }

        val showFilled = when (item.type) {
            GameItemType.LITTER_BOX -> litterBox.needsScooping
            else -> foodStock.bowls[item.uid] != null
        }
        ItemRenderer.drawItem(canvas, item.type, sx, sy, scale, item.flipped, showFilled, animTimeSec)
    }

    private fun drawParticles(canvas: Canvas) {
        for (p in particles) {
            val sx = uToWorldX(p.u)
            val sy = vToWorldY(p.v)
            val alpha = (p.life * 255).toInt().coerceIn(0, 255)
            particleStrokePaint.alpha = alpha
            particleTextPaint.color = p.color
            particleTextPaint.alpha = alpha
            canvas.drawText(p.text, sx, sy, particleStrokePaint)
            canvas.drawText(p.text, sx, sy, particleTextPaint)
        }
    }

    private fun findCatAtTouch(touchU: Float, touchV: Float): CatProfile? {
        return cats.filter { it.room == currentRoom }
            .minByOrNull { hypot(touchU - it.u, (touchV - (it.v - 0.04f))) }
            ?.takeIf { hypot(touchU - it.u, (touchV - (it.v - 0.04f))) <= 0.085f }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (isPinching || event.pointerCount > 1) {
            isDraggingItem = false
            isPanningCamera = false
            pettingCat = null
            return true
        }

        val touchU = screenXToU(event.x)
        val touchV = screenYToV(event.y)
        val visualPoly = currentVisualPolygon()
        val safePoly = currentSafePolygon()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.x
                downRawY = event.y
                lastTouchRawX = event.x
                lastTouchRawY = event.y
                isPanningCamera = false
                petStrokeDistancePx = 0f

                val hitItem = findPlacedItemAt(touchU, touchV)
                if (isEditMode) {
                    if (hitItem != null) {
                        selectedPlacedItem = hitItem
                        isDraggingItem = true
                        eventListener?.onPlacementSelectionChanged(selectedPlacedItem, isEditMode)
                        invalidate()
                        return true
                    } else if (selectedPlacedItem != null && isInsidePolygon(touchU, touchV, visualPoly)) {
                        val clamped = clampToPolygon(touchU, touchV, safePoly)
                        selectedPlacedItem?.u = clamped.x
                        selectedPlacedItem?.v = clamped.y
                        isDraggingItem = true
                        invalidate()
                        return true
                    }
                } else if (isWandPlayMode) {
                    val clamped = clampToPolygon(touchU, touchV, safePoly)
                    wandU = clamped.x
                    wandV = clamped.y
                    wandActive = true
                    invalidate()
                } else {
                    // Check if user started stroking directly on a cat when zoomed in (or close)!
                    val touchedCat = findCatAtTouch(touchU, touchV)
                    if (touchedCat != null && currentZoom >= 1.18f) {
                        pettingCat = touchedCat
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isWandPlayMode && wandActive) {
                    val clamped = clampToPolygon(touchU, touchV, safePoly)
                    wandU = clamped.x
                    wandV = clamped.y
                    invalidate()
                    return true
                }
                if (isEditMode && isDraggingItem && selectedPlacedItem != null) {
                    val clamped = clampToPolygon(touchU, touchV, safePoly)
                    selectedPlacedItem?.let { sel ->
                        sel.u = clamped.x
                        sel.v = clamped.y
                        if (sel.type.autoAlignWall) {
                            if (clamped.x < 0.44f) sel.flipped = false
                            else if (clamped.x > 0.56f) sel.flipped = true
                        }
                    }
                    invalidate()
                    return true
                }

                // Interactive Chin/Head Petting when rubbing finger over a cat!
                val strokeTarget = pettingCat
                if (!isEditMode && strokeTarget != null) {
                    val stepPx = hypot(event.x - lastTouchRawX, event.y - lastTouchRawY)
                    petStrokeDistancePx += stepPx
                    lastTouchRawX = event.x
                    lastTouchRawY = event.y
                    if (petStrokeDistancePx >= MintUi.dp(context, 42f)) {
                        petStrokeDistancePx = 0f
                        activeCatId = strokeTarget.id
                        strokeTarget.happiness = (strokeTarget.happiness + 4).coerceAtMost(100)
                        if (strokeTarget.activeActionState == null) {
                            startTimedAction(strokeTarget, CatState.RELAXING, 2.5f)
                        }
                        awardCarePoints(strokeTarget, 1)
                        onCatCareDailyHook?.invoke()
                        SoundManager.playPurr()
                        eventListener?.onMomentUnlocked(CatMoment.PURR_THERAPY, strokeTarget)
                        spawnParticle(strokeTarget.u, strokeTarget.v - 0.11f, "♪ Rừ rừ~ 💕", Color.parseColor("#FF80AB"))
                        notifyStatsChanged()
                        invalidate()
                    }
                    return true
                }

                val moveDist = hypot(event.x - downRawX, event.y - downRawY)
                if (targetZoom > 1.05f && moveDist > 18f) {
                    isPanningCamera = true
                    targetOffsetX += (event.x - lastTouchRawX)
                    targetOffsetY += (event.y - lastTouchRawY)
                    clampTargetCameraOffsets()
                    cameraOffsetX = targetOffsetX
                    cameraOffsetY = targetOffsetY
                    lastTouchRawX = event.x
                    lastTouchRawY = event.y
                    invalidate()
                    return true
                }
                lastTouchRawX = event.x
                lastTouchRawY = event.y
            }

            MotionEvent.ACTION_UP -> {
                val wasDraggingItem = isDraggingItem
                val wasPanning = isPanningCamera
                val wasPettingMove = pettingCat != null && hypot(event.x - downRawX, event.y - downRawY) > 22f
                isDraggingItem = false
                isPanningCamera = false
                pettingCat = null
                if (isWandPlayMode) {
                    wandActive = false
                    invalidate()
                    return true
                }

                if (wasDraggingItem) {
                    selectedPlacedItem?.let { movedItem ->
                        eventListener?.onItemMovedInRoom(movedItem)
                    }
                    return true
                }
                if (wasPettingMove) return true

                if (!isEditMode && !wasPanning) {
                    val menuCat = petMenuCatId?.let { id -> cats.firstOrNull { it.id == id && it.room == currentRoom } }
                    if (menuCat != null && nearestInteractableCat()?.id == menuCat.id) {
                        val hit = actionBounds.indexOfFirst { it.contains(uToWorldX(touchU), vToWorldY(touchV)) }
                        if (hit >= 0) {
                            usePetAction(menuCat, hit)
                            return true
                        }
                    }

                    // Tap directly on any cat in the room -> select & show info/focus!
                    val tappedCat = findCatAtTouch(touchU, touchV)
                    if (tappedCat != null) {
                        activeCatId = tappedCat.id
                        eventListener?.onActiveCatSelected(tappedCat)
                        notifyStatsChanged()
                        if (hypot(playerU - tappedCat.u, playerV - tappedCat.v) <= PET_INTERACTION_DISTANCE) {
                            petMenuCatId = tappedCat.id
                            SoundManager.playMeow(if (tappedCat.lifeStage() == CatLifeStage.BABY_KITTEN) 1.25f else 1.0f)
                        } else {
                            spawnParticle(tappedCat.u, tappedCat.v - 0.08f, "🕹️ Dùng joystick lại gần!", Color.parseColor("#26A69A"))
                        }
                        invalidate()
                        return true
                    }

                    val touch = RoomNavigation.Point(touchU, touchV)
                    val tappedDoor = doors.firstOrNull { it.from == currentRoom && it.line.contains(touch, .015f) }
                    if (tappedDoor != null) {
                        spawnParticle(tappedDoor.point.x, tappedDoor.point.y - 0.06f, "🕹️ Dùng joystick đi qua cửa!", Color.parseColor("#26A69A"))
                        invalidate()
                        return true
                    }

                    val item = findPlacedItemAt(touchU, touchV)
                    if (item?.type == GameItemType.LITTER_BOX) {
                        if (litterBox.scoopClean()) {
                            cats.forEach { it.happiness = (it.happiness + 6).coerceAtMost(100) }
                            awardCarePoints(activeCat, 1)
                            foodStock.recordCatCareAction()
                            spawnParticle(item.u, item.v - 0.08f, "✨ Khay cát sạch tinh!", Color.parseColor("#4DB6AC"))
                            notifyStatsChanged()
                        } else {
                            spawnParticle(item.u, item.v - 0.08f, "🪣 Cát đang rất sạch!", Color.parseColor("#81C784"))
                        }
                        invalidate()
                        return true
                    }
                    if (item?.type == GameItemType.FOOD_BOWL && item.uid !in foodStock.bowls) {
                        onBowlTapped?.invoke(item)
                        return true
                    }
                    val targetCat = activeCat.takeIf { it.room == currentRoom && carriedCatId != it.id }
                        ?: cats.firstOrNull { it.room == currentRoom && carriedCatId != it.id }
                    if (targetCat != null && item?.type?.triggerState != null) {
                        cancelActiveAction(targetCat)
                        resetCatPlan(targetCat)
                        pursue(targetCat, item)
                        return true
                    }
                    // Joystick-only movement: tapping empty floor no longer auto-walks the player.
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (isDraggingItem) {
                    selectedPlacedItem?.let { eventListener?.onItemMovedInRoom(it) }
                }
                isDraggingItem = false
                isPanningCamera = false
                pettingCat = null
            }
        }
        return super.onTouchEvent(event)
    }

    private fun findPlacedItemAt(u: Float, v: Float): PlacedItem? {
        val roomItems = getItemsInCurrentRoom()
        for (i in roomItems.indices.reversed()) {
            val item = roomItems[i]
            if (hypot(u - item.u, v - item.v) < 0.075f * (item.sizePercent / 100f)) {
                return item
            }
        }
        return null
    }

    private fun uToWorldX(u: Float): Float = roomRect.left + u * roomRect.width()
    private fun vToWorldY(v: Float): Float = roomRect.top + v * roomRect.height()

    private fun screenXToU(screenX: Float): Float {
        if (roomRect.width() <= 0f) return 0.5f
        val cx = width / 2f
        val worldX = (screenX - cameraOffsetX - cx) / currentZoom + cx
        return (worldX - roomRect.left) / roomRect.width()
    }

    private fun screenYToV(screenY: Float): Float {
        if (roomRect.height() <= 0f) return 0.5f
        val cy = height / 2f
        val worldY = (screenY - cameraOffsetY - cy) / currentZoom + cy
        return (worldY - roomRect.top) / roomRect.height()
    }

    private fun isInsidePolygon(x: Float, y: Float, poly: Array<PointF>): Boolean {
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val cross = (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x)
            if (cross < -.000001f) return false
        }
        return true
    }

    private fun clampToPolygon(x: Float, y: Float, poly: Array<PointF>): PointF {
        if (isInsidePolygon(x, y, poly)) {
            return PointF(x, y)
        }
        var bestPoint = PointF(poly[0].x, poly[0].y)
        var minDistSq = Float.MAX_VALUE
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val closest = closestPointOnSegment(x, y, a.x, a.y, b.x, b.y)
            val dx = x - closest.x
            val dy = y - closest.y
            val distSq = dx * dx + dy * dy
            if (distSq < minDistSq) {
                minDistSq = distSq
                bestPoint = closest
            }
        }
        return bestPoint
    }

    private fun closestPointOnSegment(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): PointF {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq == 0f) return PointF(ax, ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        return PointF(ax + t * abx, ay + t * aby)
    }
}
