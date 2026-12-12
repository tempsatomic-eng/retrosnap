package com.retrosnap.photo

import com.retrosnap.model.CaptureMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoNamingTest {

    @Test
    fun modeTags() {
        assertEquals("DIGICAM", PhotoNaming.modeTag(CaptureMode.DIGICAM))
        assertEquals("INSTANT", PhotoNaming.modeTag(CaptureMode.INSTANT))
        assertEquals("POLAROID", PhotoNaming.modeTag(CaptureMode.OLD_POLAROID))
        assertEquals("PLATE", PhotoNaming.modeTag(CaptureMode.LARGE_FORMAT))
        assertEquals("TLR", PhotoNaming.modeTag(CaptureMode.TLR_FILM))
    }

    @Test
    fun displayNameSanitisesAndKeepsPlateTag() {
        val name = PhotoNaming.displayName(
            CaptureMode.LARGE_FORMAT,
            timestamp = 1_700_000_000_000,
            presetName = "Wet Plate / Tintype"
        )
        assertTrue(name.startsWith("RetroSnap_PLATE_"))
        assertTrue(name.contains("Wet_Plate_Tintype"))
        assertTrue(name.endsWith(".jpg"))
    }
}
