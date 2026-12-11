package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RelayQueueTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, CrashStore.DIR) }
    private val store by lazy { CrashStore(dir) }

    private fun crash(time: Long, kind: CrashKind = CrashKind.JAVA) =
        CrashInfo(kind, time, "1.0 (build 1)", "Google Pixel, Android 16 (API 36)", "app", "E$time", "x.E\n    at a.b(C.kt:1)")

    /** Answers each send with the next of [answers] (the last one repeats) and counts the sends. */
    private class FakeSender(vararg answers: SendResult) : CrashSender {
        private val queue = answers.toMutableList()
        val sent = mutableListOf<Long>()
        override fun send(info: CrashInfo, installId: String?): SendResult {
            sent += info.time
            return if (queue.size > 1) queue.removeAt(0) else queue.first()
        }
    }

    private val ok = SendResult.Sent("sig", 42)

    @Test
    fun `a crash the relay took is marked and never sent again`() {
        store.save(crash(1_000))
        val sender = FakeSender(ok)
        val queue = RelayQueue(store, sender)
        val saved = store.pending().single()
        assertEquals(ok, queue.send(saved, null))
        assertEquals(ok, queue.send(saved, null))
        assertEquals(1, sender.sent.size)
        assertEquals(RelayMark(RelayMark.Outcome.SENT, "sig", 42), store.relayMark(saved.id))
    }

    @Test
    fun `the start sends new crashes oldest first, once each`() {
        store.save(crash(3_000))
        store.save(crash(2_000))
        val sender = FakeSender(ok)
        val queue = RelayQueue(store, sender)
        assertEquals(2, queue.sendNew(since = 0, installId = null))
        assertEquals(0, queue.sendNew(since = 0, installId = null))
        assertEquals(listOf(2_000L, 3_000L), sender.sent)
    }

    @Test
    fun `crashes from before automatic sending was turned on are not sent by themselves`() {
        store.save(crash(1_000))
        store.save(crash(5_000))
        val sender = FakeSender(ok)
        RelayQueue(store, sender).sendNew(since = 2_000, installId = null)
        assertEquals(listOf(5_000L), sender.sent)
    }

    @Test
    fun `turning automatic reporting off after the first send stops the rest`() {
        store.save(crash(1_000))
        store.save(crash(2_000))
        store.save(crash(3_000))
        var on = true
        // The user turns the switch off while the first request is under way.
        val sender = object : CrashSender {
            val sent = mutableListOf<Long>()
            override fun send(info: CrashInfo, installId: String?): SendResult {
                sent += info.time
                on = false
                return ok
            }
        }
        assertEquals(1, RelayQueue(store, sender).sendNew(since = { if (on) 0L else null }, installId = { null }))
        assertEquals(listOf(1_000L), sender.sent)
        // The other two stay unsent for the next start with the switch on.
        assertEquals(2, store.pending().count { store.relayMark(it.id) == null })
    }

    @Test
    fun `a crash dismissed or sent while the start runs is skipped`() {
        store.save(crash(1_000))
        store.save(crash(2_000))
        store.save(crash(3_000))
        val (first, second, third) = store.pending().sortedBy { it.info.time }
        val sender = object : CrashSender {
            val sent = mutableListOf<Long>()
            override fun send(info: CrashInfo, installId: String?): SendResult {
                sent += info.time
                // Meanwhile the card dismisses the second and Report sends the third.
                store.delete(second.id)
                store.markRelayed(third.id, RelayMark(RelayMark.Outcome.SENT, "other", 9))
                return ok
            }
        }
        assertEquals(1, RelayQueue(store, sender).sendNew(since = 0, installId = null))
        assertEquals(listOf(first.info.time), sender.sent)
    }

    @Test
    fun `the install id is asked again before each request`() {
        store.save(crash(1_000))
        store.save(crash(2_000))
        val ids = mutableListOf<String?>()
        var id: String? = "install-1234"
        val sender = object : CrashSender {
            override fun send(info: CrashInfo, installId: String?): SendResult {
                ids += installId
                id = null // Debug mode turned off after the first request
                return ok
            }
        }
        RelayQueue(store, sender).sendNew(since = { 0L }, installId = { id })
        assertEquals(listOf("install-1234", null), ids)
    }

    @Test
    fun `Report on a crash dismissed since the card was drawn sends nothing`() {
        store.save(crash(1_000))
        val saved = store.pending().single()
        store.delete(saved.id)
        val sender = FakeSender(ok)
        assertEquals(SendResult.Failed(RelayQueue.GONE), RelayQueue(store, sender).send(saved, null))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `a freeze is never sent through the relay`() {
        store.save(crash(1_000, CrashKind.ANR))
        val sender = FakeSender(ok)
        assertEquals(0, RelayQueue(store, sender).sendNew(since = 0, installId = null))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `a rate limit stops the start and leaves the crashes for the next one`() {
        store.save(crash(1_000))
        store.save(crash(2_000))
        val sender = FakeSender(SendResult.RateLimited(60), ok)
        val queue = RelayQueue(store, sender)
        assertEquals(0, queue.sendNew(since = 0, installId = null))
        assertEquals(listOf(1_000L), sender.sent)
        assertTrue(store.pending().all { store.relayMark(it.id) == null })
        assertEquals(2, queue.sendNew(since = 0, installId = null))
    }

    @Test
    fun `a failure leaves the crash unmarked for the next start`() {
        store.save(crash(1_000))
        val queue = RelayQueue(store, FakeSender(SendResult.Failed("offline")))
        queue.sendNew(since = 0, installId = null)
        assertNull(store.relayMark(store.pending().single().id))
    }

    @Test
    fun `a crash the relay refused is marked and not sent again`() {
        store.save(crash(1_000))
        store.save(crash(2_000))
        val sender = FakeSender(SendResult.Rejected(400, "bad"), ok)
        val queue = RelayQueue(store, sender)
        assertEquals(1, queue.sendNew(since = 0, installId = null))
        assertEquals(0, queue.sendNew(since = 0, installId = null))
        assertEquals(listOf(1_000L, 2_000L), sender.sent)
        assertEquals(RelayMark.Outcome.REJECTED, store.relayMark(store.pending().last().id)?.outcome)
    }

    @Test
    fun `the relay mark survives the debug sync's sent mark and goes with Dismiss`() {
        store.save(crash(1_000))
        val saved = store.pending().single()
        assertTrue(store.markRelayed(saved.id, RelayMark(RelayMark.Outcome.SENT, "sig")))
        assertTrue(store.markSent(saved.file))
        assertEquals(RelayMark(RelayMark.Outcome.SENT, "sig"), store.relayMark(saved.id))
        assertTrue(store.unsent().isEmpty())
        assertEquals(1, store.pending().size)
        store.delete(saved.id)
        assertNull(store.relayMark(saved.id))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `no mark is written for a crash that is gone`() {
        assertEquals(false, store.markRelayed("crash-1-gone", RelayMark(RelayMark.Outcome.SENT)))
    }

    @Test
    fun `a mark reads back what was written`() {
        val mark = RelayMark(RelayMark.Outcome.REJECTED, reason = "two\nlines")
        assertEquals(RelayMark(RelayMark.Outcome.REJECTED, reason = "two lines"), RelayMark.parse(mark.serialize()))
        assertNull(RelayMark.parse("nonsense"))
    }
}
