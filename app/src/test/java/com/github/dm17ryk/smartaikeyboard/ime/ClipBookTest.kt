package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ClipBookTest {
    /** A history file in memory; [failReads] read errors come first. */
    private class FakeStorage(var saved: String? = null, var failReads: Int = 0) : ClipStorage {
        var reads = 0
        var deletes = 0

        override fun read(): String? {
            reads++
            if (failReads > 0) {
                failReads--
                throw IOException("disk busy")
            }
            return saved
        }

        override fun write(text: String) {
            saved = text
        }

        override fun delete() {
            deletes++
            saved = null
        }
    }

    @Test
    fun `turning the history off erases the cards, the last copy seen and the file`() {
        val storage = FakeStorage()
        val book = ClipBook(storage)
        book.record("kept", 1000, ClipHistory.eventKey(1000, 4), copied = false)
        book.update { ClipHistory.togglePin(it, "kept") }
        book.forget()
        assertTrue(book.items().isEmpty())
        assertNull(storage.saved)
        assertEquals(1, storage.deletes)
        // On again: the copy still on the clipboard is recorded, not taken as already seen.
        assertTrue(book.record("kept", 1000, ClipHistory.eventKey(1000, 4), copied = false))
        assertEquals(listOf("kept"), book.items().map { it.text })
    }

    @Test
    fun `nothing saved yet is an empty history, read once`() {
        val storage = FakeStorage()
        val book = ClipBook(storage)
        assertTrue(book.items().isEmpty())
        book.items()
        assertEquals(1, storage.reads)
    }

    @Test
    fun `a read error is reported and tried again, and the saved history is not overwritten meanwhile`() {
        val original = FakeStorage().also { s ->
            val b = ClipBook(s)
            b.record("old", 1000, ClipHistory.eventKey(1000, 3), copied = false)
        }.saved
        val storage = FakeStorage(saved = original, failReads = 1)
        val errors = mutableListOf<IOException>()
        val book = ClipBook(storage) { errors += it }

        book.record("new", 2000, ClipHistory.eventKey(2000, 3), copied = true)
        assertEquals(1, errors.size)
        assertEquals(original, storage.saved) // not replaced by a history of only the new copy

        assertEquals(listOf("old"), book.items().map { it.text }) // read again, this time it works
        assertEquals(2, storage.reads)
    }

    @Test
    fun `a history read ahead of time is used without reading again`() {
        val storage = FakeStorage(saved = "@\n1000\t0\tearly\n")
        val book = ClipBook(storage)
        book.preloaded(Result.success(storage.read()))
        assertEquals(listOf("early"), book.items().map { it.text })
        assertEquals(1, storage.reads) // only the read made ahead of time
    }

    @Test
    fun `a late read ahead of time does not undo changes made since`() {
        val storage = FakeStorage(saved = "@\n1000\t0\told\n")
        val stale = Result.success(storage.read())
        val book = ClipBook(storage)
        book.update { ClipHistory.delete(it, "old") } // read here, at once
        book.preloaded(stale)
        assertTrue(book.items().isEmpty())
    }

    @Test
    fun `a failed read ahead of time is reported and the next use reads again`() {
        val storage = FakeStorage(saved = "@\n1000\t0\tkept\n")
        val errors = mutableListOf<IOException>()
        val book = ClipBook(storage) { errors += it }
        book.preloaded(Result.failure(IOException("disk busy")))
        assertEquals(1, errors.size)
        assertEquals(listOf("kept"), book.items().map { it.text })
    }

    @Test
    fun `a copy without a key saves no identity and is always recorded`() {
        val storage = FakeStorage(saved = "@c7:12345\n") // a fingerprint an earlier build saved
        val book = ClipBook(storage)
        assertTrue(book.record("a", 1000, key = null, copied = true))
        assertTrue(storage.saved!!.startsWith("@\n"))
        assertTrue(book.record("b", 2000, key = null, copied = true))
        assertEquals(listOf("b", "a"), book.items().map { it.text })
    }

    @Test
    fun `the same copy seen again on opening is not recorded twice`() {
        val book = ClipBook(FakeStorage())
        val key = ClipHistory.eventKey(1000, 1)
        assertTrue(book.record("a", 1000, key, copied = false))
        book.update { ClipHistory.delete(it, "a") }
        assertFalse(book.record("a", 1000, key, copied = false)) // a deleted card stays deleted
        assertTrue(book.record("a", 3000, ClipHistory.eventKey(3000, 1), copied = true))
    }

    @Test
    fun `the history and the last copy seen survive a restart`() {
        val storage = FakeStorage()
        val key = ClipHistory.eventKey(1000, 1)
        ClipBook(storage).record("a", 1000, key, copied = false)
        val again = ClipBook(storage)
        assertEquals(listOf("a"), again.items().map { it.text })
        again.update { ClipHistory.delete(it, "a") }
        assertFalse(again.record("a", 1000, key, copied = false))
    }
}
