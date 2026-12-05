package com.zendastudio.animalsimulator

import com.zendastudio.animalsimulator.BathRoutine.Action
import com.zendastudio.animalsimulator.BathRoutine.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BathRoutineTest {
    @Test fun allFourStepsAreRequiredToFinish() {
        val bath = BathRoutine()
        val wet = bath.apply(Action.WATER, 32, inBathroom = true)
        assertEquals(Step.SOAP, bath.step)
        val soap = bath.apply(Action.SOAP, wet.dirtiness, inBathroom = true)
        assertEquals(Step.RINSE, bath.step)
        val rinse = bath.apply(Action.WATER, soap.dirtiness, inBathroom = true)
        assertEquals(1, rinse.dirtiness)
        assertEquals(Step.DRY, bath.step)
        assertFalse(rinse.completed)
        val dry = bath.apply(Action.DRY, rinse.dirtiness, inBathroom = true)
        assertTrue(dry.completed)
        assertEquals(0, dry.dirtiness)
        assertEquals(Step.WET, bath.step)
    }

    @Test fun soapBeforeWaterAndEarlyDryingOnlyCleanPartially() {
        val bath = BathRoutine()
        val soap = bath.apply(Action.SOAP, 22, inBathroom = true)
        assertEquals(6, soap.dirtiness)
        assertFalse(soap.advanced)
        assertEquals(Step.WET, bath.step)
        bath.apply(Action.WATER, soap.dirtiness, inBathroom = true)
        bath.apply(Action.SOAP, 1, inBathroom = true)
        val earlyDry = bath.apply(Action.DRY, 1, inBathroom = true)
        assertEquals(1, earlyDry.dirtiness)
        assertFalse(earlyDry.completed)
        assertEquals(Step.WET, bath.step)
    }

    @Test fun usingBathItemsOutsideBathroomOrInterruptingDoesNotFinishTheBath() {
        val bath = BathRoutine()
        val soFar = listOf(Action.WATER, Action.SOAP, Action.WATER)
        soFar.forEach { bath.apply(it, 10, inBathroom = true) }
        assertEquals(Step.DRY, bath.step)
        assertFalse(bath.apply(Action.DRY, 3, inBathroom = false).completed)
        bath.reset()
        assertFalse(bath.apply(Action.DRY, 3, inBathroom = true).completed)
    }
}
