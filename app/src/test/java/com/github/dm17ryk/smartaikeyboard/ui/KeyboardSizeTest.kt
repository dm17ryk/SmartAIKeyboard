package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.ime.OneHanded
import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardCase
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The size of the area behind the keys, which the photo frame in the settings matches (#163). */
class KeyboardSizeTest {

    @Test
    fun `a page is four rows of keys, the bottom row and the gaps above all but the first row`() {
        val s = KeyboardStyle(heightPct = 100, gapDp = 4)
        // 4 x 48 + 50 + 4 x (4 + 2) dp
        assertEquals(266, KeyboardSize.pageHeightPx(s, 1f))
        assertEquals(532, KeyboardSize.pageHeightPx(s, 2f))
    }

    @Test
    fun `the area behind the keys takes in the case frame and the room for the navigation bar`() {
        val s = KeyboardStyle(heightPct = 100, gapDp = 4)
        assertEquals(266 * 3 + 63, KeyboardSize.backdropHeightPx(s, 3f, bottomInsetPx = 63))
        val cased = s.copy(case = KeyboardCase.WOOD)
        assertEquals(266 + 2 * KeyboardCase.WOOD.frameDp, KeyboardSize.backdropHeightPx(cased, 1f, 0))
        // The keyboard's side padding is not behind the keys.
        assertEquals(1080 - 2 * 18, KeyboardSize.backdropWidthPx(1080, 3f))
    }

    @Test
    fun `one-handed, the area behind the keys is the share the side strip leaves them`() {
        val density = 2.625f
        val row = 1080 - 2 * 16 // the screen less the 6dp side padding, rounded as Android does
        val full = KeyboardSize.backdropWidthPx(1080, density)
        assertEquals(row, full)
        assertEquals(full, KeyboardSize.backdropWidthPx(1080, density, OneHandedMode.OFF))
        for (side in listOf(OneHandedMode.LEFT, OneHandedMode.RIGHT)) {
            val narrow = KeyboardSize.backdropWidthPx(1080, density, side)
            // The same width the keyboard gives its keys (OneHandedController.apply).
            assertEquals(OneHanded.split(side, row, density).keysPx, narrow)
            assertTrue("$side: $narrow of $full", narrow < full)
        }
        val s = KeyboardStyle()
        assertTrue(KeyboardSize.backdropAspect(s, 1080, density, 0, OneHandedMode.LEFT) <
            KeyboardSize.backdropAspect(s, 1080, density, 0))
    }

    @Test
    fun `the taller art panel makes the whole keyboard 70 percent of the screen (#236)`() {
        // A 2400 px screen: the keyboard may take 1680 px; the toolbar and paddings take 200 of them.
        assertEquals(1480, KeyboardSize.tallerAreaPx(normalPx = 700, screenPx = 2400, aroundPx = 200))
        assertEquals(0.7f, KeyboardSize.TALLER_SCREEN_SHARE)
    }

    @Test
    fun `the taller art panel is never lower than the keys (#236)`() {
        // Landscape: 70 percent of a short screen is less than the keys already take.
        assertEquals(700, KeyboardSize.tallerAreaPx(normalPx = 700, screenPx = 1080, aroundPx = 200))
        assertEquals(700, KeyboardSize.tallerAreaPx(normalPx = 700, screenPx = 0, aroundPx = 0))
        assertEquals(700, KeyboardSize.tallerAreaPx(normalPx = 700, screenPx = 1000, aroundPx = 0))
    }

    @Test
    fun `taller keys, wider gaps and a navigation bar make the frame less wide for its height`() {
        val s = KeyboardStyle(heightPct = 100, gapDp = 4)
        val base = KeyboardSize.backdropAspect(s, 1080, 2.625f, 0)
        assertTrue(KeyboardSize.backdropAspect(s.copy(heightPct = 130), 1080, 2.625f, 0) < base)
        assertTrue(KeyboardSize.backdropAspect(s.copy(gapDp = 10), 1080, 2.625f, 0) < base)
        assertTrue(KeyboardSize.backdropAspect(s, 1080, 2.625f, 126) < base)
    }
}
