package com.github.dm17ryk.smartaikeyboard.ui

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
    fun `taller keys, wider gaps and a navigation bar make the frame less wide for its height`() {
        val s = KeyboardStyle(heightPct = 100, gapDp = 4)
        val base = KeyboardSize.backdropAspect(s, 1080, 2.625f, 0)
        assertTrue(KeyboardSize.backdropAspect(s.copy(heightPct = 130), 1080, 2.625f, 0) < base)
        assertTrue(KeyboardSize.backdropAspect(s.copy(gapDp = 10), 1080, 2.625f, 0) < base)
        assertTrue(KeyboardSize.backdropAspect(s, 1080, 2.625f, 126) < base)
    }
}
