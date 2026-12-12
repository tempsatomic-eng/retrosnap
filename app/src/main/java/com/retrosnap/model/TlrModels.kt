package com.retrosnap.model

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * TLR frame proportions. The labels are the familiar 4:3 / 3:2 ratios; because
 * the phone viewfinder is portrait, the actual crops are 3:4 and 2:3, just as a
 * portrait phone photo labelled "4:3" is normally upright.
 */
enum class TlrFormat(
    val label: String,
    val imageAspect: Float
) {
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 3f / 4f),
    THREE_TWO("3:2", 2f / 3f)
}

object TlrLayout {
    /** 35-mm-equivalent focal presets for the TLR look. */
    val FOCAL_STEPS_MM = listOf(24, 35, 58)
    const val TARGET_MM = 35
    const val MAX_DIGITAL_CROP = 4f
    val GRID_FRACTIONS = listOf(1f / 3f, 2f / 3f)
}

object TlrOptics {
    fun chooseLens(lenses: List<LensOption>, targetMm: Int = TlrLayout.TARGET_MM): LensOption? {
        if (lenses.isEmpty()) return null
        val atOrBelow = lenses
            .filter { it.focalLength35mm <= targetMm }
            .maxByOrNull { it.focalLength35mm }
        return atOrBelow ?: lenses.minByOrNull {
            abs(it.focalLength35mm - targetMm)
        }
    }

    fun zoomFor(lens: LensOption, targetMm: Int = TlrLayout.TARGET_MM): Float {
        if (lens.focalLength35mm <= 0) return 1f
        return (targetMm.toFloat() / lens.focalLength35mm.toFloat())
            .coerceIn(1f, TlrLayout.MAX_DIGITAL_CROP)
    }

    fun effectiveFocal(lens: LensOption, targetMm: Int = TlrLayout.TARGET_MM): Int =
        (lens.focalLength35mm * zoomFor(lens, targetMm)).roundToInt()

    fun isReachable(lens: LensOption, targetMm: Int = TlrLayout.TARGET_MM): Boolean =
        targetMm <= lens.focalLength35mm * TlrLayout.MAX_DIGITAL_CROP
}
