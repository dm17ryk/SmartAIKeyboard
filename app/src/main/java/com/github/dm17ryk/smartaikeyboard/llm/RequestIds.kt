package com.github.dm17ryk.smartaikeyboard.llm

import java.util.concurrent.atomic.AtomicInteger

/**
 * Request ids for LlmService, shared by every LlmClient in the process (the Translate & style panel, the
 * Translate panel, the AI settings page). The service knows a request only by its id, so two clients that
 * each counted from 1 could stop each other's requests: a cancel for one would be taken, and then
 * forgotten, by the other's request with the same id.
 */
object RequestIds {
    private val last = AtomicInteger(0)

    /** A new id, never used before by any client in this process: positive, and back to 1 after the largest. */
    fun next(): Int = last.updateAndGet { if (it == Int.MAX_VALUE) 1 else it + 1 }
}
