package com.github.dm17ryk.smartaikeyboard.feedback

import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.IdentityHashMap
import java.util.Locale
import java.util.TimeZone

/** How the app stopped. */
enum class CrashKind(val label: String) {
    /** An uncaught exception in Kotlin or Java code. */
    JAVA("Crash"),
    /** A crash in native code (the on-device model's engine), seen at the next start. */
    NATIVE("Engine crash"),
    /** Android closed the app because it stopped responding, seen at the next start. */
    ANR("Not responding"),
}

/**
 * One stop of the app, as kept on the phone and reported. Holds no text the user typed: [trace] has
 * exception class names and code frames only, never exception messages.
 */
data class CrashInfo(
    val kind: CrashKind,
    /** When it happened, ms since the epoch. */
    val time: Long,
    /** App version and build, e.g. "1.2.3 (build 10203)". */
    val version: String,
    /** Phone and Android version, e.g. "samsung SM-S938B, Android 16 (API 36)". */
    val device: String,
    /** Which process stopped: "app" (keyboard and settings) or "llm" (the on-device model). */
    val process: String,
    /** Short name of what went wrong: the exception class, or the signal. */
    val title: String,
    val trace: String,
    /**
     * The phone's state and the last moments before the crash ([CrashDump]); empty in files kept
     * before #241. In the file and in Copy, never in the GitHub link.
     */
    val dump: String = "",
)

/**
 * Builds crash reports. Pure logic, so it can be tested without Android: the trace without
 * messages, its shortened form that fits a link, the GitHub form link, and the file format.
 */
object CrashReport {
    /** The issue form in .github/ISSUE_TEMPLATE. */
    const val TEMPLATE = "crash.yml"
    /** Frames kept per exception; deeper ones are counted, not kept. */
    const val MAX_FRAMES = 60
    /** Exceptions kept along the "caused by" chain. */
    const val MAX_CAUSES = 8

    /**
     * The stack trace of [error] and its causes: class names and code frames only. Messages are
     * dropped, because they can carry typed text.
     */
    fun traceOf(error: Throwable): String {
        val lines = mutableListOf<String>()
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        var t: Throwable? = error
        while (t != null && seen.add(t) && seen.size <= MAX_CAUSES) {
            lines += (if (seen.size > 1) "Caused by: " else "") + t.javaClass.name
            val frames = t.stackTrace
            frames.take(MAX_FRAMES).forEach { lines += "    at " + frame(it) }
            if (frames.size > MAX_FRAMES) lines += "    ... ${frames.size - MAX_FRAMES} more"
            t = t.cause
        }
        return lines.joinToString("\n")
    }

    /** One frame as Java prints it, without the module or class loader prefix newer JVMs add. */
    private fun frame(e: StackTraceElement): String {
        val where = when {
            e.isNativeMethod -> "Native Method"
            e.fileName == null -> "Unknown Source"
            e.lineNumber >= 0 -> "${e.fileName}:${e.lineNumber}"
            else -> e.fileName
        }
        return "${e.className}.${e.methodName}($where)"
    }

    /** The short name for a report title: the outermost exception's simple class name. */
    fun titleOf(error: Throwable): String = error.javaClass.simpleName.ifEmpty { error.javaClass.name }

    /**
     * The main thread's frames from an "app not responding" dump (the trace Android keeps in
     * ApplicationExitInfo). Everything else in the dump (other threads, locks, the command line,
     * thread details) is left out. Empty when the dump has no main thread.
     */
    fun anrTrace(dump: String): String {
        val lines = dump.lineSequence()
            .dropWhile { !it.trimStart().startsWith("\"main\"") } // some dumps indent the thread headers
            .drop(1)
            .takeWhile { it.isNotBlank() }
            .map { it.trim() }
            .filter { it.startsWith("at ") || it.startsWith("native: ") }
            .map { it.replace(BUILD_ID, "") }
            .toList()
        if (lines.isEmpty()) return ""
        val kept = lines.take(MAX_FRAMES).map { "    $it" }
        val more = if (lines.size > MAX_FRAMES) listOf("    ... ${lines.size - MAX_FRAMES} more") else emptyList()
        return (listOf("main thread") + kept + more).joinToString("\n")
    }

