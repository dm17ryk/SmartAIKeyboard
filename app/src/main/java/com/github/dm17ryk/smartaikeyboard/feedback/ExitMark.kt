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

    /** `time` or `time:pid,pid`, for a preference. */
    fun serialize(): String = if (pids.isEmpty()) "$time" else "$time:" + pids.sorted().joinToString(",")

    companion object {
        /**
         * A mark past every exit up to and including [time]: an exit in that same millisecond is
         * old too (an empty pid set at [time] would still let it through).
         */
        fun allUpTo(time: Long): ExitMark = ExitMark(time + 1)

        /** Reads what [serialize] wrote; null when there is no mark yet (or it is damaged). */
        fun parse(text: String?): ExitMark? {
            if (text.isNullOrBlank()) return null
            val time = text.substringBefore(':').toLongOrNull() ?: return null
            val pids = text.substringAfter(':', "").split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
            return ExitMark(time, pids)
        }
    }
}
