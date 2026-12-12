package com.retrosnap.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.retrosnap.R
import com.retrosnap.model.CaptureDates
import com.retrosnap.model.CaptureMode
import kotlin.math.roundToInt

/**
 * Per-medium date treatments. The same typeface and relative position are used
 * by the viewfinder cards, animations and final JPEGs.
 */
object DateWatermarkRenderer {

    fun plateTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.great_vibes_regular)
            ?: Typeface.create(Typeface.SERIF, Typeface.ITALIC)

    fun polaroidTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.homemade_apple_regular)
            ?: Typeface.create(Typeface.SERIF, Typeface.ITALIC)

    fun instantTypeface(): Typeface =
        Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)

    fun tlrTypeface(): Typeface =
        Typeface.create(Typeface.SERIF, Typeface.ITALIC)

    fun drawOnImage(
        context: Context,
        bitmap: Bitmap,
        mode: CaptureMode,
        capturedAtMillis: Long
    ): Bitmap {
        val mutable = if (bitmap.isMutable) bitmap else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true).also { bitmap.recycle() }
        }
        val canvas = Canvas(mutable)
        val date = CaptureDates.format(mode, capturedAtMillis)
        val size = mutable.width
        when (mode) {
            CaptureMode.LARGE_FORMAT -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = plateTypeface(context)
                    textSize = size * 0.055f
                    color = Color.argb(225, 232, 216, 184)
                    textAlign = Paint.Align.RIGHT
                    setShadowLayer(size * 0.003f, size * 0.0015f, size * 0.002f, Color.argb(170, 0, 0, 0))
                }
                val x = size * 0.945f
                val y = mutable.height * 0.955f
                canvas.save()
                canvas.rotate(-4f, x, y)
                canvas.drawText(date, x, y, paint)
                canvas.restore()
            }

            CaptureMode.TLR_FILM -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = tlrTypeface()
                    textSize = size * 0.028f
                    color = Color.argb(220, 216, 210, 196)
                    textAlign = Paint.Align.RIGHT
                    setShadowLayer(size * 0.002f, 0f, size * 0.0015f, Color.argb(150, 0, 0, 0))
                }
                canvas.drawText(
                    date,
                    size * 0.945f,
                    mutable.height * 0.965f,
                    paint
                )
            }

            else -> Unit
        }
        return mutable
    }

    fun polaroidImageDate(
        context: Context,
        bitmap: Bitmap,
        capturedAtMillis: Long
    ): Bitmap {
        val mutable = if (bitmap.isMutable) bitmap else {
            bitmap.copy(Bitmap.Config.ARGB_8888, true).also { bitmap.recycle() }
        }
        val canvas = Canvas(mutable)
        val size = mutable.width
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = polaroidTypeface(context)
            textSize = size * 0.045f
            color = Color.argb(225, 255, 248, 230)
            textAlign = Paint.Align.RIGHT
            setShadowLayer(size * 0.003f, 0f, size * 0.002f, Color.argb(180, 0, 0, 0))
        }
        canvas.save()
        canvas.rotate(-3f, size * 0.94f, mutable.height * 0.94f)
        canvas.drawText(
            CaptureDates.format(CaptureMode.OLD_POLAROID, capturedAtMillis),
            size * 0.94f,
            mutable.height * 0.94f,
            paint
        )
        canvas.restore()
        return mutable
    }

    fun relativeFontSize(width: Int, fraction: Float): Float =
        (width * fraction).coerceAtLeast(8f).roundToInt().toFloat()
}