    private val BUILD_ID = Regex("\\s*\\(BuildId: [0-9a-fA-F]+\\)")

    // The values of ApplicationExitInfo.REASON_* read here.
    const val EXIT_CRASH = 4
    const val EXIT_CRASH_NATIVE = 5
    const val EXIT_ANR = 6

    /**
     * The report kind for a system exit record's reason: native crashes and "not responding"
     * closes. Null for the rest, Java crashes ([EXIT_CRASH]) included: the handler already wrote
     * those down, so they are not reported twice.
     */
    fun exitKind(reason: Int): CrashKind? = when (reason) {
        EXIT_CRASH_NATIVE -> CrashKind.NATIVE
        EXIT_ANR -> CrashKind.ANR
        else -> null
    }

    /**
     * What is known of a native crash: the signal, then the crashing thread's frames from the
     * system's tombstone ([Tombstone.trace]) when Android gave one (Android 12+).
     */
    fun nativeTrace(signal: Int, process: String, frames: String = ""): String =
        "Native crash in the $process process, signal ${signalTitle(signal)}" + (if (frames.isEmpty()) "" else "\n$frames")

    /** "11 (SIGSEGV)" for the common crash signals, the number alone otherwise. */
    fun signalTitle(signal: Int): String = SIGNALS[signal]?.let { "$signal ($it)" } ?: "$signal"

    private val SIGNALS = mapOf(4 to "SIGILL", 5 to "SIGTRAP", 6 to "SIGABRT", 7 to "SIGBUS", 8 to "SIGFPE", 11 to "SIGSEGV")

    /**
     * The version to name for an exit the system recorded at [exitTime]: the [installed] one, unless
     * the app was updated after it ([updatedAt]); then the build that stopped is not known, and the
     * new build must not be blamed.
     */
    fun versionAt(exitTime: Long, updatedAt: Long, installed: String): String =
        if (exitTime < updatedAt) "unknown (before the update to $installed)" else installed

    /** "app" for the main process, "llm" for `<package>:llm`. */
    fun processLabel(processName: String?): String =
        processName?.substringAfter(':', "")?.ifEmpty { null } ?: "app"

    /**
     * [trace] with at most [keepFrames] frames under each exception; the rest of each one becomes
     * a "... N more" line. Exception lines (those that do not start with a space) are always kept.
     */
    fun shorten(trace: String, keepFrames: Int): String {
        val out = mutableListOf<String>()
        var kept = 0
        var dropped = 0
        fun flush() {
            if (dropped > 0) out += "    ... $dropped more"
            kept = 0
            dropped = 0
        }
        for (line in trace.lines()) {
            when {
                line.isNotEmpty() && !line[0].isWhitespace() -> { flush(); out += line }
                kept < keepFrames -> { out += line; kept++ }
                else -> dropped += MORE.matchEntire(line)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            }
        }
        flush()
        return out.joinToString("\n")
    }

    private val MORE = Regex("\\s*\\.\\.\\. (\\d+) more")

