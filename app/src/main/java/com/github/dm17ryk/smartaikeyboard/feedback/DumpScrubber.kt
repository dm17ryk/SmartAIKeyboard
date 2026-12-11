package com.github.dm17ryk.smartaikeyboard.feedback

import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView

/**
 * Takes every word out of a crash dump (#248) before it is kept or leaves the phone, in any mode:
 * a dump never holds what was typed.
 *
 * - A debug event keeps its time, its name and only the fields [FIELDS] lists for that event, each
 *   only when its value has the field's [Kind]. A field not listed, or an event not listed, is
 *   dropped by default: a new field never slips into a dump. A pressed key becomes its class
 *   ([keyClass]), as a run of letter keys spells words.
 * - An app log line is kept only when one of the app's own tags ([OWN_TAGS]) wrote it. Of an
 *   error it keeps the class and the frames, never the message, which can quote any text.
 *
 * Pure logic, so it is tested on the JVM; it reads JSON with its own small reader, as org.json is
 * not there in JVM tests.
 */
object DumpScrubber {
    /** What a kept field's value must be; any other value is dropped. */
    enum class Kind {
        /** A JSON number. */
        NUMBER,
        /** true or false. */
        BOOLEAN,
        /** A short name the app chose from a known set, such as an enum name or a language code. */
        NAME,
        /** A pressed key: kept as its class only ([keyClass]). */
        KEY,
    }

    private val N = Kind.NUMBER
    private val B = Kind.BOOLEAN
    private val ID = Kind.NAME

    /** The keyboard language, added to every trace of the typing session and the learner. */
    private val LANG = "lang" to ID

    /**
     * The fields kept, per event; every other field is dropped. Word-bearing fields (typed,
     * committed, candidates, text, context, word, shown words, phrase, emoji, punctuation, the
     * app's package name) are never listed.
     */
    val FIELDS: Map<String, Map<String, Kind>> = mapOf(
        "key" to mapOf("k" to Kind.KEY, "mode" to ID, "dx" to N, "dy" to N, "hold" to N),
        "slow_key" to mapOf("k" to Kind.KEY, "ms" to N),
        "keys_back" to mapOf("shown" to ID, "panelOpen" to B, "typing" to B),
        "clip_paste" to mapOf("chars" to N),
        "clip_history_paste" to mapOf("chars" to N, "pinned" to B),
        "field" to mapOf("inputType" to N, "restarting" to B),
        "text" to mapOf("why" to ID),
        "emoji" to mapOf(LANG),
        "emoji_after" to mapOf(LANG),
        "suggest" to mapOf("fragment" to B, LANG),
        "phrase" to mapOf(LANG),
        "pick" to mapOf(LANG),
        "picture_art" to mapOf("action" to ID, "mode" to ID, "width" to N, "codeBlock" to B),
        "picture_art_failed" to mapOf("error" to ID),
        "draw_me" to mapOf("action" to ID, "found" to ID, "mode" to ID, "width" to N, "codeBlock" to B),
        "llm_run" to mapOf(
            "tool" to ID, "style" to ID, "translate" to B, "chars" to N,
            "thermal" to ID, "threads" to N, "maxTokens" to N,
        ),
        "llm_end" to mapOf("tool" to ID, "outcome" to ID, "thermal" to ID, "tokens" to N, "ms" to N),
        "llm_unload" to mapOf("thermal" to ID),
        "translate" to mapOf("engine" to ID, "from" to ID, "to" to ID, "chars" to N),
        "translate_download" to mapOf("wifiOnly" to B, "from" to ID),
        "font_download_failed" to mapOf("font" to ID, "weight" to N, "status" to N, "error" to ID),
        "font_read_failed" to mapOf("font" to ID, "error" to ID),
        "gap" to mapOf("dx" to N, "dy" to N),
        "backdrop_work_failed" to mapOf("error" to ID),
        "backdrop_photo_failed" to mapOf("error" to ID),
        "stall" to mapOf("ms" to N),
        "space_after_punct" to mapOf(LANG),
        "pick_up" to mapOf("undone" to B, LANG),
        "undo_kept" to mapOf(LANG),
        "punct_glue" to mapOf("spaces" to N, LANG),
        "undo" to mapOf(LANG),
        "word" to mapOf(
            "corrected" to B, "why" to ID, "checked" to B, "known" to B,
            "typedScore" to N, "ms" to N, LANG,
        ),
        "contraction" to mapOf(LANG),
        "merge" to mapOf(LANG),
        "dash_join" to mapOf(LANG),
        "learn_undo" to mapOf(LANG),
        "learn_word" to mapOf("count" to N, LANG),
        "learn_revert" to mapOf(LANG),
        "learn_fix" to mapOf("corrected" to B, "forgotten" to B, LANG),
    )

