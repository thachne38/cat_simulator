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
import android.graphics.RectF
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
private const val PET_INTERACTION_DISTANCE = .075f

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
    }

    var eventListener: GameEventListener? = null

    // Room Bitmaps
    private val livingRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.living_room, 1024) }
    private val bedRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bed_room, 1024) }
    private val bathRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bath_room, 1024) }
    private val diningRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.dining_room, 1024) }
    private val sunRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.sun_room, 1024) }

    // Multi-Frame Cat Animation Bitmaps (8-frame walk cycles + 4-frame action cycles)
    private val catSitFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_sits_still, 512),
            decodeSampledBitmap(R.drawable.cat_sits_still_2, 512)
        )
    }
    private val catLeftFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_move_left, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_2, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_3, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_4, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_5, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_6, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_7, 512),
            decodeSampledBitmap(R.drawable.cat_move_left_8, 512)
        )
    }
    private val catRightFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_move_right, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_2, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_3, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_4, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_5, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_6, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_7, 512),
            decodeSampledBitmap(R.drawable.cat_move_right_8, 512)
        )
    }
    private val catEatFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_eating, 512),
            decodeSampledBitmap(R.drawable.cat_eating_2, 512),
            decodeSampledBitmap(R.drawable.cat_eating_3, 512),
            decodeSampledBitmap(R.drawable.cat_eating_4, 512)
        )
    }
    private val catPlayFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_playing, 512),
            decodeSampledBitmap(R.drawable.cat_playing_2, 512),
            decodeSampledBitmap(R.drawable.cat_playing_3, 512),
            decodeSampledBitmap(R.drawable.cat_playing_4, 512)
        )
    }
    private val catRelaxFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_relaxing, 512),
            decodeSampledBitmap(R.drawable.cat_relaxing_2, 512)
        )
    }
    private val catSleepFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_sleeping, 512),
            decodeSampledBitmap(R.drawable.cat_sleeping_2, 512)
        )
    }
    private val catBathFrames: Array<Bitmap> by lazy {
        arrayOf(
            decodeSampledBitmap(R.drawable.cat_bathing_1, 512),
            decodeSampledBitmap(R.drawable.cat_bathing_2, 512)
        )
    }

    // Active Room
    var currentRoom: RoomType = RoomType.LIVING_ROOM
        private set

    // Cat Fur Color & Equipped Outfits (4 slots: Hat, Glasses, Neck, Back)
    var furColor: CatFurColor = CatFurColor.ORANGE
        private set
    var equippedHat: CatOutfit? = CatOutfit.CROWN
        private set
    var equippedGlasses: CatOutfit? = null
        private set
    var equippedNeck: CatOutfit? = CatOutfit.RED_BOW
        private set
    var equippedBack: CatOutfit? = null
        private set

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

    // Cat coordinates & state
    var catU = 0.50f
        private set
    var catV = 0.62f
        private set
    var facingLeft = false
        private set
    var catState: CatState = CatState.IDLE
        private set

    var playerU = .60f
        private set
    var playerV = .66f
        private set
    private var playerLeft = true
    private var motion: FarmerAnimator? = null
    private var lift = 0f
    private var pickupU = 0f
    private var pickupV = 0f
    var carried = false
        private set
    var catRoom = RoomType.LIVING_ROOM
        private set
    private data class Door(val from: RoomType, val to: RoomType, val line: RoomDoorway, val arrival: PointF) {
        val point = line.center
    }

    private fun door(from: RoomType, to: RoomType, edge: Int, position: Float, arrival: PointF): Door {
        val floor = currentVisualPolygon(from)
        val start = floor[edge]
        val end = floor[(edge + 1) % floor.size]
        return Door(from, to, RoomDoorway(RoomNavigation.Point(start.x, start.y),
            RoomNavigation.Point(end.x, end.y), position), arrival)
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
    private var plannedDoor: Door? = null
    private val catRoute = ArrayDeque<RoomNavigation.Point>()
    private val roomNavigation = mutableMapOf<RoomType, RoomNavigation>()
    var foodStock = FarmState()
    var onBowlTapped: ((PlacedItem) -> Unit)? = null
    private fun usable(item: PlacedItem) =
        item.type.triggerState != null && (item.type != GameItemType.FOOD_BOWL || item.uid in foodStock.bowls)
    private var plannedItem: PlacedItem? = null
    private val routineRandom = kotlin.random.Random.Default
    private var catMessage = CatRoutine.Message.CALM
    private var messageSeconds = 0f
    private val bathRoutine = BathRoutine()
    private var bathingCat = false
    private var bathFinishedUntil = 0f
    private var nextMealTime = 0f
    private var nextSleepTime = 0f
    private fun restInterval() = 4f + routineRandom.nextFloat()*11f
    private var decisionDelay = restInterval()
    private val petActions = listOf("Bế mèo","Chơi","Thông tin")
    private val actionBounds = Array(3) { RectF() }
    private var petMenuActive = false
    private val menuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var catHeadX = 0f
    private var catHeadY = 0f

    fun chooseAvatar(resource: Int) {
        motion = FarmerAnimator(resources,resource,decodeSampledBitmap(resource,512))
        invalidate()
    }

    private fun resetCatPlan() {
        plannedDoor = null
        catRoute.clear()
        plannedItem = null
        decisionDelay = restInterval()
    }



    // Joystick 360 input vector
    private var joyDx = 0f
    private var joyDy = 0f
    private var joyStrength = 0f

    // Tap-to-walk target
    private val playerRoute = ArrayDeque<RoomNavigation.Point>()

    // Cat Stats (0..100)
    var dirtiness = 28
        private set
    var health = 94
        private set
    var hungerLevel = 25
        private set
    var happiness = 90
        private set
    var energy = 88
        private set

    // Active Timed Action & Interacting Item
    private var activeActionState: CatState? = null
    private var activeInteractingItem: PlacedItem? = null
    private var actionElapsedSec = 0f
    private var actionDurationSec = 3.0f

    // Animation & timing
    private var lastFrameTimeNanos = System.nanoTime()
    private var animTimeSec = 0f
    private var walkCycleDist = 0f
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

    // Adopted Companion Cats & Visiting Guest Cat state
    private inner class CompanionActor(
        val spec: CompanionCatSpec,
        var room: RoomType,
        var u: Float,
        var v: Float,
        var left: Boolean = false,
        var state: CatState = CatState.IDLE,
        var goalU: Float? = null,
        var goalV: Float? = null,
        var timerSec: Float = 3f,
        var walkDist: Float = 0f,
        var petCooldownSec: Float = 0f,
        var bubbleText: String? = null,
        var bubbleTimerSec: Float = 0f
    )

    private inner class GuestActor(
        val spec: GuestCatSpec,
        val room: RoomType,
        var u: Float,
        var v: Float,
        var left: Boolean = false,
        var gifted: Boolean = false,
        var stayTimerSec: Float = 42f
    )

    private val companionActors = mutableMapOf<CompanionCatSpec, CompanionActor>()
    private var activeGuest: GuestActor? = null
    private var nextGuestCountdownSec = 38f
    private val extraCatPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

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

    private fun currentVisualPolygon(room: RoomType = currentRoom): Array<PointF> = when (room) {
        RoomType.LIVING_ROOM -> livingVisualPoly
        RoomType.BED_ROOM -> bedVisualPoly
        RoomType.BATH_ROOM -> bathVisualPoly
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

    fun loadFromSavedState(savedPlayer: SavedPlayerState, savedItems: List<PlacedItem>) {
        currentRoom = savedPlayer.currentRoom
        catRoom = savedPlayer.catRoom
        carried = savedPlayer.carried && catRoom == currentRoom
        lift = if (carried) 1f else 0f
        val clampedCat = clampToPolygon(savedPlayer.catU, savedPlayer.catV, currentSafePolygon(catRoom))
        catU = clampedCat.x
        catV = clampedCat.y
        val player = clampToPolygon(savedPlayer.playerU,savedPlayer.playerV,currentSafePolygon())
        playerU = player.x; playerV = player.y
        facingLeft = savedPlayer.facingLeft
        dirtiness = savedPlayer.dirtiness.coerceIn(0, 100)
        health = savedPlayer.health.coerceIn(0, 100)
        hungerLevel = savedPlayer.hungerLevel.coerceIn(0, 100)
        happiness = savedPlayer.happiness.coerceIn(0, 100)
        energy = savedPlayer.energy.coerceIn(0, 100)
        furColor = savedPlayer.furColor
        catBitmapPaint.colorFilter = furColor.colorFilter
        equippedHat = savedPlayer.equippedHat
        equippedGlasses = savedPlayer.equippedGlasses
        equippedNeck = savedPlayer.equippedNeck
        equippedBack = savedPlayer.equippedBack
        setZoomLevel(savedPlayer.zoomScale, immediate = true)

        allPlacedItems.clear()
        allPlacedItems.addAll(savedItems)
        roomNavigation.clear()
        resetCatPlan()
        resetBath()
        catMessage = CatRoutine.Message.CALM
        messageSeconds = 0f
        petMenuActive = false
        playerRoute.clear()
        resolveActorPositions()
        foodStock.recordRoomVisited(currentRoom)
        eventListener?.onRoomChanged(currentRoom)
        invalidate()
    }

    fun applyCatFurColor(color: CatFurColor) {
        furColor = color
        catBitmapPaint.colorFilter = color.colorFilter
        spawnParticle(catU, catV - 0.13f, color.icon, Color.parseColor(color.previewHex))
        invalidate()
    }

    fun isOutfitEquipped(outfit: CatOutfit): Boolean {
        return when (outfit.slot) {
            OutfitSlot.HAT -> equippedHat == outfit
            OutfitSlot.GLASSES -> equippedGlasses == outfit
            OutfitSlot.NECK -> equippedNeck == outfit
            OutfitSlot.BACK -> equippedBack == outfit
        }
    }

    fun toggleEquipOutfit(outfit: CatOutfit) {
        when (outfit.slot) {
            OutfitSlot.HAT -> equippedHat = if (equippedHat == outfit) null else outfit
            OutfitSlot.GLASSES -> equippedGlasses = if (equippedGlasses == outfit) null else outfit
            OutfitSlot.NECK -> equippedNeck = if (equippedNeck == outfit) null else outfit
            OutfitSlot.BACK -> equippedBack = if (equippedBack == outfit) null else outfit
        }
        spawnParticle(catU, catV - 0.13f, outfit.icon, Color.parseColor("#FFD54F"))
        invalidate()
    }

    fun switchToRoom(newRoom: RoomType, spawnU: Float = 0.50f, spawnV: Float = 0.62f, faceLeft: Boolean = false) {
        if (!foodStock.isRoomUnlocked(newRoom)) {
            eventListener?.onLockedRoomTapped(newRoom)
            return
        }
        if (currentRoom == RoomType.BATH_ROOM && newRoom != currentRoom) resetBath()
        if (isEditMode) toggleEditMode(false)
        currentRoom = newRoom
        foodStock.recordRoomVisited(newRoom)
        val poly = currentSafePolygon()
        val clamped = clampToPolygon(spawnU, spawnV, poly)
        playerU = clamped.x
        playerV = clamped.y
        playerLeft = faceLeft
        particles.clear()
        if (carried) {
            catRoom = newRoom
            catU = playerU
            catV = playerV
            facingLeft = faceLeft
        }
        resolveActorPositions()
        playerRoute.clear()
        petMenuActive = false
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

    fun focusOnCatWithZoom(desiredZoom: Float = 1.35f) {
        if (catRoom != currentRoom) return
        targetZoom = desiredZoom.coerceIn(minZoom, maxZoom)
        val cx = width / 2f
        val cy = height / 2f
        val catWorldX = uToWorldX(catU)
        val catWorldY = vToWorldY(catV) - roomRect.height() * 0.06f
        targetOffsetX = (cx - catWorldX) * targetZoom
        targetOffsetY = (cy - catWorldY) * targetZoom
        clampTargetCameraOffsets()
        catHighlightTimerSec = 3.0f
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
        if (carried) {
            catU = playerU
            catV = playerV
        } else {
            navigation(catRoom).nearestClear(RoomNavigation.Point(catU, catV))?.let {
                catU = it.x
                catV = it.y
            }
        }
    }

    private fun findActivityItem(activity: CatState): PlacedItem? =
        allPlacedItems.filter {
            it.type.triggerState == activity && usable(it) && foodStock.isRoomUnlocked(it.room)
        }.minByOrNull {
            if (it.room == catRoom) hypot(it.u - catU, it.v - catV) else 2f
        }

    private fun pursue(item: PlacedItem) {
        if (!foodStock.isRoomUnlocked(item.room)) return
        if (item.room == RoomType.BATH_ROOM && catRoom == item.room && currentRoom == item.room &&
            item.type.triggerState?.bathAction() != null) {
            bathingCat = true
            bathFinishedUntil = 0f
        }
        plannedItem = item
        plannedDoor = if (item.room == catRoom) null else
            doors.firstOrNull { it.from == catRoom && it.to == item.room && foodStock.isRoomUnlocked(it.to) }
                ?: doors.firstOrNull { it.from == catRoom && it.to == RoomType.LIVING_ROOM }
        val door = plannedDoor
        val footprint = item.floorFootprint()
        if (door != null) {
            planCatWalk(door.point.x, door.point.y)
        } else if (footprint != null) {
            catRoute.clear()
            catRoute.addAll(navigation(catRoom).pathToItem(RoomNavigation.Point(catU, catV), footprint))
            if (catRoute.isEmpty()) resetCatPlan()
        } else {
            planCatWalk(item.u, item.v)
        }
    }

    private fun planCatWalk(u: Float, v: Float) {
        val target = clampToPolygon(u, v, currentVisualPolygon(catRoom))
        val route = navigation(catRoom).pathTo(RoomNavigation.Point(catU, catV), RoomNavigation.Point(target.x, target.y))
        catRoute.clear()
        val destination = route.lastOrNull()
        if (destination == null || plannedDoor?.line?.contains(destination) == false) {
            resetCatPlan()
        } else {
            catRoute.addAll(route)
        }
    }

    private fun atItem(item: PlacedItem): Boolean {
        if (!usable(item) || item.room != catRoom || item !in allPlacedItems) return false
        return item.floorFootprint()?.contains(RoomNavigation.Point(catU, catV), 1.20f)
            ?: (hypot(item.u - catU, item.v - catV) <= .055f)
    }

    private fun startItemTimedAction(item: PlacedItem) {
        val actionState = item.type.triggerState ?: return
        if (!atItem(item)) return
        val durationSeconds = when (actionState) {
            CatState.SLEEPING -> currentCatPeriod().napSeconds.random(routineRandom).toFloat()
            CatState.EATING -> 3f + routineRandom.nextFloat()*4f
            else -> 3f
        }
        startTimedAction(actionState, durationSeconds, item)
    }

    private fun startTimedAction(actionState: CatState, durationSeconds: Float, item: PlacedItem? = null) {
        activeInteractingItem = item
        activeActionState = actionState
        actionElapsedSec = 0f
        actionDurationSec = durationSeconds
        decisionDelay = restInterval()

        setCatStateInternal(actionState)
        invalidate()
    }

    private fun cancelActiveAction() {
        if (activeActionState != null) {
            activeActionState = null
            activeInteractingItem = null
            actionElapsedSec = 0f
        }
    }

    private fun completeActiveAction(completedState: CatState) {
        if (completedState == CatState.EATING) nextMealTime = animTimeSec + 30f + routineRandom.nextFloat()*40f
        if (completedState == CatState.SLEEPING) nextSleepTime = animTimeSec + 45f + routineRandom.nextFloat()*60f
        val completedItem = activeInteractingItem
        activeActionState = null
        activeInteractingItem = null
        actionElapsedSec = 0f

        when (completedState) {
            CatState.EATING -> {
                val dish = completedItem?.let { foodStock.bowls.remove(it.uid) }
                if (dish != null) {
                    hungerLevel = (hungerLevel - dish.nutrition).coerceAtLeast(0)
                    energy = (energy + dish.energy).coerceAtMost(100)
                    happiness = (happiness + dish.happiness).coerceAtMost(100)
                    spawnParticle(catU, catV - .12f, dish.icon, Color.GREEN)
                    if (CompanionCatSpec.MOCHI_CREAM in foodStock.adoptedCompanions) {
                        spawnRoomParticle(catU + 0.05f, catV - .15f, "🍰 +10🪙", Color.parseColor("#FFB74D"))
                        eventListener?.onGoldEarned(10)
                    }
                }
            }
            CatState.PLAYING -> {
                happiness = (happiness + 22).coerceAtMost(100)
                health = (health + 5).coerceAtMost(100)
                hungerLevel = (hungerLevel + 8).coerceAtMost(100)
                dirtiness = (dirtiness + 6).coerceAtMost(100)
                energy = (energy - 8).coerceAtLeast(10)
                foodStock.recordCatCareAction()
                val playGold = if (CompanionCatSpec.SMOKEY_BLUE in foodStock.adoptedCompanions) 25 else 20
                spawnParticle(catU, catV - 0.12f, "🧶 +${playGold}🪙", Color.parseColor("#FF8A65"))
                eventListener?.onGoldEarned(playGold)
            }
            CatState.RELAXING -> {
                if (completedItem == null) {
                    energy = (energy + 4).coerceAtMost(100)
                } else {
                    happiness = (happiness + 15).coerceAtMost(100)
                    energy = (energy + 12).coerceAtMost(100)
                    health = (health + 8).coerceAtMost(100)
                    spawnParticle(catU, catV - 0.12f, "😺 +12🪙", Color.parseColor("#F48FB1"))
                    eventListener?.onGoldEarned(12)
                }
            }
            CatState.SLEEPING -> {
                if (completedItem == null) {
                    energy = (energy + 12).coerceAtMost(100)
                } else {
                    energy = (energy + 30).coerceAtMost(100)
                    health = (health + 12).coerceAtMost(100)
                    hungerLevel = (hungerLevel + 5).coerceAtMost(100)
                    spawnParticle(catU, catV - 0.12f, "💤 +15🪙", Color.parseColor("#90CAF9"))
                    eventListener?.onGoldEarned(15)
                }
            }
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE, CatState.BATH_DRY -> completeBathAction(completedState)
            else -> {}
        }
        setCatStateInternal(CatState.IDLE)
        notifyStatsChanged()
    }

    private fun CatState.bathAction(): BathRoutine.Action? = when (this) {
        CatState.BATH_TUB, CatState.BATH_RINSE -> BathRoutine.Action.WATER
        CatState.BATH_SOAP -> BathRoutine.Action.SOAP
        CatState.BATH_DRY -> BathRoutine.Action.DRY
        else -> null
    }

    private fun resetBath() {
        bathRoutine.reset()
        bathingCat = false
        bathFinishedUntil = 0f
    }

    private fun completeBathAction(state: CatState) {
        val action = state.bathAction() ?: return
        val inBathroom = catRoom == RoomType.BATH_ROOM && currentRoom == catRoom
        val result = bathRoutine.apply(action, dirtiness, inBathroom)
        dirtiness = result.dirtiness
        if (!result.advanced) return

        val gold = if (result.completed) 20 else 15
        when (state) {
            CatState.BATH_TUB -> happiness = (happiness + 10).coerceAtMost(100)
            CatState.BATH_RINSE -> health = (health + 8).coerceAtMost(100)
            CatState.BATH_DRY -> {
                health = (health + 10).coerceAtMost(100)
                happiness = (happiness + 15).coerceAtMost(100)
            }
            else -> Unit
        }
        if (result.completed) {
            bathingCat = false
            statTickAccumSec = 0f
            bathFinishedUntil = animTimeSec + 5f
        }
        foodStock.recordCatCareAction()
        val icon = if (result.completed) "✨" else state.icon
        spawnParticle(catU, catV - 0.12f, "$icon +$gold🪙", Color.parseColor("#4FC3F7"))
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
                resetCatPlan()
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
        val spawnU = if (type == GameItemType.SOFA_CORNER_L) 0.50f else catU
        val spawnV = if (type == GameItemType.SOFA_CORNER_L) 0.45f else (catV + 0.04f).coerceAtMost(0.76f)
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

    private fun setCatStateInternal(newState: CatState) {
        if (catState != newState) {
            catState = newState
            notifyStatsChanged()
        }
    }

    private fun notifyStatsChanged() {
        eventListener?.onCatStateChanged(
            catState,
            dirtiness,
            health,
            hungerLevel,
            happiness,
            energy
        )
    }

    private fun spawnParticle(u: Float, v: Float, text: String, color: Int) {
        if (catRoom != currentRoom) return
        particles.add(FloatingParticle(u, v, text, color, 1f))
    }

    private fun spawnRoomParticle(u: Float, v: Float, text: String, color: Int) {
        particles.add(FloatingParticle(u, v, text, color, 1f))
    }

    private fun shouldHideItemDuringInteraction(item: PlacedItem): Boolean {
        val interacting = activeInteractingItem ?: return false
        if (interacting.uid != item.uid || activeActionState == null) return false
        return when (item.type) {
            GameItemType.FOOD_BOWL -> catState == CatState.EATING
            GameItemType.YARN_BALL, GameItemType.TOY_MOUSE -> catState == CatState.PLAYING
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

        // 2. Draw doorway portal indicator
        drawRoomDoorPortal(canvas)

        // 3. Optionally draw floor boundary polygon
        if (isEditMode || showFloorBorder) {
            drawFloorPolygonOverlay(canvas)
        }

        // 4. Draw tap-to-walk target indicator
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

        // 5. Draw flat floor items (rugs)
        for (item in roomItems) {
            if (item.type.isFloorFlat && !shouldHideItemDuringInteraction(item)) {
                drawPlacedItem(canvas, item)
            }
        }

        val standingItems = roomItems.filter { !it.type.isFloorFlat && !shouldHideItemDuringInteraction(it) }

        // 6. Depth-sort 3D furniture, player, main cat, companion cats & visiting guest cat by vertical coordinate (v)
        data class Renderable(val v: Float, val order: Int, val draw: () -> Unit)
        val renderQueue = ArrayList<Renderable>(standingItems.size + 6)
        standingItems.forEachIndexed { idx, item ->
            renderQueue.add(Renderable(item.v, 10 + idx) { drawPlacedItem(canvas, item) })
        }
        val playerOrder = if (carried || lift > 0f) 1 else 4
        renderQueue.add(Renderable(playerV, playerOrder) { drawPlayer(canvas) })
        if (catRoom == currentRoom) {
            renderQueue.add(Renderable(catV, 2) { drawCat(canvas) })
        }
        companionActors.values.filter { it.room == currentRoom }.forEachIndexed { idx, comp ->
            renderQueue.add(Renderable(comp.v, 30 + idx) { drawCompanionCat(canvas, comp) })
        }
        activeGuest?.takeIf { it.room == currentRoom }?.let { guest ->
            renderQueue.add(Renderable(guest.v, 40) { drawGuestCat(canvas, guest) })
        }
        renderQueue.sortWith(compareBy<Renderable> { it.v }.thenBy { it.order })
        for (entry in renderQueue) {
            entry.draw()
        }

        // 7. Draw active action visual effects around the cat
        if (catRoom == currentRoom) drawActiveActionEffects(canvas)

        // 8. Draw floating particles & speech bubbles
        drawParticles(canvas)
        drawExtraCatBubbles(canvas)
        if (catRoom == currentRoom) {
            if (petMenuActive) drawPetMenu(canvas)
            drawCatMessage(canvas, petMenuActive)
        }

        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun drawRoomDoorPortal(canvas: Canvas) {
        for (door in doors) {
            if (door.from == currentRoom) {
                val unlocked = foodStock.isRoomUnlocked(door.to)
                val line = door.line
                doorLinePaint.color = if (unlocked) 0xff057d69.toInt() else 0xffbe7024.toInt()
                doorLinePaint.strokeWidth = roomRect.width() * .005f
                canvas.drawLine(uToWorldX(line.start.x), vToWorldY(line.start.y),
                    uToWorldX(line.end.x), vToWorldY(line.end.y), doorLinePaint)

                val label = if (unlocked) door.to.icon else "🔒${door.to.icon}"
                doorIconPaint.textSize = roomRect.width() * .031f
                val textY = vToWorldY(line.icon.y) - (doorIconPaint.ascent() + doorIconPaint.descent()) / 2f
                canvas.drawText(label, uToWorldX(line.icon.x), textY, doorIconPaint)
            }
        }
    }

    private fun drawActiveActionEffects(canvas: Canvas) {
        val action = activeActionState ?: return
        val sx = uToWorldX(catU)
        val sy = vToWorldY(catV) - roomRect.height() * 0.065f
        val r = roomRect.width() * 0.06f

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
                // Floating animated Zzz bubbles
                val zOffset = (animTimeSec * 28f) % 45f
                val alpha = ((1f - zOffset / 45f) * 230).toInt().coerceIn(0, 255)
                particleTextPaint.color = Color.parseColor("#90CAF9")
                particleTextPaint.alpha = alpha
                canvas.drawText("Zzz", sx + r * 0.65f, sy - r * 0.4f - zOffset, particleTextPaint)
            }
            CatState.EATING -> {
                // Happy munching crumbs around bowl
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
                // Playful sparkles around yarn ball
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

        val currentAction = activeActionState
        if (currentAction != null && activeInteractingItem?.let { !atItem(it) } == true) {
            cancelActiveAction()
            resetCatPlan()
            setCatStateInternal(CatState.IDLE)
        } else if (currentAction != null) {
            actionElapsedSec += dt
            if (actionElapsedSec >= actionDurationSec) {
                completeActiveAction(currentAction)
            }
        }

        val lerpSpeed = (dt * 10f).coerceIn(0f, 1f)
        currentZoom += (targetZoom - currentZoom) * lerpSpeed
        cameraOffsetX += (targetOffsetX - cameraOffsetX) * lerpSpeed
        cameraOffsetY += (targetOffsetY - cameraOffsetY) * lerpSpeed

        statTickAccumSec += dt
        if (statTickAccumSec >= 12f) {
            statTickAccumSec = 0f
            if (catState != CatState.SLEEPING) energy = (energy-2).coerceAtLeast(0)
            hungerLevel = (hungerLevel + 2).coerceAtMost(100)
            dirtiness = (dirtiness + 1).coerceAtMost(100)
            if (hungerLevel > 80 || dirtiness > 80) {
                health = (health - 1).coerceAtLeast(20)
            }
            notifyStatsChanged()
        }

        val beforeU = playerU
        val beforeV = playerV
        val beforeRoom = currentRoom
        lift = if (carried) (lift+dt/.5f).coerceAtMost(1f) else (lift-dt/.5f).coerceAtLeast(0f)
        if (!isEditMode) {
            updatePlayer(dt)
            updateCatRoutine(dt)
            updateCompanionsAndGuests(dt)
        }
        updatePetMenu(beforeRoom, beforeU, beforeV)
        updateCatMessage(dt)

        val distance = hypot((playerU-beforeU)*roomRect.width(),(playerV-beforeV)*roomRect.height())
        motion?.advance(if (currentRoom == beforeRoom && roomRect.width()>0f) distance/(roomRect.width()*HOME_PLAYER_HEIGHT) else 0f)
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
        playerU = point.x; playerV = point.y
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

    private fun chooseCatActivity() {
        val period = currentCatPeriod()
        val meal = if (animTimeSec >= nextMealTime || hungerLevel >= 75) findActivityItem(CatState.EATING) else null
        val toy = findActivityItem(CatState.PLAYING)
        when (CatRoutine.chooseActivity(
            period, hungerLevel, energy, happiness, meal != null, animTimeSec >= nextSleepTime,
            toy != null, routineRandom
        )) {
            CatRoutine.Activity.EAT -> meal?.let(::pursue)
            CatRoutine.Activity.PLAY -> toy?.let(::pursue)
            CatRoutine.Activity.NAP -> {
                val bed = findActivityItem(CatState.SLEEPING)
                if (bed != null) pursue(bed)
                else startTimedAction(CatState.SLEEPING, period.napSeconds.random(routineRandom).toFloat())
            }
            CatRoutine.Activity.LOUNGE -> {
                val spot = findActivityItem(CatState.RELAXING)?.takeIf { it.room == catRoom }
                if (spot != null && routineRandom.nextBoolean()) pursue(spot)
                else startTimedAction(CatState.RELAXING, 5f + routineRandom.nextFloat() * 8f)
            }
            CatRoutine.Activity.EXPLORE -> {
                val door = if (routineRandom.nextInt(100) < period.roomChangeChance) {
                    doors.filter { it.from == catRoom && foodStock.isRoomUnlocked(it.to) }.randomOrNull(routineRandom)
                } else null
                plannedDoor = door
                if (door != null) planCatWalk(door.point.x, door.point.y)
                else planCatWalk(.24f + routineRandom.nextFloat() * .5f, .46f + routineRandom.nextFloat() * .30f)
            }
        }
    }

    private fun updateCatRoutine(dt: Float) {
        if (carried) {
            catU = playerU; catV = playerV; facingLeft = playerLeft
            return
        }
        if (activeActionState != null) return
        val goal = catRoute.firstOrNull()
        if (goal == null) {
            decisionDelay -= dt
            if (decisionDelay > 0f) return
            if (bathingCat) {
                decisionDelay = restInterval()
                setCatStateInternal(CatState.IDLE)
                return
            }
            chooseCatActivity()
            return
        }
        val from = RoomNavigation.Point(catU, catV)
        val next = stepToward(from, goal, .075f * dt)
        if (!navigation(catRoom).canTravel(from, next)) {
            resetCatPlan()
            setCatStateInternal(CatState.IDLE)
            return
        }
        catU = next.x
        catV = next.y
        if (next == goal) catRoute.removeFirst()
        if (catRoute.isEmpty()) {
            val door = plannedDoor
            if (door != null) {
                val arrival = clampToPolygon(door.arrival.x, door.arrival.y, currentSafePolygon(door.to))
                val clear = navigation(door.to).nearestClear(RoomNavigation.Point(arrival.x, arrival.y))
                if (clear != null) {
                    catRoom = door.to
                    catU = clear.x; catV = clear.y
                    particles.clear()
                }
                val target = plannedItem
                if (clear != null && target != null && target in allPlacedItems) pursue(target) else resetCatPlan()
                setCatStateInternal(CatState.IDLE)
                return
            }
            val item = plannedItem
            if (item != null && atItem(item)) {
                plannedItem = null
                startItemTimedAction(item)
            } else {
                resetCatPlan()
                setCatStateInternal(CatState.IDLE)
            }
            return
        }
        if (abs(goal.x - from.x) > .005f) facingLeft = goal.x < from.x
        walkCycleDist += dt*14f
        setCatStateInternal(CatState.MOVING)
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

    /**
     * Selects the current animation frame bitmap for the cat based on CatState and animation timers.
     */
    private fun selectAnimatedCatBitmap(): Bitmap {
        return when (catState) {
            CatState.IDLE -> {
                // Blink and wag tail periodically
                val cycle = animTimeSec % 2.4f
                val frameIdx = if (cycle > 1.95f) 1 else 0
                catSitFrames[frameIdx]
            }
            CatState.MOVING -> {
                val frames = if (facingLeft) catLeftFrames else catRightFrames
                val idx = (walkCycleDist.toInt().coerceAtLeast(0)) % frames.size
                frames[idx]
            }
            CatState.EATING -> {
                val idx = ((animTimeSec * 4.8f).toInt()) % catEatFrames.size
                catEatFrames[idx]
            }
            CatState.PLAYING -> {
                val idx = ((animTimeSec * 5.2f).toInt()) % catPlayFrames.size
                catPlayFrames[idx]
            }
            CatState.RELAXING -> {
                val idx = ((animTimeSec * 2.0f).toInt()) % catRelaxFrames.size
                catRelaxFrames[idx]
            }
            CatState.SLEEPING -> {
                val idx = ((animTimeSec * 1.6f).toInt()) % catSleepFrames.size
                catSleepFrames[idx]
            }
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE -> {
                val idx = ((animTimeSec * 3.5f).toInt()) % catBathFrames.size
                catBathFrames[idx]
            }
            CatState.BATH_DRY -> {
                val idx = ((animTimeSec * 6.0f).toInt()) % catRelaxFrames.size
                catRelaxFrames[idx]
            }
        }
    }

    private fun drawPlayer(canvas: Canvas) {
        motion?.draw(canvas,uToWorldX(playerU),vToWorldY(playerV),roomRect.width()*HOME_PLAYER_HEIGHT,
            !playerLeft,lift,carried && lift < 1f || !carried && lift > 0f)

    }

    private fun nearCat(): Boolean {
        if (catRoom != currentRoom || isEditMode) return false
        if (carried) return true
        return hypot(playerU - catU, playerV - catV) <= PET_INTERACTION_DISTANCE &&
            navigation(currentRoom).canTravel(RoomNavigation.Point(playerU, playerV), RoomNavigation.Point(catU, catV))
    }

    private fun updatePetMenu(beforeRoom: RoomType, beforeU: Float, beforeV: Float) {
        if (!nearCat()) {
            petMenuActive = false
        } else if (carried || (beforeRoom == currentRoom &&
                hypot(playerU - catU, playerV - catV) < hypot(beforeU - catU, beforeV - catV))) {
            petMenuActive = true
        }
    }

    private fun updateCatMessage(dt: Float) {
        messageSeconds -= dt
        val emptyBowls = foodStock.bowls.isEmpty()
        val canAskToPlay = !carried && activeActionState == null && energy >= 20
        if (messageSeconds > 0f && catMessage.applies(hungerLevel, dirtiness, emptyBowls, canAskToPlay)) return
        catMessage = CatRoutine.nextMessage(catMessage, hungerLevel, dirtiness, emptyBowls, canAskToPlay, routineRandom)
        messageSeconds = 5f + routineRandom.nextFloat() * 3f
    }

    private fun drawCatMessage(canvas: Canvas, showPetMenu: Boolean) {
        val unit = roomRect.width()
        val y = catHeadY - unit * (if (showPetMenu) .112f else .024f)
        val text = when {
            currentRoom == RoomType.BATH_ROOM && animTimeSec < bathFinishedUntil -> "✨ Em sạch rồi!"
            currentRoom == RoomType.BATH_ROOM && (bathingCat || dirtiness > 0) -> bathRoutine.step.hint
            else -> catMessage.text
        }
        menuPaint.isFakeBoldText = true
        menuPaint.textSize = unit * .020f
        val halfWidth = menuPaint.measureText(text) / 2f + unit * .012f
        val halfHeight = (menuPaint.descent() - menuPaint.ascent()) / 2f + unit * .006f
        val border = unit * .003f

        menuPaint.color = Color.WHITE
        canvas.drawRoundRect(catHeadX - halfWidth - border, y - halfHeight - border,
            catHeadX + halfWidth + border, y + halfHeight + border, halfHeight, halfHeight, menuPaint)
        menuPaint.color = 0xffe0f7f1.toInt()
        canvas.drawRoundRect(catHeadX - halfWidth, y - halfHeight, catHeadX + halfWidth, y + halfHeight,
            halfHeight, halfHeight, menuPaint)
        menuPaint.color = 0xff14423a.toInt()
        canvas.drawText(text, catHeadX, y - (menuPaint.ascent() + menuPaint.descent()) / 2f, menuPaint)
    }

    private fun drawPetMenu(canvas: Canvas) {
        val unit = roomRect.width()
        val w = unit * .096f; val h = unit * .044f
        menuPaint.isFakeBoldText = true
        for (i in petActions.indices) {
            val cx = catHeadX + (i - 1) * unit * .108f
            val cy = catHeadY - unit * (if (i == 1) .053f else .015f)
            val bounds = actionBounds[i]
            bounds.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            menuPaint.color = Color.WHITE
            canvas.drawRoundRect(bounds, h / 2, h / 2, menuPaint)
            bounds.inset(unit * .003f, unit * .003f)
            menuPaint.color = 0xffdff7f0.toInt()
            canvas.drawRoundRect(bounds, h / 2, h / 2, menuPaint)
            menuPaint.color = 0xff14423a.toInt()
            menuPaint.textSize = unit * .018f
            canvas.drawText(if (carried && i == 0) "Thả mèo" else petActions[i], cx, cy - menuPaint.ascent() / 2 - menuPaint.descent() / 2, menuPaint)
        }
    }

    private fun usePetAction(index: Int) {
        if (index == 2) {
            eventListener?.onCatTapped(dirtiness,health,hungerLevel)
            return
        }
        cancelActiveAction()
        resetCatPlan()
        if (index == 0) {
            if (!carried) { pickupU = catU; pickupV = catV }
            carried = !carried
            catU = playerU; catV = playerV
            if (!carried) {
                val item = getItemsInCurrentRoom().filter { usable(it) }
                    .minByOrNull { hypot(it.u-catU,it.v-catV) }
                if (item != null && hypot(item.u-catU,item.v-catV) <= .12f) {
                    pursue(item)
                }
            }
            setCatStateInternal(CatState.IDLE)
        } else {
            val toy = findActivityItem(CatState.PLAYING)
            if (toy == null) {
                android.widget.Toast.makeText(context,"Hãy đặt đồ chơi trong nhà trước.",android.widget.Toast.LENGTH_SHORT).show()
                setCatStateInternal(CatState.IDLE)
                return
            }
            carried = false
            pursue(toy)
        }
    }

    private fun drawCat(canvas: Canvas) {
        val blend = lift*lift*(3f-2f*lift)
        val u = if (carried && lift < 1f) pickupU+(playerU-pickupU)*blend else catU
        val v = if (carried && lift < 1f) pickupV+(playerV-pickupV)*blend else catV
        val sx = uToWorldX(u) + roomRect.width()*(if (playerLeft) -.016f else .016f)*blend
        val sy = vToWorldY(v) - roomRect.width()*.068f*blend
        val depthFraction = ((catV - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val perspectiveScale = 0.82f + 0.28f * depthFraction
        val baseCatSize = roomRect.width() * HOME_CAT_SIZE * (1f - .44f * blend) * perspectiveScale

        // Dynamic squash-and-stretch + bounce + tilt per state
        var bobY = 0f
        var scaleX = 1f
        var scaleY = 1f
        var tiltDeg = 0f

        when (catState) {
            CatState.MOVING -> {
                // Play the 8 sliced walk frames purely with zero artificial distortion
                bobY = 0f
                scaleX = 1f
                scaleY = 1f
                tiltDeg = 0f
            }
            CatState.PLAYING -> {
                val wave = sin(animTimeSec * 8f)
                val smoothBounce = (1f - cos(animTimeSec * 8f)) * 0.5f
                bobY = smoothBounce * (baseCatSize * 0.038f)
                scaleX = 1f + 0.022f * wave
                scaleY = 1f - 0.022f * wave
                tiltDeg = wave * 2.0f
            }
            CatState.EATING -> {
                val chomp = sin(animTimeSec * 10f)
                scaleX = 1f + 0.018f * chomp
                scaleY = 1f - 0.018f * chomp
            }
            CatState.SLEEPING, CatState.RELAXING -> {
                val breath = sin(animTimeSec * 3.2f)
                scaleX = 1f + 0.022f * breath
                scaleY = 1f - 0.018f * breath
            }
            CatState.BATH_SOAP, CatState.BATH_TUB, CatState.BATH_RINSE -> {
                val sway = sin(animTimeSec * 6f)
                tiltDeg = sway * 2.5f
                scaleX = 1f + 0.02f * sway
                scaleY = 1f - 0.02f * sway
            }
            CatState.BATH_DRY -> {
                // Fast fluffy fur shake when drying
                val shake = sin(animTimeSec * 24f)
                tiltDeg = shake * 4.0f
                scaleX = 1f + 0.03f * abs(shake)
            }
            CatState.IDLE -> {
                val breath = sin(animTimeSec * 2.6f)
                bobY = breath * (baseCatSize * 0.012f)
                scaleY = 1f + 0.012f * breath
            }
        }

        val shadowW = baseCatSize * 0.72f
        val shadowH = baseCatSize * 0.24f
        canvas.drawOval(
            sx - shadowW / 2f,
            sy - shadowH / 2f,
            sx + shadowW / 2f,
            sy + shadowH / 2f,
            shadowPaint
        )

        if (catHighlightTimerSec > 0f) {
            val pulse = 1f + 0.08f * sin(animTimeSec * 10f)
            val rw = shadowW * 0.75f * pulse
            val rh = shadowH * 0.85f * pulse
            canvas.drawOval(sx - rw, sy - rh, sx + rw, sy + rh, catFocusRingPaint)
        }

        val bmp = selectAnimatedCatBitmap()

        val halfW = baseCatSize / 2f
        val footOffset = baseCatSize * 0.10f
        destRect.set(
            sx - halfW,
            sy - baseCatSize + footOffset - bobY,
            sx + halfW,
            sy + footOffset - bobY
        )
        catHeadX = sx
        catHeadY = destRect.top - roomRect.width() * .012f

        canvas.save()
        canvas.rotate(tiltDeg, sx, sy)
        canvas.scale(scaleX, scaleY, sx, sy)

        // 1) Layer 1: Back outfit (Angel Wings / Hero Cape)
        CatFashionRenderer.drawBackOutfit(canvas, destRect, catState, facingLeft, equippedBack)

        // 2) Layer 2: Multi-Frame PNG Cat Sprite with dynamic Fur ColorMatrix filter
        canvas.drawBitmap(bmp, null, destRect, catBitmapPaint)

        // 3) Layer 3: Front & Head outfits (Collar/Bow/Scarf, Glasses, Hat/Crown/Bunny Ears)
        CatFashionRenderer.drawFrontOutfits(
            canvas,
            destRect,
            catState,
            facingLeft,
            equippedNeck,
            equippedGlasses,
            equippedHat
        )

        canvas.restore()
    }

    private fun drawPlacedItem(canvas: Canvas, item: PlacedItem) {
        val sx = uToWorldX(item.u)
        val sy = vToWorldY(item.v)
        val scale = roomRect.width() * item.roomScale()

        if (isEditMode && selectedPlacedItem?.uid == item.uid) {
            val r = 56f * scale
            canvas.drawOval(sx - r, sy - r * 0.55f, sx + r, sy + r * 0.55f, selectionRingPaint)
        }

        ItemRenderer.drawItem(canvas, item.type, sx, sy, scale, item.flipped, foodStock.bowls[item.uid] != null)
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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (isPinching || event.pointerCount > 1) {
            isDraggingItem = false
            isPanningCamera = false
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
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isEditMode && isDraggingItem && selectedPlacedItem != null) {
                    val clamped = clampToPolygon(touchU, touchV, safePoly)
                    selectedPlacedItem?.let { sel ->
                        sel.u = clamped.x
                        sel.v = clamped.y
                        // Auto-align wall-oriented furniture (sofas, tables, desks, TVs) when dragged near Left or Right wall
                        if (sel.type.autoAlignWall) {
                            if (clamped.x < 0.44f) sel.flipped = false
                            else if (clamped.x > 0.56f) sel.flipped = true
                        }
                    }
                    invalidate()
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
                isDraggingItem = false
                isPanningCamera = false

                if (wasDraggingItem) {
                    selectedPlacedItem?.let { movedItem ->
                        eventListener?.onItemMovedInRoom(movedItem)
                    }
                    return true
                }

                if (!isEditMode && !wasPanning) {
                    if (petMenuActive && nearCat()) {
                        val hit = actionBounds.indexOfFirst { it.contains(uToWorldX(touchU),vToWorldY(touchV)) }
                        if (hit >= 0) { usePetAction(hit); return true }
                    }
                    val touch = RoomNavigation.Point(touchU, touchV)
                    if (handleExtraCatTap(touchU, touchV)) {
                        return true
                    }
                    val tappedDoor = doors.firstOrNull { it.from == currentRoom && it.line.contains(touch, .015f) }
                    if (tappedDoor != null) {
                        walkPlayerTo(tappedDoor.point)
                        return true
                    }
                    val item = findPlacedItemAt(touchU,touchV)
                    if (item?.type == GameItemType.FOOD_BOWL && item.uid !in foodStock.bowls) {
                        onBowlTapped?.invoke(item)
                        return true
                    }
                    if (catRoom == currentRoom && !carried && item?.type?.triggerState != null) {
                        cancelActiveAction()
                        resetCatPlan()
                        pursue(item)
                        return true
                    }
                    if (isInsidePolygon(touchU, touchV, visualPoly)) {
                        walkPlayerTo(touch)
                        return true
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (isDraggingItem) {
                    selectedPlacedItem?.let { eventListener?.onItemMovedInRoom(it) }
                }
                isDraggingItem = false
                isPanningCamera = false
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

    // ---- Multi-Cat Companions & Visiting Guest Cat Logic ----

    private fun syncAdoptedCompanionActors() {
        val unlockedRoomList = RoomType.entries.filter {
            it != RoomType.BATH_ROOM && foodStock.isRoomUnlocked(it)
        }.ifEmpty { listOf(RoomType.LIVING_ROOM) }

        for (spec in foodStock.adoptedCompanions) {
            if (spec !in companionActors) {
                val roomPick = if (spec.ordinal == 0) RoomType.LIVING_ROOM else unlockedRoomList[spec.ordinal % unlockedRoomList.size]
                val basePt = clampToPolygon(0.36f + spec.ordinal * 0.14f, 0.56f + (spec.ordinal % 2) * 0.09f, currentSafePolygon(roomPick))
                companionActors[spec] = CompanionActor(
                    spec = spec,
                    room = roomPick,
                    u = basePt.x,
                    v = basePt.y,
                    timerSec = 2f + routineRandom.nextFloat() * 4f
                )
            }
        }
        val stale = companionActors.keys.filter { it !in foodStock.adoptedCompanions }
        stale.forEach { companionActors.remove(it) }
    }

    private fun updateCompanionsAndGuests(dt: Float) {
        syncAdoptedCompanionActors()

        for (comp in companionActors.values) {
            if (comp.petCooldownSec > 0f) comp.petCooldownSec -= dt
            if (comp.bubbleTimerSec > 0f) {
                comp.bubbleTimerSec -= dt
                if (comp.bubbleTimerSec <= 0f) comp.bubbleText = null
            }

            val gx = comp.goalU
            val gy = comp.goalV
            if (gx != null && gy != null) {
                val dx = gx - comp.u
                val dy = gy - comp.v
                val d = hypot(dx, dy)
                if (d <= 0.008f) {
                    comp.goalU = null
                    comp.goalV = null
                    comp.state = when (routineRandom.nextInt(4)) {
                        0 -> CatState.SLEEPING
                        1 -> CatState.PLAYING
                        else -> CatState.IDLE
                    }
                    comp.timerSec = 4f + routineRandom.nextFloat() * 7f
                } else {
                    val step = min(d, 0.062f * dt)
                    val next = clampToPolygon(comp.u + dx / d * step, comp.v + dy / d * step, currentSafePolygon(comp.room))
                    comp.u = next.x
                    comp.v = next.y
                    if (abs(dx) > 0.003f) comp.left = dx < 0f
                    comp.walkDist += dt * 12f
                    comp.state = CatState.MOVING
                }
            } else {
                comp.timerSec -= dt
                if (comp.timerSec <= 0f) {
                    if (routineRandom.nextInt(6) == 0) {
                        val openRooms = RoomType.entries.filter { it != RoomType.BATH_ROOM && foodStock.isRoomUnlocked(it) }
                        if (openRooms.size > 1) {
                            comp.room = openRooms.random(routineRandom)
                        }
                    }
                    val dest = clampToPolygon(
                        0.25f + routineRandom.nextFloat() * 0.50f,
                        0.48f + routineRandom.nextFloat() * 0.28f,
                        currentSafePolygon(comp.room)
                    )
                    comp.goalU = dest.x
                    comp.goalV = dest.y
                }
            }
        }

        // Visiting Guest Cat timer
        val guest = activeGuest
        if (guest != null) {
            guest.stayTimerSec -= dt
            if (guest.stayTimerSec <= 0f) {
                activeGuest = null
                nextGuestCountdownSec = 50f + routineRandom.nextFloat() * 35f
            }
        } else {
            nextGuestCountdownSec -= dt
            if (nextGuestCountdownSec <= 0f && currentRoom != RoomType.BATH_ROOM && allPlacedItems.size >= 4) {
                val spec = GuestCatSpec.entries.random(routineRandom)
                val spawn = clampToPolygon(0.62f, 0.68f, currentSafePolygon(currentRoom))
                activeGuest = GuestActor(spec, currentRoom, spawn.x, spawn.y, left = true)
            }
        }
    }

    private fun handleExtraCatTap(touchU: Float, touchV: Float): Boolean {
        val guest = activeGuest
        if (guest != null && guest.room == currentRoom && hypot(touchU - guest.u, touchV - guest.v) <= 0.072f) {
            if (!guest.gifted) {
                guest.gifted = true
                guest.stayTimerSec = 10f
                foodStock.addXp(18)
                spawnRoomParticle(guest.u, guest.v - 0.11f, "🎁 +${guest.spec.giftGold}🪙", Color.parseColor("#FFD54F"))
                eventListener?.onGoldEarned(guest.spec.giftGold)
                android.widget.Toast.makeText(
                    context,
                    "${guest.spec.title}: “${guest.spec.greeting}” (+${guest.spec.giftGold} 🪙)",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(context, "${guest.spec.title}: “Cảm ơn chủ nhà tốt bụng nhé~”", android.widget.Toast.LENGTH_SHORT).show()
            }
            invalidate()
            return true
        }

        val hitComp = companionActors.values.firstOrNull {
            it.room == currentRoom && hypot(touchU - it.u, touchV - it.v) <= 0.068f
        }
        if (hitComp != null) {
            val catName = foodStock.companionCustomNames[hitComp.spec] ?: hitComp.spec.defaultName
            if (hitComp.petCooldownSec <= 0f) {
                hitComp.petCooldownSec = 20f
                hitComp.bubbleText = "💖 $catName (+10🪙)"
                hitComp.bubbleTimerSec = 3.5f
                if (hitComp.spec.personality == CatPersonality.EXPLORER && routineRandom.nextInt(3) == 0) {
                    foodStock.goods[AnimalProduct.FOREST_MUSHROOM] = (foodStock.goods[AnimalProduct.FOREST_MUSHROOM] ?: 0) + 1
                    hitComp.bubbleText = "🍄 $catName tặng 1 Nấm!"
                }
                foodStock.recordCatCareAction()
                spawnRoomParticle(hitComp.u, hitComp.v - 0.10f, "💖 +10🪙", Color.parseColor("#F48FB1"))
                eventListener?.onGoldEarned(10)
            } else {
                hitComp.bubbleText = "${hitComp.spec.personality.icon} $catName"
                hitComp.bubbleTimerSec = 2.8f
            }
            invalidate()
            return true
        }
        return false
    }

    private fun drawCompanionCat(canvas: Canvas, comp: CompanionActor) {
        val sx = uToWorldX(comp.u)
        val sy = vToWorldY(comp.v)
        val depthFraction = ((comp.v - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val size = roomRect.width() * HOME_CAT_SIZE * 0.90f * (0.82f + 0.28f * depthFraction)

        canvas.drawOval(sx - size * 0.35f, sy - size * 0.12f, sx + size * 0.35f, sy + size * 0.12f, shadowPaint)

        val frame = when (comp.state) {
            CatState.MOVING -> {
                val arr = if (comp.left) catLeftFrames else catRightFrames
                arr[(comp.walkDist.toInt().coerceAtLeast(0)) % arr.size]
            }
            CatState.SLEEPING -> catSleepFrames[((animTimeSec * 1.6f).toInt()) % catSleepFrames.size]
            CatState.PLAYING -> catPlayFrames[((animTimeSec * 5.0f).toInt()) % catPlayFrames.size]
            else -> catSitFrames[if ((animTimeSec + comp.spec.ordinal) % 2.5f > 2.0f) 1 else 0]
        }

        val bob = sin(animTimeSec * 3f + comp.spec.ordinal) * size * 0.012f
        destRect.set(sx - size / 2f, sy - size + size * 0.10f - bob, sx + size / 2f, sy + size * 0.10f - bob)
        extraCatPaint.colorFilter = comp.spec.furColor.colorFilter
        canvas.drawBitmap(frame, null, destRect, extraCatPaint)
        CatFashionRenderer.drawFrontOutfits(canvas, destRect, comp.state, comp.left, null, null, comp.spec.defaultHat)
    }

    private fun drawGuestCat(canvas: Canvas, guest: GuestActor) {
        val sx = uToWorldX(guest.u)
        val sy = vToWorldY(guest.v)
        val depthFraction = ((guest.v - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val size = roomRect.width() * HOME_CAT_SIZE * 0.94f * (0.82f + 0.28f * depthFraction)

        val pulse = 1f + 0.08f * sin(animTimeSec * 7f)
        if (!guest.gifted) {
            canvas.drawOval(
                sx - size * 0.44f * pulse, sy - size * 0.16f * pulse,
                sx + size * 0.44f * pulse, sy + size * 0.16f * pulse,
                catFocusRingPaint
            )
        }
        canvas.drawOval(sx - size * 0.36f, sy - size * 0.12f, sx + size * 0.36f, sy + size * 0.12f, shadowPaint)

        val frame = catSitFrames[if (animTimeSec % 2.2f > 1.8f) 1 else 0]
        val bounce = if (!guest.gifted) abs(sin(animTimeSec * 4.5f)) * size * 0.03f else 0f
        destRect.set(sx - size / 2f, sy - size + size * 0.10f - bounce, sx + size / 2f, sy + size * 0.10f - bounce)
        extraCatPaint.colorFilter = guest.spec.furColor.colorFilter
        canvas.drawBitmap(frame, null, destRect, extraCatPaint)
        CatFashionRenderer.drawFrontOutfits(canvas, destRect, CatState.IDLE, guest.left, guest.spec.neck, null, guest.spec.hat)
    }

    private fun drawExtraCatBubbles(canvas: Canvas) {
        val unit = roomRect.width()
        menuPaint.isFakeBoldText = true
        menuPaint.textSize = unit * 0.0175f

        fun drawPillBubble(cx: Float, cy: Float, label: String, bgFill: Int) {
            val hw = menuPaint.measureText(label) / 2f + unit * 0.011f
            val hh = (menuPaint.descent() - menuPaint.ascent()) / 2f + unit * 0.005f
            val b = unit * 0.0025f
            menuPaint.color = Color.WHITE
            canvas.drawRoundRect(cx - hw - b, cy - hh - b, cx + hw + b, cy + hh + b, hh, hh, menuPaint)
            menuPaint.color = bgFill
            canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, hh, hh, menuPaint)
            menuPaint.color = 0xff14423a.toInt()
            canvas.drawText(label, cx, cy - (menuPaint.ascent() + menuPaint.descent()) / 2f, menuPaint)
        }

        for (comp in companionActors.values) {
            if (comp.room == currentRoom && comp.bubbleText != null) {
                val sx = uToWorldX(comp.u)
                val sy = vToWorldY(comp.v) - unit * 0.115f
                drawPillBubble(sx, sy, comp.bubbleText!!, 0xffe0f7f1.toInt())
            }
        }
        activeGuest?.takeIf { it.room == currentRoom }?.let { guest ->
            val sx = uToWorldX(guest.u)
            val sy = vToWorldY(guest.v) - unit * 0.125f
            val label = if (!guest.gifted) "🎁 Khách ghé! Chạm nhận quà" else "💛 ${guest.spec.title}"
            drawPillBubble(sx, sy, label, if (!guest.gifted) 0xfffff4d4.toInt() else 0xffe0f7f1.toInt())
        }
    }
}
