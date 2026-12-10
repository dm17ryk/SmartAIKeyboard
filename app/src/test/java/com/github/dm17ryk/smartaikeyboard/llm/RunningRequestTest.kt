package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunningRequestTest {
    private val running = RunningRequest()

    @Test
    fun `nothing runs at first, so a heat stop or a cancel reaches nothing`() {
        assertNull(running.overheat())
        assertFalse(running.isRunning(1))
        assertFalse(running.finish())
    }

    @Test
    fun `a running request is the one a cancel stops`() {
        running.start(7)
        assertTrue(running.isRunning(7))
        assertFalse(running.isRunning(8))
    }

    @Test
    fun `heat while the engine runs stops the request and it ends hot`() {
        running.start(7)
        assertEquals(7, running.overheat())
        assertTrue(running.stoppedByHeat(7))
        assertTrue(running.finish())
    }

    @Test
    fun `heat after the engine returned does not turn a finished answer into a hot one`() {
        running.start(7)
        assertFalse(running.finish())
        // onThermal() arrives between the engine returning and generate()'s cleanup.
        assertNull(running.overheat())
        assertFalse(running.stoppedByHeat(7))
        assertFalse(running.finish())
    }

    @Test
    fun `finishing twice reports the heat stop only once`() {
        running.start(7)
        running.overheat()
        assertTrue(running.finish())
        assertFalse(running.finish())
        assertFalse(running.isRunning(7))
    }

    @Test
    fun `a request cancelled before it starts never starts, so the engine never runs it`() {
        // Stop came after the last check before starting: the start sees it in the same locked step.
        var resets = 0
        assertFalse(running.startUnlessCancelled(7, cancelled = { it == 7 }, resetEngineStop = { resets++ }))
        assertEquals(0, resets)
        assertFalse(running.isRunning(7))
        assertNull(running.overheat())
        assertFalse(running.finish())
    }

    @Test
    fun `a request not cancelled starts, and a later cancel finds it running`() {
        assertTrue(running.startUnlessCancelled(7, cancelled = { it == 8 }, resetEngineStop = {}))
        assertTrue(running.isRunning(7))
    }

    @Test
    fun `the engine's stop flag is cleared once, in the start, before a cancel can find the request running`() {
        // The flag is still set by the request before; only the start of the next one clears it.
        var engineStop = true
        var runningWhenCleared: Boolean? = null
        assertTrue(running.startUnlessCancelled(8, cancelled = { false }, resetEngineStop = {
            runningWhenCleared = running.isRunning(8)
            engineStop = false
        }))
        assertFalse(engineStop)
        // Cleared before the request counts as running: a cancel that finds it running sets the flag
        // after the clear, never before it.
        assertEquals(false, runningWhenCleared)
        assertTrue(running.isRunning(8))
    }

    @Test
    fun `a heat stop reaches a client as a flag it words itself, by default the hot message`() {
        var shown: String? = null
        val listener = object : LlmClient.Listener {
            override fun onError(message: String) {
                shown = message
            }
        }
        listener.onHot()
        assertEquals(ThermalPolicy.HOT_MESSAGE, shown)
    }

    @Test
    fun `a new request does not inherit the heat stop of the one before`() {
        running.start(7)
        running.overheat()
        running.finish()
        running.start(8)
        assertFalse(running.stoppedByHeat(8))
        assertFalse(running.finish())
    }
}
