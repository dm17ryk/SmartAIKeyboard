package com.github.dm17ryk.smartaikeyboard.llm

/**
 * The request the native engine is running, and whether the heat stopped it (#148).
 *
 * Not thread-safe: LlmService calls every method under its lock, the lock a cancel and a heat stop also
 * take. A heat stop therefore lands either while the request runs, and it ends with
 * ThermalPolicy.HOT_MESSAGE, or after [finish], and then it changes nothing: an answer that was already
 * complete is never reported as stopped by the heat.
 */
class RunningRequest {
    private var id = NONE
    private var hot = false

    /** [id] starts running: from now a cancel or a heat stop reaches it. */
    fun start(id: Int) {
        this.id = id
        hot = false
    }

    /** True while [id] runs, so a cancel for it must stop the engine. */
    fun isRunning(id: Int) = id != NONE && this.id == id

    /** The phone got too hot: the request to stop (it then ends hot), or null when none runs. */
    fun overheat(): Int? {
        if (id == NONE) return null
        hot = true
        return id
    }

    /** True when the heat stopped [id]: no more of its answer is sent. */
    fun stoppedByHeat(id: Int) = isRunning(id) && hot

    /**
     * The engine returned: a later heat stop no longer reaches this request. True when the heat stopped
     * it first. Calling it again, or with nothing running, returns false.
     */
    fun finish(): Boolean {
        val wasHot = id != NONE && hot
        id = NONE
        hot = false
        return wasHot
    }

    private companion object {
        const val NONE = Int.MIN_VALUE
    }
}
