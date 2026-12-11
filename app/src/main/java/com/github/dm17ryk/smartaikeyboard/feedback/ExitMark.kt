package com.github.dm17ryk.smartaikeyboard.feedback

/**
 * How far the system's exit records (ApplicationExitInfo) have been looked at: the newest exit
 * [time] handled, and the [pids] handled at exactly that time, so two exits in the same
 * millisecond are told apart. Pure logic, so it is tested on the JVM.
 */
data class ExitMark(val time: Long, val pids: Set<Int> = emptySet()) {

    /** Whether the exit at [time] of process [pid] has not been handled yet. */
    fun isNew(time: Long, pid: Int): Boolean = time > this.time || (time == this.time && pid !in pids)

    /** The mark once the exit at [time] of [pid] is handled. Handle exits oldest first. */
    fun after(time: Long, pid: Int): ExitMark = when {
        time > this.time -> ExitMark(time, setOf(pid))
        time == this.time -> copy(pids = pids + pid)
        else -> this
    }

    /**
     * Handles the new ones among [exits] oldest first and returns the mark past the last one
     * handled. [exits] may come in any order and include exits already handled. [save] keeps an
     * exit's report and returns false when it could not: the mark then stops before that exit, so
     * it and every later one are tried again next time. [onMark] gets the mark after each exit, so
     * progress is kept even if the process dies midway.
     */
    fun <T> advance(
        exits: Iterable<T>,
        timeOf: (T) -> Long,
        pidOf: (T) -> Int,
        onMark: (ExitMark) -> Unit = {},
        save: (T) -> Boolean,
    ): ExitMark {
        var mark = this
        val pending = exits.filter { isNew(timeOf(it), pidOf(it)) }.sortedWith(compareBy(timeOf, pidOf))
        for (exit in pending) {
            if (!save(exit)) break
            mark = mark.after(timeOf(exit), pidOf(exit))
            onMark(mark)
        }
        return mark
    }

    /** `time` or `time:pid,pid`, for a preference. */
    fun serialize(): String = if (pids.isEmpty()) "$time" else "$time:" + pids.sorted().joinToString(",")

    companion object {
        /**
         * A mark past every exit up to and including [time]: an exit in that same millisecond is
         * old too (an empty pid set at [time] would still let it through).
         */
        fun allUpTo(time: Long): ExitMark = ExitMark(time + 1)

        /**
         * The mark before the very first look: exits up to when the installed build was installed
         * or updated ([updatedAt]) are old, and those since then are read on this look. When
         * [updatedAt] is unknown (0) or later than [now], only exits after [now] count.
         */
        fun firstLook(updatedAt: Long, now: Long): ExitMark = allUpTo(if (updatedAt in 1..now) updatedAt else now)

        /** Reads what [serialize] wrote; null when there is no mark yet (or it is damaged). */
        fun parse(text: String?): ExitMark? {
            if (text.isNullOrBlank()) return null
            val time = text.substringBefore(':').toLongOrNull() ?: return null
            val pids = text.substringAfter(':', "").split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
            return ExitMark(time, pids)
        }
    }
}

/**
 * Which exits a look keeps as crash reports. In Debug mode every one, for the debug log to take.
 * Otherwise only those after [offeredAfter] while crash offers are on: [offeredAfter] is the last
 * time the offer switch moved, so an exit from while offers were off is never offered later.
 * Kept apart from [ExitMark], which only says how far the records were read: moving the switch
 * never skips an exit that has not been read yet. With automatic reporting on since [autoSendSince]
 * (#248; null when off), an exit from then on that the relay takes ([relayable]) is kept for it
 * too, whatever the offer switch says. Pure logic, so it is tested on the JVM.
 */
data class ExitKeeping(val offer: Boolean, val debug: Boolean, val offeredAfter: Long, val autoSendSince: Long? = null) {
    /** Whether the exit at [time] is kept; [relayable] when the crash relay takes its kind. */
    fun keeps(time: Long, relayable: Boolean = false): Boolean =
        debug || (offer && time > offeredAfter) || (relayable && autoSendSince != null && time >= autoSendSince)
}

/**
 * Whether a crash is written down at all: when crash offers are on, when automatic reporting
 * (#248) is on, or for testers in Debug mode. Any one is enough, so no switch quietly undoes
 * another. Pure logic, so it is tested on the JVM.
 */
object CrashRecording {
    fun records(offer: Boolean, debug: Boolean, autoReport: Boolean): Boolean = offer || debug || autoReport
}
