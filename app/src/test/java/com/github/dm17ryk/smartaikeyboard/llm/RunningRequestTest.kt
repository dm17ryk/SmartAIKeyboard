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
    fun `a new request does not inherit the heat stop of the one before`() {
        running.start(7)
        running.overheat()
        running.finish()
        running.start(8)
        assertFalse(running.stoppedByHeat(8))
        assertFalse(running.finish())
    }
}
