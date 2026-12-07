package com.github.dm17ryk.smartaikeyboard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyHapticsTest {
    private val letter = 100
    private fun press(width: Int, pct: Int = 100) = KeyHaptics.scale(true, width, letter, pct)
    private fun release(width: Int, pct: Int = 100) = KeyHaptics.scale(false, width, letter, pct)

    @Test
    fun `bigger keys vibrate stronger`() {
        assertTrue(press(letter) < press(150))   // Shift, Backspace
        assertTrue(press(150) < press(250))      // Enter
        assertTrue(press(250) < press(500))      // space bar
        assertEquals(1f, press(500), 1e-6f)
        assertEquals(1f, press(900), 1e-6f)      // never above full strength
    }

    @Test
    fun `release is softer than press`() {
        for (w in listOf(60, 100, 250, 500)) assertTrue(release(w) < press(w))
    }

    @Test
    fun `strength scales and zero turns it off`() {
        assertEquals(press(letter) / 2, press(letter, 50), 1e-6f)
        assertEquals(0f, press(500, 0), 0f)
        assertEquals(0f, release(500, 0), 0f)
    }

    @Test
    fun `narrow or unknown keys still get the letter strength`() {
        assertEquals(press(letter), press(40), 1e-6f)
        assertEquals(press(letter), KeyHaptics.scale(true, 0, 0, 100), 1e-6f)
    }
}
