package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipChipTest {

    @Test
    fun `the chip shows the copied text on one line`() {
        assertEquals("Привет, как дела?", ClipChip.label("  Привет,\n  как   дела?\t", sensitive = false))
    }

    @Test
    fun `long text is shortened with an ellipsis`() {
        val label = ClipChip.label("a".repeat(100), sensitive = false)!!
        assertEquals(ClipChip.MAX_LABEL, label.length)
        assertTrue(label.endsWith("…"))
    }

    @Test
    fun `text of exactly the limit is shown whole`() {
        val exact = "b".repeat(ClipChip.MAX_LABEL)
        assertEquals(exact, ClipChip.label(exact, sensitive = false))
        val over = ClipChip.label("b".repeat(ClipChip.MAX_LABEL + 1), sensitive = false)!!
        assertEquals(ClipChip.MAX_LABEL, over.length)
        assertTrue(over.endsWith("…"))
    }

    @Test
    fun `an emoji at the cut is not split in half`() {
        val text = "a".repeat(ClipChip.MAX_LABEL - 2) + "😀" + "tail"
        val label = ClipChip.label(text, sensitive = false)!!
        assertFalse(label.dropLast(1).last().isHighSurrogate())
        assertTrue(label.endsWith("…"))
    }

    @Test
    fun `a huge copy is only looked at in part`() {
        val huge = "word ".repeat(100_000)
        val label = ClipChip.label(huge, sensitive = false)!!
        assertTrue(label.length <= ClipChip.MAX_LABEL)
        assertTrue(label.endsWith("…"))
    }

    @Test
    fun `a short start of a long copy still shows that there is more`() {
        val text = " ".repeat(ClipChip.SCAN_CHARS - 3) + "abc" + " more text"
        assertEquals("abc…", ClipChip.label(text, sensitive = false))
    }

    @Test
    fun `sensitive text is hidden`() {
        assertEquals(ClipChip.HIDDEN, ClipChip.label("hunter2", sensitive = true))
    }

    @Test
    fun `nothing to paste gives no chip`() {
        assertNull(ClipChip.label(null, sensitive = false))
        assertNull(ClipChip.label(" \n\t ", sensitive = false))
        assertNull(ClipChip.label("", sensitive = true))
    }

    @Test
    fun `a copy is offered for an hour`() {
        val copied = 1_000_000L
        assertTrue(ClipChip.isFresh(copied, copied))
        assertTrue(ClipChip.isFresh(copied, copied + ClipChip.FRESH_MS - 1))
        assertFalse(ClipChip.isFresh(copied, copied + ClipChip.FRESH_MS))
        assertFalse(ClipChip.isFresh(copied, copied - 1)) // a clock that went back
    }
}
