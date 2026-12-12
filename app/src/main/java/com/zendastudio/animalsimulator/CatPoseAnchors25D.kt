package com.zendastudio.animalsimulator

import kotlin.math.abs
import kotlin.math.sin

/**
 * Every distinct visual sprite pose in the 35-frame per-breed cat sprite pack.
 * Separates GROOM, PET, RELAX, SLEEP, EAT, PLAY, WALK_LEFT, WALK_RIGHT, SIT, and BATH
 * so accessories track each pose's true head/eye/neck/back position and tilt angle!
 */
enum class CatVisualPose {
    SIT,
    WALK_LEFT,
    WALK_RIGHT,
    EAT,
    PLAY,
    SCRATCH,
    WATCH,
    RELAX,
    SLEEP,
    GROOM,
    PET,
    BATH
}

/**
 * Perspective view orientation for an individual accessory slot.
 */
enum class AnchorViewMode {
    FRONT,
    SIDE_LEFT,
    SIDE_RIGHT,
    THREE_QUARTER_LEFT
}

/**
 * 2.5D transform anchor calibrated directly against the 256×256 per-breed sprite sheets:
 * - `(x, y)` normalized in `[0..1]` inside the cat sprite bounds
 * - `angleDeg` clockwise rotation matching the head, neck collar curve, or spine slope
 * - `(scaleX, scaleY)` perspective foreshortening & proportion fit
 * - `viewMode` selects the matching multi-angle drawing geometry
 */
data class SlotAnchor25D(
    val x: Float,
    val y: Float,
    val angleDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val viewMode: AnchorViewMode = AnchorViewMode.FRONT,
    val visible: Boolean = true
)

/**
 * Complete 2.5D attachment rig for a single `CatVisualPose`.
 */
data class CatPoseRig25D(
    val pose: CatVisualPose,
    val headTop: SlotAnchor25D,
    val eyes: SlotAnchor25D,
    val neck: SlotAnchor25D,
    val back: SlotAnchor25D,
    val backDrawsOverTorso: Boolean,
    val hideClothes: Boolean = false
)

/**
 * Smooth 60-FPS secondary motion evaluated per frame for natural living clothes
 * (trailing scarf, pendulum bell, billowing cape, fluttering wings, ear/hat bounce).
 */
data class OutfitPhysics25D(
    val hatTiltExtraDeg: Float = 0f,
    val bunnyEarBounceDeg: Float = 0f,
    val scarfSwayDeg: Float = 0f,
    val bellSwingDeg: Float = 0f,
    val capeFlutter: Float = 0f,
    val wingFlapDeg: Float = 0f
)

/**
 * Pure Kotlin (zero Android framework imports) 2.5D Pose Rig & Secondary Cloth Physics Evaluator.
 * Every anchor coordinate was measured directly on the synchronized 10-breed sprite sheets.
 */
object CatPoseAnchorRegistry {

    fun resolveVisualPose(
        state: CatState,
        facingLeft: Boolean,
        overridePose: CatVisualPose? = null
    ): CatVisualPose {
        if (overridePose != null) return overridePose
        return when (state) {
            CatState.IDLE -> CatVisualPose.SIT
            CatState.MOVING -> if (facingLeft) CatVisualPose.WALK_LEFT else CatVisualPose.WALK_RIGHT
            CatState.EATING -> CatVisualPose.EAT
            CatState.PLAYING -> CatVisualPose.PLAY
            CatState.RELAXING, CatState.BATH_DRY -> CatVisualPose.RELAX
            CatState.SLEEPING -> CatVisualPose.SLEEP
            CatState.BATH_TUB, CatState.BATH_SOAP, CatState.BATH_RINSE -> CatVisualPose.BATH
        }
    }

