package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolaroidOpticsTest {

    private fun lens(focal35: Int, key: String = focal35.toString()): LensOption =
        LensOption(
            key = key,
            facing = LensFacing.BACK,
            openCameraId = "0",
            physicalCameraId = null,
            focalLengthMm = 4.3f,
            focalLength35mm = focal35,
            zoomFactor = 1f,
            zoomLabel = "${focal35 / 10f}x",
            sensorOrientation = 90,
            flashAvailable = true,
            isPhysical = false
        )

    @Test
    fun choosesLongestLensAtOrBelowTarget() {
        val chosen = PolaroidOptics.chooseLens(
            listOf(lens(13), lens(24), lens(70)),
            targetMm = 40
        )
        assertNotNull(chosen)
        assertEquals(24, chosen!!.focalLength35mm)
    }

    @Test
    fun choosesNearestWhenAllLensesAreLongerThanTarget() {
        val chosen = PolaroidOptics.chooseLens(
            listOf(lens(70), lens(100)),
            targetMm = 40
        )
        assertNotNull(chosen)
        assertEquals(70, chosen!!.focalLength35mm)
    }

    @Test
    fun zoomMatchesTargetRatio() {
        val zoom = PolaroidOptics.zoomFor(lens(24), targetMm = 40)
        assertEquals(40f / 24f, zoom, 0.0001f)
    }

    @Test
    fun zoomNeverGoesBelowOne() {
        assertEquals(1f, PolaroidOptics.zoomFor(lens(70), targetMm = 35), 0.0001f)
    }

    @Test
    fun effectiveFocalUsesReachableValue() {
        assertEquals(40, PolaroidOptics.effectiveFocal(lens(24), targetMm = 40))
        assertEquals(70, PolaroidOptics.effectiveFocal(lens(70), targetMm = 40))
    }

    @Test
    fun emptyInventorySafelyReturnsNull() {
        assertNull(PolaroidOptics.chooseLens(emptyList(), targetMm = 40))
    }

    @Test
    fun selectedLensSatisfiesTargetWhenPossible() {
        val chosen = PolaroidOptics.chooseLens(
            listOf(lens(13), lens(24), lens(50), lens(70)),
            targetMm = 40
        )
        assertNotNull(chosen)
        assertTrue(chosen!!.focalLength35mm <= 40)
    }
}
