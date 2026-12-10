package com.github.dm17ryk.smartaikeyboard.translate

/**
 * The AI translator's runs that have logged llm_run and not yet llm_end (#200), so each run logs exactly
 * one llm_end, as the style panel's runs do. Pure, so it can be tested.
 */
class RunEnds {
    private val open = LinkedHashSet<Int>()

    fun started(run: Int) {
        open += run
    }

    /** True the first time [run] ends: log its llm_end then; false when it was already logged. */
    fun end(run: Int): Boolean = open.remove(run)

    /** The client is closed and reports nothing more: every open run ends now (as cancelled). */
    fun endAll(): List<Int> = open.toList().also { open.clear() }

    companion object {
        const val DONE = "done"
        const val CANCELLED = "cancelled"
        const val FAILED = "failed"
        const val HOT = "hot"

        /** A run that finished is done when it is still the current one; an older one was cancelled. */
        fun onDone(run: Int, current: Int) = if (run == current) DONE else CANCELLED
    }
}
