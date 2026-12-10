package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.sound.SoundProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntranceTimingTest {

    @Test
    fun `the whole entrance stays under 600 ms on every page`() {
        // Letter pages have 5 rows (digits, three letter rows, the bottom row); digit pads 4.
        for (rows in 1..5) assertTrue("$rows rows: ${EntranceTiming.totalMs(rows)} ms", EntranceTiming.totalMs(rows) < 600)
    }

    @Test
    fun `every keycap has landed when the entrance ends`() {
        val total = EntranceTiming.totalMs(5)
        for (row in 0 until 5) for (x in listOf(0f, 0.3f, 0.5f, 1f)) {
            assertTrue(EntranceTiming.capDelayMs(row, x) + EntranceTiming.CAP_MS <= total)
        }
    }

    @Test
    fun `rows land top to bottom and each from its middle out`() {
        for (row in 0 until 4) {
            assertTrue(EntranceTiming.capDelayMs(row + 1, 0.5f) > EntranceTiming.capDelayMs(row, 0.5f))
            assertTrue(EntranceTiming.seatMs(row + 1) > EntranceTiming.seatMs(row))
        }
        assertTrue(EntranceTiming.capDelayMs(0, 0.5f) < EntranceTiming.capDelayMs(0, 0.8f))
        assertTrue(EntranceTiming.capDelayMs(0, 0.8f) < EntranceTiming.capDelayMs(0, 1f))
        assertEquals(EntranceTiming.capDelayMs(2, 0f), EntranceTiming.capDelayMs(2, 1f))
    }

    @Test
    fun `a keycap starts hidden and above, and ends exactly in place`() {
        val start = EntranceTiming.cap(0f)
        assertEquals(0f, start.alpha, 0f)
        assertTrue(start.scale > 1f)
        assertEquals(1f, start.drop, 1e-6f)
        val end = EntranceTiming.cap(1f)
        assertEquals(1f, end.alpha, 0f)
        assertEquals(1f, end.scale, 1e-6f)
        assertEquals(0f, end.drop, 1e-6f)
        assertEquals(end, EntranceTiming.cap(5f))
        assertEquals(start, EntranceTiming.cap(-1f))
    }

    @Test
    fun `a keycap bounces a little past its place`() {
        val path = (0..100).map { EntranceTiming.cap(it / 100f) }
        val lowest = path.minOf { it.scale }
        assertTrue("lowest scale $lowest", lowest < 1f && lowest > 0.95f)
        assertTrue(path.all { it.alpha in 0f..1f })
    }

    @Test
    fun `the plate rises from 0 to 1`() {
        assertEquals(0f, EntranceTiming.rise(0f), 0f)
        assertEquals(1f, EntranceTiming.rise(1f), 0f)
        assertEquals(1f, EntranceTiming.rise(3f), 0f)
        assertTrue(EntranceTiming.rise(0.5f) > 0.5f) // fast first, then settling
    }

    @Test
    fun `switch stems follow the sound's switch, else the theme accent`() {
        val accent = 0xFF123456.toInt()
        val mechanical = listOf(SoundProfile.CLICKY, SoundProfile.TACTILE, SoundProfile.LINEAR, SoundProfile.THOCK)
        val colors = mechanical.map { EntranceTiming.stemColor(it, accent) }
        assertEquals(mechanical.size, colors.toSet().size)
        colors.forEach { assertNotEquals(accent, it) }
        assertEquals(accent, EntranceTiming.stemColor(SoundProfile.NONE, accent))
        assertEquals(accent, EntranceTiming.stemColor(SoundProfile.TYPEWRITER, accent))
    }
}
