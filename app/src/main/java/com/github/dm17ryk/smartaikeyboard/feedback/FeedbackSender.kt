package com.github.dm17ryk.smartaikeyboard.feedback

import java.io.IOException

/** What the relay made of one feedback message (#278). */
sealed interface FeedbackResult {
    /** Stored by the relay: it reached the developer's private inbox. */
    data object Sent : FeedbackResult

    /**
     * A limit is reached: [code] is [INSTALL_LIMIT] (this phone's messages today) or [DAILY_CAP]
     * (everyone's), null when the relay did not say; try again after [retryAfterSeconds].
     */
    data class RateLimited(val code: String?, val retryAfterSeconds: Long?) : FeedbackResult

    /** The relay will never take this message as it is (400, 413, 415): [reason] says why. */
    data class Rejected(val status: Int, val code: String?, val reason: String) : FeedbackResult

    /** No answer, or the relay could not store it now (no network, 5xx): a later try may work. */
    data class Failed(val reason: String) : FeedbackResult

    companion object {
        const val INSTALL_LIMIT = "install_limit"
        const val DAILY_CAP = "daily_cap"
    }
}

/** Sends one feedback body somewhere the developer reads it. Tests give their own. */
fun interface FeedbackSender {
    /** Sends [json] ([FeedbackPayload.json]). Blocks: never on the main thread. */
    fun send(json: String): FeedbackResult
}

/**
 * Sends feedback to the relay at [url] (server/crash-relay): POST /v1/feedback. The same transport
 * as crash reports: HTTPS only, with timeouts, and a fake one in tests.
 */
class RelayFeedbackSender(
    private val url: String,
    private val transport: RelayTransport = HttpsRelayTransport(),
) : FeedbackSender {

    override fun send(json: String): FeedbackResult = try {
        resultOf(transport.post(url, json.toByteArray(Charsets.UTF_8)))
    } catch (e: IOException) {
        FeedbackResult.Failed(e.message ?: e.javaClass.simpleName)
    } catch (e: RuntimeException) {
        // A broken URL or a TLS problem the platform reports unchecked: still only a failed try.
        FeedbackResult.Failed(e.message ?: e.javaClass.simpleName)
    }

    companion object {
        /** The relay's answer as a [FeedbackResult]: 2xx sent, 429 later, 400/413/415 never, the rest later. */
        fun resultOf(answer: RelayAnswer): FeedbackResult = when (answer.status) {
            in 200..299 -> FeedbackResult.Sent
            429 -> FeedbackResult.RateLimited(codeOf(answer.body), answer.retryAfter?.trim()?.toLongOrNull()?.takeIf { it >= 0 })
            400, 413, 415 -> FeedbackResult.Rejected(answer.status, codeOf(answer.body), errorOf(answer.body) ?: "HTTP ${answer.status}")
            else -> FeedbackResult.Failed(errorOf(answer.body)?.let { "HTTP ${answer.status}: $it" } ?: "HTTP ${answer.status}")
        }

        /** The relay's stable code, `{"code": "install_limit"}`; null when the body has none. */
        private fun codeOf(body: String): String? = CODE.find(body)?.groupValues?.get(1)

        /** The relay's short reason, `{"error": "..."}`; null when the body has none. */
        private fun errorOf(body: String): String? =
            ERROR.find(body)?.groupValues?.get(1)?.replace(ESCAPE) { it.groupValues[1] }?.take(MAX_REASON_CHARS)

        private const val MAX_REASON_CHARS = 200
        private val CODE = Regex("\"code\"\\s*:\\s*\"([a-z_]{1,40})\"")
        private val ERROR = Regex("\"error\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val ESCAPE = Regex("\\\\(.)")
    }
}
