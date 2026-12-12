package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeFormatMathTest {

    @Test
    fun legacyDefaultsAreNotEnhanced() {
        assertFalse(LargeFormatMath.requiresEnhanced(FilterSettings()))
    }

    @Test
    fun plateSampleIsEnhanced() {
        val plate = FilterCatalog.preset(CaptureMode.LARGE_FORMAT, "wetplate")
        assertTrue(LargeFormatMath.requiresEnhanced(plate.settings))
    }

    @Test
    fun marginCoversDistortionAndFieldBlur() {
        val settings = FilterSettings(distortion = 0.012f, fieldSoftness = 0.30f)
        assertEquals(43, LargeFormatMath.requiredMarginPx(4000, 3000, settings))
    }

    @Test
    fun seedValuesAreNormalisedAndVary() {
        val x1 = LargeFormatMath.seedX(12345)
        val y1 = LargeFormatMath.seedY(12345)
        val x2 = LargeFormatMath.seedX(54321)
        assertTrue(x1 in 0f..1f)
        assertTrue(y1 in 0f..1f)
        assertTrue(x1 != x2)
        assertTrue(LargeFormatMath.nextSeed(1) != 0)
    }
}
