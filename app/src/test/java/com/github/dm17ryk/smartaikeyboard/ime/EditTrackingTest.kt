package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When the keyboard may mark a word as the composing region by absolute offsets ([regionCursor]). */
class EditTrackingTest {

    @Test
    fun `a fresh collapsed cursor is used`() {
        assertEquals(12, regionCursor(fresh = true, selStart = 12, selEnd = 12, count = 5, reported = null))
        assertEquals(12, regionCursor(fresh = true, selStart = 12, selEnd = 12, count = 12, reported = 12))
    }

    @Test
    fun `a cursor reported before our last edit is not used`() {
        assertNull(regionCursor(fresh = false, selStart = 12, selEnd = 12, count = 5, reported = null))
    }

    @Test
    fun `a cursor the editor places elsewhere right now is not used`() {
        // An update for an earlier edit is still on its way.
        assertNull(regionCursor(fresh = true, selStart = 12, selEnd = 12, count = 5, reported = 13))
        assertNull(regionCursor(fresh = true, selStart = 12, selEnd = 12, count = 5, reported = -1))
    }

    @Test
    fun `a selection or a word longer than the text before the cursor is not used`() {
        assertNull(regionCursor(fresh = true, selStart = 10, selEnd = 12, count = 5, reported = null))
        assertNull(regionCursor(fresh = true, selStart = 3, selEnd = 3, count = 5, reported = null))
        assertNull(regionCursor(fresh = true, selStart = -1, selEnd = -1, count = 1, reported = null))
        assertNull(regionCursor(fresh = true, selStart = 3, selEnd = 3, count = 0, reported = null))
    }
}
