package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

/** Feedback that could not go yet waits on the phone and goes later; nothing is lost silently (#278). */
class FeedbackOutboxTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, FeedbackOutbox.DIR) }
    private var now = 1_765_454_400_000L

    /** Answers each send with the next of [answers] (the last one repeats) and keeps the bodies sent. */
    private class FakeSender(vararg answers: FeedbackResult) : FeedbackSender {
        private val queue = answers.toMutableList()
        val sent = mutableListOf<String>()
        override fun send(json: String): FeedbackResult {
            sent += json
            return if (queue.size > 1) queue.removeAt(0) else queue.first()
        }
    }

    private val offline = FeedbackResult.Failed("no network")
    private val limited = FeedbackResult.RateLimited(FeedbackResult.INSTALL_LIMIT, 3600)
    private val refused = FeedbackResult.Rejected(400, "invalid", "title is too long")

    private fun outbox(sender: FeedbackSender) = FeedbackOutbox(dir, sender) { now++ }

    /** Message [n]'s id, a UUID as FeedbackPayload.newMessageId makes them. */
    private fun mid(n: Int) = String.format(Locale.ROOT, "00000000-0000-4000-8000-%012d", n)
    private fun body(n: Int) = "{\"messageId\":\"${mid(n)}\",\"n\":$n}"

    private fun FeedbackOutbox.submit(kind: FeedbackKind, title: String, n: Int) = submit(kind, title, mid(n), body(n))

    @Test
    fun `a message the relay took is not kept`() {
        val box = outbox(FakeSender(FeedbackResult.Sent))
        assertEquals(FeedbackOutbox.Outcome.Sent, box.submit(FeedbackKind.IDEA, "t", 1))
        assertTrue(box.pending().isEmpty())
    }

    @Test
    fun `offline, the message is kept exactly as previewed and goes at the next try`() {
        val sender = FakeSender(offline)
        val box = outbox(sender)
        assertEquals(FeedbackOutbox.Outcome.Queued(offline), box.submit(FeedbackKind.BUG, "Crash", 1))
        val kept = box.pending().single()
        assertEquals(FeedbackKind.BUG, kept.kind)
        assertEquals("Crash", kept.title)
        assertEquals(body(1), kept.json)
        assertNull(kept.refused)
        assertTrue(box.hasWaiting())

        val later = FakeSender(FeedbackResult.Sent)
        assertEquals(1, outbox(later).flush())
        assertEquals(listOf(body(1)), later.sent)
        assertTrue(outbox(later).pending().isEmpty())
    }

    @Test
    fun `the kept message keeps its message id`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "Crash", 7)
        val kept = outbox(FakeSender(offline)).pending().single()
        assertEquals(mid(7), kept.messageId)
        assertTrue(kept.json.contains("\"messageId\":\"${mid(7)}\""))
    }

    @Test
    fun `every retry sends the same message id, so the relay files it once`() {
        // The first answer is lost (the relay may have stored it), then two more tries fail before one gets through.
        val first = FakeSender(offline)
        outbox(first).submit(FeedbackKind.IDEA, "once", 3)
        val retries = FakeSender(offline, limited, FeedbackResult.Sent)
        repeat(3) { outbox(retries).flush() }
        val all = first.sent + retries.sent
        assertEquals(4, all.size)
        assertEquals(setOf(body(3)), all.toSet())
        assertTrue(outbox(retries).pending().isEmpty())
    }

    @Test
    fun `a message refused later keeps its id with the mark`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.FEATURE, "first", 1)
        outbox(FakeSender(refused)).flush()
        val left = box.pending().single()
        assertEquals("title is too long", left.refused)
        assertEquals(mid(1), left.messageId)
        assertEquals(body(1), left.json)
    }

    @Test
    fun `a message is kept 30 days from the first Send, then deleted unsent and counted once`() {
        val start = now
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "Crash", 1)
        val kept = box.pending().single()
        assertTrue(kept.firstTry in start..start + 1)
        assertEquals(FeedbackOutbox.EXPIRY_DAYS, FeedbackOutbox.daysLeft(kept, kept.firstTry))

        // A moment before the 30 days: still kept, and a retry still goes.
        now = kept.firstTry + FeedbackOutbox.EXPIRY_MS - 1_000
        assertEquals(1, FeedbackOutbox.daysLeft(box.pending().single(), now))
        val before = FakeSender(offline)
        outbox(before).flush()
        assertEquals(listOf(body(1)), before.sent)
        assertEquals(0, box.expiredCount())

        // At 30 days: never sent again, gone from the phone, and the form is told once.
        now = kept.firstTry + FeedbackOutbox.EXPIRY_MS
        val after = FakeSender(FeedbackResult.Sent)
        assertEquals(0, outbox(after).flush())
        assertTrue(after.sent.isEmpty())
        assertTrue(box.pending().isEmpty())
        assertFalse(box.hasWaiting())
        assertEquals(1, box.expiredCount())
        box.ackExpired(1)
        assertEquals(0, box.expiredCount())
    }

    @Test
    fun `expiry counts from the first Send, not from a later retry or refusal`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.IDEA, "a", 1)
        val first = box.pending().single().firstTry
        now = first + 10 * FeedbackOutbox.DAY_MS
        outbox(FakeSender(refused)).flush()
        val marked = box.pending().single()
        assertEquals("title is too long", marked.refused)
        assertEquals(first, marked.firstTry)
        // A message refused for good expires too: nothing waits on the phone for ever.
        now = first + FeedbackOutbox.EXPIRY_MS
        assertTrue(box.pending().isEmpty())
        assertEquals(1, box.expiredCount())
    }

    @Test
    fun `messages that expire while the form is closed are reported as a count, without their text`() {
        val box = outbox(FakeSender(offline))
        (1..2).forEach { box.submit(FeedbackKind.QUESTION, "secret $it", it) }
        now += FeedbackOutbox.EXPIRY_MS + 1
        // The app's start: no send, the two go.
        assertFalse(outbox(FakeSender(FeedbackResult.Sent)).hasWaiting())
        val left = dir.listFiles().orEmpty().filter { it.isFile }
        assertEquals(listOf("expired.count"), left.map { it.name })
        assertEquals("2", left.single().readText())
        // The form opens later: told once, and forgotten only once it has shown it.
        assertEquals(2, box.expiredCount())
        box.ackExpired(2)
        assertTrue(dir.listFiles().orEmpty().none { it.isFile })
    }

    @Test
    fun `the expired count stays until the form has shown it`() {
        val box = outbox(FakeSender(offline))
        (1..3).forEach { box.submit(FeedbackKind.BUG, "b$it", it) }
        now += FeedbackOutbox.EXPIRY_MS + 1
        // A page asks, then is torn down before it shows the count (the phone turned): still there.
        assertEquals(3, box.expiredCount())
        assertEquals(3, box.expiredCount())
        // The new page shows it and says so.
        box.ackExpired(3)
        assertEquals(0, box.expiredCount())
        assertTrue(dir.listFiles().orEmpty().none { it.isFile })
    }

    @Test
    fun `an expiry while a page shows the count is not lost by its acknowledgement`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "old", 1)
        now += 10 * FeedbackOutbox.DAY_MS
        box.submit(FeedbackKind.BUG, "newer", 2)
        now += FeedbackOutbox.EXPIRY_MS - 5 * FeedbackOutbox.DAY_MS
        assertEquals(1, box.expiredCount()) // the page shows 1
        now += 10 * FeedbackOutbox.DAY_MS
        assertTrue(box.pending().isEmpty()) // meanwhile the second expires
        box.ackExpired(1)
        assertEquals(1, box.expiredCount())
    }

    @Test
    fun `a write that never finished leaves no temporary file behind`() {
        dir.mkdirs()
        // The app stopped mid-write: a temporary copy of a message that never became one.
        val stray = File(dir, "fb-000000000000001-abcdef12.tmp").apply { writeText("kind: bug\n---\n{\"text\":\"secret\"}") }
        val other = File(dir, "notes.tmp").apply { writeText("not ours") }
        assertTrue(outbox(FakeSender(offline)).pending().isEmpty())
        assertFalse(stray.exists())
        assertTrue(other.exists())
        // Saving and flushing leave none either.
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.IDEA, "i", 1)
        box.flush()
        assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("fb-") && it.name.endsWith(".tmp") })
    }

    @Test
    fun `a write that fails deletes its temporary file`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "b", 1)
        val kept = box.pending().single()
        // The temporary file cannot be written: an (empty) folder stands where it would go.
        val tmpFile = File(dir, kept.id + ".tmp")
        assertTrue(tmpFile.mkdir())
        outbox(FakeSender(refused)).flush() // tries to mark it refused: the write fails
        assertFalse(tmpFile.exists())
        // Unmarked, the message is still kept whole and is tried again next time.
        val still = box.pending().single()
        assertNull(still.refused)
        assertEquals(body(1), still.json)
    }

    @Test
    fun `a rate limit keeps the message too, with the limit for the form to show`() {
        assertEquals(FeedbackOutbox.Outcome.Queued(limited), outbox(FakeSender(limited)).submit(FeedbackKind.QUESTION, "q", 1))
        assertEquals(1, outbox(FakeSender(limited)).pending().size)
    }

    @Test
    fun `a message refused for good is not kept, the form keeps it and says why`() {
        val box = outbox(FakeSender(refused))
        assertEquals(FeedbackOutbox.Outcome.Rejected(refused), box.submit(FeedbackKind.BUG, "t", 1))
        assertTrue(box.pending().isEmpty())
    }

    @Test
    fun `waiting messages go oldest first`() {
        val box = outbox(FakeSender(offline))
        (1..3).forEach { box.submit(FeedbackKind.IDEA, "m$it", it) }
        assertEquals(listOf("m1", "m2", "m3"), box.pending().map { it.title })
        val later = FakeSender(FeedbackResult.Sent)
        assertEquals(3, outbox(later).flush())
        assertEquals(listOf(body(1), body(2), body(3)), later.sent)
    }

    @Test
    fun `a limit or failure stops the flush, the rest wait for the next try`() {
        val box = outbox(FakeSender(offline))
        (1..3).forEach { box.submit(FeedbackKind.IDEA, "m$it", it) }
        val sender = FakeSender(FeedbackResult.Sent, limited)
        assertEquals(1, outbox(sender).flush())
        assertEquals(listOf(body(1), body(2)), sender.sent)
        assertEquals(listOf("m2", "m3"), box.pending().map { it.title })
    }

    @Test
    fun `a waiting message refused later is marked and stays for the user to see`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.FEATURE, "first", 1)
        box.submit(FeedbackKind.FEATURE, "second", 2)
        val sender = FakeSender(refused, FeedbackResult.Sent)
        assertEquals(1, outbox(sender).flush())
        val left = box.pending().single()
        assertEquals("first", left.title)
        assertEquals("title is too long", left.refused)
        assertEquals(FeedbackKind.FEATURE, left.kind)
        assertFalse(box.hasWaiting())

        // Never tried again: the user deletes it.
        val again = FakeSender(FeedbackResult.Sent)
        assertEquals(0, outbox(again).flush())
        assertTrue(again.sent.isEmpty())
        assertTrue(box.delete(left.id))
        assertTrue(box.pending().isEmpty())
    }

    @Test
    fun `a full queue keeps nothing more and says so`() {
        val box = outbox(FakeSender(offline))
        repeat(FeedbackOutbox.MAX_QUEUED) { box.submit(FeedbackKind.IDEA, "m$it", it) }
        assertEquals(FeedbackOutbox.Outcome.NotQueued(offline, queueFull = true), box.submit(FeedbackKind.IDEA, "one more", 99))
        assertEquals(FeedbackOutbox.MAX_QUEUED, box.pending().size)
    }

    @Test
    fun `a queue that cannot be written says so instead of losing the message`() {
        // A file where the folder should be: nothing can be written there.
        tmp.root.resolve(FeedbackOutbox.DIR).writeText("not a folder")
        val box = outbox(FakeSender(offline))
        assertEquals(FeedbackOutbox.Outcome.NotQueued(offline, queueFull = false), box.submit(FeedbackKind.BUG, "t", 1))
    }

    @Test
    fun `delete removes only that message`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.IDEA, "a", 1)
        box.submit(FeedbackKind.IDEA, "b", 2)
        assertTrue(box.delete(box.pending().first().id))
        assertEquals(listOf("b"), box.pending().map { it.title })
        assertFalse(box.delete("fb-nothing"))
    }

    @Test
    fun `the kept file reads back what was written, a title on one line`() {
        val text = FeedbackOutbox.serialize("bug", "two\nlines", "no\r\nway", "{\"text\":\"a\\n---\\nb\"}", mid(5), 1234L)
        val item = FeedbackOutbox.parse("fb-1", text)!!
        assertEquals(QueuedFeedback("fb-1", FeedbackKind.BUG, "two lines", "{\"text\":\"a\\n---\\nb\"}", "no way", mid(5), 1234L), item)
        // Without a first try, the time in the file's name stands in.
        val old = FeedbackOutbox.parse("fb-001765454400000-abcd1234", FeedbackOutbox.serialize("idea", "t", null, "{}"))!!
        assertEquals(1_765_454_400_000L, old.firstTry)
        assertNull(FeedbackOutbox.parse("fb-2", "garbage"))
        assertNull(FeedbackOutbox.parse("fb-3", "kind: bug\n---\nnot json"))
    }

    @Test
    fun `a message set aside by a replace that never finished comes back`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "b", 1)
        val kept = box.pending().single()
        val file = File(dir, kept.id + ".txt")
        // The app stopped after the old file stepped aside, before the new one took its place.
        assertTrue(file.renameTo(File(dir, kept.id + ".txt.old")))
        val back = box.pending().single()
        assertEquals(kept.id, back.id)
        assertEquals(body(1), back.json)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".old") })
    }

    @Test
    fun `a stepped-aside copy is dropped once the new version is in place`() {
        val box = outbox(FakeSender(offline))
        box.submit(FeedbackKind.BUG, "b", 1)
        val kept = box.pending().single()
        File(dir, kept.id + ".txt.old").writeText("an older version")
        outbox(FakeSender(refused)).flush() // replaces the file to mark it refused
        assertEquals("title is too long", box.pending().single().refused)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".old") || it.name.endsWith(".tmp") })
    }

    @Test
    fun `files that are not kept messages are left alone`() {
        dir.mkdirs()
        File(dir, "notes.txt").writeText("hello")
        File(dir, "fb-0.txt").writeText("damaged")
        assertTrue(outbox(FakeSender(FeedbackResult.Sent)).pending().isEmpty())
    }
}
