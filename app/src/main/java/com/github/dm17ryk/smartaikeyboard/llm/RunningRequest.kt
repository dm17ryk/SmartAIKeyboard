package com.github.dm17ryk.smartaikeyboard.llm

import java.util.concurrent.atomic.AtomicReference

/**
 * The request the native engine is running, and whether the heat stopped it (#148).
 *
 * The request and its heat mark are one value that changes atomically, so [overheat] and [finish] never
 * interleave: LlmService calls [finish] without its lock the moment the engine returns, while onThermal()
 * may call [overheat] on the main thread. One of them comes first as a whole. When the heat stop does,
 * it stops the request and [finish] reports it; when the end does, the heat stop finds nothing, so an
 * answer the engine already finished is never reported as stopped by the heat.
 *
 * Starting is different: LlmService calls [startUnlessCancelled] under the lock a cancel and a heat stop
 * take to set the engine's stop flag, because the start also clears that flag (see there).
 *
 * [stoppedByHeat] and [isRunning] read the value without any lock: the engine's per-piece callback asks
 * [stoppedByHeat] many times a second, so it never waits for the main thread.
 *
 * It is internal, so nothing outside this module uses it.
 */
internal class RunningRequest {
    private class Active(val id: Int, val hot: Boolean)

    /** The running request, or null when none runs. */
    private val active = AtomicReference<Active?>(null)

    /** [requestId] starts running: from now a cancel or a heat stop reaches it. LlmService uses [startUnlessCancelled]. */
    fun start(requestId: Int) = active.set(Active(requestId, hot = false))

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

    /** True while [requestId] runs, so a cancel for it must stop the engine. False once it has finished. */
    fun isRunning(requestId: Int) = active.get()?.id == requestId

    /**
     * The phone got too hot: marks the running request hot and returns it (the caller then stops the
     * engine), or null when none runs, also when its engine call has already returned ([finish]).
     */
    fun overheat(): Int? {
        while (true) {
            val current = active.get() ?: return null
            if (current.hot || active.compareAndSet(current, Active(current.id, hot = true))) return current.id
        }
    }

    /** True when the heat stopped [requestId]: no more of its answer is sent. */
    fun stoppedByHeat(requestId: Int) = active.get().let { it != null && it.hot && it.id == requestId }

    /**
     * The engine returned: from now a heat stop or a cancel no longer reaches this request. True when the
     * heat stopped it first. Safe without LlmService's lock. Calling it again, or with nothing running,
     * returns false.
     */
    fun finish(): Boolean = active.getAndSet(null)?.hot == true
}
