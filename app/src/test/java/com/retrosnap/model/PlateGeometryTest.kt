package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateGeometryTest {

    @Test
    fun landscapeToPortraitCropsSides() {
        assertEquals(CropWindow(875, 0, 2250, 3000), PlateGeometry.cropWindow(4000, 3000, 0.75f))
        assertEquals(CropWindow(800, 0, 2400, 3000), PlateGeometry.cropWindow(4000, 3000, 0.80f))
    }

    @Test
    fun portraitToWiderPlateCropsTopAndBottom() {
        assertEquals(CropWindow(0, 125, 3000, 3750), PlateGeometry.cropWindow(3000, 4000, 0.80f))
        assertEquals(CropWindow(0, 0, 3000, 4000), PlateGeometry.cropWindow(3000, 4000, 0.75f))
    }

    @Test
    fun squareToFourFiveCropsSides() {
        assertEquals(CropWindow(300, 0, 2400, 3000), PlateGeometry.cropWindow(3000, 3000, 0.80f))
    }

    @Test
    fun cropStaysInsideSourceAndCentres() {
        val window = PlateGeometry.cropWindow(1999, 1333, 0.8f)
        assertTrue(window.left >= 0)
        assertTrue(window.top >= 0)
        assertTrue(window.left + window.width <= 1999)
        assertTrue(window.top + window.height <= 1333)
        assertEquals((1999 - window.width) / 2, window.left)
        assertEquals((1333 - window.height) / 2, window.top)
    }

    @Test
    fun exactAspectReturnsWholeFrame() {
        assertEquals(CropWindow(0, 0, 3000, 4000), PlateGeometry.cropWindow(3000, 4000, 0.75f))
    }

    @Test
    fun cropIsIdempotentWithinOnePixel() {
        val first = PlateGeometry.cropWindow(4032, 3024, 0.8f)
        val second = PlateGeometry.cropWindow(first.width, first.height, 0.8f)
        assertEquals(first.width, second.width)
        assertEquals(first.height, second.height)
    }
}