    /**
     * The link to the crash issue form with the build, the phone and the trace filled in. A trace
     * too long for [maxLength] keeps fewer frames under each exception, as many as fit.
     */
    fun issueUrl(info: CrashInfo, maxLength: Int = GithubLinks.MAX_URL): String {
        fun url(trace: String) = GithubLinks.issueForm(
            TEMPLATE,
            listOf(
                "title" to "${info.kind.label}: ${info.title}",
                "build" to info.version,
                "device" to info.device,
                "trace" to traceField(info, trace),
            ),
        )
        val full = url(info.trace)
        if (full.length <= maxLength) return full
        // The link grows with the frames kept, so the most that fit is found by halving.
        var lo = 0
        var hi = info.trace.lines().size
        if (url(shorten(info.trace, 0)).length > maxLength) return url(cut(shorten(info.trace, 0), maxLength, ::url))
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (url(shorten(info.trace, mid)).length <= maxLength) lo = mid else hi = mid - 1
        }
        return url(shorten(info.trace, lo))
    }

    /** The longest start of [text] (plus a mark) whose link fits; for a chain of causes too long even without frames. */
    private fun cut(text: String, maxLength: Int, url: (String) -> String): String {
        fun piece(n: Int): String {
            var end = n
            if (end in 1 until text.length && text[end - 1].isHighSurrogate()) end--
            return text.take(end) + "\n... (shortened, use Copy for the whole report)"
        }
        var lo = 0
        var hi = text.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (url(piece(mid)).length <= maxLength) lo = mid else hi = mid - 1
        }
        return piece(lo)
    }

    /** The form's trace field: where and when, then the frames. */
    private fun traceField(info: CrashInfo, trace: String) =
        "Process: ${info.process}\nTime: ${utc(info.time)}\n\n$trace"

    /**
     * The whole report as plain text. With [withDump] (Copy), the dump follows under its heading, so
     * the user sees it before sharing; without it, the text matches what the GitHub form gets.
     */
    fun text(info: CrashInfo, withDump: Boolean = true): String = buildString {
        append("Typegrain: ${info.kind.label}: ${info.title}\n")
        append("Build: ${info.version}\n")
        append("Phone: ${info.device}\n")
        append("Process: ${info.process}\n")
        append("Time: ${utc(info.time)}\n\n")
        append(info.trace)
        if (withDump && info.dump.isNotEmpty()) append(DUMP_START).append(info.dump)
    }

    fun utc(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(time))

    /**
     * The file format: `key: value` lines, a blank line, then the trace; then, when there is one, a
     * blank line, the [CrashDump.HEADING] line and the dump. A trace never holds that heading.
     */
    fun serialize(info: CrashInfo): String = buildString {
        fun field(key: String, value: Any) = append(key).append(": ").append(value.toString().replace(NEWLINES, " ")).append('\n')
        field("kind", info.kind.name)
        field("time", info.time)
        field("version", info.version)
        field("device", info.device)
        field("process", info.process)
        field("title", info.title)
        append('\n')
        append(info.trace)
        if (info.dump.isNotEmpty()) append(DUMP_START).append(info.dump)
    }

    /** Where the dump starts, after the trace. */
    private const val DUMP_START = "\n\n${CrashDump.HEADING}\n"

    /** Reads what [serialize] wrote, also files kept before there was a dump; null when it is not a crash file. */
    fun parse(text: String): CrashInfo? {
        // serialize() always writes the blank line, even for an empty trace: without it the file is cut short.
        if (!text.contains("\n\n")) return null
        val head = text.substringBefore("\n\n")
        val fields = head.lines().mapNotNull { line ->
            val colon = line.indexOf(": ")
            if (colon <= 0) null else line.substring(0, colon) to line.substring(colon + 2)
        }.toMap()
        val kind = CrashKind.entries.firstOrNull { it.name == fields["kind"] } ?: return null
        val time = fields["time"]?.toLongOrNull() ?: return null
        val body = text.substringAfter("\n\n")
        val dumpAt = body.indexOf(DUMP_START)
        return CrashInfo(
            kind = kind,
            time = time,
            version = fields["version"].orEmpty(),
            device = fields["device"].orEmpty(),
            process = fields["process"].orEmpty(),
            title = fields["title"].orEmpty(),
            trace = if (dumpAt < 0) body else body.substring(0, dumpAt),
            // Scrubbed again on reading: a file kept before #248 can still hold words.
            dump = if (dumpAt < 0) "" else DumpScrubber.dump(body.substring(dumpAt + DUMP_START.length)),
        )
    }

    private val NEWLINES = Regex("[\\r\\n]+")
}
