package com.retrosnap.photo

import com.retrosnap.model.CaptureMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PhotoNaming {
    fun modeTag(mode: CaptureMode): String = when (mode) {
        CaptureMode.DIGICAM -> "DIGICAM"
        CaptureMode.INSTANT -> "INSTANT"
        CaptureMode.OLD_POLAROID -> "POLAROID"
        CaptureMode.LARGE_FORMAT -> "PLATE"
        CaptureMode.TLR_FILM -> "TLR"
    }

    fun displayName(mode: CaptureMode, timestamp: Long, presetName: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
            .format(Date(timestamp))
        val preset = presetName
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "LOOK" }
        return "RetroSnap_${modeTag(mode)}_${stamp}_$preset.jpg"
    }
}
