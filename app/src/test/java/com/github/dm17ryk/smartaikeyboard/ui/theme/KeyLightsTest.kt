package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyLightsTest {

    private fun alpha(c: Int) = c ushr 24

    @Test
    fun `normal is dark and static does not change over time`() {
        assertEquals(0, KeyLights.light(LightEffect.NONE, 0.5f, 0.5f, 1000))
        assertEquals(KeyLights.light(LightEffect.STATIC, 0.3f, 0.5f, 0), KeyLights.light(LightEffect.STATIC, 0.3f, 0.5f, 99_999))
    }

    @Test
    fun `animated effects change over time`() {
        for (e in LightEffect.entries.filter { it.animated }) {
            val frames = (0 until 40).map { i -> (0..9).map { k -> KeyLights.light(e, k / 9f, (k % 3) / 2f, i * 97L) } }.toSet()
            assertTrue("$e should move", frames.size > 1)
        }
    }

    @Test
    fun `every lit color has a non-zero alpha`() {
        val presses = listOf(LightPress(0.5f, 0.5f, 100))
        for (e in LightEffect.entries) for (t in longArrayOf(0, 150, 400, 5000)) for (i in 0..10) for (j in 0..4) {
            val c = KeyLights.light(e, i / 10f, j / 4f, t, presses)
            if (c != 0) assertTrue("$e lights with zero alpha", alpha(c) > 0)
        }
    }

    @Test
    fun `reactive lights the pressed key and fades`() {
        val p = listOf(LightPress(0.2f, 0.3f, 1000))
        val fresh = alpha(KeyLights.light(LightEffect.REACTIVE, 0.2f, 0.3f, 1050, p))
        val later = alpha(KeyLights.light(LightEffect.REACTIVE, 0.2f, 0.3f, 1600, p))
        assertTrue(fresh > later && later > 0)
        assertEquals(0, KeyLights.light(LightEffect.REACTIVE, 0.8f, 0.3f, 1050, p))
        assertEquals(0, KeyLights.light(LightEffect.REACTIVE, 0.2f, 0.3f, 1000 + KeyLights.PRESS_LIFE_MS + 1, p))
        assertTrue(KeyLights.anyAlive(p, 1500))
        assertTrue(!KeyLights.anyAlive(p, 3000))
    }

    @Test
    fun `time stays precise after weeks of uptime`() {
        val month = 30L * 24 * 3600 * 1000
        val hues = (0 until 31).map { KeyLights.light(LightEffect.SPIRAL, 0.5f, 0.4f, month + it * 33L) }.toSet()
        assertTrue("only ${hues.size} distinct frames", hues.size > 20)
        assertEquals(KeyLights.cycle(month + 1234, 3000), KeyLights.cycle(1234 + month % 3000, 3000), 1e-6f)
    }

    @Test
    fun `lit legends stay readable on every theme and every light`() {
        for (t in Themes.ALL) for (p in listOf(t.letter, t.function, t.accent)) for (hue in 0 until 360 step 15) {
            val light = KeyLights.color(hue.toFloat(), 1f)
            val c = ThemeColors.contrast(KeyLights.litLegend(p, light), KeyLights.litFace(p.top, light))
            assertTrue("${t.id} hue $hue contrast $c", c >= ThemeColors.MIN_CONTRAST)
        }
    }

    @Test
    fun `white is one steady color on every key and keeps legends readable`() {
        val white = KeyLights.light(LightEffect.WHITE, 0f, 0f, 0)
        assertEquals(0xFF, alpha(white))
        assertEquals(white, KeyLights.light(LightEffect.WHITE, 0.9f, 0.7f, 99_999))
        for (t in Themes.ALL) for (p in listOf(t.letter, t.function, t.accent)) {
            val c = ThemeColors.contrast(KeyLights.litLegend(p, white), KeyLights.litFace(p.top, white))
            assertTrue("${t.id} contrast $c", c >= ThemeColors.MIN_CONTRAST)
        }
    }

    /** Full-intensity lights of every kind: hues, the warm white, and effect lights at a few places and times. */
    private fun someLights(): List<Int> {
        val presses = listOf(LightPress(0.5f, 0.5f, 0))
        val effects = listOf(LightEffect.STATIC, LightEffect.WHITE, LightEffect.WAVE, LightEffect.WATERFALL, LightEffect.SPECTRUM,
            LightEffect.REACTIVE, LightEffect.RIPPLE, LightEffect.STARLIGHT, LightEffect.RAIN, LightEffect.FIRE)
        val fromEffects = effects.flatMap { e -> (0..4).map { i -> KeyLights.light(e, i / 4f, 0.5f, 50L + i * 300, presses) } }
        return ((0 until 360 step 30).map { KeyLights.color(it.toFloat(), 1f) } + fromEffects).filter { it != 0 }
    }

    @Test
    fun `a dimmed backlight stays dim under every light`() {
        for (t in Themes.ALL) for (p in listOf(t.letter, t.function, t.accent)) for (light in someLights()) {
            val c = ThemeColors.contrast(KeyLights.backlitLegend(p, light, 0), KeyLights.litFace(p.top, light))
            assertTrue("${t.id} light ${Integer.toHexString(light)} contrast $c", c < 1.6)
        }
    }

    @Test
    fun `from neutral up the backlight lights legends as before`() {
        for (t in Themes.ALL) for (p in listOf(t.letter, t.function, t.accent)) for (pct in listOf(50, 75, 100)) {
            val backlit = p.copy(legend = Backlight.legend(p.top, p.legend, pct))
            for (light in someLights()) assertEquals(KeyLights.litLegend(backlit, light), KeyLights.backlitLegend(p, light, pct))
        }
    }

    @Test
    fun `with no light the legend is the backlit one`() {
        for (t in Themes.ALL) for (pct in listOf(0, 25, 50, 75, 100)) {
            val p = t.letter
            assertEquals(Backlight.legend(p.top, p.legend, pct), KeyLights.backlitLegend(p, 0, pct))
        }
    }

    @Test
    fun `ripple spreads outward from the press`() {
        val p = listOf(LightPress(0.5f, 0.5f, 0))
        val nearEarly = alpha(KeyLights.light(LightEffect.RIPPLE, 0.55f, 0.5f, 50, p))
        val farEarly = alpha(KeyLights.light(LightEffect.RIPPLE, 0.9f, 0.5f, 50, p))
        val farLater = alpha(KeyLights.light(LightEffect.RIPPLE, 0.9f, 0.5f, 380, p))
        assertTrue(nearEarly > farEarly)
        assertTrue(farLater > farEarly)
    }

    @Test
    fun `fire is hotter at the bottom and effects are stored by name`() {
        assertTrue(alpha(KeyLights.light(LightEffect.FIRE, 0.5f, 1f, 500)) > alpha(KeyLights.light(LightEffect.FIRE, 0.5f, 0f, 500)))
        assertEquals(LightEffect.WAVE, LightEffect.byName("WAVE"))
        assertEquals(LightEffect.NONE, LightEffect.byName("DISCO"))
        assertNotEquals(0, KeyLights.color(120f, 1f))
        assertEquals(0, KeyLights.color(120f, 0f))
    }
}
