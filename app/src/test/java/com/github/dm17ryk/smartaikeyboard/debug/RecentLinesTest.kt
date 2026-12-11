package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentLinesTest {

    @Test
    fun `only the last lines are kept, oldest first`() {
        val recent = RecentLines(3)
        (1..5).forEach { recent.add("e$it") }
        assertEquals(listOf("e3", "e4", "e5"), recent.snapshot())
    }

    @Test
    fun `a snapshot does not change with later lines`() {
        val recent = RecentLines(2)
        recent.add("a")
        val before = recent.snapshot()
        recent.add("b")
        assertEquals(listOf("a"), before)
    }

    @Test
    fun `clear forgets every line`() {
        val recent = RecentLines(2)
        recent.add("a")
        recent.clear()
        assertTrue(recent.snapshot().isEmpty())
    }

    @Test
    fun `no room keeps nothing`() {
        val recent = RecentLines(0)
        recent.add("a")
        assertTrue(recent.snapshot().isEmpty())
    }
}
