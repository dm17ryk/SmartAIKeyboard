package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The simulator's keys sit where the corrector's [com.github.dm17ryk.smartaikeyboard.engine.KeyGeometry] puts them (#297). */
class SimKeyboardTest {

    private val eps = 1e-9

    @Test
    fun `every key centre is the corrector's, with and without Shift`() {
        for (lang in TestData.shippedLanguages) {
            val sim = SimLanguage.load(lang).keyboard()
            val geometry = TestData.geometry(lang)
            for (ch in sim.letters) {
                val (sx, sy) = sim.center(ch)!!
                val (gx, gy) = geometry.center(ch)!!
                assertEquals("$lang '$ch' x", gx, sx, eps)
                assertEquals("$lang '$ch' y", gy, sy, eps)
            }
        }
    }

    @Test
    fun `hebrew letters start at the left edge and Delete takes the last place`() {
        val he = SimLanguage.load("he").keyboard()
        assertNull(he.shift)
        assertEquals(0.0, he.lastRowStart, eps)
        assertEquals(9.0, he.lastRowEnd, eps)
        assertEquals(9.5, he.delete.first, eps)
        assertEquals(1.0, he.keyWidth('ז')!!, eps)
    }

    @Test
    fun `english keeps Shift and Delete of one and a half keys`() {
        val en = SimLanguage.load("en").keyboard()
        assertNotNull(en.shift)
        assertEquals(SimKeyboard.EDGE_KEYS_WIDTH, en.lastRowStart, eps)
        assertEquals(en.width - SimKeyboard.EDGE_KEYS_WIDTH, en.lastRowEnd, eps)
        assertEquals(en.width - SimKeyboard.EDGE_KEYS_WIDTH / 2, en.delete.first, eps)
    }
}
