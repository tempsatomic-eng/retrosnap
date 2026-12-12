package com.retrosnap.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Portrait book/plate proportions used by the LARGE_FORMAT mode. */
enum class PlateFormat(
    val label: String,
    val imageAspect: Float
) {
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_4_5("4:5", 4f / 5f)
}

object PlateLayout {
    val FOCAL_STEPS_MM = listOf(55, 85, 135)
    const val DEFAULT_FOCAL_MM = 85
    const val MAX_DIGITAL_CROP = 4f
    val GRID_FRACTIONS = listOf(1f / 3f, 2f / 3f)
}

data class CropWindow(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Pure geometry shared by the plate renderer and unit tests. The rounding
 * intentionally matches PolaroidCardRenderer so both modes centre-crop the
 * same source identically.
 */
object PlateGeometry {
    fun cropWindow(srcW: Int, srcH: Int, targetAspect: Float): CropWindow {
        require(srcW > 0 && srcH > 0 && targetAspect > 0f)
        val current = srcW.toFloat() / srcH
        if (abs(current - targetAspect) < 0.002f) {
            return CropWindow(0, 0, srcW, srcH)
        }
        return if (current > targetAspect) {
            val width = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            CropWindow((srcW - width) / 2, 0, width, srcH)
        } else {
            val height = (srcW / targetAspect).roundToInt().coerceIn(1, srcH)
            CropWindow(0, (srcH - height) / 2, srcW, height)
        }
    }
}
