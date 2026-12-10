package com.github.dm17ryk.smartaikeyboard.llm

/**
 * The request the native engine is running, and whether the heat stopped it (#148).
 *
 * LlmService changes it only under its lock, the lock a cancel and a heat stop also take: [start],
 * [overheat] and [finish]. A heat stop therefore lands either while the request runs, and it ends with
 * ThermalPolicy.HOT_MESSAGE, or after [finish], and then it changes nothing: an answer that was already
 * complete is never reported as stopped by the heat.
 *
 * [stoppedByHeat] is the one read without the lock: the engine's per-piece callback asks it many times a
 * second, so it must not wait for a cancel on the main thread. Both fields are volatile for it, and it is
 * exact there: it is asked on the worker thread for the request that thread is running, so [start] and
 * [finish] (also on the worker thread) cannot run meanwhile, and only the heat flag can change.
 *
 * It is not thread-safe on its own: every call but [stoppedByHeat] must hold LlmService's lock. It is
 * internal, so nothing outside this module uses it.
 */
internal class RunningRequest {
    @Volatile private var runningId = NO_REQUEST
    @Volatile private var hot = false

    /** [requestId] starts running: from now a cancel or a heat stop reaches it. LlmService uses [startUnlessCancelled]. */
    fun start(requestId: Int) {
        hot = false
        runningId = requestId
    }

    /**
     * Starts [requestId] unless [cancelled] says the client has already cancelled it; true when it started.
     * When it starts, [resetEngineStop] first clears the native engine's stop flag (left set by an earlier
     * cancel or heat stop), and only this clears it: the engine never clears the flag itself.
     *
     * LlmService calls it under the lock that cancel() (after recording the cancel) and onThermal() take
     * to set that flag. A cancel or a heat stop therefore lands either before this (the request never
     * starts, or the heat check that follows stops it) or after it: the request is running, the flag it
     * sets stays set until the next start, and the engine stops at its next check, also during the prompt.
     */
    fun startUnlessCancelled(requestId: Int, cancelled: (Int) -> Boolean, resetEngineStop: () -> Unit): Boolean {
        if (cancelled(requestId)) return false
        resetEngineStop()
        start(requestId)
        return true
    }

    /** True while [requestId] runs, so a cancel for it must stop the engine. */
    fun isRunning(requestId: Int) = requestId != NO_REQUEST && runningId == requestId

    /** The phone got too hot: the request to stop (it then ends hot), or null when none runs. */
    fun overheat(): Int? {
        val current = runningId
        if (current == NO_REQUEST) return null
        hot = true
        return current
    }

    /** True when the heat stopped [requestId]: no more of its answer is sent. Safe without the lock. */
    fun stoppedByHeat(requestId: Int) = hot && isRunning(requestId)

    /**
     * The engine returned: a later heat stop no longer reaches this request. True when the heat stopped
     * it first. Calling it again, or with nothing running, returns false.
     */
    fun finish(): Boolean {
        val wasHot = runningId != NO_REQUEST && hot
        runningId = NO_REQUEST
        hot = false
        return wasHot
    }

    private companion object {
        const val NO_REQUEST = Int.MIN_VALUE
    }
}
