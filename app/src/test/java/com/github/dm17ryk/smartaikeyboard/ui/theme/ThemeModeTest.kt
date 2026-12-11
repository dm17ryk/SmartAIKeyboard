package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(ThemeMode.SYSTEM, KeyboardStyle.fromMap(mapOf(KeyboardStyle.THEME to "sage")).themeMode)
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
    fun `a theme without a light and dark pair keeps its own colors`() {
        for (mode in listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)) for (night in listOf(false, true)) {
            assertSame(Themes.SAGE, ThemeModes.resolve(Themes.SAGE, mode, night))
            assertSame(Themes.OCEAN, ThemeModes.resolve(Themes.OCEAN, mode, night))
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
        for (t in Themes.ALL.filter { it.dark }.map(ThemeModes::amoled)) {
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

    private companion object {
        const val MIN_CONTRAST = 4.5
    }
}
