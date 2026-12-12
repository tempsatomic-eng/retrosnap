package com.retrosnap.model

import android.util.Size

/**
 * A camera module (or the logical camera that fronts one) that the UI can select.
 *
 * [openCameraId] is what we pass to CameraManager.openCamera(). For a physical
 * camera exposed only through a logical multi-camera device this is the logical
 * ID and [physicalCameraId] is set; the controller then binds CaptureRequests to
 * that physical stream. If the OEM exposes a physical camera as a standalone ID,
 * [openCameraId] points directly at it and [physicalCameraId] is null.
 */
data class LensOption(
    val key: String,
    val facing: LensFacing,
    val openCameraId: String,
    val physicalCameraId: String?,
    val focalLengthMm: Float,
    val focalLength35mm: Int,
    val zoomFactor: Float,
    val zoomLabel: String,
    val sensorOrientation: Int,
    val flashAvailable: Boolean,
    val isPhysical: Boolean,
    val isDefault: Boolean = false
) {
    val displayFocalLength: Int get() = focalLength35mm
    val hasOpticalModule: Boolean get() = isPhysical || physicalCameraId != null
}

data class CameraInventory(
    val back: List<LensOption> = emptyList(),
    val front: List<LensOption> = emptyList()
) {
    fun lensesFor(facing: LensFacing): List<LensOption> =
        if (facing == LensFacing.BACK) back else front

    fun defaultFor(facing: LensFacing): LensOption? {
        val lenses = lensesFor(facing)
        return lenses.firstOrNull { it.isDefault }
            ?: lenses.firstOrNull { it.zoomFactor in 0.8f..1.25f }
            ?: lenses.firstOrNull()
    }

    fun byKey(facing: LensFacing, key: String?): LensOption? =
        lensesFor(facing).firstOrNull { it.key == key }

    fun isEmpty(): Boolean = back.isEmpty() && front.isEmpty()
}

data class JpegFrame(
    val bytes: ByteArray,
    val lens: LensOption,
    val capturedAtMillis: Long,
    val captureSequence: Long = 0L
)

data class CaptureRecipe(
    val mode: CaptureMode,
    val presetName: String,
    val filter: FilterSettings,
    val dateStamp: Boolean,
    val focalLengthMm: Float,
    val focalLength35mm: Int,
    val polaroidFormat: PolaroidFormat = PolaroidFormat.SQUARE,
    val polaroidFrameEnabled: Boolean = true,
    val plateFormat: PlateFormat = PlateFormat.RATIO_3_4,
    val tlrFormat: TlrFormat = TlrFormat.SQUARE,
    val shotSeed: Int = 0,
    val instantBrandWatermark: Boolean = true,
    val polaroidBrandWatermark: Boolean = true,
    /** Optional handwritten/watermark date override; EXIF keeps real capture time. */
    val dateOverrideEpochDay: Long? = null
)

enum class PolaroidFormat(
    val label: String,
    val imageAspect: Float
) {
    SQUARE("1:1", 1f),
    WIDE("1.25:1", 1.25f)
}

/**
 * Shared geometry for the on-screen Polaroid card and the final JPEG card.
 * All margins are fractions of the card width.
 */
object PolaroidLayout {
    val FOCAL_STEPS_MM = listOf(35, 40, 50)
    const val DEFAULT_FOCAL_MM = 40
    const val SIDE_MARGIN = 0.06f
    const val TOP_MARGIN = 0.04f
    const val BOTTOM_MARGIN = 0.13f
    const val IMAGE_WIDTH_FRACTION = 1f - SIDE_MARGIN * 2f

    fun imageHeightFraction(format: PolaroidFormat): Float =
        IMAGE_WIDTH_FRACTION / format.imageAspect

    fun cardHeightFraction(format: PolaroidFormat): Float =
        TOP_MARGIN + imageHeightFraction(format) + BOTTOM_MARGIN

    fun cardAspect(format: PolaroidFormat): Float =
        1f / cardHeightFraction(format)
}

/**
 * Camera preview geometry selected by Camera2Controller.
 *
 * [contentRotationDegrees] is only used to decide whether the post-transform
 * image is landscape or portrait when center-cropping.
 * [displayCorrectionDegrees] is the UI-rotation correction applied in the
 * preview shader. Camera2's SurfaceTexture transform already carries the sensor
 * mount rotation and the front-camera mirror, so neither is repeated here.
 */
data class PreviewDimensions(
    val width: Int,
    val height: Int,
    val contentRotationDegrees: Int,
    val displayCorrectionDegrees: Int
) {
    val bufferSize: Size get() = Size(width, height)
}

enum class LensFacing { BACK, FRONT }

/** Fixed normal-lens framing for front-camera PLATE/TLR. */
object FrontOptics {
    const val TARGET_MM = 35
}

/** Geometry for labels; all focal values are 35-mm equivalents. */
object FocalMagnification {
    const val BASE_FOCAL_MM = 24

    fun label(focal35: Int): String {
        if (focal35 <= 0) return "—"
        val value = focal35.toFloat() / BASE_FOCAL_MM
        return if (kotlin.math.abs(value - value.toInt()) < 0.04f) {
            "${value.toInt()}x"
        } else {
            String.format(java.util.Locale.US, "%.1fx", value)
        }
    }
}

object OpticsMath {
    private const val FULL_FRAME_DIAGONAL_MM = 43.266f

    fun diagonalFovDegrees(focal35: Int): Int {
        if (focal35 <= 0) return 0
        val half = FULL_FRAME_DIAGONAL_MM / (2f * focal35)
        return (2.0 * kotlin.math.atan(half.toDouble()) * 180.0 / Math.PI)
            .toInt()
    }
}

enum class FlashMode { AUTO, ON, OFF }

enum class CaptureMode { DIGICAM, INSTANT, OLD_POLAROID, LARGE_FORMAT, TLR_FILM }
