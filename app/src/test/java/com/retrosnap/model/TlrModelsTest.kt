package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TlrModelsTest {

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
    fun frameAspectsArePortrait() {
        assertEquals(1f, TlrFormat.SQUARE.imageAspect, 0.0001f)
        assertEquals(0.75f, TlrFormat.FOUR_THREE.imageAspect, 0.0001f)
        assertEquals(2f / 3f, TlrFormat.THREE_TWO.imageAspect, 0.0001f)
    }

    @Test
    fun targetThirtyFiveUsesNormalLens() {
        val chosen = TlrOptics.chooseLens(listOf(lens(13), lens(24), lens(70)))
        assertNotNull(chosen)
        assertEquals(24, chosen!!.focalLength35mm)
        assertEquals(35, TlrOptics.effectiveFocal(chosen))
        assertTrue(TlrOptics.isReachable(chosen))
    }

    @Test
    fun frontTargetThirtyFiveUsesNormalWide() {
        val frontWide = lens(24)
        assertEquals(35, TlrOptics.effectiveFocal(frontWide, 35))
        assertTrue(TlrOptics.isReachable(frontWide, 35))
    }

    @Test
    fun wideOnlyStillReachesTarget() {
        val wide = lens(24)
        assertEquals(35f / 24f, TlrOptics.zoomFor(wide), 0.0001f)
        assertEquals(35, TlrOptics.effectiveFocal(wide))
        assertTrue(TlrOptics.isReachable(wide))
    }

    @Test
    fun capPreventsUnreachableLongTarget() {
        val wide = lens(24)
        assertFalse(TlrOptics.isReachable(wide, 150))
        assertEquals(96, TlrOptics.effectiveFocal(wide, 150))
    }

    @Test
    fun emptyInventoryIsNull() {
        assertNull(TlrOptics.chooseLens(emptyList()))
    }

    @Test
    fun cropForSquareAndStreet() {
        assertEquals(CropWindow(500, 0, 3000, 3000), PlateGeometry.cropWindow(4000, 3000, 1f))
        assertEquals(CropWindow(1000, 0, 2000, 3000), PlateGeometry.cropWindow(4000, 3000, 2f / 3f))
    }
}
