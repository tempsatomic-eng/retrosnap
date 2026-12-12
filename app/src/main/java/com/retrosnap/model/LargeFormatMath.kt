package com.retrosnap.model

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Pure helpers for the enhanced shader/tile path. Kept free of Android APIs.
 */
object LargeFormatMath {
    const val DISTORTION_K = 0.32f
    const val FIELD_BLUR_FRACTION = 0.010f

    fun requiresEnhanced(settings: FilterSettings): Boolean =
        abs(settings.distortion) > 1e-4f ||
            settings.fieldSoftness > 1e-4f ||
            settings.monochrome > 1e-4f ||
            settings.orthoMix > 1e-4f ||
            settings.plateTexture > 1e-4f ||
            settings.plateCreases > 1e-4f ||
            settings.plateScuffs > 1e-4f ||
            settings.plateStains > 1e-4f ||
            settings.plateScratches > 1e-4f ||
            settings.plateDust > 1e-4f ||
            settings.silverStarvation > 1e-4f ||
            settings.metallicSheen > 1e-4f ||
            settings.lightLeak > 1e-4f ||
            settings.crossProcess > 1e-4f ||
            settings.cyanotype > 1e-4f ||
            settings.autochrome > 1e-4f

    fun requiredMarginPx(
        width: Int,
        height: Int,
        settings: FilterSettings
    ): Int {
        if (width <= 0 || height <= 0) return 24
        val distortionPx = abs(settings.distortion) * DISTORTION_K *
            0.5f * hypot(width.toFloat(), height.toFloat())
        val blurPx = settings.fieldSoftness * FIELD_BLUR_FRACTION * height
        return ceil(distortionPx + blurPx + 24f)
            .toInt()
            .coerceIn(24, 256)
    }

    fun seedX(seed: Int): Float {
        var x = seed * -0x61c88647
        x = x xor (x ushr 16)
        x *= -0x7a143595
        x = x xor (x ushr 13)
        return ((x and 0x7fffffff).toFloat() / 2147483647f)
    }

    fun seedY(seed: Int): Float {
        var x = seed xor 0x5f356495
        x = x xor (x ushr 15)
        x *= 0x2c1b3c6d
        x = x xor (x ushr 12)
        return ((x and 0x7fffffff).toFloat() / 2147483647f)
    }

    fun nextSeed(previous: Int): Int {
        var x = previous
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        return if (x == 0) 1 else x
    }
}
