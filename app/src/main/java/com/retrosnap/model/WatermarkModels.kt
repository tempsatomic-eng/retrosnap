package com.retrosnap.model

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * Dates are not one stamp for every mode: each historical medium gets its own
 * format and typographic treatment.
 */
object CaptureDates {
    /**
     * The date drawn on the photo. EXIF keeps the real capture time; only the
     * visible watermark follows an explicit user override.
     */
    fun watermarkMillis(
        overrideEpochDay: Long?,
        capturedAtMillis: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long = overrideEpochDay?.let { epochDay ->
        LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()
    } ?: capturedAtMillis

    fun format(mode: CaptureMode, capturedAtMillis: Long): String {
        val pattern = when (mode) {
            CaptureMode.DIGICAM,
            CaptureMode.INSTANT,
            CaptureMode.TLR_FILM -> "yyyy.MM.dd"

            CaptureMode.OLD_POLAROID -> "MMM d, yyyy"
            CaptureMode.LARGE_FORMAT -> "d MMM yyyy"
        }
        return SimpleDateFormat(pattern, Locale.US).format(Date(capturedAtMillis))
    }
}
