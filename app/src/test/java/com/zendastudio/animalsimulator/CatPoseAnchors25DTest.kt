package com.zendastudio.animalsimulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CatPoseAnchors25DTest {

    @Test
    fun allTwelveVisualPosesHaveValidBounded25DAnchors() {
        assertEquals(12, CatVisualPose.entries.size)
        for (pose in CatVisualPose.entries) {
            val rig = CatPoseAnchorRegistry.getRig(pose)
            assertEquals(pose, rig.pose)
            val slots = listOf(rig.headTop, rig.eyes, rig.neck, rig.back)
            for (slot in slots) {
                assertTrue("x out of bounds for $pose: ${slot.x}", slot.x in 0.08f..0.92f)
                assertTrue("y out of bounds for $pose: ${slot.y}", slot.y in 0.08f..0.92f)
                assertTrue("angle out of range for $pose: ${slot.angleDeg}", slot.angleDeg in -45f..45f)
                assertTrue("scaleX out of range for $pose: ${slot.scaleX}", slot.scaleX in 0.5f..1.25f)
                assertTrue("scaleY out of range for $pose: ${slot.scaleY}", slot.scaleY in 0.5f..1.25f)
            }
        }
    }

    @Test
    fun walkLeftAndWalkRightAreExactHorizontalMirrors() {
        val left = CatPoseAnchorRegistry.getRig(CatVisualPose.WALK_LEFT)
        val right = CatPoseAnchorRegistry.getRig(CatVisualPose.WALK_RIGHT)

        assertEquals(1f, left.headTop.x + right.headTop.x, 0.001f)
        assertEquals(left.headTop.y, right.headTop.y, 0.001f)
        assertEquals(-left.headTop.angleDeg, right.headTop.angleDeg, 0.001f)

        assertEquals(1f, left.eyes.x + right.eyes.x, 0.001f)
        assertEquals(left.eyes.y, right.eyes.y, 0.001f)
        assertEquals(-left.eyes.angleDeg, right.eyes.angleDeg, 0.001f)

        assertEquals(1f, left.neck.x + right.neck.x, 0.001f)
        assertEquals(left.neck.y, right.neck.y, 0.001f)
        assertEquals(-left.neck.angleDeg, right.neck.angleDeg, 0.001f)

        assertEquals(1f, left.back.x + right.back.x, 0.001f)
        assertEquals(left.back.y, right.back.y, 0.001f)
        assertTrue(left.backDrawsOverTorso)
        assertTrue(right.backDrawsOverTorso)
    }

    @Test
    fun contextVisibilityHidesGlassesDuringSleepPetAndClothesDuringBath() {
        assertFalse(CatPoseAnchorRegistry.getRig(CatVisualPose.SLEEP).eyes.visible)
        assertFalse(CatPoseAnchorRegistry.getRig(CatVisualPose.PET).eyes.visible)
        assertFalse(CatPoseAnchorRegistry.getRig(CatVisualPose.EAT).eyes.visible)
        assertTrue(CatPoseAnchorRegistry.getRig(CatVisualPose.SIT).eyes.visible)
        assertTrue(CatPoseAnchorRegistry.getRig(CatVisualPose.WALK_LEFT).eyes.visible)

        assertTrue(CatPoseAnchorRegistry.getRig(CatVisualPose.BATH).hideClothes)
        assertFalse(CatPoseAnchorRegistry.getRig(CatVisualPose.SIT).hideClothes)
    }

    @Test
    fun groomAndPetHaveDistinctAnchorsFromRelax() {
        val relax = CatPoseAnchorRegistry.getRig(CatVisualPose.RELAX)
        val groom = CatPoseAnchorRegistry.getRig(CatVisualPose.GROOM)
        val pet = CatPoseAnchorRegistry.getRig(CatVisualPose.PET)

        assertTrue("GROOM crown higher than RELAX", groom.headTop.y < relax.headTop.y - 0.08f)
        assertTrue("PET crown higher than RELAX", pet.headTop.y < relax.headTop.y - 0.08f)
        assertTrue("PET head tilts blissfully right", pet.headTop.angleDeg > 8f)
        assertTrue("SLEEP head tilts left onto paws", CatPoseAnchorRegistry.getRig(CatVisualPose.SLEEP).headTop.angleDeg < -12f)
    }

    @Test
    fun secondaryClothPhysicsStreamsBackwardOnWalkAndRestsOnSleep() {
        val walkL = CatPoseAnchorRegistry.evaluatePhysics(CatVisualPose.WALK_LEFT, timeSec = 0.5f, walkPhase = 1.0f)
        val walkR = CatPoseAnchorRegistry.evaluatePhysics(CatVisualPose.WALK_RIGHT, timeSec = 0.5f, walkPhase = 1.0f)
        val sleep = CatPoseAnchorRegistry.evaluatePhysics(CatVisualPose.SLEEP, timeSec = 0.5f)

        assertTrue("Walking left streams scarf right (negative CCW rotation)", walkL.scarfSwayDeg < -15f)
        assertTrue("Walking right streams scarf left (positive CW rotation)", walkR.scarfSwayDeg > 15f)
        assertEquals(-walkL.scarfSwayDeg, walkR.scarfSwayDeg, 0.001f)
        assertTrue("Walking billows cape", walkL.capeFlutter > 0.3f)
        assertTrue("Sleeping rests scarf still", abs(sleep.scarfSwayDeg) < 0.01f)
        assertTrue("Sleeping rests cape calm", sleep.capeFlutter < 0.1f)
    }

    @Test
    fun resolveVisualPoseMapsStatesAndOverridesCleanly() {
        assertEquals(CatVisualPose.SIT, CatPoseAnchorRegistry.resolveVisualPose(CatState.IDLE, true))
        assertEquals(CatVisualPose.WALK_LEFT, CatPoseAnchorRegistry.resolveVisualPose(CatState.MOVING, true))
        assertEquals(CatVisualPose.WALK_RIGHT, CatPoseAnchorRegistry.resolveVisualPose(CatState.MOVING, false))
        assertEquals(CatVisualPose.EAT, CatPoseAnchorRegistry.resolveVisualPose(CatState.EATING, true))
        assertEquals(CatVisualPose.PLAY, CatPoseAnchorRegistry.resolveVisualPose(CatState.PLAYING, true))
        assertEquals(CatVisualPose.RELAX, CatPoseAnchorRegistry.resolveVisualPose(CatState.RELAXING, true))
        assertEquals(CatVisualPose.SLEEP, CatPoseAnchorRegistry.resolveVisualPose(CatState.SLEEPING, true))
        assertEquals(CatVisualPose.BATH, CatPoseAnchorRegistry.resolveVisualPose(CatState.BATH_SOAP, true))
        assertEquals(CatVisualPose.GROOM, CatPoseAnchorRegistry.resolveVisualPose(CatState.RELAXING, true, CatVisualPose.GROOM))
        assertEquals(CatVisualPose.PET, CatPoseAnchorRegistry.resolveVisualPose(CatState.RELAXING, true, CatVisualPose.PET))
    }
}