    /** The tags the app's own code logs under; a line under any other tag is dropped. */
    val OWN_TAGS = setOf(
        "ChangeLog", "ClipStore", "CorrectorRepository", "CrashCatcher", "CrashRelay", "DebugLog",
        "DebugSync", "KeySounds", "LlmKeyboardService", "LogSharing", "OpenSource", "TokenStore", "TypegrainLlm",
    )

    /** The classes a key is reported as, besides the names of the keyboard's own keys. */
    private val KEY_CLASSES = setOf("letter", "digit", "space", "delete", "shift", "enter", "symbol")

    private val SPECIAL_KEYS = DynamicKeyboardView.SpecialKey.entries.associate { it.name to specialClass(it) }

    private fun specialClass(key: DynamicKeyboardView.SpecialKey): String = when (key) {
        DynamicKeyboardView.SpecialKey.SPACE -> "space"
        DynamicKeyboardView.SpecialKey.SHIFT -> "shift"
        DynamicKeyboardView.SpecialKey.ENTER -> "enter"
        DynamicKeyboardView.SpecialKey.DELETE, DynamicKeyboardView.SpecialKey.DELETE_WORD,
        DynamicKeyboardView.SpecialKey.DELETE_FORWARD, DynamicKeyboardView.SpecialKey.SELECT_WORDS -> "delete"
        else -> key.name
    }

    /**
     * What a key event's `k` becomes: letter, digit, space, enter or symbol for a key that types
     * text; space, delete, shift or enter for those keys; the name of any other key of the
     * keyboard's own (LANG, MODE_NUM, EMOJI, ...). A class already given stays as it is.
     */
    fun keyClass(k: String): String = when {
        k in KEY_CLASSES -> k
        k in SPECIAL_KEYS -> SPECIAL_KEYS.getValue(k)
        k == " " -> "space"
        k == "\n" -> "enter"
        k.isNotEmpty() && k.all(Char::isLetter) -> "letter"
        k.isNotEmpty() && k.all(Char::isDigit) -> "digit"
        else -> "symbol"
    }

    /** [lines] of debug events with their words taken out; a line that is not an event is dropped. */
    fun events(lines: List<String>): List<String> = lines.mapNotNull(::event)

    /** One debug event's JSON line with only its allowed fields, or null when it cannot be read. */
    fun event(line: String): String? {
        val fields = JsonLine.read(line) ?: return null
        val name = (fields["e"] as? JsonLine.Value.Text)?.text ?: return null
        if (!EVENT_NAME.matches(name)) return null
        val allowed = FIELDS[name].orEmpty()
        return buildString {
            append('{')
            (fields["t"] as? JsonLine.Value.Raw)?.takeIf { NUMBER.matches(it.token) }?.let { append("\"t\":").append(it.token).append(',') }
            append("\"e\":\"").append(name).append('"')
            fields.forEach { (key, value) ->
                val kept = allowed[key]?.let { keep(it, value) } ?: return@forEach
                append(",\"").append(key).append("\":").append(kept)
            }
            append('}')
        }
    }

    /** The value as it is written in the dump, or null when it is not of [kind]. */
    private fun keep(kind: Kind, value: JsonLine.Value): String? = when (kind) {
        Kind.NUMBER -> (value as? JsonLine.Value.Raw)?.token?.takeIf { NUMBER.matches(it) }
        Kind.BOOLEAN -> (value as? JsonLine.Value.Raw)?.token?.takeIf { it == "true" || it == "false" }
        Kind.NAME -> (value as? JsonLine.Value.Text)?.text?.takeIf { NAME.matches(it) }?.let { "\"$it\"" }
        Kind.KEY -> (value as? JsonLine.Value.Text)?.text?.let { "\"${keyClass(it)}\"" }
    }

    /**
     * [lines] of the app's log (`logcat` threadtime) with only the app's own lines; of an error, its
     * class and frames, never its message. A line that follows another of the same entry and is
     * neither of those is dropped: it can only be the rest of a message.
     */
    fun log(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        var entry: String? = null
        for (line in lines) {
            val m = LOG_LINE.matchEntire(line)
            if (m == null) {
                entry = null
                continue
            }
            val (head, time, pid, tid, tag, message) = m.destructured
            val key = "$time $pid $tid $tag"
            val continues = key == entry
            entry = key
            if (tag.trim() !in OWN_TAGS) continue
            val kept = logMessage(message, continues) ?: continue
            out.add("$head$kept")
        }
        return out
    }

    /** What is kept of one log line's [message]: the first line of an entry is the app's own words. */
    private fun logMessage(message: String, continues: Boolean): String? {
        if (FRAME.matches(message) || MORE.matches(message)) return message
        ERROR.matchEntire(message)?.let { return it.groupValues[1] + it.groupValues[2] }
        return if (continues) null else message
    }

