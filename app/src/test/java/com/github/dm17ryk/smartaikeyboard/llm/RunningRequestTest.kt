package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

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
    fun `a client that does not ask whether the run was slowed still gets its answer`() {
        var done: NativeLlm.Stats? = null
        val stats = NativeLlm.Stats(1, 2, 3, 4)
        val listener = object : LlmClient.Listener {
            override fun onDone(stats: NativeLlm.Stats?) {
                done = stats
            }
        }
        listener.onDone(stats, slowed = true)
        assertEquals(stats, done)
    }

    @Test
    fun `a heat stop racing the engine's return is reported whole or not at all`() {
        // LlmService ends the request without its lock the moment the engine returns, while onThermal()
        // may be stopping it on the main thread. Either the heat stop comes first (it stops the request
        // and the request ends hot) or the end does (the heat stop finds nothing): never a stop that
        // the result does not report, or a hot mark left behind by a request that had already ended.
        val rounds = 20_000
        val requests = Array(rounds) { RunningRequest().apply { start(it) } }
        val stopped = arrayOfNulls<Int>(rounds)
        val endedHot = BooleanArray(rounds)
        val go = AtomicInteger(-1)
        val ready = AtomicInteger(0)
        val heat = thread {
            for (i in 0 until rounds) {
                ready.incrementAndGet()
                while (go.get() < i) Thread.onSpinWait()
                stopped[i] = requests[i].overheat()
            }
        }
        for (i in 0 until rounds) {
            while (ready.get() <= i) Thread.onSpinWait()
            go.set(i)
            endedHot[i] = requests[i].finish()
        }
        heat.join()
        for (i in 0 until rounds) {
            assertEquals("round $i: the heat stop and the result disagree", stopped[i] != null, endedHot[i])
            assertFalse("round $i: a hot mark outlived the request", requests[i].stoppedByHeat(i))
            assertNull(requests[i].overheat())
        }
    }

    @Test
    fun `a cancel after the engine returned finds nothing to stop`() {
        running.start(7)
        running.finish()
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
