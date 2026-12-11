package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RelayCrashSenderTest {
    private val crash = CrashInfo(CrashKind.JAVA, 1_765_454_400_000, "1.0 (build 1)", "Google Pixel 8, Android 15 (API 35)", "app", "E", "x.E\n    at a.b(C.kt:1)")
    private val url = "https://relay.example/v1/crash"

    /** A transport that answers [answer] and remembers what it was given. */
    private class FakeTransport(private val answer: () -> RelayAnswer) : RelayTransport {
        val posts = mutableListOf<Pair<String, String>>()
        override fun post(url: String, json: ByteArray): RelayAnswer {
            posts += url to String(json, Charsets.UTF_8)
            return answer()
        }
    }

    private fun sendWith(answer: RelayAnswer) = RelayCrashSender(url, FakeTransport { answer }).send(crash, null)

    @Test
    fun `202 with an issue is sent with its signature and issue number`() {
        assertEquals(SendResult.Sent("ab12cd", 321), sendWith(RelayAnswer(202, "{\"signature\":\"ab12cd\",\"issue\":321}")))
    }

    @Test
    fun `202 before the issue exists is sent without a number`() {
        assertEquals(SendResult.Sent("ab12cd", null), sendWith(RelayAnswer(202, "{\"signature\":\"ab12cd\",\"issue\":null}")))
    }

    @Test
    fun `429 is rate limited with the retry-after seconds`() {
        assertEquals(SendResult.RateLimited(60), sendWith(RelayAnswer(429, "{\"error\":\"too many reports, try later\"}", "60")))
        assertEquals(SendResult.RateLimited(null), sendWith(RelayAnswer(429, "", "soon")))
    }

    @Test
    fun `400, 413 and 415 are rejected for good, with the relay's reason`() {
        assertEquals(SendResult.Rejected(400, "stack has more than 600 lines"), sendWith(RelayAnswer(400, "{\"error\":\"stack has more than 600 lines\"}")))
        assertEquals(SendResult.Rejected(413, "body is larger than 524288 bytes"), sendWith(RelayAnswer(413, "{\"error\":\"body is larger than 524288 bytes\"}")))
        assertEquals(SendResult.Rejected(415, "HTTP 415"), sendWith(RelayAnswer(415, "")))
    }

    @Test
    fun `an escaped quote in the reason is read back`() {
        assertEquals(SendResult.Rejected(400, "kind must be \"java\" or \"native\""), sendWith(RelayAnswer(400, "{\"error\":\"kind must be \\\"java\\\" or \\\"native\\\"\"}")))
    }

    @Test
    fun `503 and 500 fail, to be tried again later`() {
        assertEquals(SendResult.Failed("HTTP 503: storage unavailable, try later"), sendWith(RelayAnswer(503, "{\"error\":\"storage unavailable, try later\"}", "60")))
        assertEquals(SendResult.Failed("HTTP 500"), sendWith(RelayAnswer(500, "")))
        assertEquals(SendResult.Failed("HTTP 404: not found"), sendWith(RelayAnswer(404, "{\"error\":\"not found\"}")))
    }

    @Test
    fun `no network fails, to be tried again later`() {
        val sender = RelayCrashSender(url, FakeTransport { throw IOException("Unable to resolve host") })
        assertEquals(SendResult.Failed("Unable to resolve host"), sender.send(crash, null))
    }

    @Test
    fun `the body goes to the relay's address as the payload builds it`() {
        val transport = FakeTransport { RelayAnswer(202, "{\"signature\":\"s\",\"issue\":1}") }
        RelayCrashSender(url, transport).send(crash, "abcdefgh-1234")
        assertEquals(listOf(url to RelayPayload.json(crash, "abcdefgh-1234")), transport.posts)
    }

    @Test
    fun `a freeze is never posted`() {
        val transport = FakeTransport { RelayAnswer(202, "") }
        val result = RelayCrashSender(url, transport).send(crash.copy(kind = CrashKind.ANR), null)
        assertTrue(result is SendResult.Rejected)
        assertTrue(transport.posts.isEmpty())
    }

    @Test
    fun `the https transport refuses a plain http address`() {
        val result = RelayCrashSender("http://relay.example/v1/crash").send(crash, null)
        assertEquals(SendResult.Failed("the relay address must be https"), result)
    }
}
