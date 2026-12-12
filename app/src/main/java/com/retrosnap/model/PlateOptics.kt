package com.retrosnap.model

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Optics for the simulated large-format portrait lenses. Values are 35 mm
 * equivalents; the digital crop is capped so a wide-only phone does not turn
 * into an unusable 6x upscale.
 */
object PlateOptics {
    private val TARGETS = PlateLayout.FOCAL_STEPS_MM

    fun chooseLens(lenses: List<LensOption>, targetMm: Int): LensOption? {
        if (lenses.isEmpty()) return null
        val atOrBelow = lenses
            .filter { it.focalLength35mm <= targetMm }
            .maxByOrNull { it.focalLength35mm }
        return atOrBelow ?: lenses.minByOrNull {
            abs(it.focalLength35mm - targetMm)
        }
    }

    fun zoomFor(lens: LensOption, targetMm: Int): Float {
        if (lens.focalLength35mm <= 0) return 1f
        return (targetMm.toFloat() / lens.focalLength35mm.toFloat())
            .coerceIn(1f, PlateLayout.MAX_DIGITAL_CROP)
    }

    fun effectiveFocal(lens: LensOption, targetMm: Int): Int =
        (lens.focalLength35mm * zoomFor(lens, targetMm)).roundToInt()

    fun isReachable(lens: LensOption, targetMm: Int): Boolean =
        targetMm <= lens.focalLength35mm * PlateLayout.MAX_DIGITAL_CROP

    fun isValidTarget(targetMm: Int): Boolean = targetMm in TARGETS
}
