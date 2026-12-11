package com.github.dm17ryk.smartaikeyboard.debug

/**
 * The last [capacity] lines added, oldest first; older ones fall out. Safe from any thread. Pure
 * logic, so it is tested on the JVM. [DebugLog] keeps its last events here for a crash report (#241).
 */
class RecentLines(private val capacity: Int) {
    private val lines = ArrayDeque<String>(capacity)

    /** Adds [line]; the oldest one goes when there are already [capacity]. */
    @Synchronized
    fun add(line: String) {
        if (capacity <= 0) return
        if (lines.size == capacity) lines.removeFirst()
        lines.addLast(line)
    }

    /** A copy of the lines kept, oldest first. */
    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    @Synchronized
    fun clear() = lines.clear()
}
