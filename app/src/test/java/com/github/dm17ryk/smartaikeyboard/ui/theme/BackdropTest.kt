package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The background gallery (#163): what is drawn, the keys that match it, and how it is saved. */
class BackdropTest {

    @Test
    fun `there are more than twenty built-in backgrounds in materials and moods`() {
        val builtIn = Backdrop.BUILT_IN
        assertTrue("${builtIn.size} built-in backgrounds", builtIn.size >= 20)
        assertTrue(builtIn.count { it.group == BackdropGroup.MATERIALS } >= 10)
        assertTrue(builtIn.count { it.group == BackdropGroup.MOODS } >= 8)
        assertEquals(Backdrop.entries.size, Backdrop.entries.map { it.title }.toSet().size)
        assertFalse(Backdrop.NONE.builtIn)
        assertFalse(Backdrop.PHOTO.builtIn)
    }

    @Test
    fun `every built-in background is drawn the same way every time`() {
        val seen = HashSet<List<Int>>()
        for (b in Backdrop.BUILT_IN) {
            val first = b.render(64, 40)
            assertArrayEquals(b.name, first, b.render(64, 40))
            assertTrue("${b.name} is opaque", first.all { it ushr 24 == 0xFF })
            assertTrue("${b.name} is not one flat color", first.toSet().size > 16)
            assertTrue("${b.name} looks like another background", seen.add(first.toList()))
        }
    }

    @Test
    fun `legends on the matching keys keep 4_5 to 1 over every pixel of every built-in background`() {
        val min = ThemeColors.MIN_CONTRAST
        for (b in Backdrop.BUILT_IN) {
            val t = BackdropKeys.forBackdrop(b)
            val pixels = b.render(240, 150) + b.highlights
            var worst = Double.MAX_VALUE
            for (px in pixels) {
                for (p in listOf(t.letter, t.function)) {
                    worst = minOf(worst, readable(p.legend, p, px))
                }
                worst = minOf(worst, readable(t.hint, t.letter, px))
            }
            assertTrue("${b.name}: worst legend contrast $worst", worst >= min)
            assertTrue("${b.name} Enter", ThemeColors.contrast(t.accent.legend, t.accent.top) >= min)
            assertTrue("${b.name} strip", ThemeColors.contrast(t.stripText, t.deck) >= min)
            assertTrue("${b.name} popup", ThemeColors.contrast(t.popupText, t.popup) >= min)
        }
    }

    @Test
    fun `background keys are plain glass, so the colors checked for contrast are the ones drawn`() {
        // The keycap draws no shading or gloss over a glass face (KeyPalette.glass), whatever the
        // key shape: the face and layered colors the contrast tests check are the final composite.
        val themes = Backdrop.BUILT_IN.map(BackdropKeys::forBackdrop) +
            listOf(0, 50, 85).map { BackdropKeys.forPhoto(0xFF808080.toInt(), it) }
        for (t in themes) {
            assertTrue("${t.id} letters", t.letter.glass)
            assertTrue("${t.id} letters by position", t.letterAt(2, 0.5f).glass)
            assertTrue("${t.id} function keys", t.function.glass)
        }
        // A gloss over the glass would have broken that: 45% white on the top half of the face.
        val gloss = 0x73 / 255f
        val dark = BackdropKeys.forBackdrop(Backdrop.EBONY)
        val face = BackdropKeys.over(dark.letter.top or (0xFF shl 24), (dark.letter.top ushr 24) / 255f, 0xFF000000.toInt())
        assertTrue(ThemeColors.contrast(dark.hint, BackdropKeys.over(0xFFFFFFFF.toInt(), gloss, face)) < ThemeColors.MIN_CONTRAST)
        // Solid themes keep their shape's shading and gloss.
        for (t in ThemeSides.EVERY_SIDE) for (p in listOf(t.letter, t.function, t.accent)) assertFalse("${t.id}", p.glass)
    }

    @Test
    fun `the keys let the background show through`() {
        for (b in Backdrop.BUILT_IN) {
            val alpha = (BackdropKeys.forBackdrop(b).letter.top ushr 24) / 255f
            assertTrue("${b.name} letter keys are solid ($alpha)", alpha < 0.95f)
        }
    }

    @Test
    fun `rimmed keys over a dark and a light background keep 4_5 to 1 on their metal rim`() {
        // A rimmed key's face is drawn on its metal rim, so the rim, not the background, is under it.
        val themes = listOf(Backdrop.EBONY, Backdrop.MARBLE).map(BackdropKeys::forBackdrop) +
            listOf(0, 85).map { BackdropKeys.forPhoto(0xFF808080.toInt(), it) }
        assertTrue(ThemeColors.isLight(BackdropKeys.forBackdrop(Backdrop.MARBLE).deck))
        assertFalse(ThemeColors.isLight(BackdropKeys.forBackdrop(Backdrop.EBONY).deck))
        for (t in themes) for (p in listOf(t.letter, t.function)) for (darken in listOf(0f, 0.12f)) {
            val face = p.rimmedFace(darken)
            assertEquals("${t.id} face is solid", 0xFF, face ushr 24)
            for (metal in Metal.entries) for (under in listOf(metal.light, metal.mid, metal.dark)) {
                val seen = BackdropKeys.over(face, (face ushr 24) / 255f, under)
                val c = ThemeColors.contrast(p.legend, seen)
                assertTrue("${t.id} ${metal.name}: legend contrast $c", c >= ThemeColors.MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `keys on the user's photo stay readable whatever the photo holds`() {
        val random = Random(163)
        val photo = IntArray(400) { random.nextInt() or (0xFF shl 24) } + intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt())
        for (dim in KeyboardStyle.PHOTO_DIM_RANGE step 5) for (tint in listOf(0xFF000000, 0xFFFFFFFF, 0xFF3366CC, 0xFFE0C090)) {
            val t = BackdropKeys.forPhoto(tint.toInt(), dim)
            val dimmed = photo.copyOf().also { PhotoEffects.dim(it, dim) }
            for (px in dimmed) {
                assertTrue("dim $dim tint $tint letter", readable(t.letter.legend, t.letter, px) >= ThemeColors.MIN_CONTRAST)
                assertTrue("dim $dim tint $tint function", readable(t.function.legend, t.function, px) >= ThemeColors.MIN_CONTRAST)
                assertTrue("dim $dim tint $tint hint", readable(t.hint, t.letter, px) >= ThemeColors.MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `a background and the photo settings survive a round trip through storage`() {
        val wood = KeyboardStyle().withBackdrop(Backdrop.WALNUT)
        assertEquals(wood, KeyboardStyle.fromMap(wood.toMap()))
        val photo = KeyboardStyle(photoZoomPct = 180, photoXPct = 20, photoYPct = 75, photoDimPct = 45, photoBlurPct = 60)
            .withNewPhoto(0xFF336699.toInt(), 1_700_000_000_123L).copy(photoZoomPct = 180).withPhotoDim(45)
        val back = KeyboardStyle.fromMap(photo.toMap())
        assertEquals(photo, back)
        assertEquals(BackdropKeys.PHOTO_ID, back.theme.id)
        assertEquals(1_700_000_000_123L, back.photoRev)
    }

    @Test
    fun `a new photo always changes the style, even with the same colors and frame`() {
        val first = KeyboardStyle().withNewPhoto(0xFF336699.toInt(), 10L)
        val second = first.withNewPhoto(0xFF336699.toInt(), 11L)
        assertNotEquals(first, second)
        assertNotEquals(BackdropSpec.of(first, 100, 60, first.photoRev), BackdropSpec.of(second, 100, 60, second.photoRev))
        // Built-in backgrounds do not depend on the photo.
        assertEquals(BackdropSpec.of(first.withBackdrop(Backdrop.FELT), 100, 60, 10L),
            BackdropSpec.of(second.withBackdrop(Backdrop.FELT), 100, 60, 11L))
    }

    @Test
    fun `unknown or out of range stored values fall back`() {
        val s = KeyboardStyle.fromMap(mapOf(
            KeyboardStyle.BACKDROP to "VELVET", KeyboardStyle.PHOTO_ZOOM to "9999", KeyboardStyle.PHOTO_DIM to "-5",
            KeyboardStyle.PHOTO_TINT to "zz", KeyboardStyle.THEME to BackdropKeys.PREFIX + "VELVET",
        ))
        assertEquals(Backdrop.NONE, s.backdrop)
        assertEquals(KeyboardStyle.PHOTO_ZOOM_RANGE.last, s.photoZoomPct)
        assertEquals(KeyboardStyle.PHOTO_DIM_RANGE.first, s.photoDimPct)
        assertEquals(KeyboardStyle().photoTint, s.photoTint)
        assertEquals(Themes.GRAPHITE, s.theme)
    }

    @Test
    fun `a background brings matching keys and replaces the case, and the other way round`() {
        val mine = KeyboardStyle(theme = Themes.SAGE, case = KeyboardCase.WOOD)
        val marble = mine.withBackdrop(Backdrop.MARBLE)
        assertEquals(KeyboardCase.NONE, marble.case)
        assertEquals(BackdropKeys.PREFIX + "MARBLE", marble.theme.id)
        val plain = marble.withBackdrop(Backdrop.NONE)
        assertEquals(Backdrop.NONE, plain.backdrop)
        assertEquals(Themes.GRAPHITE, plain.theme)
        assertEquals(Themes.SAGE, mine.copy(backdrop = Backdrop.CARBON).withBackdrop(Backdrop.NONE).theme)
        val cased = marble.withCase(KeyboardCase.ALUMINIUM)
        assertEquals(Backdrop.NONE, cased.backdrop)
        assertEquals(KeyboardCase.ALUMINIUM, cased.case)
        assertEquals(Backdrop.MARBLE, marble.withCase(KeyboardCase.NONE).backdrop)
        // Another theme keeps the background; a theme with its own case takes its place.
        assertEquals(Backdrop.MARBLE, marble.withTheme(Themes.OCEAN).backdrop)
        val skinWithCase = Themes.ALL.first { it.skin != null && it.skin.case != KeyboardCase.NONE }
        assertEquals(Backdrop.NONE, marble.withTheme(skinWithCase).backdrop)
    }

    @Test
    fun `dimming the photo darkens its keys' worst case and a new photo is framed whole`() {
        val s = KeyboardStyle().withNewPhoto(0xFF808080.toInt(), 1L).copy(photoZoomPct = 250, photoXPct = 10)
        val dimmer = s.withPhotoDim(80)
        assertNotEquals(s.theme, dimmer.theme)
        val again = dimmer.withNewPhoto(0xFF204060.toInt(), 2L)
        assertEquals(100, again.photoZoomPct)
        assertEquals(50, again.photoXPct)
        assertEquals(Backdrop.PHOTO, again.backdrop)
        // A theme of the user's own is not replaced by dimming.
        assertEquals(Themes.PAPER, s.withTheme(Themes.PAPER).withPhotoDim(10).theme)
    }

    /** Contrast of [legend] on glass key [p] over background pixel [px], on the face and where it lies over the side. */
    private fun readable(legend: Int, p: KeyPalette, px: Int): Double {
        fun glass(c: Int, bg: Int) = BackdropKeys.over(c or (0xFF shl 24), (c ushr 24) / 255f, bg)
        val face = glass(p.top, px)
        val layered = glass(p.top, glass(p.side, px))
        return minOf(ThemeColors.contrast(legend, face), ThemeColors.contrast(legend, layered))
    }
}
