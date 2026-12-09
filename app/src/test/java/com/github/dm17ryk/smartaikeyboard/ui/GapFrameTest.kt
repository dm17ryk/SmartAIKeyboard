package com.github.dm17ryk.smartaikeyboard.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GapFrameTest {

    @Test
    fun `a touch on the key is not moved`() {
        assertEquals(0f, GapFrame.shift(10f, 4, 104), 0f)
        assertEquals(0f, GapFrame.shift(4f, 4, 104), 0f)     // first pixel of the key
        assertEquals(0f, GapFrame.shift(103f, 4, 104), 0f)   // last pixel of the key
    }

    @Test
    fun `a touch in the gap moves onto the nearest edge of the key`() {
        assertEquals(3f, GapFrame.shift(1f, 4, 104), 0f)      // left gap -> first pixel
        assertEquals(-2f, GapFrame.shift(105f, 4, 104), 0f)   // right gap -> last pixel
        assertEquals(4f, GapFrame.shift(0f, 4, 104), 0f)      // the frame's very edge
    }
}
