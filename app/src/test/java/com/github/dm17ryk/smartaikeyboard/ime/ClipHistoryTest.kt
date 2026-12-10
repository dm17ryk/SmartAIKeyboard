package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipHistoryTest {
    private val hour = 60L * 60 * 1000

    @Test
    fun `new copies come first`() {
        val items = ClipHistory.add(ClipHistory.add(emptyList(), "one", 1000), "two", 2000)
        assertEquals(listOf("two", "one"), ClipHistory.visible(items, 3000, hour).map { it.text })
    }

    @Test
    fun `copying the same text again moves it to the top and keeps its pin`() {
        var items = ClipHistory.add(emptyList(), "one", 1000)
        items = ClipHistory.togglePin(items, "one", 1000)
        items = ClipHistory.add(items, "two", 2000)
        items = ClipHistory.add(items, "one", 3000)
        assertEquals(2, items.size)
        val one = items.first { it.text == "one" }
        assertEquals(3000L, one.at)
        assertTrue(one.pinned)
    }

    @Test
    fun `blank and very long copies are not kept`() {
        assertEquals(emptyList<ClipItem>(), ClipHistory.add(emptyList(), "  \n ", 1000))
        val long = "x".repeat(ClipHistory.MAX_CHARS + 1)
        assertEquals(emptyList<ClipItem>(), ClipHistory.add(emptyList(), long, 1000))
    }

    @Test
    fun `pinned items stay at the top and never expire`() {
        var items = ClipHistory.add(emptyList(), "old pinned", 0)
        items = ClipHistory.togglePin(items, "old pinned", 0)
        items = ClipHistory.add(items, "old", 0)
        items = ClipHistory.add(items, "new", 5 * hour)
        val shown = ClipHistory.visible(items, 5 * hour + 1, hour).map { it.text }
        assertEquals(listOf("old pinned", "new"), shown)
    }

    @Test
    fun `pinning keeps the copy time, unpinning restarts it and puts the card first among the others`() {
        var items = ClipHistory.add(emptyList(), "a", 1000)
        items = ClipHistory.add(items, "b", 2000)
        items = ClipHistory.togglePin(items, "a", 2500)
        assertEquals(1000L, items.first { it.text == "a" }.at)
        assertEquals(listOf("a", "b"), ClipHistory.visible(items, 3000, hour).map { it.text })
        items = ClipHistory.togglePin(items, "a", 3000)
        assertEquals(3000L, items.first { it.text == "a" }.at)
        assertEquals(listOf("a", "b"), ClipHistory.visible(items, 3000, hour).map { it.text })
    }

    @Test
    fun `setting the pin twice gives the same result as once`() {
        val items = ClipHistory.add(emptyList(), "a", 1000)
        val pinned = ClipHistory.setPin(items, "a", pinned = true, now = 2000)
        assertEquals(pinned, ClipHistory.setPin(pinned, "a", pinned = true, now = 3000))
        val unpinned = ClipHistory.setPin(pinned, "a", pinned = false, now = 4000)
        assertEquals(4000L, unpinned.single().at)
        // Unpinning a card already unpinned does not restart its clock.
        assertEquals(unpinned, ClipHistory.setPin(unpinned, "a", pinned = false, now = 5000))
    }

    @Test
    fun `a card pinned long ago and unpinned stays for the whole keep time from the unpin`() {
        var items = ClipHistory.add(emptyList(), "old", 0)
        items = ClipHistory.togglePin(items, "old", 0)
        val unpinAt = 24 * hour // pinned a day ago, kept for an hour
        items = ClipHistory.togglePin(items, "old", unpinAt)
        assertEquals(listOf("old"), ClipHistory.prune(items, unpinAt, hour).map { it.text })
        assertEquals(listOf("old"), ClipHistory.visible(items, unpinAt + hour - 1, hour).map { it.text })
        assertEquals(unpinAt + hour, ClipHistory.nextExpiry(items, hour))
        assertTrue(ClipHistory.visible(items, unpinAt + hour, hour).isEmpty())
    }

    @Test
    fun `unpinning an old card with the history full drops only the oldest other card`() {
        var items = ClipHistory.togglePin(ClipHistory.add(emptyList(), "old", 0), "old", 0)
        val now = 24 * hour
        for (i in 1..ClipHistory.MAX_UNPINNED) items = ClipHistory.add(items, "t$i", now - hour / 2 + i)
        items = ClipHistory.togglePin(items, "old", now)
        val shown = ClipHistory.visible(ClipHistory.prune(items, now, hour), now, hour).map { it.text }
        assertEquals(ClipHistory.MAX_UNPINNED, shown.size)
        assertEquals("old", shown.first())
        assertTrue("t1" !in shown) // the cap's one drop
        assertTrue("t2" in shown)
    }

    @Test
    fun `delete removes one item, clear removes all but the pinned`() {
        var items = ClipHistory.add(emptyList(), "a", 1000)
        items = ClipHistory.add(items, "b", 2000)
        items = ClipHistory.add(items, "c", 3000)
        items = ClipHistory.togglePin(items, "a", 3000)
        assertEquals(listOf("a", "c"), ClipHistory.visible(ClipHistory.delete(items, "b"), 4000, hour).map { it.text })
        assertEquals(listOf("a"), ClipHistory.clear(items).map { it.text })
    }

    @Test
    fun `only the newest unpinned items are kept`() {
        var items = emptyList<ClipItem>()
        for (i in 0..ClipHistory.MAX_UNPINNED) items = ClipHistory.add(items, "t$i", i.toLong())
        assertEquals(ClipHistory.MAX_UNPINNED, items.size)
        assertTrue(items.none { it.text == "t0" })
    }

    @Test
    fun `prune drops expired unpinned items`() {
        var items = ClipHistory.add(emptyList(), "old", 0)
        items = ClipHistory.add(items, "new", 2 * hour)
        assertEquals(listOf("new"), ClipHistory.prune(items, 2 * hour + 1, hour).map { it.text })
    }

    @Test
    fun `items survive saving with new lines, tabs and backslashes`() {
        var items = ClipHistory.add(emptyList(), "line 1\nline 2\ttab \\ slash\r\n", 1000)
        items = ClipHistory.add(items, "plain", 2000)
        items = ClipHistory.togglePin(items, "plain", 2000)
        assertEquals(items, ClipHistory.decode(ClipHistory.encode(items)))
    }

    @Test
    fun `damaged lines are skipped when reading`() {
        val text = "garbage\n1000\t1\tkept\nx\t0\tbad time\n"
        assertEquals(listOf(ClipItem("kept", 1000, pinned = true)), ClipHistory.decode(text))
    }

    @Test
    fun `a copy is told apart by its time and length, not by being newer`() {
        assertEquals(ClipHistory.eventKey(5000, 3), ClipHistory.eventKey(5000, 3))
        assertTrue(ClipHistory.eventKey(5000, 3) != ClipHistory.eventKey(5000, 4))
        // A clock set back gives an earlier time: still a new copy.
        assertTrue(ClipHistory.eventKey(4000, 3) != ClipHistory.eventKey(5000, 3))
    }

    @Test
    fun `unpinning keeps the cap and the unpinned card`() {
        var items = ClipHistory.togglePin(ClipHistory.add(emptyList(), "first", 0), "first", 0)
        for (i in 1..ClipHistory.MAX_UNPINNED) items = ClipHistory.add(items, "t$i", i.toLong())
        items = ClipHistory.togglePin(items, "first", 100)
        assertEquals(ClipHistory.MAX_UNPINNED, items.count { !it.pinned })
        assertTrue(items.any { it.text == "first" })
        assertTrue(items.none { it.text == "t1" })
    }

    @Test
    fun `a damaged file with one text many times is read once and unpinning it does not crash`() {
        val line = "1000\t1\tsame\n"
        val items = ClipHistory.decode(line.repeat(ClipHistory.MAX_UNPINNED + 5) + "2000\t0\tother\n")
        assertEquals(listOf("same", "other"), items.map { it.text })
        // Even if duplicates reach cap() some other way, a negative drop count is clamped.
        val dupes = List(ClipHistory.MAX_UNPINNED + 5) { ClipItem("same", it.toLong(), pinned = true) } + ClipItem("other", 0)
        val unpinned = ClipHistory.togglePin(dupes, "same", 0)
        assertTrue(unpinned.none { it.text == "other" })
        assertTrue(unpinned.all { it.text == "same" && !it.pinned })
    }

    @Test
    fun `pinning does not drop any other card`() {
        var items = emptyList<ClipItem>()
        for (i in 1..ClipHistory.MAX_UNPINNED) items = ClipHistory.add(items, "t$i", i.toLong())
        assertEquals(ClipHistory.MAX_UNPINNED, ClipHistory.togglePin(items, "t5", 100).size)
    }

    @Test
    fun `with clip times every copy seen is recorded or marked as seen`() {
        for (copied in listOf(true, false)) {
            assertEquals(ClipAction.RECORD, ClipHistory.action(timed = true, copied = copied, keepable = true))
            assertEquals(ClipAction.MARK_SEEN, ClipHistory.action(timed = true, copied = copied, keepable = false))
        }
    }

    @Test
    fun `without clip times only a copy just reported is recorded and nothing else is kept`() {
        assertEquals(ClipAction.RECORD, ClipHistory.action(timed = false, copied = true, keepable = true))
        // Seen on opening: it may be an old copy, and telling it apart would mean saving its content.
        assertEquals(ClipAction.NONE, ClipHistory.action(timed = false, copied = false, keepable = true))
        // Private or too long: no fingerprint of it is ever saved.
        assertEquals(ClipAction.NONE, ClipHistory.action(timed = false, copied = true, keepable = false))
        assertEquals(ClipAction.NONE, ClipHistory.action(timed = false, copied = false, keepable = false))
    }

    @Test
    fun `the next expiry is the oldest unpinned copy's, pinned ones never expire`() {
        var items = ClipHistory.add(emptyList(), "pinned", 100)
        items = ClipHistory.togglePin(items, "pinned", 100)
        assertEquals(null, ClipHistory.nextExpiry(items, hour))
        items = ClipHistory.add(ClipHistory.add(items, "a", 2000), "b", 1000)
        assertEquals(1000 + hour, ClipHistory.nextExpiry(items, hour))
    }

    @Test
    fun `keep times parse from their names`() {
        assertEquals(ClipKeep.DEFAULT, ClipKeep.byName(null))
        assertEquals(ClipKeep.HOURS_6, ClipKeep.byName("HOURS_6"))
    }
}
