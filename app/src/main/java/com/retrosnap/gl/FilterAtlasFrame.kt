package com.retrosnap.gl

import android.graphics.Bitmap

/**
 * One GPU-rendered atlas of filter thumbnails. The UI slices cells by index;
 * no per-card CPU filtering or approximation is needed.
 */
data class FilterAtlasFrame(
    val bitmap: Bitmap,
    val cellSize: Int,
    val columns: Int,
    val rows: Int,
    val ids: List<String>
)
