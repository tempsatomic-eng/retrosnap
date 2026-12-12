package com.retrosnap.gl

import android.content.Context
import android.graphics.BitmapFactory
import com.retrosnap.R

/** Shared opaque noise texture used by both the GL and CPU grain paths. */
internal object BlueNoise {
    const val SIZE = 256

    @Volatile
    private var cached: IntArray? = null

    fun pixels(context: Context): IntArray? {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return it }
            val bitmap = try {
                BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.filter_blue_noise
                )
            } catch (_: Exception) {
                null
            } ?: return null
            val width = bitmap.width
            val height = bitmap.height
            if (width != SIZE || height != SIZE) {
                bitmap.recycle()
                return null
            }
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()
            cached = pixels
            pixels
        }
    }
}
