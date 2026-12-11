package com.github.dm17ryk.smartaikeyboard.feedback

/**
 * The dump kept with a crash (#241): the phone's state when it happened, the last debug events and
 * the app's own log lines. It goes in the crash file, so Copy shows it and the Debug mode upload
 * takes it, but never in the GitHub link. Pure logic, so it is tested on the JVM.
 *
 * It never holds typed text, in any mode (#248): the events and log lines are scrubbed
 * ([DumpScrubber]) before they are kept, and again when a kept dump is read. The events are there
 * only in Debug mode, never from private fields or incognito, and the log lines only in Debug mode too.
 */
object CrashDump {
    /** The heading the dump starts with, in the crash file and in Copy. */
    const val HEADING = "----- Dump: phone state and the last moments before the crash -----"
    /** Debug events kept: the newest ones. */
    const val MAX_EVENTS = 200
    /** Log lines kept: the newest ones. */
    const val MAX_LOG_LINES = 300
    /** Each part (events, log lines) is cut to this many characters, keeping its newest lines. */
    const val MAX_PART_CHARS = 64 * 1024
    /** One line longer than this is cut: a field's whole text in a debug event can be long. */
    const val MAX_LINE_CHARS = 2_000

    /**
     * The dump as text: [state] as `name: value` lines, then the [events] (JSON lines, oldest
     * first) and the [log] lines (oldest first), each capped. A part with no lines says why; a
     * null part is left out (a crash seen only at the next start has neither).
     */
    fun format(state: List<Pair<String, String>>, events: List<String>?, log: List<String>?): String = buildString {
        append("State\n")
        state.forEach { (name, value) -> append(name).append(": ").append(oneLine(value)).append('\n') }
        if (events != null) {
            part(EVENTS_TITLE, newest(events, MAX_EVENTS), "none (kept only in Debug mode, never in private fields or incognito)")
        }
        if (log != null) part(LOG_TITLE, newest(log, MAX_LOG_LINES), "none (read only in Debug mode)")
    }.trimEnd()

    /** The headings of the two parts, which [DumpScrubber.dump] looks for. */
    const val EVENTS_TITLE = "Debug events, oldest first"
    const val LOG_TITLE = "App log, oldest first"

    private fun StringBuilder.part(title: String, lines: List<String>, empty: String) {
        append('\n')
        if (lines.isEmpty()) {
            append(title).append(": ").append(empty).append('\n')
            return
        }
        append(title).append(" (").append(lines.size).append(")\n")
        lines.forEach { append(it).append('\n') }
    }

    /**
     * The newest of [lines], at most [maxLines] and [MAX_PART_CHARS] characters in all, oldest
     * first. Each line is cut to [MAX_LINE_CHARS] and kept on one line.
     */
    fun newest(lines: List<String>, maxLines: Int, maxChars: Int = MAX_PART_CHARS): List<String> {
        val kept = ArrayDeque<String>()
        var chars = 0
        for (line in lines.asReversed()) {
            if (kept.size >= maxLines) break
            val cut = cutLine(oneLine(line))
            if (chars + cut.length + 1 > maxChars) break
            kept.addFirst(cut)
            chars += cut.length + 1
        }
        return kept.toList()
    }

    /**
     * [text] cut to its first [maxLines] lines and [maxChars] characters, with a note when
     * something was left out: for a trace read from the system.
     */
    fun head(text: String, maxLines: Int, maxChars: Int): String {
        val lines = text.lines()
        var out = lines.take(maxLines).joinToString("\n")
        var cut = lines.size > maxLines
        if (out.length > maxChars) {
            out = out.take(maxChars).substringBeforeLast('\n')
            cut = true
        }
        return if (cut) "$out\n... (cut)" else out
    }

    private fun cutLine(line: String): String =
        if (line.length <= MAX_LINE_CHARS) line else line.take(MAX_LINE_CHARS) + "... (cut)"

    private fun oneLine(text: String) = text.replace(NEWLINES, " ")

    private val NEWLINES = Regex("[\\r\\n]+")

    /** "1.5 GB" or "512 MB", for memory. */
    fun size(bytes: Long): String {
        val mb = bytes / MB
        return if (mb >= MB_PER_GB) String.format(java.util.Locale.US, "%.1f GB", mb / MB_PER_GB.toDouble()) else "$mb MB"
    }

    /** "2 h 5 min", "5 min 3 s" or "12 s", for how long something was up. */
    fun duration(ms: Long): String {
        val s = ms / MS_PER_S
        val h = s / S_PER_H
        val min = s % S_PER_H / S_PER_MIN
        return when {
            h > 0 -> "$h h $min min"
            min > 0 -> "$min min ${s % S_PER_MIN} s"
            else -> "$s s"
        }
    }

    private const val MB = 1024L * 1024L
    private const val MB_PER_GB = 1024L
    private const val MS_PER_S = 1000L
    private const val S_PER_MIN = 60L
    private const val S_PER_H = 3600L
}
