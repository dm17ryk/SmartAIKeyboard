package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    private val black = 0xFF000000.toInt()

    @Test
    fun `a fresh install defaults to System, and an unknown stored mode falls back to System`() {
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle().themeMode)
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(emptyMap()).themeMode)
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME_MODE to "SEPIA")).themeMode)
        val graphiteSepia = mapOf(KeyboardStyle.THEME to "graphite", KeyboardStyle.THEME_MODE to "SEPIA")
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(graphiteSepia).themeMode)
    }

    @Test
    fun `a saved Graphite without a mode still draws Graphite on a light phone`() {
        val old = KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "graphite"))
        assertEquals(ThemeMode.DARK, old.themeMode)
        assertEquals(Themes.GRAPHITE, old.shown(systemNight = false).theme)
        assertEquals(Themes.GRAPHITE, old.shown(systemNight = true).theme)
    }

    @Test
    fun `every theme saved before modes is drawn as it was, on light and dark phones`() {
        for (t in Themes.ALL) {
            val old = KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to t.id))
            for (night in listOf(false, true)) assertEquals("${t.id} night=$night", t, old.shown(night).theme)
        }
        assertEquals(ThemeMode.LIGHT, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "paper")).themeMode)
        assertEquals(ThemeMode.LIGHT, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "sage")).themeMode)
        assertEquals(ThemeMode.DARK, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "carbon")).themeMode)
        // An unknown id loads Graphite, and keeps it.
        assertEquals(Themes.GRAPHITE, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "gone")).shown(systemNight = false).theme)
        // The keys of a background follow the background, not the mode.
        assertEquals(ThemeMode.SYSTEM, ThemeModes.keepingLook(BackdropKeys.PHOTO_ID))
        // Material You followed the phone already: it keeps doing so.
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to DynamicTheme.ID)).themeMode)
    }

    @Test
    fun `a stored mode wins over the inferred one`() {
        val m = mapOf(KeyboardStyle.THEME to "graphite", KeyboardStyle.THEME_MODE to ThemeMode.SYSTEM.name)
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(m).themeMode)
    }

    @Test
    fun `every mode survives a round trip through storage`() {
        for (mode in ThemeMode.entries) {
            val style = KeyboardStyle(theme = Themes.SAGE, themeMode = mode)
            assertEquals(mode.name, mode.name, style.toMap()[KeyboardStyle.THEME_MODE])
            assertEquals(mode.name, style, KeyboardStyle.fromMap(style.toMap()))
        }
    }

    @Test
    fun `System follows the phone's dark mode`() {
        assertEquals(Themes.GRAPHITE, ThemeModes.resolve(Themes.PAPER, ThemeMode.SYSTEM, systemNight = true))
        assertEquals(Themes.PAPER, ThemeModes.resolve(Themes.PAPER, ThemeMode.SYSTEM, systemNight = false))
        assertEquals(Themes.PAPER, ThemeModes.resolve(Themes.GRAPHITE, ThemeMode.SYSTEM, systemNight = false))
        assertEquals(Themes.GRAPHITE, ThemeModes.resolve(Themes.GRAPHITE, ThemeMode.SYSTEM, systemNight = true))
    }

    @Test
    fun `Light and Dark force their side whatever the phone says`() {
        for (night in listOf(false, true)) {
            assertEquals(Themes.PAPER, ThemeModes.resolve(Themes.GRAPHITE, ThemeMode.LIGHT, night))
            assertEquals(Themes.PAPER, ThemeModes.resolve(Themes.PAPER, ThemeMode.LIGHT, night))
            assertEquals(Themes.GRAPHITE, ThemeModes.resolve(Themes.PAPER, ThemeMode.DARK, night))
            assertEquals(Themes.byId("ink"), ThemeModes.resolve(Themes.byId("snow"), ThemeMode.DARK, night))
            assertEquals(Themes.byId("cloud"), ThemeModes.resolve(Themes.byId("midnight"), ThemeMode.LIGHT, night))
        }
    }

    @Test
    fun `every theme follows the mode, in Light, Dark, AMOLED and System`() {
        for (t in Themes.ALL) for (night in listOf(false, true)) {
            for (mode in ThemeMode.entries) {
                val shown = ThemeModes.resolve(t, mode, night)
                assertEquals("${t.id} $mode night=$night", mode.night(night), shown.dark)
                if (ThemeModes.PAIRS.none { t.id in it.toList() }) assertEquals("${t.id} keeps its id", t.id, shown.id)
                if (mode == ThemeMode.AMOLED) assertEquals("${t.id} AMOLED", black, shown.deck)
            }
        }
    }

    @Test
    fun `Sage turns dark and Carbon light, each keeping its accent color`() {
        val sage = ThemeModes.resolve(Themes.SAGE, ThemeMode.DARK, systemNight = false)
        assertTrue(sage.dark)
        assertEquals("sage", sage.id)
        assertEquals("Sage", sage.name)
        assertEquals(Themes.SAGE.accent.top.hue(), sage.accent.top.hue(), HUE_SLACK)
        val carbon = ThemeModes.resolve(Themes.CARBON, ThemeMode.LIGHT, systemNight = true)
        assertFalse(carbon.dark)
        assertEquals("Carbon's blue Enter", Themes.CARBON.accent.top, carbon.accent.top)
        // System follows the phone, and a side asked for twice is the same side.
        assertSame(Themes.SAGE, ThemeModes.resolve(Themes.SAGE, ThemeMode.SYSTEM, systemNight = false))
        assertSame(sage, ThemeModes.resolve(Themes.SAGE, ThemeMode.SYSTEM, systemNight = true))
        assertSame(Themes.SAGE, ThemeModes.resolve(sage, ThemeMode.LIGHT, systemNight = true))
    }

    @Test
    fun `every gallery theme has a light and a dark side of one design`() {
        for (t in Themes.ALL) {
            val (light, dark) = requireNotNull(ThemeSides.of(t)) { "${t.id} has no other side" }
            assertFalse("${t.id} light side", light.dark)
            assertTrue("${t.id} dark side", dark.dark)
            assertTrue("${t.id} is one of its sides", t === light || t === dark)
        }
        assertEquals("one other side per theme outside the pairs",
            Themes.ALL.size - 2 * ThemeModes.PAIRS.size, ThemeSides.COUNTERPARTS.size)
        assertEquals("one other side per theme", ThemeSides.COUNTERPARTS.size, ThemeSides.COUNTERPARTS.map { it.id }.toSet().size)
        // Not a theme of its own: picked, saved and found under the gallery theme's id.
        for (o in ThemeSides.COUNTERPARTS) {
            val t = Themes.ALL.single { it.id == o.id }
            assertTrue("${o.id} is the other brightness", t.dark != o.dark)
            assertEquals(o.id, t.name, o.name)
            assertEquals(o.id, t.collection, o.collection)
            assertEquals(o.id, t.skin, o.skin)
            assertEquals(o.id, t.metal, o.metal)
            assertEquals(o.id, t.morph, o.morph)
            assertEquals(o.id, t.spread, o.spread)
            assertEquals(o.id, t.letters.size, o.letters.size)
        }
        assertNull(ThemeSides.of(Themes.GRAPHITE.copy(id = BackdropKeys.PHOTO_ID)))
    }

    @Test
    fun `every other side keeps its theme's accent hue`() {
        for (o in ThemeSides.COUNTERPARTS) {
            val t = Themes.ALL.single { it.id == o.id }
            // A grey accent (white, black, chrome) has no hue to keep.
            if (t.accent.top.saturation() < GREY || o.accent.top.saturation() < GREY) continue
            val d = abs(t.accent.top.hue() - o.accent.top.hue()).let { min(it, 360f - it) }
            assertTrue("${o.id}: accent hue moved by $d degrees", d <= HUE_SLACK)
        }
    }

    @Test
    fun `every pair is a light and a dark theme that exist`() {
        for ((light, dark) in ThemeModes.PAIRS) {
            val l = Themes.ALL.single { it.id == light }
            val d = Themes.ALL.single { it.id == dark }
            assertFalse(light, l.dark)
            assertTrue(dark, d.dark)
        }
        val ids = ThemeModes.PAIRS.flatMap { listOf(it.first, it.second) }
        assertEquals("a theme is in one pair only", ids.size, ids.toSet().size)
    }

    @Test
    fun `AMOLED shows the dark side with a pure black background and darker keys, legends unchanged`() {
        for (night in listOf(false, true)) {
            val t = ThemeModes.resolve(Themes.PAPER, ThemeMode.AMOLED, night)
            val g = Themes.GRAPHITE
            assertEquals(g.id, t.id)
            assertEquals(black, t.deck)
            assertTrue(ThemeColors.luminance(t.letter.top) < ThemeColors.luminance(g.letter.top))
            assertTrue(ThemeColors.luminance(t.function.top) < ThemeColors.luminance(g.function.top))
            assertEquals(ThemeColors.darken(g.letter.top, ThemeModes.AMOLED_KEY_DARKEN), t.letter.top)
            assertEquals(g.letter.legend, t.letter.legend)
            assertEquals(g.function.legend, t.function.legend)
            assertEquals("Enter keeps the theme's accent", g.accent, t.accent)
        }
    }

    @Test
    fun `AMOLED leaves light themes, bright keys and background keys alone`() {
        assertSame(Themes.SAGE, ThemeModes.amoled(Themes.SAGE))
        val bright = KeyPalette(0xFFF0F0F0.toInt(), 0xFFB0B0B0.toInt(), 0xFF101010.toInt())
        val mixed = Themes.GRAPHITE.copy(letter = bright)
        assertEquals(bright, ThemeModes.amoled(mixed).letter)
        val glass = Themes.GRAPHITE.copy(id = BackdropKeys.PREFIX + "test")
        assertSame(glass, ThemeModes.amoled(glass))
    }

    @Test
    fun `AMOLED keeps every text of every dark theme readable`() {
        for (t in ThemeSides.EVERY_SIDE.filter { it.dark }.map(ThemeModes::amoled)) {
            assertEquals(t.id, black, t.deck)
            for ((name, p) in listOf("letter" to t.letter, "function" to t.function, "accent" to t.accent)) {
                assertTrue("${t.id} $name", ThemeColors.contrast(p.legend, p.top) >= MIN_CONTRAST)
            }
            assertTrue("${t.id} strip", ThemeColors.contrast(t.stripText, t.deck) >= MIN_CONTRAST)
            for (row in 0..4) for (step in 0..20) {
                val p = t.letterAt(row, step / 20f)
                assertTrue("${t.id} row $row x $step legend", ThemeColors.contrast(p.legend, p.top) >= MIN_CONTRAST)
                assertTrue("${t.id} row $row x $step hint", ThemeColors.contrast(t.hintFor(p), p.top) >= MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `the shown style changes with the mode, the stored choice does not`() {
        val style = KeyboardStyle(theme = Themes.PAPER, themeMode = ThemeMode.DARK)
        val shown = style.shown(systemNight = false)
        assertEquals(Themes.GRAPHITE, shown.theme)
        assertEquals(style.copy(theme = Themes.GRAPHITE), shown)
        assertEquals("paper", style.toMap()[KeyboardStyle.THEME])
    }

    /** HSL hue of an ARGB color, 0..360. */
    private fun Int.hue(): Float {
        val r = (this shr 16 and 0xFF) / 255f; val g = (this shr 8 and 0xFF) / 255f; val b = (this and 0xFF) / 255f
        val hi = max(r, max(g, b)); val lo = min(r, min(g, b)); val d = hi - lo
        if (d == 0f) return 0f
        val h = when (hi) {
            r -> ((g - b) / d).mod(6f)
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        return h * 60
    }

    /** HSL saturation of an ARGB color, 0..1. */
    private fun Int.saturation(): Float {
        val r = (this shr 16 and 0xFF) / 255f; val g = (this shr 8 and 0xFF) / 255f; val b = (this and 0xFF) / 255f
        val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
        val l = (hi + lo) / 2
        return if (hi == lo) 0f else (hi - lo) / (1 - abs(2 * l - 1))
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
        /** How far an other side's accent may move around the color wheel, in degrees. */
        const val HUE_SLACK = 20f
        /** Below this saturation an accent counts as grey. */
        const val GREY = 0.15f
    }
}
