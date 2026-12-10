package com.github.dm17ryk.smartaikeyboard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupCellWidthTest {

    @Test
    fun `a letter key's grid keeps the key width`() {
        assertEquals(100, popupCellWidth(keyWidth = 100, minCell = 90, available = 1000, columns = 5))
    }

    @Test
    fun `a narrow key gets the minimum cell`() {
        assertEquals(90, popupCellWidth(keyWidth = 60, minCell = 90, available = 1000, columns = 5))
    }

    @Test
    fun `a wide pad key's grid shrinks to fit the screen`() {
        // A phone pad key is about a quarter of a 1080 px screen; five columns of that would be 1350 px.
        val cell = popupCellWidth(keyWidth = 270, minCell = 90, available = 1040, columns = 5)
        assertEquals(208, cell)
        assertTrue(5 * cell <= 1040)
    }

    @Test
    fun `fewer options keep the full key width when they fit`() {
        assertEquals(270, popupCellWidth(keyWidth = 270, minCell = 90, available = 1040, columns = 2))
    }
}
