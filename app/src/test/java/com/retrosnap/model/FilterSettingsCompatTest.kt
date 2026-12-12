package com.retrosnap.model

import org.junit.Assert.assertFalse
import org.junit.Test

class FilterSettingsCompatTest {

    @Test
    fun legacyPresetsKeepBaseShaderPath() {
        val legacy = FilterCatalog.digicamPresets +
            FilterCatalog.instantPresets +
            FilterCatalog.polaroidPresets
        legacy.forEach { preset ->
            assertFalse(
                "${preset.id} must not activate plate shader",
                LargeFormatMath.requiresEnhanced(preset.settings)
            )
        }
    }
}
