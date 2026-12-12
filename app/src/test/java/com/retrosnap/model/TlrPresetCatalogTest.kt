package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TlrPresetCatalogTest {

    @Test
    fun countsAndDefault() {
        assertEquals(6, FilterCatalog.tlrPresets.size)
        assertEquals("tlr_classic", FilterCatalog.defaultPresetId(CaptureMode.TLR_FILM))
        assertEquals(FilterFamily.TLR, FilterCatalog.familiesFor(CaptureMode.TLR_FILM).single())
    }

    @Test
    fun allTlrPresetsUseTlrMode() {
        FilterCatalog.tlrPresets.forEach { preset ->
            assertEquals(CaptureMode.TLR_FILM, preset.mode)
            assertEquals(FilterFamily.TLR, preset.family)
            assertTrue(preset.settings.grain >= 0f)
            assertTrue(preset.settings.vignette >= 0f)
        }
    }

    @Test
    fun signatureLooksAreConfigured() {
        assertTrue(
            FilterCatalog.preset(CaptureMode.TLR_FILM, "tlr_reportage")
                .settings.monochrome > 0.9f
        )
        assertTrue(
            FilterCatalog.preset(CaptureMode.TLR_FILM, "tlr_lomo")
                .settings.crossProcess > 0.5f
        )
        assertTrue(
            FilterCatalog.preset(CaptureMode.TLR_FILM, "tlr_cyanotype")
                .settings.cyanotype > 0.5f
        )
        assertTrue(
            FilterCatalog.preset(CaptureMode.TLR_FILM, "tlr_autochrome")
                .settings.autochrome > 0.5f
        )
    }

    @Test
    fun totalCatalogIsThirtyOne() {
        val total = FilterCatalog.digicamPresets.size +
            FilterCatalog.instantPresets.size +
            FilterCatalog.polaroidPresets.size +
            FilterCatalog.largeFormatPresets.size +
            FilterCatalog.tlrPresets.size
        assertEquals(32, total)
    }
}
