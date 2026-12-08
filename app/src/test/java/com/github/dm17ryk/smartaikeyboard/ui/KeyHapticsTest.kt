package com.github.dm17ryk.smartaikeyboard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyHapticsTest {
    private val letter = 100
    private fun press(width: Int, pct: Int = 100) = KeyHaptics.scale(true, width, letter, pct)
    private fun release(width: Int, pct: Int = 100) = KeyHaptics.scale(false, width, letter, pct)

    @Test
    fun `bigger keys vibrate stronger in the middle of the range`() {
        assertTrue(press(letter, 50) < press(150, 50))   // Shift, Backspace
        assertTrue(press(150, 50) < press(250, 50))      // Enter
        assertTrue(press(250, 50) < press(500, 50))      // space bar
        assertEquals(1f, press(900, 100), 1e-6f)         // never above full strength
        assertEquals(1f, press(letter, 250), 1e-6f)      // a stored value above 100 is clamped
    }

    @Test
    fun `at full strength every key vibrates fully`() {
        for (w in listOf(40, 100, 150, 250, 500)) assertEquals(1f, press(w), 1e-6f)
    }

    @Test
    fun `a letter key gets the strength setting itself`() {
        for (pct in listOf(10, 35, 60, 100)) assertEquals(pct / 100f, press(letter, pct), 1e-6f)
    }

    @Test
    fun `pulses grow longer and stronger with the strength`() {
        assertEquals(KeyHaptics.PRESS_MS, KeyHaptics.pulseMs(true, 1f))
        assertEquals(KeyHaptics.RELEASE_MS, KeyHaptics.pulseMs(false, 1f))
        assertEquals(KeyHaptics.MIN_MS, KeyHaptics.pulseMs(true, 0f))
        assertTrue(KeyHaptics.pulseMs(true, 0.3f) < KeyHaptics.pulseMs(true, 0.8f))
        assertEquals(255, KeyHaptics.amplitude(1f))
        assertEquals(1, KeyHaptics.amplitude(0f))
        assertEquals(255, KeyHaptics.amplitude(2f))   // never above the motor's maximum
        assertTrue(KeyHaptics.amplitude(0.3f) < KeyHaptics.amplitude(0.8f))
    }

    @Test
    fun `release is softer than press`() {
        for (w in listOf(60, 100, 250, 500)) assertTrue(release(w, 60) < press(w, 60))
        assertEquals(KeyHaptics.RELEASE_FACTOR, release(letter), 1e-6f)   // still felt at full strength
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
