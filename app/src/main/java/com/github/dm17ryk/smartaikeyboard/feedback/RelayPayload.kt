package com.github.dm17ryk.smartaikeyboard.feedback

/**
 * The crash relay's request body (#248, schema 1 of server/crash-relay/src/validate.js), built from
 * a kept crash. Pure logic, so it is tested on the JVM. Every field is cut to the relay's caps here,
 * so a report is never refused for its size: the stack to [MAX_STACK_CHARS], [MAX_STACK_LINES] and
 * [MAX_LINE_CHARS], the dump to [MAX_DUMP_CHARS], and the whole body to [MAX_BODY_BYTES].
 */
object RelayPayload {
    const val SCHEMA = 1
    const val MAX_BODY_BYTES = 512 * 1024
    const val MAX_DUMP_CHARS = 144 * 1024
    const val MAX_STACK_CHARS = 64 * 1024
    const val MAX_STACK_LINES = 600
    const val MAX_LINE_CHARS = 1000
    const val MAX_FIELD_CHARS = 100
    private const val MAX_SIGNAL = 64

    /** Put where a stack or a dump was cut. */
    const val CUT = "... (cut)"
    /** Sent when there is no frame at all: the relay needs a stack. */
    const val NO_TRACE = "No trace"
    private const val UNKNOWN = "unknown"

    /**
     * The relay's name for [kind], or null when the relay does not take it. The relay takes only
     * crashes in Kotlin or Java code and native (engine) crashes. A "not responding" close (ANR) is
     * not a crash with a signature of its own: it stays on the card for GitHub's form.
     */
    fun relayKind(kind: CrashKind): String? = when (kind) {
        CrashKind.JAVA -> "java"
        CrashKind.NATIVE -> "native"
        CrashKind.ANR -> null
    }

    /**
     * The JSON body for [info], or null when the relay does not take its kind ([relayKind]).
     * [installId] goes only when it has the shape the relay accepts; the caller decides whether the
     * user agreed to it.
     */
    fun json(info: CrashInfo, installId: String? = null): String? {
        val kind = relayKind(info.kind) ?: return null
        val phone = Phone.parse(info.device)
        val fields = listOf(
            "schema" to SCHEMA,
            "kind" to kind,
            "time" to info.time,
            "appVersion" to line(info.version),
            "maker" to line(phone.maker),
            "model" to line(phone.model),
            "android" to line(phone.android),
            "process" to line(info.process),
            "stack" to stack(info.trace),
        ) + listOfNotNull(
            signal(info)?.let { "signal" to it },
            installId?.takeIf { INSTALL_ID.matches(it) }?.let { "installId" to it },
        )
        return withDump(fields, dump(info.dump))
    }

    /** The body with as much of [dump] as fits in [MAX_BODY_BYTES]; without it when none fits. */
    private fun withDump(fields: List<Pair<String, Any>>, dump: String): String {
        var kept = dump
        while (kept.isNotEmpty()) {
            val body = objectOf(fields + ("dump" to kept))
            val over = utf8Length(body) - MAX_BODY_BYTES
            if (over <= 0) return body
            // Each character is at least one byte, so dropping [over] more characters is enough.
            val keep = kept.length - over - CUT.length - 1
            kept = if (keep <= 0) "" else cutTo(kept, keep) + "\n" + CUT
        }
        return objectOf(fields)
    }

    /** The phone line [CrashCatcher.device] wrote, split back into the relay's three fields. */
    data class Phone(val maker: String, val model: String, val android: String) {
        companion object {
            private const val ANDROID = ", Android "

            /** "samsung SM-S938B, Android 16 (API 36)" -> samsung / SM-S938B / 16 (API 36). */
            fun parse(device: String): Phone {
                val at = device.lastIndexOf(ANDROID)
                val name = (if (at < 0) device else device.substring(0, at)).trim()
                val android = if (at < 0) "" else device.substring(at + ANDROID.length).trim()
                val maker = name.substringBefore(' ')
                val model = name.substringAfter(' ', "").trim()
                return Phone(maker, model, android)
            }
        }
    }

    /** A one-line field: no control or invisible characters, at most [MAX_FIELD_CHARS], never empty. */
    fun line(text: String): String =
        cutTo(text.replace(CONTROL, " ").replace(INVISIBLE, "").trim(), MAX_FIELD_CHARS).trim().ifEmpty { UNKNOWN }

