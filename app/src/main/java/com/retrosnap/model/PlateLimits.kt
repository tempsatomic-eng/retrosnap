package com.retrosnap.model

/**
 * Conservative memory limits for the heavy large-format path. Legacy modes
 * keep their current full-resolution behaviour.
 */
object PlateLimits {
    const val MIN_PIXELS = 4_000_000
    const val MAX_PIXELS = 24_000_000
    const val CPU_MAX_PIXELS = 8_000_000

    fun maxPixelsForHeap(maxHeapBytes: Long): Int {
        val budget = (maxHeapBytes / 32L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return budget.coerceIn(MIN_PIXELS, MAX_PIXELS)
    }

    fun sampleSizeFor(width: Int, height: Int, maxPixels: Int): Int {
        if (width <= 0 || height <= 0 || maxPixels <= 0) return 1
        var sample = 1
        while ((width / sample).toLong() * (height / sample) > maxPixels &&
            sample < 64
        ) {
            sample *= 2
        }
        return sample
    }
}
