package com.retrosnap.model

import kotlin.math.abs

/**
 * Pure math for choosing an available optical module and reaching the
 * Polaroid-like 35/40/50 mm equivalent focal length with a centered digital
 * crop. Kept free of Android APIs so it can be unit-tested on the JVM.
 */
object PolaroidOptics {

    /**
     * Prefer the longest module that is still at or below [targetMm]; cropping
     * the main/wide camera is usually cleaner than cropping a tele. If every
     * module is longer, use the nearest one.
     */
    fun chooseLens(
        lenses: List<LensOption>,
        targetMm: Int
    ): LensOption? {
        if (lenses.isEmpty()) return null
        val atOrBelow = lenses
            .filter { it.focalLength35mm <= targetMm }
            .maxByOrNull { it.focalLength35mm }
        return atOrBelow ?: lenses.minByOrNull {
            abs(it.focalLength35mm - targetMm)
        }
    }

    /** Digital crop needed to reach [targetMm] from this optical module. */
    fun zoomFor(lens: LensOption, targetMm: Int): Float {
        if (lens.focalLength35mm <= 0) return 1f
        return (targetMm.toFloat() / lens.focalLength35mm.toFloat())
            .coerceIn(1f, 10f)
    }

    /** Effective 35 mm-equivalent focal length actually recorded. */
    fun effectiveFocal(lens: LensOption, targetMm: Int): Int =
        maxOf(lens.focalLength35mm, targetMm)
}
