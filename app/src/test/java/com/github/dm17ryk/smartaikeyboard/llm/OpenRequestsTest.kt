package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class OpenRequestsTest {
    private val requests = OpenRequests()
    private val panel = Any()
    private val settings = Any()

    @Test
    fun `a Stop for a queued or running request is recorded until the request ends`() {
        requests.open(panel, 7)
        assertTrue(requests.cancel(panel, 7))
        assertTrue(requests.isCancelled(panel, 7))
        requests.close(panel, 7)
        assertFalse(requests.isCancelled(panel, 7))
    }

    @Test
    fun `a Stop that arrives after its request ended is dropped and leaves nothing behind`() {
        // The Stop crossed the DONE in flight: the request had already ended when the CANCEL came.
        requests.open(panel, 7)
        requests.close(panel, 7)
        assertFalse(requests.cancel(panel, 7))
        assertFalse(requests.isCancelled(panel, 7))
    }

    @Test
    fun `a late Stop does not end a later request with the same id from the same client`() {
        requests.open(panel, 7)
        requests.close(panel, 7)
        requests.cancel(panel, 7)
        // A new client instance counts again from where the process started (#186).
        requests.open(panel, 7)
        assertFalse(requests.isCancelled(panel, 7))
    }

    @Test
    fun `a late Stop does not end a later request with the same id from another client`() {
        requests.open(panel, 7)
        requests.close(panel, 7)
        requests.cancel(panel, 7)
        requests.open(settings, 7)
        assertFalse(requests.isCancelled(settings, 7))
    }

    @Test
    fun `a Stop from one client never stops another client's open request with the same id`() {
        requests.open(panel, 7)
        requests.open(settings, 7)
        assertTrue(requests.cancel(panel, 7))
        assertFalse(requests.isCancelled(settings, 7))
        assertFalse(requests.cancel(Any(), 7))
        assertFalse(requests.isCancelled(settings, 7))
    }

    @Test
    fun `a Stop for an id never sent is dropped`() {
        assertFalse(requests.cancel(panel, 3))
        requests.open(panel, 3)
        assertFalse(requests.isCancelled(panel, 3))
    }

    @Test
    fun `a Stop racing the end of its request never outlives it`() {
        // cancel() runs on the main thread while generate()'s finally closes the request on the worker:
        // either the Stop comes first (it is recorded and then removed with the request) or the end does
        // (the Stop is dropped). Never a Stop recorded after the end.
        val rounds = 20_000
        val go = AtomicInteger(-1)
        val ready = AtomicInteger(0)
        for (i in 0 until rounds) requests.open(panel, i)
        val stop = thread {
            for (i in 0 until rounds) {
                ready.incrementAndGet()
                while (go.get() < i) Thread.onSpinWait()
                requests.cancel(panel, i)
            }
        }
        for (i in 0 until rounds) {
            while (ready.get() <= i) Thread.onSpinWait()
            go.set(i)
            requests.close(panel, i)
        }
        stop.join()
        for (i in 0 until rounds) {
            requests.open(panel, i)
            assertFalse("round $i: a Stop outlived its request", requests.isCancelled(panel, i))
        }
    }
}
