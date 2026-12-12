package com.retrosnap.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.retrosnap.gl.BlueNoise
import com.retrosnap.gl.CpuFilterProcessor
import com.retrosnap.gl.GpuFilterProcessor
import com.retrosnap.model.CaptureDates
import com.retrosnap.model.CaptureMode
import com.retrosnap.model.CaptureRecipe
import com.retrosnap.model.LensOption
import com.retrosnap.model.PlateLimits
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes the camera JPEG, applies the selected film look at native resolution,
 * and adds the physical-media artefacts: orange date stamp or instant frame.
 */
object PhotoProcessor {

    private const val TAG = "PhotoProcessor"

    fun process(
        jpegBytes: ByteArray,
        lens: LensOption,
        recipe: CaptureRecipe,
        capturedAtMillis: Long,
        context: Context
    ): Bitmap {
        val isPlate = recipe.mode == CaptureMode.LARGE_FORMAT
        val isTlr = recipe.mode == CaptureMode.TLR_FILM
        // Every mode gets the same heap-aware decode budget. On a 48-200 MP
        // sensor this avoids an ARGB decode OOM (and keeps the CPU fallback
        // bounded) while preserving far more than display resolution.
        val maxPixels = PlateLimits.maxPixelsForHeap(
            Runtime.getRuntime().maxMemory()
        )
        val decoded = decodeUpright(jpegBytes, maxPixels)
        val watermarkMillis = CaptureDates.watermarkMillis(
            overrideEpochDay = recipe.dateOverrideEpochDay,
            capturedAtMillis = capturedAtMillis
        )

        if (isPlate || isTlr) {
            val cropped = if (isPlate) {
                PlateRenderer.crop(decoded, recipe.plateFormat)
            } else {
                PlateRenderer.crop(decoded, recipe.tlrFormat.imageAspect)
            }
            val filtered = filterWithFallback(
                source = cropped,
                settings = recipe.filter,
                seed = recipe.shotSeed,
                plate = true,
                context = context
            )
            if (filtered !== cropped) cropped.recycle()
            return if (recipe.dateStamp) {
                DateWatermarkRenderer.drawOnImage(
                    context = context,
                    bitmap = filtered,
                    mode = recipe.mode,
                    capturedAtMillis = watermarkMillis
                )
            } else {
                filtered
            }
        }

        val filtered = filterWithFallback(
            source = decoded,
            settings = recipe.filter,
            seed = recipe.shotSeed,
            plate = false,
            context = context
        )
        if (filtered !== decoded) decoded.recycle()

        return when (recipe.mode) {
            CaptureMode.INSTANT -> buildInstantFrame(
                bitmap = filtered,
                capturedAtMillis = watermarkMillis,
                drawDate = recipe.dateStamp,
                drawBrand = recipe.instantBrandWatermark
            )

            CaptureMode.DIGICAM -> applyDateStampIfNeeded(
                bitmap = filtered,
                capturedAtMillis = watermarkMillis,
                drawDate = recipe.dateStamp
            )

            CaptureMode.OLD_POLAROID -> PolaroidCardRenderer.render(
                source = filtered,
                format = recipe.polaroidFormat,
                frameEnabled = recipe.polaroidFrameEnabled,
                dateStamp = recipe.dateStamp,
                capturedAtMillis = watermarkMillis,
                context = context,
                brandWatermark = recipe.polaroidBrandWatermark
            )

            CaptureMode.LARGE_FORMAT -> filtered
            CaptureMode.TLR_FILM -> filtered
        }
    }

