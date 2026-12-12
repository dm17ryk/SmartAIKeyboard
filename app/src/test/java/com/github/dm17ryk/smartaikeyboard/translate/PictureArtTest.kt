package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.translate.PictureArt.Mode
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PictureArtTest {

    /** A [w]×[h] picture whose pixel brightness is [value] (0 black, 1 white). */
    private fun picture(w: Int, h: Int, value: (x: Int, y: Int) -> Float) =
        Luma(w, h, FloatArray(w * h) { i -> value(i % w, i / w) })

    /** White on the left to black on the right, in [w] even steps. */
    private fun gradient(w: Int, h: Int) = picture(w, h) { x, _ -> 1f - x.toFloat() / (w - 1) }

    private fun render(image: Luma, mode: Mode, width: Int, invert: Boolean = false, contrast: Float = 1f) =
        PictureArt.render(image, Options(mode, width, contrast, invert))

    // ------------------------------------------------------------------ brightness to characters

    @Test
    fun `the classic ramp goes from a space for white to an at sign for black`() {
        for (i in PictureArt.RAMP.indices) {
            assertEquals(PictureArt.RAMP[i], PictureArt.classicChar(i / (PictureArt.RAMP.length - 1f)))
        }
        assertEquals(' ', PictureArt.classicChar(-1f))
        assertEquals('@', PictureArt.classicChar(2f))
        assertEquals(" .:-=+*#%@", PictureArt.RAMP)
    }

    @Test
    fun `blocks go from a space to a full block`() {
        assertEquals(listOf(' ', '░', '▒', '▓', '█'), (0..4).map { PictureArt.blockChar(it / 4f) })
    }

    @Test
    fun `a classic gradient draws the whole ramp, and invert turns it around`() {
        val image = gradient(10, 10)
        // 10 columns of a square picture: 5 rows, as a cell is twice as tall as wide.
        assertEquals(List(5) { " .:-=+*#%@" }.joinToString("\n"), render(image, Mode.CLASSIC, 10))
        // The space at the end is trimmed.
        assertEquals(List(5) { "@%#*+=-:." }.joinToString("\n"), render(image, Mode.CLASSIC, 10, invert = true))
    }

    @Test
    fun `a blocks gradient draws every shade, and invert turns it around`() {
        val image = gradient(5, 4)
        assertEquals(" ░▒▓█\n ░▒▓█", render(image, Mode.BLOCKS, 5))
        assertEquals("█▓▒░\n█▓▒░", render(image, Mode.BLOCKS, 5, invert = true))
    }

    @Test
    fun `braille draws black as full cells and white as nothing, and invert swaps them`() {
        val black = picture(4, 8) { _, _ -> 0f }
        val white = picture(4, 8) { _, _ -> 1f }
        // 2 columns of 2×4 dots: a 4×8 picture is 2 characters wide and 2 high.
        assertEquals("⣿⣿\n⣿⣿", render(black, Mode.BRAILLE, 2))
        assertEquals("", render(white, Mode.BRAILLE, 2))
        assertEquals("⣿⣿\n⣿⣿", render(white, Mode.BRAILLE, 2, invert = true))
        assertEquals("", render(black, Mode.BRAILLE, 2, invert = true))
    }

    @Test
    fun `braille keeps the blank cells inside a row and trims them at its end`() {
        // Black, white, black, white: 2 dots wide each, so one character each.
        val stripes = picture(8, 4) { x, _ -> if ((x / 2) % 2 == 0) 0f else 1f }
        assertEquals("⣿⠀⣿", render(stripes, Mode.BRAILLE, 4))
    }

    @Test
    fun `the Braille dots are numbered as in the Unicode block`() {
        assertEquals(0x01, PictureArt.brailleBit(0, 0))
        assertEquals(0x02, PictureArt.brailleBit(0, 1))
        assertEquals(0x04, PictureArt.brailleBit(0, 2))
        assertEquals(0x08, PictureArt.brailleBit(1, 0))
        assertEquals(0x10, PictureArt.brailleBit(1, 1))
        assertEquals(0x20, PictureArt.brailleBit(1, 2))
        assertEquals(0x40, PictureArt.brailleBit(0, 3))
        assertEquals(0x80, PictureArt.brailleBit(1, 3))
        assertEquals('⠀', PictureArt.brailleChar(0))
        assertEquals('⣿', PictureArt.brailleChar(0xFF))
        assertEquals('⡇', PictureArt.brailleChar(0x01 or 0x02 or 0x04 or 0x40))
    }

    @Test
    fun `braille dithering lights a share of the dots that follows the gray`() {
        fun lit(ink: Float) = (0 until 4).sumOf { y -> (0 until 4).count { x -> PictureArt.dot(ink, x, y) } }
        assertEquals(0, lit(0f))
        assertEquals(4, lit(0.25f))
        assertEquals(8, lit(0.5f))
        assertEquals(12, lit(0.75f))
        assertEquals(16, lit(1f))
    }

    @Test
    fun `contrast pushes grays toward black and white`() {
        val steps = listOf(0f, 0.4f, 0.6f, 1f)
        val image = picture(4, 2) { x, _ -> steps[x] }
        assertEquals("@+=", render(image, Mode.CLASSIC, 4))
        assertEquals("@*-", render(image, Mode.CLASSIC, 4, contrast = 2f))
    }

    @Test
    fun `a dim picture is stretched to the full ramp`() {
        val dim = picture(10, 10) { x, _ -> 0.3f + 0.4f * (1f - x / 9f) }
        assertEquals(render(gradient(10, 10), Mode.CLASSIC, 10), render(dim, Mode.CLASSIC, 10))
    }

    @Test
    fun `transparent parts are blank, also inverted`() {
        val clear = Luma(4, 8, FloatArray(32), FloatArray(32))
        for (mode in Mode.entries) {
            assertEquals("", render(clear, mode, 4))
            assertEquals("", render(clear, mode, 4, invert = true))
        }
    }

    @Test
    fun `blank rows above and below the art are dropped`() {
        // A black band in the middle of a white picture: 8 rows of 2 pixels each, the band in rows 3 and 4.
        val band = picture(4, 16) { _, y -> if (y in 6..9) 0f else 1f }
        assertEquals("@@@@\n@@@@", render(band, Mode.CLASSIC, 4))
    }

    // ------------------------------------------------------------------ width and shape

    @Test
    fun `the art is never wider than the width asked for`() {
        val random = Random(217)
        repeat(300) {
            val w = random.nextInt(1, 400)
            val h = random.nextInt(1, 400)
            val image = picture(w, h) { _, _ -> random.nextFloat() }
            val width = if (random.nextBoolean()) PictureArt.WIDTHS.random(random) else random.nextInt(1, 100)
            for (mode in Mode.entries) {
                val art = render(image, mode, width, invert = random.nextBoolean(), contrast = PictureArt.CONTRASTS.random(random))
                val rows = art.split('\n')
                assertTrue("$mode ${w}x$h at $width", rows.all { it.length <= width })
                assertTrue("$mode ${w}x$h at $width: ${rows.size} rows", rows.size <= PictureArt.MAX_ROWS)
                assertTrue("$mode ${w}x$h at $width: trailing blank", rows.none { it.endsWith(' ') || it.endsWith(PictureArt.BRAILLE_BLANK) })
            }
        }
    }

    @Test
    fun `rows keep the picture's shape`() {
        // A square: half as many rows as columns, as a character cell is twice as tall as wide.
        assertEquals(PictureArt.Size(30, 15), PictureArt.size(100, 100, Mode.CLASSIC, 30))
        assertEquals(PictureArt.Size(30, 15), PictureArt.size(100, 100, Mode.BLOCKS, 30))
        // Braille: 60×60 square dots, four rows of dots to a character.
        assertEquals(PictureArt.Size(30, 15), PictureArt.size(100, 100, Mode.BRAILLE, 30))
        // Twice as wide as tall: a quarter as many rows as columns.
        assertEquals(PictureArt.Size(40, 10), PictureArt.size(200, 100, Mode.CLASSIC, 40))
        assertEquals(PictureArt.Size(40, 10), PictureArt.size(200, 100, Mode.BRAILLE, 40))
        // A thin strip still gets one row.
        assertEquals(PictureArt.Size(20, 1), PictureArt.size(1000, 1, Mode.BRAILLE, 20))
    }

    @Test
    fun `a very tall picture is drawn narrower instead of longer`() {
        val size = PictureArt.size(10, 1000, Mode.CLASSIC, 60)
        assertTrue(size.rows <= PictureArt.MAX_ROWS)
        assertTrue(size.columns < 60)
        // Still the picture's shape: 100 times taller than wide, in cells twice as tall as wide.
        assertEquals(50f, size.rows.toFloat() / size.columns, 15f)
    }

    @Test
    fun `a wide photo is drawn the full 256 columns`() {
        // 16:9 at the size a picked photo is read at: Braille's 512 dots keep the shape in 72 rows.
        val photo = picture(640, 360) { x, y -> ((x * 7 + y * 13) % 256) / 255f }
        val art = render(photo, Mode.BRAILLE, PictureArt.MAX_WIDTH)
        val rows = art.split('\n')
        assertEquals(PictureArt.MAX_WIDTH, rows.maxOf { it.length })
        assertTrue(rows.size <= PictureArt.MAX_ROWS)
    }

    @Test
    fun `256 columns are drawn quickly (#300)`() {
        // A photo as it is picked (longest side 640) and a drawn emoji (256 square), in every mode.
        val photo = picture(640, 480) { x, y -> ((x * 31 + y * 17) % 256) / 255f }
        val emoji = picture(256, 256) { x, y -> if ((x - 128) * (x - 128) + (y - 128) * (y - 128) < 100 * 100) 0.2f else 1f }
        fun drawAll() = Mode.entries.sumOf { mode ->
            render(photo, mode, PictureArt.MAX_WIDTH).length + render(emoji, mode, PictureArt.MAX_WIDTH).length
        }
        repeat(3) { drawAll() } // warm up the JIT, as a phone's ART has warmed up after the first redraws
        val runs = 5
        val start = System.nanoTime()
        repeat(runs) { drawAll() }
        val perDrawMs = (System.nanoTime() - start) / 1e6 / runs / (Mode.entries.size * 2)
        println("picture-art: 256 columns in ${"%.1f".format(perDrawMs)} ms a drawing")
        assertTrue("$perDrawMs ms a drawing", perDrawMs < 50)
    }

    // ------------------------------------------------------------------ code block and the field

    @Test
    fun `a code block puts fences on lines of their own`() {
        assertEquals("```\n⣿⣿\n⣿⣿\n```", PictureArt.codeBlock("⣿⣿\n⣿⣿"))
    }

    @Test
    fun `the art starts on a line of its own after text`() {
        assertEquals("@@", PictureArt.forField("@@", codeBlock = false, before = ""))
        assertEquals("@@", PictureArt.forField("@@", codeBlock = false, before = "Look:\n"))
        assertEquals("\n@@", PictureArt.forField("@@", codeBlock = false, before = "Look:"))
        assertEquals("\n```\n@@\n```", PictureArt.forField("@@", codeBlock = true, before = "Look:"))
        assertEquals("```\n@@\n```", PictureArt.forField("@@", codeBlock = true, before = ""))
        // Text after the cursor starts on a line of its own: the closing fence stays alone (#220 review).
        assertEquals("```\n@@\n```\n", PictureArt.forField("@@", codeBlock = true, before = "", after = "w"))
        assertEquals("\n@@\n", PictureArt.forField("@@", codeBlock = false, before = "Look:", after = "w"))
        assertEquals("@@", PictureArt.forField("@@", codeBlock = false, before = "", after = "\nw"))
    }

    // ------------------------------------------------------------------ pixels

    @Test
    fun `pixels become brightness, with alpha only when some are see-through`() {
        val opaque = Luma.fromArgb(intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt()), 3, 1)
        assertEquals(1f, opaque.values[0], 0.001f)
        assertEquals(0f, opaque.values[1], 0.001f)
        assertEquals(0.5f, opaque.values[2], 0.01f)
        assertNull(opaque.alpha)
        val clear = Luma.fromArgb(intArrayOf(0x00000000, 0xFFFFFFFF.toInt()), 2, 1)
        assertNotNull(clear.alpha)
        assertEquals(0f, clear.alpha!![0], 0.001f)
        assertEquals(1f, clear.alpha!![1], 0.001f)
    }

    @Test
    fun `unknown modes fall back to Braille`() {
        assertEquals(Mode.BRAILLE, Mode.byName(null))
        assertEquals(Mode.BRAILLE, Mode.byName("ROSES"))
        assertEquals(Mode.BLOCKS, Mode.byName("BLOCKS"))
    }
}
