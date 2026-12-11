package com.github.dm17ryk.smartaikeyboard.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestGuideTest {

    private val day = TestGuide.REMIND_AFTER_MS

    private fun note(id: String, vararg events: String, testedOn: String? = null) =
        ChangeNote(id, id, listOf(1), null, events.toList(), testedOn, "What changed.", listOf("Try it."), emptyList())

    private fun dated(id: String, mergedAt: Long, vararg events: String) = DatedNote(note(id, *events), mergedAt)

    private fun state(firstSeen: Long, baseline: Map<String, Int> = emptyMap(), done: Boolean = false) =
        NoteState(firstSeen, baseline, done)

    @Test
    fun `an event seen after the note arrived makes it tried`() {
        val e = TestGuide.entry(dated("a", 0, "draw_me"), state(1000), mapOf("draw_me" to Use(3, 2000)))
        assertTrue(e.tried)
        assertEquals(3, e.tries)
        assertEquals(2000L, e.lastTried)
    }

    @Test
    fun `an event seen only before the note arrived does not count`() {
        val e = TestGuide.entry(dated("a", 0, "draw_me"), state(5000), mapOf("draw_me" to Use(3, 2000)))
        assertFalse(e.tried)
        assertEquals(0, e.tries)
        assertNull(e.lastTried)
    }

    @Test
    fun `uses before the note arrived are taken off the count`() {
        val e = TestGuide.entry(dated("a", 0, "draw_me"), state(1000, mapOf("draw_me" to 5)), mapOf("draw_me" to Use(7, 2000)))
        assertEquals(2, e.tries)
    }

    @Test
    fun `a use after arrival that is already in the baseline still counts as tried`() {
        val e = TestGuide.entry(dated("a", 0, "draw_me"), state(1000, mapOf("draw_me" to 7)), mapOf("draw_me" to Use(7, 2000)))
        assertTrue(e.tried)
        assertEquals(1, e.tries)
    }

    @Test
    fun `every event of a note adds up, and the latest use is shown`() {
        val uses = mapOf("picture_art" to Use(2, 3000), "tool_picture_art" to Use(1, 4000), "key" to Use(99, 5000))
        val e = TestGuide.entry(dated("a", 0, "picture_art", "tool_picture_art"), state(1000), uses)
        assertEquals(3, e.tries)
        assertEquals(4000L, e.lastTried)
    }

    @Test
    fun `a note without events is tried only when marked done`() {
        val uses = mapOf("key" to Use(10, 9000))
        assertFalse(TestGuide.entry(dated("a", 0), state(1000), uses).tried)
        assertTrue(TestGuide.entry(dated("a", 0), state(1000, done = true), uses).tried)
    }

    @Test
    fun `a note already tested when written counts as tried`() {
        val e = TestGuide.entry(DatedNote(note("a", testedOn = "2026-12-11"), 0), state(1000), emptyMap())
        assertTrue(e.tried)
        assertEquals(0, e.tries)
    }

    @Test
    fun `untried come first, newest first, then the tried ones`() {
        val uses = mapOf("x" to Use(1, 10_000))
        val entries = listOf(
            TestGuide.entry(dated("old-untried", 100), state(1000), uses),
            TestGuide.entry(dated("new-tried", 400, "x"), state(1000), uses),
            TestGuide.entry(dated("new-untried", 300), state(1000), uses),
            TestGuide.entry(dated("old-tried", 200), state(1000, done = true), uses),
        )
        assertEquals(listOf("new-untried", "old-untried", "new-tried", "old-tried"), TestGuide.order(entries).map { it.note.id })
        assertEquals(2, TestGuide.toTest(entries))
    }

    @Test
    fun `an untried note a day after it arrived is a reminder`() {
        val e = TestGuide.entry(dated("a", 0, "x"), state(1000), emptyMap())
        assertFalse(TestGuide.overdue(e, 1000 + day - 1))
        assertTrue(TestGuide.overdue(e, 1000 + day))
        val tried = TestGuide.entry(dated("a", 0), state(1000, done = true), emptyMap())
        assertFalse(TestGuide.overdue(tried, 1000 + 3 * day))
    }

    @Test
    fun `the baseline keeps the counts of the note's own events only`() {
        val uses = mapOf("draw_me" to Use(4, 1), "key" to Use(50, 1))
        assertEquals(mapOf("draw_me" to 4), TestGuide.baseline(listOf("draw_me", "tool_draw_me"), uses))
    }

    @Test
    fun `uses and counts survive saving`() {
        assertEquals(Use(3, 1765000000000), TestGuide.decodeUse(TestGuide.encodeUse(Use(3, 1765000000000))))
        assertNull(TestGuide.decodeUse("garbage"))
        assertNull(TestGuide.decodeUse(null))
        val counts = mapOf("draw_me" to 3, "picture_art" to 1)
        assertEquals(counts, TestGuide.decodeCounts(TestGuide.encodeCounts(counts)))
        assertEquals(emptyMap<String, Int>(), TestGuide.decodeCounts(null))
        assertEquals(emptyMap<String, Int>(), TestGuide.decodeCounts(""))
    }
}
