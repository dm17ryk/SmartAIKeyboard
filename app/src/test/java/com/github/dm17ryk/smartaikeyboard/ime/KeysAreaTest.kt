package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.ime.KeysArea.Shows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysAreaTest {

    @Test
    fun `what the area shows`() {
        assertEquals(Shows.NOTHING, KeysArea.shows(0, openPanelShown = false, panelShown = false))
        assertEquals(Shows.KEYS, KeysArea.shows(5, openPanelShown = false, panelShown = false))
        assertEquals(Shows.OPEN_PANEL, KeysArea.shows(1, openPanelShown = true, panelShown = true))
        assertEquals(Shows.OTHER_PANEL, KeysArea.shows(1, openPanelShown = false, panelShown = true))
    }

    @Test
    fun `with no panel open only the keys may show`() {
        assertFalse(KeysArea.needsKeys(panelOpen = false, Shows.KEYS))
        assertTrue(KeysArea.needsKeys(panelOpen = false, Shows.NOTHING))
        assertTrue(KeysArea.needsKeys(panelOpen = false, Shows.OTHER_PANEL))
        assertTrue(KeysArea.needsKeys(panelOpen = false, Shows.OPEN_PANEL))
    }

    @Test
    fun `an open panel must be the one on screen`() {
        assertFalse(KeysArea.needsKeys(panelOpen = true, Shows.OPEN_PANEL))
        assertTrue(KeysArea.needsKeys(panelOpen = true, Shows.KEYS))
        assertTrue(KeysArea.needsKeys(panelOpen = true, Shows.NOTHING))
        assertTrue(KeysArea.needsKeys(panelOpen = true, Shows.OTHER_PANEL))
    }

    @Test
    fun `the entrance plays on keys only`() {
        assertTrue(KeysArea.canPlayEntrance(Shows.KEYS))
        assertFalse(KeysArea.canPlayEntrance(Shows.OPEN_PANEL))
        assertFalse(KeysArea.canPlayEntrance(Shows.OTHER_PANEL))
        assertFalse(KeysArea.canPlayEntrance(Shows.NOTHING))
    }

    @Test
    fun `keys there to see are not empty`() {
        assertNull(KeysArea.emptyReason(rows = 5, heightPx = 700, keys = 44, hiddenKeys = 0))
    }

    @Test
    fun `an area that shows nothing says why`() {
        assertEquals("noRows", KeysArea.emptyReason(rows = 0, heightPx = 700, keys = 0, hiddenKeys = 0))
        assertEquals("noHeight", KeysArea.emptyReason(rows = 5, heightPx = 0, keys = 44, hiddenKeys = 0))
        assertEquals("noKeys", KeysArea.emptyReason(rows = 5, heightPx = 700, keys = 0, hiddenKeys = 0))
        // Keys left transparent (#286): all of them, or only some.
        assertEquals("hidden", KeysArea.emptyReason(rows = 5, heightPx = 700, keys = 44, hiddenKeys = 44))
        assertEquals("hidden", KeysArea.emptyReason(rows = 5, heightPx = 700, keys = 44, hiddenKeys = 1))
    }
}
