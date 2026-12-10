package com.github.dm17ryk.smartaikeyboard.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunEndsTest {

    @Test
    fun `a run ends once`() {
        val ends = RunEnds()
        ends.started(1)
        assertTrue(ends.end(1))
        assertFalse(ends.end(1))
    }

    @Test
    fun `a run never started has no end to log`() {
        assertFalse(RunEnds().end(7))
    }

    @Test
    fun `the current run is done, an older one was cancelled`() {
        assertEquals(RunEnds.DONE, RunEnds.onDone(run = 3, current = 3))
        assertEquals(RunEnds.CANCELLED, RunEnds.onDone(run = 2, current = 3))
    }

    @Test
    fun `closing ends every open run, and only those`() {
        val ends = RunEnds()
        ends.started(1)
        ends.started(2)
        ends.started(3)
        ends.end(2)
        assertEquals(listOf(1, 3), ends.endAll())
        assertEquals(emptyList<Int>(), ends.endAll())
        assertFalse(ends.end(1))
    }
}
