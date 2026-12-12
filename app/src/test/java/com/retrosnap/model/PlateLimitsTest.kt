package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateLimitsTest {

    @Test
    fun heapBudget() {
        assertEquals(8_388_608, PlateLimits.maxPixelsForHeap(256L * 1024 * 1024))
        assertEquals(16_777_216, PlateLimits.maxPixelsForHeap(512L * 1024 * 1024))
        assertEquals(24_000_000, PlateLimits.maxPixelsForHeap(1024L * 1024 * 1024))
        assertEquals(4_194_304, PlateLimits.maxPixelsForHeap(128L * 1024 * 1024))
    }

    @Test
    fun sampleSizesArePowersOfTwoAndUnderBudget() {
        assertEquals(2, PlateLimits.sampleSizeFor(8000, 6000, 16_000_000))
        assertEquals(4, PlateLimits.sampleSizeFor(12000, 9000, 16_000_000))
        assertEquals(1, PlateLimits.sampleSizeFor(4000, 3000, 16_000_000))
        for (sample in listOf(1, 2, 4, 8)) {
            assertTrue(sample and (sample - 1) == 0)
        }
    }
}
