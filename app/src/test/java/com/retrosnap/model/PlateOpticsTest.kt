package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateOpticsTest {

    private fun lens(focal35: Int): LensOption = LensOption(
        key = focal35.toString(),
        facing = LensFacing.BACK,
        openCameraId = "0",
        physicalCameraId = null,
        focalLengthMm = 4.3f,
        focalLength35mm = focal35,
        zoomFactor = 1f,
        zoomLabel = "1x",
        sensorOrientation = 90,
        flashAvailable = true,
        isPhysical = false
    )

    @Test
    fun prefersTeleForEighty() {
        val chosen = PlateOptics.chooseLens(listOf(lens(13), lens(24), lens(70)), 80)
        assertNotNull(chosen)
        assertEquals(70, chosen!!.focalLength35mm)
        assertEquals(80, PlateOptics.effectiveFocal(chosen, 80))
    }

    @Test
    fun capsWideOnlyOneHundredFifty() {
        val wide = lens(24)
        assertEquals(4f, PlateOptics.zoomFor(wide, 150), 0.0001f)
        assertEquals(96, PlateOptics.effectiveFocal(wide, 150))
        assertFalse(PlateOptics.isReachable(wide, 150))
    }

    @Test
    fun eightyReachableOnWide() {
        val wide = lens(24)
        assertEquals(80, PlateOptics.effectiveFocal(wide, 80))
        assertTrue(PlateOptics.isReachable(wide, 80))
    }

    @Test
    fun hundredFiftyReachableOnTele() {
        val tele = lens(70)
        assertEquals(150, PlateOptics.effectiveFocal(tele, 150))
        assertTrue(PlateOptics.isReachable(tele, 150))
    }

    @Test
    fun emptyInventoryIsNull() {
        assertNull(PlateOptics.chooseLens(emptyList(), 80))
    }

    @Test
    fun invalidTargetRejected() {
        assertFalse(PlateOptics.isValidTarget(100))
        assertTrue(PlateOptics.isValidTarget(135))
    }

    @Test
    fun frontThirtyFiveIsReachableOnWide() {
        val wide = lens(24)
        assertEquals(35, PlateOptics.effectiveFocal(wide, 35))
        assertTrue(PlateOptics.isReachable(wide, 35))
    }

    @Test
    fun plateTargetsAreFiftyFiveEightyFiveAndOneThirtyFive() {
        assertTrue(PlateOptics.isValidTarget(55))
        assertTrue(PlateOptics.isValidTarget(85))
        assertTrue(PlateOptics.isValidTarget(135))
        assertFalse(PlateOptics.isValidTarget(35))
        assertFalse(PlateOptics.isValidTarget(80))
    }
}
