package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardThemeTest {

    @Test
    fun `every legend is readable on its key`() {
        for (t in Themes.ALL) {
            for ((name, p) in listOf("letter" to t.letter, "function" to t.function, "accent" to t.accent)) {
                val c = contrast(p.legend, p.top)
                assertTrue("${t.id} $name legend contrast $c", c >= MIN_CONTRAST)
            }
            assertTrue("${t.id} hint contrast", contrast(t.hint, t.letter.top) >= MIN_CONTRAST)
            assertTrue("${t.id} strip text contrast", contrast(t.stripText, t.deck) >= MIN_CONTRAST)
            assertTrue("${t.id} popup text contrast", contrast(t.popupText, t.popup) >= MIN_CONTRAST)
        }
    }

    @Test
    fun `theme ids are unique and unknown ids fall back`() {
        assertEquals(Themes.ALL.size, Themes.ALL.map { it.id }.toSet().size)
        assertEquals(Themes.GRAPHITE, Themes.byId("no-such-theme"))
        assertEquals(Themes.PAPER, Themes.byId("paper"))
    }

    @Test
    fun `style survives a round trip through storage`() {
        val style = KeyboardStyle(Themes.SAGE, KeyShape.PILL, heightPct = 120, legendPct = 90, springPct = 30,
            gapDp = 6, uppercaseLegends = true, showHints = false, keyPreview = false)
        assertEquals(style, KeyboardStyle.fromMap(style.toMap()))
    }

    @Test
    fun `broken stored values fall back or are clamped`() {
        val style = KeyboardStyle.fromMap(mapOf(
            KeyboardStyle.THEME to "gone", KeyboardStyle.SHAPE to "TRIANGLE",
            KeyboardStyle.HEIGHT to "999", KeyboardStyle.SPRING to "abc", KeyboardStyle.HINTS to "maybe",
        ))
        assertEquals(KeyboardStyle().theme, style.theme)
        assertEquals(KeyboardStyle().shape, style.shape)
        assertEquals(KeyboardStyle.HEIGHT_RANGE.last, style.heightPct)
        assertEquals(KeyboardStyle().springPct, style.springPct)
        assertEquals(KeyboardStyle().showHints, style.showHints)
    }

    @Test
    fun `a snappier spring releases faster`() {
        assertTrue(KeyboardStyle.releaseMs(100) < KeyboardStyle.releaseMs(0))
        assertTrue(KeyboardStyle.releaseMs(100) > 0)
    }

    /** WCAG 2 contrast ratio. */
    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(argb: Int): Double {
        fun ch(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
    }
}
