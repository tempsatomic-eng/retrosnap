package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatePresetCatalogTest {

    @Test
    fun catalogCountsAreStable() {
        assertEquals(11, FilterCatalog.digicamPresets.size)
        assertEquals(5, FilterCatalog.instantPresets.size)
        assertEquals(5, FilterCatalog.polaroidPresets.size)
        assertEquals(5, FilterCatalog.largeFormatPresets.size)
    }

    @Test
    fun platePresetsAreMonochromeAndPlateFamily() {
        FilterCatalog.largeFormatPresets.forEach { preset ->
            assertEquals(CaptureMode.LARGE_FORMAT, preset.mode)
            assertEquals(FilterFamily.PLATE, preset.family)
            assertEquals(0f, preset.settings.saturation, 0.0001f)
            assertEquals(1f, preset.settings.monochrome, 0.0001f)
            assertTrue(preset.settings.sepia in 0f..1f)
            assertTrue(preset.settings.grain in 0f..1f)
            assertTrue(preset.settings.distortion >= 0f)
            assertTrue(preset.settings.fieldSoftness >= 0f)
        }
    }

    @Test
    fun wornPlateIsModerateAndHasFoldsAndScuffs() {
        val worn = FilterCatalog.preset(CaptureMode.LARGE_FORMAT, "plate_worn")
        assertTrue(worn.settings.plateCreases in 0.20f..0.35f)
        assertTrue(worn.settings.plateScuffs in 0.20f..0.35f)
        assertTrue(worn.settings.plateScratches <= 0.05f)
        assertTrue(worn.settings.plateDust <= 0.05f)
        assertTrue(worn.settings.vignette <= 0.30f)
    }

    @Test
    fun plateDefaultsAndPresetLookup() {
        assertEquals("wetplate", FilterCatalog.defaultPresetId(CaptureMode.LARGE_FORMAT))
        assertEquals(
            "ambrotype",
            FilterCatalog.preset(CaptureMode.LARGE_FORMAT, "ambrotype").id
        )
        assertEquals(
            FilterFamily.PLATE,
            FilterCatalog.familyFor(CaptureMode.LARGE_FORMAT, "daguerreotype")
        )
    }

    @Test
    fun oldDefaultsDidNotMove() {
        assertEquals("portra400", FilterCatalog.defaultPresetId(CaptureMode.DIGICAM))
        assertEquals(5, FilterCatalog.instantPresets.size)
        assertEquals(5, FilterCatalog.polaroidPresets.size)
    }
}
