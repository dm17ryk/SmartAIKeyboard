package com.github.dm17ryk.smartaikeyboard.ui

import android.view.HapticFeedbackConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `presses pick heavier system effects as the strength grows`() {
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, KeyHaptics.feedbackFor(true, 0.1f))
        assertEquals(KeyHaptics.LIGHT, KeyHaptics.feedbackFor(true, 0.3f))
        assertEquals(HapticFeedbackConstants.KEYBOARD_TAP, KeyHaptics.feedbackFor(true, 0.6f))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, KeyHaptics.feedbackFor(true, 1f))
        // The default 60% strength gives a letter the keyboard tap, not the lightest tick.
        assertEquals(HapticFeedbackConstants.KEYBOARD_TAP, KeyHaptics.feedbackFor(true, press(letter, 60)))
    }

    @Test
    fun `a release is never heavier than a light tick`() {
        assertEquals(KeyHaptics.LIGHT, KeyHaptics.feedbackFor(false, 1f))
        assertEquals(KeyHaptics.LIGHT, KeyHaptics.feedbackFor(false, release(letter)))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, KeyHaptics.feedbackFor(false, 0.1f))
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
    fun `only the system test samples have a system effect`() {
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, KeyHaptics.Sample.SYSTEM_TICK.feedback())
        assertEquals(HapticFeedbackConstants.KEYBOARD_TAP, KeyHaptics.Sample.SYSTEM_KEY.feedback())
        assertEquals(HapticFeedbackConstants.LONG_PRESS, KeyHaptics.Sample.SYSTEM_HEAVY.feedback())
        for (s in listOf(KeyHaptics.Sample.CLICK, KeyHaptics.Sample.HEAVY_CLICK, KeyHaptics.Sample.PULSE, KeyHaptics.Sample.PULSE_TOUCH)) {
            assertNull(s.feedback())
        }
    }

    @Test
    fun `narrow or unknown keys still get the letter strength`() {
        assertEquals(press(letter), press(40), 1e-6f)
        assertEquals(press(letter), KeyHaptics.scale(true, 0, 0, 100), 1e-6f)
    }
}
