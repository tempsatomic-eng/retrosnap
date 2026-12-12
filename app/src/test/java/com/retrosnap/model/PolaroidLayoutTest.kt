package com.retrosnap.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolaroidLayoutTest {

    @Test
    fun squareCardKeepsSquareImageWindow() {
        val format = PolaroidFormat.SQUARE
        assertEquals(1f, format.imageAspect, 0.0001f)

        val imageWidth = PolaroidLayout.IMAGE_WIDTH_FRACTION
        val imageHeight = PolaroidLayout.imageHeightFraction(format)
        assertEquals(imageWidth, imageHeight, 0.0001f)
    }

    @Test
    fun wideCardMatchesRequestedImageAspect() {
        val format = PolaroidFormat.WIDE
        val imageWidth = PolaroidLayout.IMAGE_WIDTH_FRACTION
        val imageHeight = PolaroidLayout.imageHeightFraction(format)
        assertEquals(format.imageAspect, imageWidth / imageHeight, 0.0001f)
    }

    @Test
    fun cardHeightIsTopPlusImagePlusBottom() {
        PolaroidFormat.entries.forEach { format ->
            val expected = PolaroidLayout.TOP_MARGIN +
                PolaroidLayout.imageHeightFraction(format) +
                PolaroidLayout.BOTTOM_MARGIN
            assertEquals(expected, PolaroidLayout.cardHeightFraction(format), 0.0001f)
        }
    }

    @Test
    fun cardAspectIsWidthOverHeight() {
        PolaroidFormat.entries.forEach { format ->
            val expected = 1f / PolaroidLayout.cardHeightFraction(format)
            assertEquals(expected, PolaroidLayout.cardAspect(format), 0.0001f)
        }
    }

    @Test
    fun squareCardIsSlightlyTallerThanWide() {
        assertTrue(PolaroidLayout.cardAspect(PolaroidFormat.SQUARE) < 1f)
    }

    @Test
    fun wideImageMakesWiderCard() {
        assertTrue(
            PolaroidLayout.cardAspect(PolaroidFormat.WIDE) >
                PolaroidLayout.cardAspect(PolaroidFormat.SQUARE)
        )
    }
}
