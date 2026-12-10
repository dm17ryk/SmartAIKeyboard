package com.github.dm17ryk.smartaikeyboard.llm

/**
 * How hard the on-device model may run at the phone's thermal status (#148). Pure, so it can be tested:
 * the status is a PowerManager.THERMAL_STATUS_* value, read by [ThermalWatch].
 *
 * - None or light: full speed.
 * - Moderate: fewer threads and a shorter answer.
 * - Severe or worse: no model runs, and a running answer stops.
 *
 * Nothing is remembered between calls, so the model is back to full speed as soon as the phone cools down.
 */
object ThermalPolicy {
    // The values of PowerManager.THERMAL_STATUS_*.
    const val NONE = 0
    const val LIGHT = 1
    const val MODERATE = 2
    const val SEVERE = 3
    const val CRITICAL = 4
    const val EMERGENCY = 5
    const val SHUTDOWN = 6

    /** Threads the model loads with when the phone is cool. */
    const val FULL_THREADS = 4
    /** Threads when the phone is warm (moderate). */
    const val WARM_THREADS = 2
    /** The longest answer when the phone is warm (moderate). */
    const val WARM_MAX_TOKENS = 256

    /** What the panel says when the phone is too hot to run the model. */
    const val HOT_MESSAGE = "The phone is hot. Try again in a minute."

    /** What one run may use: [allowed] false means no run at all. */
    data class Limits(val allowed: Boolean, val threads: Int, val maxTokens: Int) {
        /** True when the run is held back below full speed. */
        val slowed get() = allowed && threads < FULL_THREADS
    }

    /** The limits for a run that asks for [maxTokens] at thermal [status]. */
    fun limits(status: Int, maxTokens: Int): Limits = when {
        tooHot(status) -> Limits(allowed = false, threads = 0, maxTokens = 0)
        status >= MODERATE -> Limits(allowed = true, threads = WARM_THREADS, maxTokens = minOf(maxTokens, WARM_MAX_TOKENS))
        else -> Limits(allowed = true, threads = FULL_THREADS, maxTokens = maxTokens)
    }

    /**
     * Loads the model for the status now, then reads the status again: loading takes seconds, and the
     * phone may warm up or cool down meanwhile. If the thread count it needs changed, loads again (at
     * most [MAX_LOADS] loads in all). Returns the limits to run with (not allowed when the phone is too
     * hot), or null when [load] returned false: it failed, or the request was cancelled before it (it has
     * reported which), and nothing more is loaded.
     */
    fun prepare(status: () -> Int, maxTokens: Int, load: (threads: Int) -> Boolean): Limits? {
        var loaded = 0
        var now = limits(status(), maxTokens)
        repeat(MAX_LOADS) {
            if (!now.allowed || now.threads == loaded) return now
            if (!load(now.threads)) return null
            loaded = now.threads
            now = limits(status(), maxTokens)
        }
        // The status kept changing: run on the model as loaded, with the answer limit for the status now.
        return if (!now.allowed || now.threads == loaded) now else now.copy(threads = loaded)
    }

    /** Loads for one run: the first, and one more if the phone warmed up or cooled down meanwhile. */
    const val MAX_LOADS = 2

    /** Severe or worse: no new run starts, and a running answer stops. */
    fun tooHot(status: Int) = status >= SEVERE

    /** Moderate or worse: the model is unloaded when the keyboard hides, so it holds no memory or power. */
    fun unloadWhenHidden(status: Int) = status >= MODERATE

    /** The status as the debug log records it. */
    fun name(status: Int) = when (status) {
        NONE -> "none"
        LIGHT -> "light"
        MODERATE -> "moderate"
        SEVERE -> "severe"
        CRITICAL -> "critical"
        EMERGENCY -> "emergency"
        SHUTDOWN -> "shutdown"
        else -> "unknown($status)"
    }
}
