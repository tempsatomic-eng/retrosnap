package com.retrosnap.photo

import android.graphics.Bitmap
import android.util.Log
import com.retrosnap.model.PlateFormat
import com.retrosnap.model.PlateGeometry

/**
 * The plate is a clean crop of the filtered frame: no paper border, no card,
 * no grid. Chemical edges are produced by the plate shader.
 */
object PlateRenderer {

    fun crop(source: Bitmap, format: PlateFormat): Bitmap =
        crop(source, format.imageAspect)

    fun crop(source: Bitmap, aspect: Float): Bitmap {
        return try {
            val window = PlateGeometry.cropWindow(
                source.width,
                source.height,
                aspect
            )
            if (window.width == source.width && window.height == source.height) {
                source
            } else {
                val cropped = Bitmap.createBitmap(
                    source,
                    window.left,
                    window.top,
                    window.width,
                    window.height
                )
                if (cropped !== source) source.recycle()
                cropped
            }
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Plate crop allocation failed; keeping source", e)
            source
        }
    }

    private const val TAG = "PlateRenderer"
}
