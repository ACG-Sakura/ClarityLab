package com.claritylab.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputScalePolicyTest {
    @Test
    fun fourXIsAllowedAtFiveMillionPixels() {
        assertEquals(setOf(1, 2, 4), OutputScalePolicy.allowedScales(2500, 2000))
        assertNull(OutputScalePolicy.blockReason(2500, 2000, 4))
    }

    @Test
    fun imagesJustAboveFiveMillionPixelsAreLimitedToTwoX() {
        assertEquals(setOf(1, 2), OutputScalePolicy.allowedScales(2500, 2001))
        assertTrue(OutputScalePolicy.blockReason(2500, 2001, 4).orEmpty().contains("500 万像素"))
    }

    @Test
    fun twelveMegapixelAspectRatiosAreAllowedAtTwoX() {
        val landscape16By9 = OutputScalePolicy.allowedScales(4608, 2592)
        val square = OutputScalePolicy.allowedScales(3464, 3464)
        val landscape4By3 = OutputScalePolicy.allowedScales(4000, 3000)

        assertEquals(setOf(1, 2), landscape16By9)
        assertEquals(setOf(1, 2), square)
        assertEquals(setOf(1, 2), landscape4By3)
        assertNull(OutputScalePolicy.blockReason(4000, 3000, 2))
    }

    @Test
    fun imagesJustAboveTwelveMillionPixelsAreLimitedToOneX() {
        assertEquals(setOf(1), OutputScalePolicy.allowedScales(4001, 3000))
        assertTrue(OutputScalePolicy.blockReason(4001, 3000, 2).orEmpty().contains("1200 万像素"))
    }

    @Test
    fun thirtyMegapixelImagesCanUseOneXButLargerImagesAreRejected() {
        assertEquals(setOf(1), OutputScalePolicy.allowedScales(6000, 5000))
        assertNull(OutputScalePolicy.blockReason(6000, 5000, 1))
        assertTrue(OutputScalePolicy.allowedScales(6001, 5000).isEmpty())
        assertTrue(OutputScalePolicy.blockReason(6001, 5000, 1).orEmpty().contains("3000 万像素上限"))
    }

    @Test
    fun aspectRatioDoesNotChangeThePixelLimit() {
        val twelveMegapixelPortrait = OutputScalePolicy.allowedScales(3000, 4000)
        assertEquals(setOf(1, 2), twelveMegapixelPortrait)
        assertFalse(OutputScalePolicy.allowedScales(3000, 4000).contains(4))
    }
}