    private fun filterWithFallback(
        source: Bitmap,
        settings: com.retrosnap.model.FilterSettings,
        seed: Int,
        plate: Boolean,
        context: Context
    ): Bitmap {
        return try {
            GpuFilterProcessor.apply(source, settings, seed, context)
        } catch (e: Exception) {
            Log.w(TAG, "GPU full-res filter failed; using CPU fallback", e)
            cpuFallback(source, settings, seed, plate, context)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "GPU full-res filter OOM; using CPU fallback", e)
            cpuFallback(source, settings, seed, plate, context)
        }
    }

    private fun cpuFallback(
        source: Bitmap,
        settings: com.retrosnap.model.FilterSettings,
        seed: Int,
        plate: Boolean,
        context: Context
    ): Bitmap {
        val cpuLimit = PlateLimits.CPU_MAX_PIXELS
        val cpuSource = if (source.width.toLong() * source.height > cpuLimit) {
            val scale = kotlin.math.sqrt(
                cpuLimit.toDouble() / (source.width.toLong() * source.height)
            ).toFloat().coerceIn(0.1f, 1f)
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        return try {
            CpuFilterProcessor.apply(
                cpuSource,
                settings,
                seed,
                noisePixels = BlueNoise.pixels(context),
                noiseSize = BlueNoise.SIZE
            )
        } finally {
            if (cpuSource !== source) cpuSource.recycle()
        }
    }

    private fun decodeUpright(bytes: ByteArray, maxPixels: Int = Int.MAX_VALUE): Bitmap {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        var bitmap: Bitmap? = if (maxPixels < Int.MAX_VALUE) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sample = PlateLimits.sampleSizeFor(
                bounds.outWidth,
                bounds.outHeight,
                maxPixels
            )
            decode(bytes, sample)
        } else {
            decode(bytes, sample = 1)
        }
        if (bitmap == null) {
            // Last-resort memory guard for very large 48/108 MP JPEGs.
            System.gc()
            bitmap = decode(bytes, sample = 2)
        }
        requireNotNull(bitmap) { "Не удалось декодировать JPEG" }

        return orient(bitmap, orientation)
    }

    private fun decode(bytes: ByteArray, sample: Int): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = sample
                inMutable = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "OOM decoding JPEG at sample $sample")
            null
        }
    }

    private fun orient(source: Bitmap, orientation: Int): Bitmap {
        if (orientation == ExifInterface.ORIENTATION_NORMAL ||
            orientation == ExifInterface.ORIENTATION_UNDEFINED
        ) {
            return source
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return source
        }
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed !== source) source.recycle()
        return transformed
    }

    private fun applyDateStampIfNeeded(
        bitmap: Bitmap,
        capturedAtMillis: Long,
        drawDate: Boolean
    ): Bitmap {
        if (!drawDate) return bitmap
        val mutable = if (bitmap.isMutable) bitmap else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true).also { bitmap.recycle() }
        }
        val canvas = Canvas(mutable)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 183, 77)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = mutable.width * 0.030f
            textAlign = Paint.Align.RIGHT
            setShadowLayer(mutable.width * 0.0025f, 0f, mutable.width * 0.0015f, Color.argb(190, 35, 18, 0))
        }
        val date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(capturedAtMillis))
        val x = mutable.width - mutable.width * 0.038f
        val y = mutable.height - mutable.height * 0.035f
        canvas.drawText(date, x, y, paint)
        return mutable
    }

    private fun buildInstantFrame(
        bitmap: Bitmap,
        capturedAtMillis: Long,
        drawDate: Boolean,
        drawBrand: Boolean
    ): Bitmap {
        val side = min(bitmap.width, bitmap.height)
        val cropX = (bitmap.width - side) / 2
        val cropY = (bitmap.height - side) / 2
        val square = Bitmap.createBitmap(bitmap, cropX, cropY, side, side)
        if (square !== bitmap) bitmap.recycle()

        // A classic 1:1 instant print with a quiet white border and a thicker
        // bottom area for the date and brand mark.
        val frameSide = side
        val output = Bitmap.createBitmap(frameSide, frameSide, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.rgb(247, 243, 234))

        val photoSize = (frameSide * 0.865f).roundToInt()
        val left = ((frameSide - photoSize) / 2).toFloat()
        val top = frameSide * 0.045f
        val photoRect = RectF(left, top, left + photoSize, top + photoSize)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(34, 70, 58, 42)
        }
        canvas.drawRect(
            RectF(
                photoRect.left + frameSide * 0.004f,
                photoRect.top + frameSide * 0.006f,
                photoRect.right + frameSide * 0.004f,
                photoRect.bottom + frameSide * 0.006f
            ),
            shadowPaint
        )

        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(square, null, photoRect, imagePaint)
        square.recycle()

        val mono = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(92, 83, 70)
            typeface = Typeface.create(mono, Typeface.BOLD)
            textSize = frameSide * 0.020f
            letterSpacing = 0.12f
        }
        val baseline = frameSide - frameSide * 0.030f
        if (drawBrand) {
            canvas.drawText("Instax", left, baseline, markPaint)
        }

        if (drawDate) {
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(121, 109, 91)
                typeface = mono
                textSize = frameSide * 0.020f
                textAlign = Paint.Align.RIGHT
            }
            val date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(capturedAtMillis))
            canvas.drawText(date, left + photoSize, baseline, datePaint)
        }

        return output
    }

    fun isNearlySquare(bitmap: Bitmap): Boolean =
        abs(bitmap.width.toFloat() / bitmap.height - 1f) < 0.02f
}
