package com.retrosnap.gl

import android.graphics.Bitmap
import com.retrosnap.model.FilterSettings
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Deterministic software fallback for devices where an offscreen EGL context
 * cannot be created. It mirrors the main colour operations and plate artefacts;
 * soft focus, field blur and geometric warp are omitted because they need
 * neighbourhood sampling and are GPU-only in the primary path.
 */
object CpuFilterProcessor {

    fun apply(
        input: Bitmap,
        settings: FilterSettings,
        seed: Int = 0,
        noisePixels: IntArray? = null,
        noiseSize: Int = 256
    ): Bitmap {
        val width = input.width
        val height = input.height
        val src = IntArray(width * height)
        input.getPixels(src, 0, width, 0, 0, width, height)
        val out = IntArray(src.size)

        val exposure = 2f.pow(settings.exposure)
        val contrast = settings.contrast
        val saturation = settings.saturation
        val fade = settings.fade
        val vignette = settings.vignette
        val grain = settings.grain
        val sepia = settings.sepia
        val shadowStrength = settings.shadowStrength
        val highlightWarmth = settings.highlightWarmth
        val halation = settings.halation
        val aberration = settings.aberration
        val flash = settings.flash
        val seedValue = (seed and 0xFFFF).toFloat() / 65535f

        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val color = src[index]
                var r = ((color shr 16) and 0xFF) / 255f
                var g = ((color shr 8) and 0xFF) / 255f
                var b = (color and 0xFF) / 255f

                r = (r * exposure).coerceIn(0f, 1f)
                g = (g * exposure).coerceIn(0f, 1f)
                b = (b * exposure).coerceIn(0f, 1f)

                r *= 1f + settings.warmth * 0.20f
                b *= 1f - settings.warmth * 0.18f
                g *= 1f + settings.tint * 0.10f

                r = (r - 0.5f) * contrast + 0.5f
                g = (g - 0.5f) * contrast + 0.5f
                b = (b - 0.5f) * contrast + 0.5f

                val mono = settings.monochrome
                val ortho = settings.orthoMix
                val wr = 0.2126f + (0.05f - 0.2126f) * ortho
                val wg = 0.7152f + (0.62f - 0.7152f) * ortho
                val wb = 0.0722f + (0.33f - 0.0722f) * ortho
                var luma = wr * r + wg * g + wb * b
                if (mono > 0f) {
                    r += (luma - r) * mono
                    g += (luma - g) * mono
                    b += (luma - b) * mono
                }
                r = luma + (r - luma) * saturation
                g = luma + (g - luma) * saturation
                b = luma + (b - luma) * saturation

                if (sepia > 0f) {
                    val sr = 0.393f * r + 0.769f * g + 0.189f * b
                    val sg = 0.349f * r + 0.686f * g + 0.168f * b
                    val sb = 0.272f * r + 0.534f * g + 0.131f * b
                    r = r + (sr - r) * sepia
                    g = g + (sg - g) * sepia
                    b = b + (sb - b) * sepia
                }

                val highlight = smoothStep(0.42f, 1f, luma)
                r += highlightWarmth * highlight * 0.09f
                g += highlightWarmth * highlight * 0.035f

                if (halation > 0f && luma > 0.55f) {
                    val bloom = (luma - 0.55f) / 0.45f
                    val amount = bloom * bloom * halation
                    r += amount * 0.42f
                    g += amount * 0.055f
                    b += amount * 0.025f
                }

                val shadow = 1f - smoothStep(0f, 0.56f, luma)
                val shadowMix = shadow * shadowStrength
                r += (r * settings.shadowR - r) * shadowMix
                g += (g * settings.shadowG - g) * shadowMix
                b += (b * settings.shadowB - b) * shadowMix

                r = r * (1f - fade * 0.26f) + fade * 0.115f
                g = g * (1f - fade * 0.26f) + fade * 0.115f
                b = b * (1f - fade * 0.26f) + fade * 0.115f

                val nx = x.toFloat() / width - 0.5f
                val ny = y.toFloat() / height - 0.5f
                val edge = kotlin.math.sqrt(nx * nx + ny * ny)
                if (settings.plateTexture > 0f) {
                    val n = hash(
                        (x / 19f).toInt().toFloat() + seedValue * 13f,
                        (y / 19f).toInt().toFloat() + seedValue * 7f
                    ) - 0.5f
                    val f = 1f + n * 0.10f * settings.plateTexture
                    r *= f; g *= f; b *= f
                }
                if (settings.plateCreases > 0f) {
                    var folds = 0f
                    for (i in 0..2) {
                        val h = hash(
                            i.toFloat() * 7.3f + seedValue * 3f,
                            2.1f
                        )
                        val angle = (h - 0.5f) * 1.15f
                        val dx = kotlin.math.cos(angle)
                        val dy = kotlin.math.sin(angle)
                        val d = kotlin.math.abs(
                            nx * -dy + ny * dx +
                                (hash(i.toFloat(), seedValue + i) - 0.5f) * 0.025f
                        )
                        val w = 0.0012f
                        val line = 1f - smoothStep(w, w * 3.8f, d)
                        val edgeLine = 1f - smoothStep(w * 2.2f, w * 6f, kotlin.math.abs(d - w * 1.8f))
                        folds += line * 0.55f + edgeLine * 0.18f
                    }
                    val amt = folds * settings.plateCreases
                    r *= 1f - amt * 0.075f
                    g *= 1f - amt * 0.075f
                    b *= 1f - amt * 0.075f
                    r += amt * 0.026f
                    g += amt * 0.025f
                    b += amt * 0.022f
                }
                if (settings.plateScuffs > 0f) {
                    val edgeMask = smoothStep(0.30f, 1f, edge)
                    val n = hash(
                        nx * 17f + 4f + seedValue * 5f,
                        ny * 17f + 11f
                    )
                    val scuff = smoothStep(0.55f, 0.84f, n) * edgeMask
                    val amt = scuff * settings.plateScuffs * 0.42f
                    r += (r * 0.90f + 0.020f - r) * amt
                    g += (g * 0.87f + 0.018f - g) * amt
                    b += (b * 0.80f + 0.014f - b) * amt
                }
                if (settings.plateStains > 0f) {
                    val n = hash(
                        (nx * 8f + 3.1f + seedValue * 5f),
                        (ny * 8f + 7.7f)
                    ) - 0.5f
                    val sAmt = (edge * 1.4f + n * 0.5f)
                        .coerceIn(0f, 1f) * settings.plateStains * 0.35f
                    r = r + (r * 0.90f - r) * sAmt
                    g = g + (g * 0.84f - g) * sAmt
                    b = b + (b * 0.70f - b) * sAmt
                }
                if (settings.silverStarvation > 0f) {
                    val sAmt = (edge - 0.25f).coerceIn(0f, 1f) *
                        settings.silverStarvation * 0.55f
                    r += (r * 0.70f - r) * sAmt
                    g += (g * 0.66f - g) * sAmt
                    b += (b * 0.60f - b) * sAmt
                }
                if (settings.metallicSheen > 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val sweep = 0.5f + 0.5f *
                        kotlin.math.sin((nx * 1.6f - ny * 1.1f) * 6.28318f)
                    val mask = smoothStep(0.5f, 0.95f, l) * (0.3f + 0.7f * sweep)
                    val amt = settings.metallicSheen * mask
                    r += (r * 0.80f + 0.025f - r) * amt
                    g += (g * 0.84f + 0.02f - g) * amt
                    b += (b * 0.93f + 0.015f - b) * amt
                }
                if (settings.plateScratches > 0f) {
                    val col = (x / 7f).toInt()
                    val h = hash(col.toFloat() + seedValue * 17f, 3.7f)
                    if (h > 0.965f) {
                        val w = ((h - 0.965f) / 0.035f).coerceIn(0f, 1f)
                        val amt = w * settings.plateScratches * 0.45f
                        r += (0.92f - r) * amt
                        g += (0.90f - g) * amt
                        b += (0.84f - b) * amt
                    }
                }
                if (settings.plateDust > 0f) {
                    val cellX = (x / 11f).toInt()
                    val cellY = (y / 11f).toInt()
                    val h = hash(
                        cellX.toFloat() + seedValue * 31f,
                        cellY.toFloat() + 5.5f
                    )
                    if (h > 0.996f - settings.plateDust * 0.004f) {
                        val amt = settings.plateDust * 0.7f
                        r += (0.06f - r) * amt
                        g += (0.05f - g) * amt
                        b += (0.04f - b) * amt
                    }
                }
                if (settings.crossProcess > 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val hi = 1f - smoothStep(0.2f, 0.85f, l)
                    val amount = settings.crossProcess
                    r += (r * (1.09f - 0.17f * hi) - r) * amount
                    g += (g * (0.99f - 0.13f * hi) - g) * amount
                    b += (b * (0.84f + 0.28f * hi) - b) * amount
                }
                if (settings.cyanotype > 0f) {
                    val l = (0.2126f * r + 0.7152f * g + 0.0722f * b)
                        .coerceIn(0f, 1f)
                    val blue = if (l < 0.58f) {
                        val t = l / 0.58f
                        Triple(
                            0.012f + (0.16f - 0.012f) * t,
                            0.055f + (0.42f - 0.055f) * t,
                            0.145f + (0.68f - 0.145f) * t
                        )
                    } else {
                        val t = (l - 0.58f) / 0.42f
                        Triple(
                            0.16f + (0.78f - 0.16f) * t,
                            0.42f + (0.90f - 0.42f) * t,
                            0.68f + (0.97f - 0.68f) * t
                        )
                    }
                    val amount = settings.cyanotype
                    r += (blue.first - r) * amount
                    g += (blue.second - g) * amount
                    b += (blue.third - b) * amount
                }
                if (settings.autochrome > 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val amount = settings.autochrome
                    r += ((l + (r - l) * 0.58f) * 1.04f + 0.025f - r) * amount
                    g += ((l + (g - l) * 0.58f) * 0.99f + 0.02f - g) * amount
                    b += ((l + (b - l) * 0.58f) * 0.94f + 0.015f - b) * amount
                    val raster = hash(x * 0.37f + seedValue * 17f, y * 0.37f)
                    r += (raster - 0.5f) * 0.03f * amount
                    g += (raster - 0.5f) * 0.025f * amount
                    b += (raster - 0.5f) * 0.02f * amount
                }

                val radius = nx * nx + ny * ny
                val vig = 1f - smoothStep(0.06f, 0.68f, radius) * vignette
                r *= vig
                g *= vig
                b *= vig

                if (aberration > 0f) {
                    // Cheap edge-only fringing approximation for thumbnails.
                    val edge = (abs(nx) + abs(ny)) * aberration
                    r += edge * 0.075f
                    b -= edge * 0.055f
                }

                if (flash > 0f) {
                    val distance = kotlin.math.sqrt(nx * nx + ny * ny)
                    val mask = (1f - smoothStep(0.04f, 0.62f, distance)) * flash
                    r += (1f - r) * mask * 0.22f
                    g += (1f - g) * mask * 0.18f
                    b += (1f - b) * mask * 0.13f
                }

                if (grain > 0f) {
                    val noise = if (noisePixels != null && noiseSize > 0) {
                        val nx = ((x % noiseSize) + noiseSize) % noiseSize
                        val ny = ((y % noiseSize) + noiseSize) % noiseSize
                        ((noisePixels[ny * noiseSize + nx] ushr 8) and 0xFF) /
                            255f - 0.5f
                    } else {
                        hash(x.toFloat(), y.toFloat()) - 0.5f
                    }
                    val amount = grain * (0.38f + 0.55f * (1f - luma))
                    r += noise * amount
                    g += noise * amount
                    b += noise * amount
                }

                if (settings.lightLeak > 0f) {
                    val edge = smoothStep(
                        0.35f,
                        1f,
                        nx + 0.5f + (0.5f - ny) * 0.55f
                    )
                    val amount = edge * settings.lightLeak * 0.55f
                    r += (1f - r) * amount
                    g += (0.38f - g) * amount
                    b += (0.12f - b) * amount
                }

                out[index] = 0xFF000000.toInt() or
                    (clampByte(r) shl 16) or
                    (clampByte(g) shl 8) or
                    clampByte(b)
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, width, 0, 0, width, height)
        return result
    }

    private fun clampByte(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (abs(edge1 - edge0) < 0.00001f) return if (x < edge0) 0f else 1f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hash(x: Float, y: Float): Float {
        var px = x * 123.34f
        var py = y * 456.21f
        px -= px.toInt()
        py -= py.toInt()
        val dot = px * (px + 45.32f) + py * (py + 45.32f)
        px += dot
        py += dot
        val v = px * py
        return v - v.toInt()
    }
}
