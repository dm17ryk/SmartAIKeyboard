package com.github.dm17ryk.smartaikeyboard.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dim and blur sliders and the frame of the user's photo behind the keys (#163). */
class PhotoEffectsTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test
    fun `dimming darkens every pixel by the percent and nothing at zero`() {
        val px = intArrayOf(white, 0xFF804020.toInt())
        PhotoEffects.dim(px, 0)
        assertArrayEquals(intArrayOf(white, 0xFF804020.toInt()), px)
        PhotoEffects.dim(px, 50)
        assertArrayEquals(intArrayOf(0xFF7F7F7F.toInt(), 0xFF402010.toInt()), px)
        PhotoEffects.dim(px, 100)
        assertArrayEquals(intArrayOf(black, black), px)
    }

    @Test
    fun `blur keeps a flat picture flat and spreads a bright point evenly`() {
        val flat = IntArray(20 * 10) { 0xFF336699.toInt() }
        PhotoEffects.blur(flat, 20, 10, 3)
        assertTrue(flat.all { it == 0xFF336699.toInt() })

        val w = 21; val h = 21
        val point = IntArray(w * h) { black }.also { it[10 * w + 10] = white }
        PhotoEffects.blur(point, w, h, 2)
        fun red(x: Int, y: Int) = (point[y * w + x] shr 16) and 0xFF
        assertTrue("the centre is softened", red(10, 10) < 255)
        assertTrue("the light spreads", red(13, 10) > 0)
        assertEquals("evenly left and right", red(8, 10), red(12, 10))
        assertEquals("evenly up and down", red(10, 8), red(10, 12))
        assertEquals("far corners stay dark", 0, red(0, 0))
    }

    @Test
    fun `no blur at zero and a radius that grows with the slider and the size`() {
        val px = IntArray(16) { if (it % 2 == 0) white else black }
        val before = px.copyOf()
        PhotoEffects.blur(px, 4, 4, PhotoEffects.blurRadius(0, 4))
        assertArrayEquals(before, px)
        assertEquals(0, PhotoEffects.blurRadius(0, 500))
        assertTrue(PhotoEffects.blurRadius(50, 500) < PhotoEffects.blurRadius(100, 500))
        assertTrue(PhotoEffects.blurRadius(100, 500) < PhotoEffects.blurRadius(100, 1000))
        assertEquals(PhotoEffects.blurRadius(100, 500), PhotoEffects.blurRadius(250, 500))
    }

    @Test
    fun `the frame is the largest piece of the keyboard's shape, centred, at 100 percent`() {
        // A tall photo behind a wide keyboard: the full width, cut in height.
        assertArrayEquals(intArrayOf(0, 1300, 1000, 400), PhotoEffects.crop(1000, 3000, 500, 200, 100, 50, 50))
        // A wide photo: the full height, cut in width.
        assertArrayEquals(intArrayOf(1000, 0, 2000, 800), PhotoEffects.crop(4000, 800, 500, 200, 100, 50, 50))
    }

    @Test
    fun `zoom shows less of the photo and the frame stays inside it`() {
        val zoomed = PhotoEffects.crop(1000, 3000, 500, 200, 200, 50, 50)
        assertEquals(500, zoomed[2])
        assertEquals(200, zoomed[3])
        assertArrayEquals(intArrayOf(250, 1400, 500, 200), zoomed)
        // Moved to a corner, the frame stops at the photo's edges.
        assertArrayEquals(intArrayOf(0, 0, 500, 200), PhotoEffects.crop(1000, 3000, 500, 200, 200, 0, 0))
        assertArrayEquals(intArrayOf(500, 2800, 500, 200), PhotoEffects.crop(1000, 3000, 500, 200, 200, 100, 100))
        // Below 100% is taken as 100%.
        assertArrayEquals(PhotoEffects.crop(1000, 3000, 500, 200, 100, 50, 50), PhotoEffects.crop(1000, 3000, 500, 200, 10, 50, 50))
    }

    @Test
    fun `a big picture is read at a power of two step that stays at least the wanted size`() {
        assertEquals(1, PhotoEffects.sampleSize(1200, 800, 1600))
        assertEquals(1, PhotoEffects.sampleSize(3199, 2000, 1600))
        assertEquals(2, PhotoEffects.sampleSize(3200, 2000, 1600))
        assertEquals(4, PhotoEffects.sampleSize(2000, 8000, 1600))
        // A size the bounds decode could not read stays at full size.
        assertEquals(1, PhotoEffects.sampleSize(-1, -1, 1600))
        assertEquals(1, PhotoEffects.sampleSize(4000, 3000, 0))
    }

    @Test
    fun `the average color is the mean of each channel`() {
        assertEquals(0xFF7F7F7F.toInt(), PhotoEffects.mean(intArrayOf(white, black)))
    }
}
