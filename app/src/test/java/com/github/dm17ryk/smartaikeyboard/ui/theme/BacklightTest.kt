package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The legend backlight and the function-key legend strength (#161), and how they are stored. */
class BacklightTest {

    private fun alpha(c: Int) = c ushr 24

    private val darkTop = 0xFF2A2D33.toInt()
    private val darkLegend = 0xFFC8CCD2.toInt()
    private val lightTop = 0xFFF2F2F2.toInt()
    private val lightLegend = 0xFF222222.toInt()

    @Test
    fun `backlight at 50 percent keeps the theme's legends`() {
        assertEquals(darkLegend, Backlight.legend(darkTop, darkLegend, 50))
        assertEquals(lightLegend, Backlight.legend(lightTop, lightLegend, 50))
        assertEquals(0, Backlight.glow(darkTop, darkLegend, 50))
        assertEquals(0f, Backlight.glowRadiusDp(50), 0f)
        assertEquals(0f, Backlight.glowRadiusDp(0), 0f)
    }

    @Test
    fun `backlight at 100 percent is whiter, glows, and stays readable`() {
        val bright = Backlight.legend(darkTop, darkLegend, 100)
        assertTrue(ThemeColors.luminance(bright) > ThemeColors.luminance(darkLegend))
        assertTrue(ThemeColors.contrast(bright, darkTop) >= ThemeColors.MIN_CONTRAST)
        assertTrue(alpha(Backlight.glow(darkTop, bright, 100)) > 0)
        assertTrue(Backlight.glowRadiusDp(100) > Backlight.glowRadiusDp(60))
        // On light keys the legend stays readable and there is no glow to smudge it.
        assertTrue(ThemeColors.contrast(Backlight.legend(lightTop, lightLegend, 100), lightTop) >= ThemeColors.MIN_CONTRAST)
        assertEquals(0, Backlight.glow(lightTop, lightLegend, 100))
    }

    @Test
    fun `backlight at 100 percent keeps every theme's legends readable`() {
        for (t in ThemeSides.EVERY_SIDE) for (p in listOf(t.letter, t.function, t.accent)) {
            val c = Backlight.legend(p.top, p.legend, 100)
            assertTrue("${t.id} ${ThemeColors.contrast(c, p.top)}", ThemeColors.contrast(c, p.top) >= ThemeColors.MIN_CONTRAST)
        }
    }

    @Test
    fun `backlight at 0 percent fades the legends almost into the key`() {
        val off = Backlight.legend(darkTop, darkLegend, 0)
        assertTrue(ThemeColors.contrast(off, darkTop) < 1.6)
        val dim = Backlight.legend(darkTop, darkLegend, 25)
        assertTrue(ThemeColors.contrast(dim, darkTop) in ThemeColors.contrast(off, darkTop)..ThemeColors.contrast(darkLegend, darkTop))
    }

    @Test
    fun `function key legend strength blends the legend into the key`() {
        val full = Backlight.functionLegend(darkTop, darkLegend, 100, 50)
        val half = Backlight.functionLegend(darkTop, darkLegend, 50, 50)
        val none = Backlight.functionLegend(darkTop, darkLegend, 0, 50)
        assertEquals(darkLegend, full)
        val c = { x: Int -> ThemeColors.contrast(x, darkTop) }
        assertTrue(c(full) > c(half) && c(half) > c(none))
        assertTrue(c(none) < 1.5)
        // A bright backlight does not undo a weak function legend.
        assertTrue(c(Backlight.functionLegend(darkTop, darkLegend, 0, 100)) < 1.8)
    }

    @Test
    fun `backlight settings are stored, clamped, and old settings load the defaults`() {
        val style = KeyboardStyle(lighting = LightingStyle(backlightPct = 80, functionLegendPct = 30))
        assertEquals(style, KeyboardStyle.fromMap(style.toMap()))
        assertEquals(LightingStyle(), KeyboardStyle.fromMap(emptyMap()).lighting)
        val broken = LightingStyle.fromMap(mapOf(LightingStyle.BACKLIGHT to "300", LightingStyle.FUNCTION_LEGEND to "-4"))
        assertEquals(100, broken.backlightPct)
        assertEquals(0, broken.functionLegendPct)
        assertEquals(Backlight.NEUTRAL, LightingStyle().backlightPct)
        assertEquals(100, LightingStyle().functionLegendPct)
    }
}
