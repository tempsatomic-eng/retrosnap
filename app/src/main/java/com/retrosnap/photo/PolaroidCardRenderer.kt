package com.retrosnap.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import com.retrosnap.model.CaptureDates
import com.retrosnap.model.CaptureMode
import com.retrosnap.model.PolaroidFormat
import com.retrosnap.model.PolaroidLayout
import kotlin.math.roundToInt

/**
 * Crops the processed frame to the true Polaroid image window and, optionally,
 * wraps it into an aged paper card. The same [PolaroidLayout] fractions are
 * used by the on-screen viewfinder so the crop is WYSIWYG.
 */
object PolaroidCardRenderer {

    fun render(
        source: Bitmap,
        format: PolaroidFormat,
        frameEnabled: Boolean,
        dateStamp: Boolean,
        capturedAtMillis: Long,
        context: Context,
        brandWatermark: Boolean
    ): Bitmap {
        val cropped = cropToAspect(source, format.imageAspect)
        if (cropped !== source) source.recycle()

        if (!frameEnabled) {
            return if (dateStamp) {
                DateWatermarkRenderer.polaroidImageDate(
                    context = context,
                    bitmap = cropped,
                    capturedAtMillis = capturedAtMillis
                )
            } else {
                cropped
            }
        }

        return try {
            buildCard(cropped, format, dateStamp, capturedAtMillis, context, brandWatermark)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Polaroid card allocation failed; saving cropped frame", e)
            if (dateStamp) {
                DateWatermarkRenderer.polaroidImageDate(
                    context = context,
                    bitmap = cropped,
                    capturedAtMillis = capturedAtMillis
                )
            } else {
                cropped
            }
        }
    }

    private fun buildCard(
        cropped: Bitmap,
        format: PolaroidFormat,
        dateStamp: Boolean,
        capturedAtMillis: Long,
        context: Context,
        brandWatermark: Boolean
    ): Bitmap {
        val imageW = cropped.width
        val imageH = cropped.height
        val cardW = (imageW / PolaroidLayout.IMAGE_WIDTH_FRACTION).roundToInt()
            .coerceAtLeast(imageW + 2)
        val side = cardW * PolaroidLayout.SIDE_MARGIN
        val top = cardW * PolaroidLayout.TOP_MARGIN
        val bottom = cardW * PolaroidLayout.BOTTOM_MARGIN
        val cardH = (top + imageH + bottom).roundToInt().coerceAtLeast(imageH + 2)

        val output = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, cardW.toFloat(), cardH.toFloat(),
                Color.rgb(248, 242, 230),
                Color.rgb(235, 224, 205),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), paperPaint)

        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 82, 68, 48)
            style = Paint.Style.STROKE
            strokeWidth = (cardW * 0.0025f).coerceAtLeast(1f)
        }
        canvas.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), edgePaint)

        val imageLeft = side
        val imageTop = top
        val imageRect = RectF(
            imageLeft,
            imageTop,
            imageLeft + imageW,
            imageTop + imageH
        )
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(30, 70, 57, 39)
        }
        val shadowOffset = (cardW * 0.004f).coerceAtLeast(1f)
        canvas.drawRect(
            RectF(
                imageRect.left + shadowOffset,
                imageRect.top + shadowOffset * 1.5f,
                imageRect.right + shadowOffset,
                imageRect.bottom + shadowOffset * 1.5f
            ),
            shadowPaint
        )
        canvas.drawBitmap(
            cropped,
            null,
            imageRect,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )

        val mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(83, 76, 65)
            typeface = mono
            textSize = (cardW * 0.019f).coerceAtLeast(8f)
            letterSpacing = 0.10f
        }
        val baseline = imageRect.bottom + bottom * 0.52f +
            textPaint.textSize * 0.35f
        if (brandWatermark) {
            canvas.drawText("Polaroid", imageLeft, baseline, textPaint)
        }

        if (dateStamp) {
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(105, 94, 77)
                typeface = DateWatermarkRenderer.polaroidTypeface(context)
                textSize = (cardW * 0.038f).coerceAtLeast(10f)
                textAlign = Paint.Align.RIGHT
            }
            val date = CaptureDates.format(CaptureMode.OLD_POLAROID, capturedAtMillis)
            canvas.drawText(date, imageRect.right, baseline + cardW * 0.004f, datePaint)
        } else {
            val formatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(160, 105, 94, 77)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textSize = textPaint.textSize
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(format.label, imageRect.right, baseline, formatPaint)
        }

        cropped.recycle()
        return output
    }

    private fun cropToAspect(source: Bitmap, targetAspect: Float): Bitmap {
        val currentAspect = source.width.toFloat() / source.height
        if (kotlin.math.abs(currentAspect - targetAspect) < 0.002f) return source

        return if (currentAspect > targetAspect) {
            val width = (source.height * targetAspect).roundToInt().coerceIn(1, source.width)
            val left = (source.width - width) / 2
            Bitmap.createBitmap(source, left, 0, width, source.height)
        } else {
            val height = (source.width / targetAspect).roundToInt().coerceIn(1, source.height)
            val top = (source.height - height) / 2
            Bitmap.createBitmap(source, 0, top, source.width, height)
        }
    }

    private const val TAG = "PolaroidCardRenderer"
}
