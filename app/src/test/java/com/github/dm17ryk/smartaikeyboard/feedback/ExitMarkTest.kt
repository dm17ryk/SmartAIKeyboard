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
    fun `the first look reads exits since the update, not older ones`() {
        // Updated at 5_000, Settings first opened at 9_000: an engine crash at 7_000 is still offered.
        val mark = ExitMark.firstLook(updatedAt = 5_000, now = 9_000)
        assertTrue(mark.isNew(7_000, 1))
        assertTrue(mark.isNew(5_001, 1))
        assertFalse(mark.isNew(5_000, 1)) // the update's own kill
        assertFalse(mark.isNew(4_000, 1)) // the build before
    }

    @Test
    fun `the first look without a usable update time reads only exits from now on`() {
        listOf(0L, -1L, 10_000L).forEach { updatedAt ->
            val mark = ExitMark.firstLook(updatedAt, now = 9_000)
            assertFalse(mark.isNew(9_000, 1))
            assertFalse(mark.isNew(7_000, 1))
            assertTrue(mark.isNew(9_001, 1))
        }
    }

    @Test
    fun `turning offers on does not offer exits up to the switch, only those after it`() {
        // The switch moved at 5_000; a crash at 5_500 is offered, those up to 5_000 are not.
        val keeping = ExitKeeping(offer = true, debug = false, offeredAfter = 5_000)
        assertFalse(keeping.keeps(4_000))
        assertFalse(keeping.keeps(5_000))
        assertTrue(keeping.keeps(5_500))
    }

    @Test
    fun `with offers off and no Debug mode no exit is kept`() {
        val keeping = ExitKeeping(offer = false, debug = false, offeredAfter = 5_000)
        assertFalse(keeping.keeps(4_000))
        assertFalse(keeping.keeps(9_000))
    }

    @Test
    fun `Debug mode keeps every exit, also those from before the switch moved`() {
        listOf(true, false).forEach { offer ->
            val keeping = ExitKeeping(offer, debug = true, offeredAfter = 5_000)
            assertTrue(keeping.keeps(4_000))
            assertTrue(keeping.keeps(5_000))
            assertTrue(keeping.keeps(9_000))
        }
    }

    @Test
    fun `offers off first, then automatic reporting on, records and keeps crashes from then on`() {
        // Offers turned off at 1_000; automatic reporting turned on at 2_000; no Debug mode.
        assertTrue(CrashRecording.records(offer = false, debug = false, autoReport = true))
        val keeping = ExitKeeping(offer = false, debug = false, offeredAfter = 1_000, autoSendSince = 2_000)
        assertFalse(keeping.keeps(1_500, relayable = true))
        assertTrue(keeping.keeps(2_000, relayable = true))
        assertTrue(keeping.keeps(2_500, relayable = true))
        // A freeze is never sent through the relay, so it is not kept for it.
        assertFalse(keeping.keeps(2_500, relayable = false))
    }

    @Test
    fun `automatic reporting on first, then offers off, still records and keeps crashes`() {
        // Automatic reporting turned on at 1_000; offers turned off at 2_000; no Debug mode.
        assertTrue(CrashRecording.records(offer = false, debug = false, autoReport = true))
        val keeping = ExitKeeping(offer = false, debug = false, offeredAfter = 2_000, autoSendSince = 1_000)
        assertFalse(keeping.keeps(500, relayable = true))
        assertTrue(keeping.keeps(1_500, relayable = true))
        assertTrue(keeping.keeps(2_500, relayable = true))
    }

    @Test
    fun `nothing is recorded only when every switch is off`() {
        assertFalse(CrashRecording.records(offer = false, debug = false, autoReport = false))
        listOf(
            Triple(true, false, false), Triple(false, true, false), Triple(false, false, true),
        ).forEach { (offer, debug, auto) -> assertTrue(CrashRecording.records(offer, debug, auto)) }
        // With automatic reporting off, no exit is kept for it.
        assertFalse(ExitKeeping(offer = false, debug = false, offeredAfter = 0, autoSendSince = null).keeps(9_000, relayable = true))
    }

    @Test
    fun `an engine crash not read before offers were turned on is still kept in Debug mode`() {
        // Read up to 1_000; the engine crashed at 2_000 while Settings was on another page (no look);
        // offers were turned on at 3_000. The next look reads it, and Debug mode keeps it.
        val exits = listOf(Exit(2_000, 42), Exit(4_000, 43))
        val kept = mutableListOf<Exit>()
        val debug = ExitKeeping(offer = true, debug = true, offeredAfter = 3_000)
        val mark = ExitMark(1_000).handle(exits) { if (debug.keeps(it.time)) kept.add(it) else true }
        assertEquals(exits, kept)
        assertEquals(ExitMark(4_000, setOf(43)), mark)
        // Without Debug mode only the exit after the switch is kept.
        kept.clear()
        val noDebug = debug.copy(debug = false)
        ExitMark(1_000).handle(exits) { if (noDebug.keeps(it.time)) kept.add(it) else true }
        assertEquals(listOf(Exit(4_000, 43)), kept)
    }

    @Test
    fun `an exit whose save failed before the switch moved is tried again after it`() {
        // In Debug mode the crash at 2_000 could not be written; offers moved at 3_000 meanwhile.
        val keeping = ExitKeeping(offer = true, debug = true, offeredAfter = 3_000)
        val exits = listOf(Exit(2_000, 42))
        val first = ExitMark(1_000).handle(exits) { false }
        val tried = mutableListOf<Exit>()
        val second = first.handle(exits) { if (keeping.keeps(it.time)) tried.add(it) else true }
        assertEquals(exits, tried)
        assertEquals(ExitMark(2_000, setOf(42)), second)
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
