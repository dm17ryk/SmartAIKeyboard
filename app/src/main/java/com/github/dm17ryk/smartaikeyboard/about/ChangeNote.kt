package com.github.dm17ryk.smartaikeyboard.about

/**
 * One change note (#223): a file in the repository's changes/ folder, one per user-visible change, so
 * parallel PRs never touch the same file. The build collects them into the asset changes/changes.json
 * (CollectChangeNotes in app/build.gradle.kts); About shows them as the changelog and the test guide.
 * The format is described in changes/README.md and read by [ChangeNotes.parse].
 */
data class ChangeNote(
    /** The file name without `.md`, e.g. `217-draw-me`. */
    val id: String,
    val title: String,
    val issues: List<Int>,
    val pr: Int?,
    /** Event names (DebugLog.event) whose use on the phone means the change was tried. */
    val events: List<String>,
    /** The day (YYYY-MM-DD) it was already seen tested on the phone when the note was written, or null. */
    val testedOn: String?,
    /** What changed, in a few words. */
    val summary: String,
    /** How to test it. */
    val steps: List<String>,
    /** What could go wrong. */
    val watchFor: List<String>,
)

/** A [note], or the [errors] that kept it from being read. */
class ParsedNote(val note: ChangeNote?, val errors: List<String>)

/**
 * Reads change notes:
 * ```
 * title: Draw me: a word becomes an emoji drawn as ASCII art
 * issue: 217
 * pr: 221
 * events: draw_me, tool_draw_me
 * ---
 * What changed, 1-3 lines.
 *
 * Test:
 * - a step
 *
 * Watch for:
 * - something that could go wrong
 * ```
 * `title` and at least one of `issue` (numbers, comma-separated) and `pr` are required, as are the
 * summary and one `Test:` step. `events`, `tested` (a day), `merged` (a UTC time) and `Watch for:`
 * are optional. `merged` is read by the build only (CollectChangeNotes dates the note by it instead
 * of its commit); here it is checked. Pure, so the app and the unit test that checks every note in
 * the repository read them the same way.
 */
object ChangeNotes {
    /** The header keys a note may use. */
    val KEYS = setOf("title", "issue", "pr", "merged", "events", "tested")
    const val SEPARATOR = "---"
    const val TEST = "Test:"
    const val WATCH = "Watch for:"
    const val MAX_TITLE = 90
    const val MAX_SUMMARY_LINES = 3

    private val ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")
    private val NUMBER = Regex("[1-9][0-9]{0,5}")
    private val EVENT = Regex("[a-z][a-z0-9_]*")
    private val DAY = Regex("""(\d{4})-(\d{2})-(\d{2})""")
    /** A UTC time as GitHub gives a PR's mergedAt, e.g. `2026-12-07T20:33:23Z`. */
    private val UTC_TIME = Regex("""(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2}):(\d{2})Z""")

    /** Parses the note stored as `<id>.md`. */
    fun parse(id: String, text: String): ParsedNote {
        val errors = mutableListOf<String>()
        if (!ID.matches(id)) errors += "the file name must be lowercase letters, digits and dashes"
        val lines = text.replace("\r", "").split('\n')
        val separator = lines.indexOfFirst { it.trim() == SEPARATOR }
        if (separator < 0) return ParsedNote(null, errors + "no '$SEPARATOR' line after the header")

        val header = readHeader(lines.subList(0, separator), errors)
        val title = header["title"].orEmpty()
        if (title.isEmpty()) errors += "no title"
        if (title.length > MAX_TITLE) errors += "the title is longer than $MAX_TITLE characters"
        val issues = header["issue"]?.let { numbers("issue", it, errors) }.orEmpty()
        val prs = header["pr"]?.let { numbers("pr", it, errors) }.orEmpty()
        if (prs.size > 1) errors += "pr: one number only"
        if ("issue" !in header && "pr" !in header) errors += "no issue or pr"
        val events = header["events"]?.let { list(it) }.orEmpty()
        events.filterNot { EVENT.matches(it) }.forEach { errors += "events: '$it' is not an event name (a-z, 0-9, _)" }
        if ("events" in header && events.isEmpty()) errors += "events: empty"
        val tested = header["tested"]
        if (tested != null && !isDay(tested)) errors += "tested: '$tested' is not a day (YYYY-MM-DD)"
        val merged = header["merged"]
        if (merged != null && !isUtcTime(merged)) errors += "merged: '$merged' is not a UTC time (YYYY-MM-DDTHH:MM:SSZ)"

        val body = readBody(lines.subList(separator + 1, lines.size), errors)
        if (errors.isNotEmpty()) return ParsedNote(null, errors)
        return ParsedNote(
            ChangeNote(id, title, issues, prs.firstOrNull(), events, tested, body.summary, body.steps, body.watchFor),
            emptyList(),
        )
    }

    private fun readHeader(lines: List<String>, errors: MutableList<String>): Map<String, String> {
        val header = LinkedHashMap<String, String>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) {
                errors += "header line '$line' is not 'key: value'"
                continue
            }
            val key = line.substring(0, colon).trim()
            when {
                key !in KEYS -> errors += "unknown key '$key' (allowed: ${KEYS.joinToString()})"
                key in header -> errors += "'$key' is given twice"
                else -> header[key] = line.substring(colon + 1).trim()
            }
        }
        return header
    }

    private class Body(val summary: String, val steps: List<String>, val watchFor: List<String>)

    private fun readBody(lines: List<String>, errors: MutableList<String>): Body {
        val summary = mutableListOf<String>()
        val steps = mutableListOf<String>()
        val watch = mutableListOf<String>()
        var part = summary
        var sawTest = false
        var sawWatch = false
        for (raw in lines) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line == TEST -> {
                    if (sawTest || sawWatch) errors += "'$TEST' must come once, before '$WATCH'"
                    sawTest = true
                    part = steps
                }
                line == WATCH -> {
                    if (sawWatch || !sawTest) errors += "'$WATCH' must come once, after '$TEST'"
                    sawWatch = true
                    part = watch
                }
                part === summary -> summary += line
                line.startsWith("- ") && line.length > 2 -> part += line.substring(2).trim()
                else -> errors += "'$line' under '${if (part === steps) TEST else WATCH}' must start with '- '"
            }
        }
        if (summary.isEmpty()) errors += "no summary of what changed before '$TEST'"
        if (summary.size > MAX_SUMMARY_LINES) errors += "the summary is longer than $MAX_SUMMARY_LINES lines"
        if (steps.isEmpty()) errors += "no '$TEST' steps ('- ' lines)"
        if (sawWatch && watch.isEmpty()) errors += "'$WATCH' has no '- ' lines"
        return Body(summary.joinToString(" "), steps, watch)
    }

    private fun list(value: String) = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun numbers(key: String, value: String, errors: MutableList<String>): List<Int> {
        val items = list(value)
        if (items.isEmpty()) errors += "$key: empty"
        items.filterNot { NUMBER.matches(it) }.forEach { errors += "$key: '$it' is not a number (digits only, no #)" }
        return items.filter { NUMBER.matches(it) }.map { it.toInt() }
    }

    private fun isDay(value: String): Boolean {
        val m = DAY.matchEntire(value) ?: return false
        val month = m.groupValues[2].toInt()
        val day = m.groupValues[3].toInt()
        return month in 1..12 && day in 1..31
    }

    private fun isUtcTime(value: String): Boolean {
        val m = UTC_TIME.matchEntire(value) ?: return false
        val (day, hour, minute, second) = m.destructured
        return isDay(day) && hour.toInt() in 0..23 && minute.toInt() in 0..59 && second.toInt() in 0..59
    }
}
