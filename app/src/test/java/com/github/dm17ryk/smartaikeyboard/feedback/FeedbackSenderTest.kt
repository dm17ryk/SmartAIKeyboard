package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** What the app makes of the relay's answers to a feedback message (#278). */
class FeedbackSenderTest {
    private val url = "https://relay.example/v1/feedback"

    private class FakeTransport(private val answer: () -> RelayAnswer) : RelayTransport {
        val posts = mutableListOf<Pair<String, String>>()
        override fun post(url: String, json: ByteArray): RelayAnswer {
            posts += url to String(json, Charsets.UTF_8)
            return answer()
        }
    }

    private fun sendWith(answer: RelayAnswer) = RelayFeedbackSender(url, FakeTransport { answer }).send("{}")

    @Test
    fun `the body goes as it is to the feedback address`() {
        val transport = FakeTransport { RelayAnswer(202, "{\"id\":\"x\"}") }
        assertEquals(FeedbackResult.Sent, RelayFeedbackSender(url, transport).send("{\"kind\":\"idea\"}"))
        assertEquals(listOf(url to "{\"kind\":\"idea\"}"), transport.posts)
    }

    @Test
    fun `429 says which limit and when to try again`() {
        assertEquals(
            FeedbackResult.RateLimited(FeedbackResult.INSTALL_LIMIT, 82800),
            sendWith(RelayAnswer(429, "{\"error\":\"5 messages a day from one phone\",\"code\":\"install_limit\"}", "82800")),
        )
        assertEquals(
            FeedbackResult.RateLimited(FeedbackResult.DAILY_CAP, 3600),
            sendWith(RelayAnswer(429, "{\"error\":\"daily cap\",\"code\":\"daily_cap\"}", " 3600 ")),
        )
        assertEquals(FeedbackResult.RateLimited(null, null), sendWith(RelayAnswer(429, "", "soon")))
    }

    @Test
    fun `400, 413 and 415 are refused for good, with the relay's code and reason`() {
        assertEquals(
            FeedbackResult.Rejected(400, "invalid", "unknown field \"extra\""),
            sendWith(RelayAnswer(400, "{\"error\":\"unknown field \\\"extra\\\"\",\"code\":\"invalid\"}")),
        )
        assertEquals(FeedbackResult.Rejected(413, "too_large", "too large"), sendWith(RelayAnswer(413, "{\"error\":\"too large\",\"code\":\"too_large\"}")))
        assertEquals(FeedbackResult.Rejected(415, null, "HTTP 415"), sendWith(RelayAnswer(415, "")))
    }

    @Test
    fun `a server error or no answer is a failed try that may work later`() {
        assertEquals(FeedbackResult.Failed("HTTP 503: unavailable"), sendWith(RelayAnswer(503, "{\"error\":\"unavailable\",\"code\":\"unavailable\"}")))
        assertEquals(FeedbackResult.Failed("HTTP 500"), sendWith(RelayAnswer(500, "")))
        val offline = RelayFeedbackSender(url, object : RelayTransport {
            override fun post(url: String, json: ByteArray): RelayAnswer = throw IOException("no network")
        })
        assertEquals(FeedbackResult.Failed("no network"), offline.send("{}"))
    }

    @Test
    fun `the feedback address is the crash relay's Worker with the feedback path`() {
        assertEquals("https://relay.example/v1/feedback", FeedbackRelay.feedbackUrl("https://relay.example/v1/crash"))
        assertEquals("https://relay.example/v1/feedback", FeedbackRelay.feedbackUrl(" https://relay.example/ "))
        assertEquals("https://r.workers.dev/v1/feedback", FeedbackRelay.feedbackUrl("https://r.workers.dev/v1/crash"))
        assertEquals("", FeedbackRelay.feedbackUrl(""))
        assertEquals("", FeedbackRelay.feedbackUrl("  "))
    }

    @Test
    fun `a build without a relay has no form and the rows open GitHub as before`() {
        // Unit tests build without -PcrashRelayUrl, like every plain build.
        assertEquals("", FeedbackRelay.url)
        assertFalse(FeedbackRelay.available)
        assertTrue(FeedbackRelay.feedbackUrl(CrashRelay.url).isEmpty())
    }
}