    fun getRig(pose: CatVisualPose): CatPoseRig25D = when (pose) {
        CatVisualPose.SIT -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.500f, 0.148f, angleDeg = 0f, scaleX = 1.00f, scaleY = 1.00f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.500f, 0.320f, angleDeg = 0f, scaleX = 1.00f, scaleY = 1.00f, viewMode = AnchorViewMode.FRONT),
            neck = SlotAnchor25D(0.500f, 0.482f, angleDeg = 0f, scaleX = 1.00f, scaleY = 1.00f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.500f, 0.545f, angleDeg = 0f, scaleX = 1.00f, scaleY = 1.00f, viewMode = AnchorViewMode.FRONT),
            backDrawsOverTorso = false
        )

        CatVisualPose.WALK_LEFT -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.282f, 0.226f, angleDeg = -7f, scaleX = 0.84f, scaleY = 0.95f, viewMode = AnchorViewMode.SIDE_LEFT),
            eyes = SlotAnchor25D(0.222f, 0.342f, angleDeg = -4f, scaleX = 0.88f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_LEFT),
            neck = SlotAnchor25D(0.338f, 0.465f, angleDeg = -20f, scaleX = 0.84f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_LEFT),
            back = SlotAnchor25D(0.556f, 0.448f, angleDeg = 0f, scaleX = 0.98f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.WALK_RIGHT -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.718f, 0.226f, angleDeg = 7f, scaleX = 0.84f, scaleY = 0.95f, viewMode = AnchorViewMode.SIDE_RIGHT),
            eyes = SlotAnchor25D(0.778f, 0.342f, angleDeg = 4f, scaleX = 0.88f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_RIGHT),
            neck = SlotAnchor25D(0.662f, 0.465f, angleDeg = 20f, scaleX = 0.84f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_RIGHT),
            back = SlotAnchor25D(0.444f, 0.448f, angleDeg = 0f, scaleX = 0.98f, scaleY = 0.94f, viewMode = AnchorViewMode.SIDE_RIGHT),
            backDrawsOverTorso = true
        )

        CatVisualPose.EAT -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.278f, 0.342f, angleDeg = -18f, scaleX = 0.88f, scaleY = 0.92f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            eyes = SlotAnchor25D(0.280f, 0.548f, angleDeg = -11f, scaleX = 0.85f, scaleY = 0.88f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT, visible = false),
            neck = SlotAnchor25D(0.456f, 0.502f, angleDeg = -32f, scaleX = 0.72f, scaleY = 0.88f, viewMode = AnchorViewMode.SIDE_LEFT),
            back = SlotAnchor25D(0.605f, 0.405f, angleDeg = 10f, scaleX = 0.92f, scaleY = 0.90f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.PLAY -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.465f, 0.252f, angleDeg = 13f, scaleX = 0.95f, scaleY = 0.96f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            eyes = SlotAnchor25D(0.392f, 0.466f, angleDeg = 13f, scaleX = 0.94f, scaleY = 0.95f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            neck = SlotAnchor25D(0.462f, 0.604f, angleDeg = -10f, scaleX = 0.88f, scaleY = 0.92f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            back = SlotAnchor25D(0.715f, 0.475f, angleDeg = 14f, scaleX = 0.84f, scaleY = 0.88f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.SCRATCH -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.395f, 0.275f, angleDeg = 28f, scaleX = 0.88f, scaleY = 0.88f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            eyes = SlotAnchor25D(0.388f, 0.450f, angleDeg = 28f, scaleX = 0.86f, scaleY = 0.86f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            neck = SlotAnchor25D(0.495f, 0.560f, angleDeg = 18f, scaleX = 0.82f, scaleY = 0.86f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            back = SlotAnchor25D(0.680f, 0.535f, angleDeg = 32f, scaleX = 0.80f, scaleY = 0.84f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.WATCH -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.490f, 0.150f, angleDeg = -4f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.488f, 0.320f, angleDeg = -4f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            neck = SlotAnchor25D(0.496f, 0.482f, angleDeg = -2f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.502f, 0.545f, angleDeg = 0f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            backDrawsOverTorso = false
        )

        CatVisualPose.RELAX -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.375f, 0.264f, angleDeg = 0f, scaleX = 0.96f, scaleY = 0.95f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.368f, 0.456f, angleDeg = 0f, scaleX = 0.95f, scaleY = 0.94f, viewMode = AnchorViewMode.FRONT),
            neck = SlotAnchor25D(0.368f, 0.606f, angleDeg = 0f, scaleX = 0.94f, scaleY = 0.90f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.675f, 0.475f, angleDeg = 14f, scaleX = 0.85f, scaleY = 0.88f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.SLEEP -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.315f, 0.286f, angleDeg = -19f, scaleX = 0.92f, scaleY = 0.92f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            eyes = SlotAnchor25D(0.365f, 0.478f, angleDeg = -19f, scaleX = 0.90f, scaleY = 0.90f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT, visible = false),
            neck = SlotAnchor25D(0.415f, 0.588f, angleDeg = -18f, scaleX = 0.78f, scaleY = 0.86f, viewMode = AnchorViewMode.THREE_QUARTER_LEFT),
            back = SlotAnchor25D(0.660f, 0.435f, angleDeg = 28f, scaleX = 0.88f, scaleY = 0.88f, viewMode = AnchorViewMode.SIDE_LEFT),
            backDrawsOverTorso = true
        )

        CatVisualPose.GROOM -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.468f, 0.158f, angleDeg = 6f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.448f, 0.358f, angleDeg = 6f, scaleX = 0.96f, scaleY = 0.96f, viewMode = AnchorViewMode.FRONT),
            neck = SlotAnchor25D(0.500f, 0.520f, angleDeg = 4f, scaleX = 0.88f, scaleY = 0.92f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.505f, 0.565f, angleDeg = 0f, scaleX = 0.98f, scaleY = 0.98f, viewMode = AnchorViewMode.FRONT),
            backDrawsOverTorso = false
        )

        CatVisualPose.PET -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.458f, 0.165f, angleDeg = 12f, scaleX = 0.96f, scaleY = 0.96f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.432f, 0.358f, angleDeg = 12f, scaleX = 0.94f, scaleY = 0.94f, viewMode = AnchorViewMode.FRONT, visible = false),
            neck = SlotAnchor25D(0.450f, 0.505f, angleDeg = 7f, scaleX = 0.90f, scaleY = 0.92f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.470f, 0.575f, angleDeg = 0f, scaleX = 0.96f, scaleY = 0.96f, viewMode = AnchorViewMode.FRONT),
            backDrawsOverTorso = false
        )

        CatVisualPose.BATH -> CatPoseRig25D(
            pose = pose,
            headTop = SlotAnchor25D(0.500f, 0.148f, viewMode = AnchorViewMode.FRONT),
            eyes = SlotAnchor25D(0.500f, 0.320f, viewMode = AnchorViewMode.FRONT, visible = false),
            neck = SlotAnchor25D(0.500f, 0.482f, viewMode = AnchorViewMode.FRONT),
            back = SlotAnchor25D(0.500f, 0.545f, viewMode = AnchorViewMode.FRONT),
            backDrawsOverTorso = false,
            hideClothes = true
        )
    }

    fun evaluatePhysics(
        pose: CatVisualPose,
        timeSec: Float,
        walkPhase: Float = 0f,
        happy: Boolean = false
    ): OutfitPhysics25D = when (pose) {
        CatVisualPose.WALK_LEFT -> {
            val stride = sin(walkPhase * 1.57f)
            OutfitPhysics25D(
                hatTiltExtraDeg = stride * 2.2f,
                bunnyEarBounceDeg = abs(stride) * 7.5f,
                scarfSwayDeg = -20f - abs(stride) * 11f, // streams naturally RIGHT (backward) when walking left!
                bellSwingDeg = -8f + stride * 12f,
                capeFlutter = 0.65f + 0.35f * sin(walkPhase * 3.14f),
                wingFlapDeg = sin(walkPhase * 3.14f) * 14f
            )
        }
        CatVisualPose.WALK_RIGHT -> {
            val stride = sin(walkPhase * 1.57f)
            OutfitPhysics25D(
                hatTiltExtraDeg = -stride * 2.2f,
                bunnyEarBounceDeg = abs(stride) * 7.5f,
                scarfSwayDeg = 20f + abs(stride) * 11f, // streams naturally LEFT (backward) when walking right!
                bellSwingDeg = 8f - stride * 12f,
                capeFlutter = 0.65f + 0.35f * sin(walkPhase * 3.14f),
                wingFlapDeg = sin(walkPhase * 3.14f) * 14f
            )
        }
        CatVisualPose.PLAY, CatVisualPose.SCRATCH -> {
            val hop = sin(timeSec * 6.4f)
            OutfitPhysics25D(
                hatTiltExtraDeg = hop * 3.5f,
                bunnyEarBounceDeg = abs(hop) * 10f,
                scarfSwayDeg = -14f + hop * 9f,
                bellSwingDeg = hop * 14f,
                capeFlutter = 0.72f + 0.28f * sin(timeSec * 8f),
                wingFlapDeg = sin(timeSec * 8f) * 17f
            )
        }
        CatVisualPose.WATCH -> {
            val tap = sin(timeSec * 4.5f)
            OutfitPhysics25D(
                hatTiltExtraDeg = tap * 1.4f,
                bunnyEarBounceDeg = abs(tap) * 4.5f,
                scarfSwayDeg = tap * 4f,
                bellSwingDeg = tap * 5f,
                capeFlutter = 0.18f + 0.08f * tap,
                wingFlapDeg = sin(timeSec * 4f) * 7f
            )
        }
        CatVisualPose.EAT -> {
            val munch = sin(timeSec * 9.5f)
            OutfitPhysics25D(
                hatTiltExtraDeg = munch * 1.6f,
                bunnyEarBounceDeg = abs(munch) * 3.5f,
                scarfSwayDeg = -4f + munch * 2.5f,
                bellSwingDeg = munch * 4f,
                capeFlutter = 0.14f + 0.08f * munch,
                wingFlapDeg = sin(timeSec * 3.5f) * 4f
            )
        }
        CatVisualPose.SLEEP -> OutfitPhysics25D(
            hatTiltExtraDeg = 0f,
            bunnyEarBounceDeg = 0f,
            scarfSwayDeg = 0f,
            bellSwingDeg = 0f,
            capeFlutter = 0.02f,
            wingFlapDeg = sin(timeSec * 1.65f) * 2.5f
        )
        CatVisualPose.RELAX -> OutfitPhysics25D(
            hatTiltExtraDeg = sin(timeSec * 1.5f) * 0.8f,
            bunnyEarBounceDeg = sin(timeSec * 2.4f) * 2f,
            scarfSwayDeg = sin(timeSec * 1.8f) * 2.5f,
            bellSwingDeg = sin(timeSec * 1.8f) * 2f,
            capeFlutter = 0.06f,
            wingFlapDeg = sin(timeSec * 2.2f) * 3.5f
        )
        CatVisualPose.PET -> {
            val purr = sin(timeSec * 6.0f)
            OutfitPhysics25D(
                hatTiltExtraDeg = purr * 2.4f,
                bunnyEarBounceDeg = abs(purr) * 6f,
                scarfSwayDeg = purr * 5f,
                bellSwingDeg = purr * 6f,
                capeFlutter = 0.22f + 0.12f * purr,
                wingFlapDeg = purr * 11f
            )
        }
        CatVisualPose.GROOM -> {
            val lick = sin(timeSec * 5.2f)
            OutfitPhysics25D(
                hatTiltExtraDeg = lick * 1.8f,
                bunnyEarBounceDeg = abs(lick) * 4f,
                scarfSwayDeg = lick * 3f,
                bellSwingDeg = lick * 3.5f,
                capeFlutter = 0.10f,
                wingFlapDeg = sin(timeSec * 3.2f) * 4.5f
            )
        }
        CatVisualPose.SIT, CatVisualPose.BATH -> {
            val breeze = sin(timeSec * 2.4f)
            val joyBoost = if (happy) abs(sin(timeSec * 7.5f)) * 5f else 0f
            OutfitPhysics25D(
                hatTiltExtraDeg = breeze * 1.0f,
                bunnyEarBounceDeg = breeze * 3.0f + joyBoost,
                scarfSwayDeg = breeze * 4.0f,
                bellSwingDeg = breeze * 3.2f + joyBoost * 0.6f,
                capeFlutter = 0.16f + 0.08f * breeze,
                wingFlapDeg = sin(timeSec * 3.6f) * 5.5f + joyBoost
            )
        }
    }
}
