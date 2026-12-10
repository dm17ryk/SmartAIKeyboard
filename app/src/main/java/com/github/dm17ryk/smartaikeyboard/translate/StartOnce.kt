package com.github.dm17ryk.smartaikeyboard.translate

/**
 * Runs [start] the first time [ensure] is called, and never again (#149). Nothing runs before the first
 * call. If [start] throws, nothing counts as started, so the next call tries again. Pure, so it can be
 * tested; safe to call from more than one thread.
 */
class StartOnce<T>(private val start: (T) -> Unit) {
    @Volatile
    var started = false
        private set

    /** Starts with [arg] unless already started; true when this call did the start. */
    @Synchronized
    fun ensure(arg: T): Boolean {
        if (started) return false
        start(arg)
        started = true
        return true
    }
}
