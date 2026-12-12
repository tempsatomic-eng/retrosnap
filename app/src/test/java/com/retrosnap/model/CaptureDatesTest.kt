package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CaptureDatesTest {

    private val sample = LocalDate.of(2026, 12, 8)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Test
    fun digitalAndTlrUseNumericDate() {
        assertEquals("2026.12.08", CaptureDates.format(CaptureMode.DIGICAM, sample))
        assertEquals("2026.12.08", CaptureDates.format(CaptureMode.INSTANT, sample))
        assertEquals("2026.12.08", CaptureDates.format(CaptureMode.TLR_FILM, sample))
    }

    @Test
    fun explicitWatermarkDateOverridesCaptureDate() {
        val overrideDay = LocalDate.of(1999, 3, 14).toEpochDay()
        val millis = CaptureDates.watermarkMillis(
            overrideEpochDay = overrideDay,
            capturedAtMillis = sample,
            zone = ZoneId.systemDefault()
        )
        assertEquals("1999.03.14", CaptureDates.format(CaptureMode.DIGICAM, millis))
        assertEquals("Mar 14, 1999", CaptureDates.format(CaptureMode.OLD_POLAROID, millis))
        assertEquals("14 Mar 1999", CaptureDates.format(CaptureMode.LARGE_FORMAT, millis))
    }

    @Test
    fun withoutOverrideCaptureDateIsKept() {
        assertEquals(
            sample,
            CaptureDates.watermarkMillis(
                overrideEpochDay = null,
                capturedAtMillis = sample
            )
        )
    }

    @Test
    fun polaroidAndPlateUseHistoricalWording() {
        assertEquals("Dec 8, 2026", CaptureDates.format(CaptureMode.OLD_POLAROID, sample))
        assertEquals("8 Dec 2026", CaptureDates.format(CaptureMode.LARGE_FORMAT, sample))
    }
}
