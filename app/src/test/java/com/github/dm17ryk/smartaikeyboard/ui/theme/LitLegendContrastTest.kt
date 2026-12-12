package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Legends under the key light are judged against the face as the keycap draws it (#48 review). */
class LitLegendContrastTest {

    private val white = 0xFFFFFFFF.toInt()
    private val contrast = ThemeColors::contrast

    /** The face under the legend as KeycapDrawable paints it: darkened while pressed, then the glow ramp at mid-height. */
    private fun drawnFace(p: KeyPalette, light: Int, down: Boolean): Int {
        val base = if (down) ThemeColors.mix(p.top, p.side, 0.12f) else p.top
        return ThemeColors.mix(base, light, (light ushr 24) / 255f * KeyLights.glow(0.5f))
    }

    @Test
    fun `the face under the legend is the one the keycap draws`() {
        // The ramp: 75% at the bottom, 25% at 45% up, none at the top; about 23% where the legend sits.
        assertEquals(0.75f, KeyLights.glow(0f), 1e-6f)
        assertEquals(0.25f, KeyLights.glow(0.45f), 1e-6f)
        assertEquals(0f, KeyLights.glow(1f), 1e-6f)
        assertEquals(0.227f, KeyLights.glow(0.5f), 0.001f)
        // Graphite pressed under white: about #646462, as the review measured.
        assertEquals(0xFF646462.toInt(), KeyLights.litFace(Themes.GRAPHITE.letter, white, down = true))
        for (down in listOf(false, true)) {
            assertEquals(drawnFace(Themes.GRAPHITE.letter, white, down), KeyLights.litFace(Themes.GRAPHITE.letter, white, down))
        }
    }

    @Test
    fun `a pressed Graphite letter under a white swatch stays readable`() {
        // Flat keys, white pressed-key color, backlight at 50%: the face is about #646462 under the legend.
        val p = Themes.GRAPHITE.letter
        val face = drawnFace(p, white, down = true)
        val c = contrast(KeyLights.backlitLegend(p, white, Backlight.NEUTRAL, down = true), face)
        assertTrue("contrast $c", c >= ThemeColors.MIN_CONTRAST)
    }

    @Test
    fun `Retro Shift kept lit by a white swatch stays readable`() {
        val p = Themes.RETRO.function
        val face = drawnFace(p, white, down = false)
        val c = contrast(KeyLights.backlitLegend(p, white, Backlight.NEUTRAL, down = false, strengthPct = 100), face)
        assertTrue("contrast $c", c >= ThemeColors.MIN_CONTRAST)
    }

    @Test
    fun `every legend stays readable under every swatch, pressed or not`() {
        for (t in ThemeSides.EVERY_SIDE) for (p in listOf(t.letter, t.function, t.accent)) for (swatch in PressColors.SWATCHES) {
            for (down in listOf(false, true)) for (pct in listOf(50, 75, 100)) {
                val c = contrast(KeyLights.backlitLegend(p, swatch, pct, down), drawnFace(p, swatch, down))
                assertTrue("${t.id} ${Integer.toHexString(swatch)} down $down backlight $pct: $c", c >= ThemeColors.MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `function keys keep their legend strength under the light`() {
        val p = Themes.RETRO.function
        for (pct in listOf(0, 50, 100)) for (strength in listOf(0, 30, 100)) {
            // No light: exactly the legend the key is built with.
            assertEquals(Backlight.functionLegend(p.top, p.legend, strength, pct), KeyLights.backlitLegend(p, 0, pct, strengthPct = strength))
        }
        val face = drawnFace(p, white, down = false)
        val full = contrast(KeyLights.backlitLegend(p, white, Backlight.NEUTRAL, strengthPct = 100), face)
        val weak = contrast(KeyLights.backlitLegend(p, white, Backlight.NEUTRAL, strengthPct = 30), face)
        assertTrue("full $full, weak $weak", weak < full)
        assertTrue("weak $weak", weak > 1.0)
    }

    @Test
    fun `a dimmed backlight stays dim on a pressed key`() {
        for (t in ThemeSides.EVERY_SIDE) for (p in listOf(t.letter, t.function)) {
            val c = contrast(KeyLights.backlitLegend(p, white, 0, down = true), drawnFace(p, white, down = true))
            assertTrue("${t.id} $c", c < 1.6)
        }
    }

    @Test
    fun `every swatch has a name`() {
        assertEquals(PressColors.SWATCHES.size, PressColors.SWATCH_NAMES.size)
        assertEquals(PressColors.SWATCH_NAMES.size, PressColors.SWATCH_NAMES.toSet().size)
        assertEquals("Sky blue", PressColors.SWATCH_NAMES[PressColors.DEFAULT_SWATCH])
        assertEquals("White", PressColors.SWATCH_NAMES[PressColors.SWATCHES.indexOf(white)])
    }
}
