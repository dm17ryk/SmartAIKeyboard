package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.translate.PictureArt

/**
 * What the art panel's status line says about the art (#300): its size, how many characters go in, the
 * style and the code block. When the app cannot take the art as it is, that comes first, so a narrow
 * status line cuts the rest and never the warning.
 *
 * Telegram (read in its source, DrKLO/Telegram 13.4.6): a message typed in the chat's own field holds
 * 4096 characters, fences included; a longer one is sent as several messages and its code block breaks.
 * A code block sent from that field ("```" lines, any language) still wraps its lines at the bubble's
 * width. Telegram's expanded editor (the expand button of the field) turns the field's fenced text into
 * its own Code block, which keeps every line whole and scrolls sideways, and takes 32768 characters. So
 * wide or long art in Telegram goes in as a code block and is sent from the expanded editor.
 */
object ArtStatus {

    /**
     * What [name] takes: at most [maxChars] characters in a message typed in the app's field (null: no
     * limit known), rows of at most [plainColumns] columns before they wrap, and [fullEditorMaxChars]: the
     * characters of the app's expanded editor, whose code block keeps lines whole (null: no such editor).
     */
    data class Limits(val name: String, val maxChars: Int?, val plainColumns: Int, val fullEditorMaxChars: Int? = null)

    /** The status line, and whether it warns. */
    data class Line(val text: String, val warn: Boolean)

    /** A Telegram message typed in the chat's field holds at most 4096 characters (8192 with Premium). */
    const val TELEGRAM_MAX_CHARS = 4096

    /** Telegram's expanded editor takes up to 32768 characters (the server may set another limit). */
    const val TELEGRAM_FULL_EDITOR_MAX_CHARS = 32_768

    /** Columns a Telegram bubble shows whole, with a large font (#232). */
    const val TELEGRAM_PLAIN_COLUMNS = 26

    /** Columns wider than this wrap in every chat app outside a code block (the old widest, #236). */
    const val PLAIN_COLUMNS = 60

    /** Telegram's own builds (and forks under its name): the expanded editor is there. */
    private const val TELEGRAM_OWN = "org.telegram."

    private val TELEGRAM = Limits("Telegram", TELEGRAM_MAX_CHARS, TELEGRAM_PLAIN_COLUMNS, TELEGRAM_FULL_EDITOR_MAX_CHARS)
    /** Other Telegram clients (Telegram X, Nekogram): the same message limit; no expanded editor known. */
    private val TELEGRAM_CLIENT = Limits("Telegram", TELEGRAM_MAX_CHARS, TELEGRAM_PLAIN_COLUMNS)
    private val OTHER = Limits("this app", null, PLAIN_COLUMNS)

    /** What [app] takes (null: unknown, so the general limits). */
    fun limits(app: String?): Limits = when {
        app != null && app.startsWith(TELEGRAM_OWN) -> TELEGRAM
        ArtChoices.isTelegram(app) -> TELEGRAM_CLIENT
        else -> OTHER
    }

    /**
     * The status for [art] (rows without the code block, not empty), put in as [inserted] (with the code
     * block when it is on), drawn in [mode], of [subject] (the emoji for Draw me, else null), for [limits].
     */
    fun line(art: String, inserted: String, codeBlock: Boolean, mode: PictureArt.Mode, subject: String?, limits: Limits): Line {
        val rows = art.count { it == '\n' } + 1
        val columns = art.split('\n').maxOf { it.length }
        val chars = inserted.length
        val size = "$columns × $rows"
        val style = " · ${mode.label}" + if (codeBlock) " · in a code block" else ""
        val max = limits.maxChars
        val editor = limits.fullEditorMaxChars
        val wide = columns > limits.plainColumns
        return when {
            editor != null && codeBlock && chars > editor ->
                Line("Too long for ${limits.name}: $chars of $editor characters · $size$style", warn = true)
            max != null && chars > max && editor != null && codeBlock ->
                Line("Over ${limits.name}'s $max characters: send it from the expanded editor · $chars characters · $size", warn = true)
            max != null && chars > max ->
                Line("Too long for ${limits.name}: $chars of $max characters · $size$style", warn = true)
            wide && !codeBlock ->
                Line("Lines may wrap: $columns columns without a code block · $chars characters", warn = true)
            wide && editor != null ->
                Line("Lines stay whole when sent from ${limits.name}'s expanded editor · $size · $chars characters", warn = true)
            else -> Line(subject.orEmpty().let { if (it.isEmpty()) "" else "$it · " } + "$size · $chars characters$style", warn = false)
        }
    }
}
