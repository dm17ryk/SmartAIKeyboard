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

    /** An exit record: its time and process id. */
    private data class Exit(val time: Long, val pid: Int)

    private fun ExitMark.handle(exits: List<Exit>, marks: MutableList<ExitMark> = mutableListOf(), save: (Exit) -> Boolean) =
        advance(exits, { it.time }, { it.pid }, onMark = { marks += it }, save = save)

    @Test
    fun `a failed save stops the mark before that exit, and later exits wait too`() {
        val saved = mutableListOf<Exit>()
        val mark = ExitMark(1_000).handle(listOf(Exit(2_000, 11), Exit(3_000, 12), Exit(4_000, 13))) {
            if (it.time == 3_000L) false else saved.add(it)
        }
        assertEquals(ExitMark(2_000, setOf(11)), mark)
        assertEquals(listOf(Exit(2_000, 11)), saved) // the exit after the failed one is not saved
        assertTrue(mark.isNew(3_000, 12))
        assertTrue(mark.isNew(4_000, 13))
    }

    @Test
    fun `the exit whose save failed is tried again next time`() {
        val exits = listOf(Exit(2_000, 11), Exit(3_000, 12))
        val first = ExitMark(1_000).handle(exits) { it.time != 3_000L }
        val tried = mutableListOf<Exit>()
        val second = first.handle(exits) { tried.add(it) }
        assertEquals(listOf(Exit(3_000, 12)), tried)
        assertEquals(ExitMark(3_000, setOf(12)), second)
    }

    @Test
    fun `exits are handled oldest first, whatever order the system gives`() {
        val order = mutableListOf<Exit>()
        val marks = mutableListOf<ExitMark>()
        val exits = listOf(Exit(3_000, 5), Exit(1_500, 9), Exit(3_000, 2), Exit(2_000, 7))
        val mark = ExitMark(1_000).handle(exits, marks) { order.add(it) }
        assertEquals(listOf(Exit(1_500, 9), Exit(2_000, 7), Exit(3_000, 2), Exit(3_000, 5)), order)
        assertEquals(ExitMark(3_000, setOf(2, 5)), mark)
        assertEquals(mark, marks.last()) // the mark is kept after every exit, not only at the end
        assertEquals(4, marks.size)
    }

    @Test
    fun `exits already handled are skipped`() {
        val tried = mutableListOf<Exit>()
        val mark = ExitMark(2_000, setOf(7)).handle(listOf(Exit(1_000, 1), Exit(2_000, 7), Exit(2_000, 8), Exit(2_500, 3))) {
            tried.add(it)
        }
        assertEquals(listOf(Exit(2_000, 8), Exit(2_500, 3)), tried)
        assertEquals(ExitMark(2_500, setOf(3)), mark)
    }

    @Test
    fun `an engine crash behind many other exits is still reached`() {
        // Low-memory kills and swipe-aways add records too; every one the system gives is read.
        val crash = Exit(1_500, 42)
        val others = (1..40).map { Exit(2_000L + it, 100 + it) }
        val saved = mutableListOf<Exit>()
        val mark = ExitMark(1_000).handle((others + crash).reversed()) { saved.add(it) }
        assertEquals(crash, saved.first())
        assertEquals(41, saved.size)
        assertEquals(ExitMark(2_040, setOf(140)), mark)
    }

    @Test
    fun `no new exits leave the mark as it was`() {
        val mark = ExitMark(5_000, setOf(1))
        val marks = mutableListOf<ExitMark>()
        assertEquals(mark, mark.handle(listOf(Exit(4_000, 2), Exit(5_000, 1)), marks) { error("nothing to save") })
        assertTrue(marks.isEmpty())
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
