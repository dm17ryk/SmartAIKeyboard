package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExitMarkTest {

    @Test
    fun `exits after the mark are new, older ones are not`() {
        val mark = ExitMark(1_000)
        assertTrue(mark.isNew(1_001, 5))
        assertFalse(mark.isNew(999, 5))
    }

    @Test
    fun `two exits in the same millisecond are told apart by pid`() {
        val mark = ExitMark(1_000).after(2_000, 7)
        assertFalse(mark.isNew(2_000, 7))
        assertTrue(mark.isNew(2_000, 8))
        val both = mark.after(2_000, 8)
        assertFalse(both.isNew(2_000, 8))
        assertEquals(setOf(7, 8), both.pids)
    }

    @Test
    fun `a newer exit moves the mark and forgets the old pids`() {
        assertEquals(ExitMark(3_000, setOf(9)), ExitMark(2_000, setOf(7, 8)).after(3_000, 9))
    }

    @Test
    fun `an older exit never moves the mark back`() {
        val mark = ExitMark(5_000, setOf(1))
        assertEquals(mark, mark.after(4_000, 2))
    }

    @Test
    fun `a failed save stops the mark before that exit`() {
        // Handled oldest first; the save of the exit at 3_000 fails, so the mark stays at 2_000.
        var mark = ExitMark(1_000)
        val exits = listOf(2_000L to 11, 3_000L to 12, 4_000L to 13)
        for ((time, pid) in exits) {
            val saved = time != 3_000L
            if (!saved) break
            mark = mark.after(time, pid)
        }
        assertEquals(ExitMark(2_000, setOf(11)), mark)
        assertTrue(mark.isNew(3_000, 12))
        assertTrue(mark.isNew(4_000, 13))
    }

    @Test
    fun `skipping up to a time also skips exits in that same millisecond`() {
        val mark = ExitMark.allUpTo(5_000)
        assertFalse(mark.isNew(5_000, 1))
        assertFalse(mark.isNew(4_999, 1))
        assertTrue(mark.isNew(5_001, 1))
        assertTrue(mark.isNew(5_002, 1))
    }

    @Test
    fun `the mark reads back as it was written`() {
        listOf(ExitMark(0), ExitMark(1_765_000_000_000), ExitMark(42, setOf(3, 1, 2))).forEach {
            assertEquals(it, ExitMark.parse(it.serialize()))
        }
        assertEquals("42:1,2,3", ExitMark(42, setOf(3, 1, 2)).serialize())
    }

    @Test
    fun `no mark yet, or a damaged one, reads as none`() {
        assertNull(ExitMark.parse(null))
        assertNull(ExitMark.parse(""))
        assertNull(ExitMark.parse("soon"))
        assertEquals(ExitMark(7), ExitMark.parse("7:x,"))
    }
}
