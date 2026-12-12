package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Sending the finished log files one by one (#336): what is deleted, and where it stops. */
class RelayLogQueueTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun files(vararg names: String) = names.map { File(tmp.root, it).apply { writeText("{\"t\":1}\n") } }

    /** A sender answering from [answers] in turn, recording the names sent. */
    private class Scripted(vararg answers: LogUploadResult) : LogSender {
        val queue = ArrayDeque(answers.toList())
        val sent = mutableListOf<String>()
        override fun send(file: File): LogUploadResult {
            sent += file.name
            return queue.removeFirst()
        }
    }

    @Test
    fun `every file the relay took is deleted from the phone`() {
        val logs = files("a.jsonl", "b.jsonl")
        val sender = Scripted(LogUploadResult.Sent, LogUploadResult.Sent)
        val run = RelayLogQueue(sender).send(logs) { true }
        assertEquals(listOf("a.jsonl", "b.jsonl"), sender.sent)
        assertEquals(2, run.sent)
        assertEquals(0, run.dropped)
        assertNull(run.stoppedBy)
        assertTrue(logs.none { it.exists() })
    }

    @Test
    fun `a file the relay will never take is dropped, and the rest still go`() {
        val logs = files("a.jsonl", "b.jsonl")
        val run = RelayLogQueue(Scripted(LogUploadResult.Rejected(413, "too large"), LogUploadResult.Sent)).send(logs) { true }
        assertEquals(1, run.sent)
        assertEquals(1, run.dropped)
        assertTrue(logs.none { it.exists() })
    }

    @Test
    fun `a limit or no network stops the run and keeps the rest for the next one`() {
        for (stop in listOf(LogUploadResult.RateLimited("install_limit", 60), LogUploadResult.Failed("no route"))) {
            val logs = files("a.jsonl", "b.jsonl", "c.jsonl")
            val sender = Scripted(LogUploadResult.Sent, stop)
            val run = RelayLogQueue(sender).send(logs) { true }
            assertEquals(listOf("a.jsonl", "b.jsonl"), sender.sent)
            assertEquals(1, run.sent)
            assertEquals(stop, run.stoppedBy)
            assertFalse(logs[0].exists())
            assertTrue("the file not taken stays", logs[1].exists())
            assertTrue(logs[2].exists())
        }
    }

    @Test
    fun `turned off during a run, nothing more is sent`() {
        val logs = files("a.jsonl", "b.jsonl")
        var on = true
        val sender = object : LogSender {
            override fun send(file: File): LogUploadResult {
                on = false // the user turns it off while the first file goes
                return LogUploadResult.Sent
            }
        }
        val run = RelayLogQueue(sender).send(logs) { on }
        assertEquals(1, run.sent)
        assertTrue(run.turnedOff)
        assertTrue(logs[1].exists())
    }

    @Test
    fun `a file gone meanwhile is skipped`() {
        val logs = files("a.jsonl", "b.jsonl")
        logs[0].delete()
        val sender = Scripted(LogUploadResult.Sent)
        val run = RelayLogQueue(sender).send(logs) { true }
        assertEquals(listOf("b.jsonl"), sender.sent)
        assertEquals(1, run.sent)
    }

    @Test
    fun `the next run is a day later, or an hour after a failure, or when the limit says`() {
        val now = 1_000_000_000_000L
        val hour = 3_600_000L
        val ok = LogRun(sent = 3, dropped = 0, stoppedBy = null)
        assertEquals(now + 24 * hour, LogSchedule.nextAfter(ok, now))
        assertEquals(now + 24 * hour, LogSchedule.nextAfter(LogRun(0, 0, null), now))
        assertEquals(now + hour, LogSchedule.nextAfter(LogRun(1, 0, LogUploadResult.Failed("x")), now))
        assertEquals(now + 5 * hour, LogSchedule.nextAfter(LogRun(0, 0, LogUploadResult.RateLimited("install_limit", 5 * 3600)), now))
        // A short wait or none said: at least an hour, so the relay is not asked again and again.
        assertEquals(now + hour, LogSchedule.nextAfter(LogRun(0, 0, LogUploadResult.RateLimited("rate_limited", 60)), now))
        assertEquals(now + hour, LogSchedule.nextAfter(LogRun(0, 0, LogUploadResult.RateLimited(null, null)), now))
        // Never more than a day.
        assertEquals(now + 24 * hour, LogSchedule.nextAfter(LogRun(0, 0, LogUploadResult.RateLimited(null, 9 * 24 * 3600)), now))
        assertTrue(LogSchedule.due(nextAt = now, now = now))
        assertFalse(LogSchedule.due(nextAt = now + 1, now = now))
    }
}
