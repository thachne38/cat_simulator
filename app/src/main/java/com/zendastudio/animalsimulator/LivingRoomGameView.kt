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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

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
        fun onActionProgressUpdated(isActive: Boolean, icon: String, progressPercent: Int)
        fun onZoomChanged(zoomScale: Float)
        fun onGoldEarned(amount: Int)
        fun onPlacementSelectionChanged(selectedItem: PlacedItem?, isEditMode: Boolean)
        fun onItemPlacedInRoom(item: PlacedItem)
        fun onItemMovedInRoom(item: PlacedItem)
        fun onItemReturnedToBag(item: PlacedItem)
    }

    var eventListener: GameEventListener? = null

    // Room Bitmaps
    private val livingRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.living_room, 1024) }
    private val bedRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bed_room, 1024) }
    private val bathRoomBitmap: Bitmap by lazy { decodeSampledBitmap(R.drawable.bath_room, 1024) }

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

    // Door portal coordinates
    private val livingRoomDoorPt = PointF(0.145f, 0.545f)
    private val bedRoomDoorPt = PointF(0.825f, 0.585f)
    private val bathRoomExitPt = PointF(0.175f, 0.625f)

    private var doorCooldownSec = 0f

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

    // Joystick 360 input vector
    private var joyDx = 0f
    private var joyDy = 0f
    private var joyStrength = 0f

    // Tap-to-walk target
    private var walkTargetU: Float? = null
    private var walkTargetV: Float? = null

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
    private var lastCompletedItemUid: Long? = null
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
    private val doorPortalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66FFD54F")
        style = Paint.Style.FILL
    }
    private val doorPortalStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFB300")
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
    }
    private val doorIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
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

    private fun currentVisualPolygon(): Array<PointF> = when (currentRoom) {
        RoomType.LIVING_ROOM -> livingVisualPoly
        RoomType.BED_ROOM -> bedVisualPoly
        RoomType.BATH_ROOM -> bathVisualPoly
    }

    private fun currentSafePolygon(): Array<PointF> = when (currentRoom) {
        RoomType.LIVING_ROOM -> livingSafePoly
        RoomType.BED_ROOM -> bedSafePoly
        RoomType.BATH_ROOM -> bathSafePoly
    }

    private fun currentRoomBitmap(): Bitmap = when (currentRoom) {
        RoomType.LIVING_ROOM -> livingRoomBitmap
        RoomType.BED_ROOM -> bedRoomBitmap
        RoomType.BATH_ROOM -> bathRoomBitmap
    }

    fun loadFromSavedState(savedPlayer: SavedPlayerState, savedItems: List<PlacedItem>) {
        currentRoom = savedPlayer.currentRoom
        val clampedCat = clampToPolygon(savedPlayer.catU, savedPlayer.catV, currentSafePolygon())
        catU = clampedCat.x
        catV = clampedCat.y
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
        currentRoom = newRoom
        val poly = currentSafePolygon()
        val clamped = clampToPolygon(spawnU, spawnV, poly)
        catU = clamped.x
        catV = clamped.y
        facingLeft = faceLeft
        walkTargetU = null
        walkTargetV = null
        doorCooldownSec = 1.6f
        isEditMode = false
        selectedPlacedItem = null
        lastCompletedItemUid = null
        cancelActiveAction()
        setCatStateInternal(CatState.IDLE)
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
            walkTargetU = null
            walkTargetV = null
            cancelActiveAction()
            if (dx < -0.08f) facingLeft = true
            else if (dx > 0.08f) facingLeft = false
            if (catState != CatState.MOVING) {
                setCatStateInternal(CatState.MOVING)
            }
        } else if (catState == CatState.MOVING && walkTargetU == null) {
            setCatStateInternal(CatState.IDLE)
            checkNearbyItemInteraction(forceTrigger = true)
        }
    }

    private fun startItemTimedAction(item: PlacedItem, actionState: CatState, durationSeconds: Float = 2.8f) {
        walkTargetU = null
        walkTargetV = null
        activeInteractingItem = item
        activeActionState = actionState
        actionElapsedSec = 0f
        actionDurationSec = durationSeconds
        val clamped = clampToPolygon(item.u, item.v, currentSafePolygon())
        catU = clamped.x
        catV = clamped.y
        setCatStateInternal(actionState)
        eventListener?.onActionProgressUpdated(true, actionState.icon, 0)
        invalidate()
    }

    private fun cancelActiveAction() {
        if (activeActionState != null) {
            activeActionState = null
            activeInteractingItem = null
            actionElapsedSec = 0f
            eventListener?.onActionProgressUpdated(false, "", 0)
        }
    }

    private fun completeActiveAction(completedState: CatState) {
        lastCompletedItemUid = activeInteractingItem?.uid
        activeActionState = null
        activeInteractingItem = null
        actionElapsedSec = 0f
        eventListener?.onActionProgressUpdated(false, completedState.icon, 100)

        when (completedState) {
            CatState.EATING -> {
                hungerLevel = (hungerLevel - 30).coerceAtLeast(0)
                health = (health + 6).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "🍲 +15🪙", Color.parseColor("#FFD54F"))
                eventListener?.onGoldEarned(15)
            }
            CatState.PLAYING -> {
                happiness = (happiness + 22).coerceAtMost(100)
                health = (health + 5).coerceAtMost(100)
                hungerLevel = (hungerLevel + 8).coerceAtMost(100)
                dirtiness = (dirtiness + 6).coerceAtMost(100)
                energy = (energy - 8).coerceAtLeast(10)
                spawnParticle(catU, catV - 0.12f, "🧶 +20🪙", Color.parseColor("#FF8A65"))
                eventListener?.onGoldEarned(20)
            }
            CatState.RELAXING -> {
                happiness = (happiness + 15).coerceAtMost(100)
                energy = (energy + 12).coerceAtMost(100)
                health = (health + 8).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "😺 +12🪙", Color.parseColor("#F48FB1"))
                eventListener?.onGoldEarned(12)
            }
            CatState.SLEEPING -> {
                energy = (energy + 30).coerceAtMost(100)
                health = (health + 12).coerceAtMost(100)
                hungerLevel = (hungerLevel + 5).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "💤 +15🪙", Color.parseColor("#90CAF9"))
                eventListener?.onGoldEarned(15)
            }
            CatState.BATH_TUB -> {
                dirtiness = (dirtiness - 25).coerceAtLeast(0)
                happiness = (happiness + 10).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "🛁 +15🪙", Color.parseColor("#4FC3F7"))
                eventListener?.onGoldEarned(15)
            }
            CatState.BATH_SOAP -> {
                dirtiness = (dirtiness - 35).coerceAtLeast(0)
                spawnParticle(catU, catV - 0.12f, "🧼 +15🪙", Color.parseColor("#F48FB1"))
                eventListener?.onGoldEarned(15)
            }
            CatState.BATH_RINSE -> {
                dirtiness = (dirtiness - 35).coerceAtLeast(0)
                health = (health + 8).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "🚿 +15🪙", Color.parseColor("#29B6F6"))
                eventListener?.onGoldEarned(15)
            }
            CatState.BATH_DRY -> {
                dirtiness = 0
                health = (health + 10).coerceAtMost(100)
                happiness = (happiness + 15).coerceAtMost(100)
                spawnParticle(catU, catV - 0.12f, "✨ +20🪙", Color.parseColor("#FFD54F"))
                eventListener?.onGoldEarned(20)
            }
            else -> {}
        }
        setCatStateInternal(CatState.IDLE)
        notifyStatsChanged()
    }

    fun toggleEditMode(enable: Boolean? = null) {
        isEditMode = enable ?: !isEditMode
        val roomItems = getItemsInCurrentRoom()
        if (!isEditMode) {
            selectedPlacedItem = null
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
        val tU = walkTargetU
        val tV = walkTargetV
        if (tU != null && tV != null) {
            val sx = uToWorldX(tU)
            val sy = vToWorldY(tV)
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

        // 6. Depth-sort 3D furniture and the cat by vertical coordinate (v)
        val standingItems = roomItems.filter { !it.type.isFloorFlat && !shouldHideItemDuringInteraction(it) }
            .sortedBy { it.v }
        var catDrawn = false
        for (item in standingItems) {
            if (!catDrawn && catV <= item.v) {
                drawCat(canvas)
                catDrawn = true
            }
            drawPlacedItem(canvas, item)
        }
        if (!catDrawn) {
            drawCat(canvas)
        }

        // 7. Draw active action visual effects around the cat
        drawActiveActionEffects(canvas)

        // 8. Draw floating particles
        drawParticles(canvas)

        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun drawRoomDoorPortal(canvas: Canvas) {
        val (pt, label) = when (currentRoom) {
            RoomType.LIVING_ROOM -> livingRoomDoorPt to "🚪🛏️"
            RoomType.BED_ROOM -> bedRoomDoorPt to "🚪🏠"
            RoomType.BATH_ROOM -> bathRoomExitPt to "🚪🏠"
        }
        val sx = uToWorldX(pt.x)
        val sy = vToWorldY(pt.y)
        val pulse = 1f + 0.08f * sin(animTimeSec * 5f)
        val rx = roomRect.width() * 0.048f * pulse
        val ry = roomRect.height() * 0.026f * pulse
        canvas.drawOval(sx - rx, sy - ry, sx + rx, sy + ry, doorPortalPaint)
        canvas.drawOval(sx - rx, sy - ry, sx + rx, sy + ry, doorPortalStrokePaint)
        canvas.drawText(label, sx, sy - ry * 1.1f, doorIconPaint)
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
        if (doorCooldownSec > 0f) doorCooldownSec -= dt
        if (catHighlightTimerSec > 0f) catHighlightTimerSec -= dt

        val currentAction = activeActionState
        if (currentAction != null) {
            actionElapsedSec += dt
            val pct = ((actionElapsedSec / actionDurationSec) * 100f).toInt().coerceIn(0, 100)
            eventListener?.onActionProgressUpdated(true, currentAction.icon, pct)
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
            hungerLevel = (hungerLevel + 2).coerceAtMost(100)
            dirtiness = (dirtiness + 1).coerceAtMost(100)
            if (hungerLevel > 80 || dirtiness > 80) {
                health = (health - 1).coerceAtLeast(20)
            }
            notifyStatsChanged()
        }

        val poly = currentSafePolygon()
        val speed = 0.26f
        if (joyStrength > 0.05f) {
            val nextU = catU + joyDx * speed * dt
            val nextV = catV + joyDy * speed * dt
            val clamped = clampToPolygon(nextU, nextV, poly)
            catU = clamped.x
            catV = clamped.y
            // Advance 8-frame walk cycle smoothly at 13..18 FPS so it never stutters
            walkCycleDist = (walkCycleDist + dt * (12.5f + 5.5f * joyStrength)) % 8000f

            lastCompletedItemUid?.let { completedUid ->
                val item = getItemsInCurrentRoom().find { it.uid == completedUid }
                if (item == null || hypot(item.u - catU, item.v - catV) > 0.085f) {
                    lastCompletedItemUid = null
                }
            }

            if (!checkDoorwayTrigger()) {
                checkNearbyItemInteraction(forceTrigger = false)
            }
        } else {
            val targetU = walkTargetU
            val targetV = walkTargetV
            if (targetU != null && targetV != null) {
                val du = targetU - catU
                val dv = targetV - catV
                val dist = hypot(du, dv)
                if (dist < 0.012f) {
                    catU = targetU
                    catV = targetV
                    walkTargetU = null
                    walkTargetV = null
                    setCatStateInternal(CatState.IDLE)
                    if (!checkDoorwayTrigger()) {
                        checkNearbyItemInteraction(forceTrigger = true)
                    }
                } else {
                    if (du < -0.005f) facingLeft = true
                    else if (du > 0.005f) facingLeft = false
                    val step = min(dist, speed * 0.85f * dt)
                    val nextU = catU + (du / dist) * step
                    val nextV = catV + (dv / dist) * step
                    val clamped = clampToPolygon(nextU, nextV, poly)
                    walkCycleDist = (walkCycleDist + dt * 15.5f) % 8000f
                    catU = clamped.x
                    catV = clamped.y
                    setCatStateInternal(CatState.MOVING)
                    checkDoorwayTrigger()
                }
            }
        }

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

    private fun checkDoorwayTrigger(): Boolean {
        if (doorCooldownSec > 0f || isEditMode) return false
        when (currentRoom) {
            RoomType.LIVING_ROOM -> {
                if (hypot(catU - livingRoomDoorPt.x, catV - livingRoomDoorPt.y) < 0.062f) {
                    switchToRoom(RoomType.BED_ROOM, spawnU = 0.73f, spawnV = 0.58f, faceLeft = true)
                    return true
                }
            }
            RoomType.BED_ROOM -> {
                if (hypot(catU - bedRoomDoorPt.x, catV - bedRoomDoorPt.y) < 0.062f) {
                    switchToRoom(RoomType.LIVING_ROOM, spawnU = 0.23f, spawnV = 0.56f, faceLeft = false)
                    return true
                }
            }
            RoomType.BATH_ROOM -> {
                if (hypot(catU - bathRoomExitPt.x, catV - bathRoomExitPt.y) < 0.060f) {
                    switchToRoom(RoomType.LIVING_ROOM, spawnU = 0.50f, spawnV = 0.62f, faceLeft = false)
                    return true
                }
            }
        }
        return false
    }

    private fun checkNearbyItemInteraction(forceTrigger: Boolean) {
        if (activeActionState != null || isEditMode) return
        var closestItem: PlacedItem? = null
        var closestDist = if (forceTrigger) 0.085f else 0.055f
        for (item in getItemsInCurrentRoom()) {
            if (item.type.triggerState != null) {
                if (!forceTrigger && item.uid == lastCompletedItemUid) continue
                val d = hypot(item.u - catU, item.v - catV)
                if (d < closestDist) {
                    closestDist = d
                    closestItem = item
                }
            }
        }
        val hit = closestItem ?: return
        val state = hit.type.triggerState ?: return
        startItemTimedAction(hit, state, 2.8f)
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

    private fun drawCat(canvas: Canvas) {
        val sx = uToWorldX(catU)
        val sy = vToWorldY(catV)

        val depthFraction = ((catV - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val perspectiveScale = 0.82f + 0.28f * depthFraction
        val baseCatSize = roomRect.width() * 0.165f * perspectiveScale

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
        val depthFraction = ((item.v - 0.41f) / (0.85f - 0.41f)).coerceIn(0f, 1f)
        val scale = (0.85f + 0.25f * depthFraction) * (roomRect.width() / 900f)

        if (isEditMode && selectedPlacedItem?.uid == item.uid) {
            val r = 56f * scale
            canvas.drawOval(sx - r, sy - r * 0.55f, sx + r, sy + r * 0.55f, selectionRingPaint)
        }

        ItemRenderer.drawItem(canvas, item.type, sx, sy, scale, item.flipped)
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
                    val tappedItem = findPlacedItemAt(touchU, touchV)
                    if (tappedItem != null && tappedItem.type.triggerState != null) {
                        lastCompletedItemUid = null
                        cancelActiveAction()
                        val clamped = clampToPolygon(tappedItem.u, tappedItem.v, safePoly)
                        walkTargetU = clamped.x
                        walkTargetV = clamped.y
                        return true
                    }

                    val catCenterV = catV - 0.065f
                    if (abs(touchU - catU) < 0.085f && abs(touchV - catCenterV) < 0.095f) {
                        catHighlightTimerSec = 3.5f
                        happiness = (happiness + 5).coerceAtMost(100)
                        spawnParticle(catU, catV - 0.13f, "❤", Color.parseColor("#FF80AB"))
                        eventListener?.onCatTapped(dirtiness, health, hungerLevel)
                        notifyStatsChanged()
                        return true
                    }

                    if (isInsidePolygon(touchU, touchV, visualPoly)) {
                        cancelActiveAction()
                        val clamped = clampToPolygon(touchU, touchV, safePoly)
                        walkTargetU = clamped.x
                        walkTargetV = clamped.y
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
            if (hypot(u - item.u, v - item.v) < 0.075f) {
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
            if (cross < 0f) return false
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
