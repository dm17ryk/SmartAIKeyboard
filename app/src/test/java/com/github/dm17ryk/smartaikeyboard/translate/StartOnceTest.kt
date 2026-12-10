package com.github.dm17ryk.smartaikeyboard.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class StartOnceTest {

    @Test
    fun `nothing starts before the first use`() {
        val starts = AtomicInteger()
        val once = StartOnce<String> { starts.incrementAndGet() }
        assertFalse(once.started)
        assertEquals(0, starts.get())
    }

    @Test
    fun `the first use starts it, later ones do nothing`() {
        val args = ArrayList<String>()
        val once = StartOnce<String> { args += it }
        assertTrue(once.ensure("panel"))
        assertFalse(once.ensure("panel again"))
        assertFalse(once.ensure("settings"))
        assertEquals(listOf("panel"), args)
        assertTrue(once.started)
    }

    @Test
    fun `a start that failed is tried again next time`() {
        var calls = 0
        val once = StartOnce<Unit> { calls++; if (calls == 1) error("not ready") }
        assertEquals("not ready", runCatching { once.ensure(Unit) }.exceptionOrNull()?.message)
        assertFalse(once.started)
        assertTrue(once.ensure(Unit))
        assertFalse(once.ensure(Unit))
        assertEquals(2, calls)
    }

    @Test
    fun `uses from many threads at once start it once`() {
        val starts = AtomicInteger()
        val once = StartOnce<Int> { Thread.sleep(5); starts.incrementAndGet() }
        val pool = Executors.newFixedThreadPool(8)
        val go = CountDownLatch(1)
        val done = CountDownLatch(32)
        repeat(32) { i -> pool.execute { go.await(); once.ensure(i); done.countDown() } }
        go.countDown()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(1, starts.get())
    }
}