    /**
     * A whole dump as [CrashDump.format] wrote it, also one kept before this scrubbing: its state
     * lines as they are, its events through [events] and its log lines through [log].
     */
    fun dump(text: String): String {
        if (text.isEmpty()) return text
        val out = mutableListOf<String>()
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val header = PART.matchEntire(lines[i])
            if (header == null) {
                out.add(lines[i++])
                continue
            }
            val title = header.groupValues[1]
            val part = mutableListOf<String>()
            i++
            while (i < lines.size && lines[i].isNotEmpty() && PART.matchEntire(lines[i]) == null) part.add(lines[i++])
            val kept = if (title == CrashDump.EVENTS_TITLE) events(part) else log(part)
            out.add("$title (${kept.size})")
            out.addAll(kept)
        }
        return out.joinToString("\n")
    }

    private val PART = Regex("(${Regex.escape(CrashDump.EVENTS_TITLE)}|${Regex.escape(CrashDump.LOG_TITLE)}) \\((\\d+)\\)")
    private val EVENT_NAME = Regex("[a-z][a-z0-9_]{0,63}")
    private val NAME = Regex("[A-Za-z][A-Za-z0-9_.-]{0,39}")
    private val NUMBER = Regex("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")
    /** `12-11 10:15:30.123  1234  5678 W Tag     : message`, the threadtime format. */
    private val LOG_LINE = Regex("((\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3})\\s+(\\d+)\\s+(\\d+)\\s+[VDIWEFA]\\s+([^:]*?)\\s*: ?)(.*)")
    /** A stack frame, `at a.b.C.m(C.kt:12)`: strict, so the rest of a message cannot pass for one. */
    private val FRAME = Regex(
        "\\s*at (?:[\\w$<>-]+\\.)+[\\w$<>-]+" +
            "\\((?:[\\w$-]+\\.(?:java|kt)(?::\\d+)?|Native Method|Unknown Source(?::\\d+)?|[\\w$]+:\\d+)\\)",
    )
    private val MORE = Regex("\\s*\\.\\.\\. \\d+ more")
    /**
     * An error's first line, `java.io.IOException: message`: the class is kept, the message is not.
     * Only a class named like an error (…Exception, …Error, Throwable) counts.
     */
    private val ERROR = Regex(
        "(\\s*(?:Caused by: |Suppressed: )?)((?:[a-z_$][\\w$]*\\.)+[A-Z][\\w$]*(?:Exception|Error|Throwable))(?::.*)?",
    )
}

/**
 * Reads one JSON object, as a debug event line is: its top-level fields in order, each a string,
 * a bare token (number, true, false, null) or something nested, which is only skipped.
 */
internal object JsonLine {
    sealed interface Value {
        data class Text(val text: String) : Value
        data class Raw(val token: String) : Value
        data object Nested : Value
    }

    /** The fields of [line], or null when it is not one well-formed JSON object. */
    fun read(line: String): Map<String, Value>? = try {
        Parser(line.trim()).obj()
    } catch (e: IllegalArgumentException) {
        null
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun obj(): Map<String, Value> {
            val fields = LinkedHashMap<String, Value>()
            expect('{')
            skipSpace()
            if (peek() == '}') return fields.also { i++; end() }
            while (true) {
                skipSpace()
                val key = string()
                skipSpace()
                expect(':')
                skipSpace()
                fields[key] = value()
                skipSpace()
                when (next()) {
                    ',' -> continue
                    '}' -> return fields.also { end() }
                    else -> fail()
                }
            }
        }

        private fun value(): Value = when (peek()) {
            '"' -> Value.Text(string())
            '{', '[' -> Value.Nested.also { skipNested() }
            else -> Value.Raw(token())
        }

        private fun token(): String {
            val start = i
            while (i < s.length && s[i] !in ",}] \t") i++
            require(i > start)
            return s.substring(start, i)
        }

        private fun string(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                when (val c = next()) {
                    '"' -> return out.toString()
                    '\\' -> out.append(escape())
                    else -> out.append(c)
                }
            }
        }

        private fun escape(): Char = when (val c = next()) {
            '"', '\\', '/' -> c
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> {
                require(i + 4 <= s.length)
                s.substring(i, i + 4).toInt(16).toChar().also { i += 4 }
            }
            else -> fail()
        }

        /** Skips an object or array, with the strings in it. */
        private fun skipNested() {
            var depth = 0
            do {
                when (peek()) {
                    '"' -> { string(); continue }
                    '{', '[' -> depth++
                    '}', ']' -> depth--
                }
                i++
            } while (depth > 0)
        }

        private fun skipSpace() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        private fun end() {
            skipSpace()
            require(i == s.length)
        }

        private fun peek(): Char = s.getOrNull(i) ?: fail()
        private fun next(): Char = peek().also { i++ }
        private fun expect(c: Char) = require(next() == c)
        private fun fail(): Nothing = throw IllegalArgumentException("not a JSON object")
    }
}