    /**
     * The trace as the relay takes it: lines joined by "\n", no control characters but tabs, no
     * invisible ones, each line at most [MAX_LINE_CHARS], at most [MAX_STACK_LINES] lines and
     * [MAX_STACK_CHARS] characters; what is left out is said on a last line.
     */
    fun stack(trace: String): String {
        val lines = trace.replace("\r\n", "\n").replace('\r', '\n')
            .replace(CONTROL_BUT_LINES, "").replace(INVISIBLE, "")
            .split('\n').map { cutTo(it, MAX_LINE_CHARS) }
        if (lines.all { it.isBlank() }) return NO_TRACE
        if (lines.size <= MAX_STACK_LINES && joinedLength(lines) <= MAX_STACK_CHARS) return lines.joinToString("\n")
        // Keep the head, the outermost exception, and say how much is gone.
        val kept = ArrayList<String>()
        var chars = 0
        for (l in lines) {
            val more = "... ${lines.size - kept.size} more lines"
            val withLine = chars + (if (kept.isEmpty()) 0 else 1) + l.length
            if (kept.size + 2 > MAX_STACK_LINES || withLine + 1 + more.length > MAX_STACK_CHARS) break
            kept += l
            chars = withLine
        }
        kept += "... ${lines.size - kept.size} more lines"
        return kept.joinToString("\n")
    }

    /** The dump cut to [MAX_DUMP_CHARS], its head kept (the phone's state comes first). */
    fun dump(text: String): String =
        if (text.length <= MAX_DUMP_CHARS) text else cutTo(text, MAX_DUMP_CHARS - CUT.length - 1) + "\n" + CUT

    /** The signal of a native crash, from the title [CrashCatcher] gave it ("signal 11 (SIGSEGV)"). */
    fun signal(info: CrashInfo): Int? {
        if (info.kind != CrashKind.NATIVE) return null
        return SIGNAL.find(info.title)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..MAX_SIGNAL }
    }

    private fun joinedLength(lines: List<String>) = lines.sumOf { it.length } + (lines.size - 1).coerceAtLeast(0)

    /** The first [n] characters of [text], never splitting a surrogate pair. */
    private fun cutTo(text: String, n: Int): String {
        if (text.length <= n) return text
        val end = if (n > 0 && text[n - 1].isHighSurrogate()) n - 1 else n
        return text.substring(0, end.coerceAtLeast(0))
    }

    /**
     * A JSON object of [fields]: strings, ints and longs, and objects given as a list of pairs
     * (the feedback form's device block, #278).
     */
    fun objectOf(fields: List<Pair<String, Any>>): String = buildString { obj(fields) }

    private fun StringBuilder.obj(fields: List<Pair<*, *>>) {
        append('{')
        fields.forEachIndexed { i, (key, value) ->
            if (i > 0) append(',')
            string(key.toString())
            append(':')
            when (value) {
                is String -> string(value)
                is List<*> -> obj(value.map { it as Pair<*, *> })
                else -> append(value.toString())
            }
        }
        append('}')
    }

    /** [text] as a JSON string. A lone surrogate, which is not valid UTF-8, becomes U+FFFD. */
    private fun StringBuilder.string(text: String) {
        append('"')
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c < ' ' -> append(String.format(java.util.Locale.ROOT, "\\u%04x", c.code))
                c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                    append(c).append(text[i + 1])
                    i++
                }
                c.isSurrogate() -> append('�')
                else -> append(c)
            }
            i++
        }
        append('"')
    }

    /** Bytes of [text] in UTF-8 (a lone surrogate, already replaced by [objectOf], would count 3 too). */
    fun utf8Length(text: String): Int {
        var n = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            n += when {
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> { i++; 4 }
                else -> 3
            }
            i++
        }
        return n
    }

    /** Control characters, as the relay counts them. */
    private val CONTROL = Regex("[\\u0000-\\u001f\\u007f]")
    private val CONTROL_BUT_LINES = Regex("[\\u0000-\\u0008\\u000b-\\u001f\\u007f]")
    /** Zero-width and bidi control characters: the relay refuses them in a public issue. */
    private val INVISIBLE = Regex("[\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069\\ufeff]")
    private val INSTALL_ID = Regex("[A-Za-z0-9_-]{8,64}")
    private val SIGNAL = Regex("signal (\\d+)")
}
