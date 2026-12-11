package com.github.dm17ryk.smartaikeyboard.engine

/**
 * Emoticons and emoji offer each other (#288): a typed ":)" offers 🙂 in the suggestion strip, and an
 * emoji just put in (🤷) offers its retro text form (¯\_(ツ)_/¯). Both are offers: nothing is replaced
 * until the user taps one.
 *
 * Everything comes from one table, [TABLE], also shown in Help (the Emoticons page): adding a row is one
 * line. Emoticons are ASCII (a few kaomoji aside), so they work the same in every keyboard language.
 *
 * - **Emoticon to emoji** ([emojiBefore]): the text before the cursor ends with an emoticon of the table
 *   that starts a word (the start of the text, or after a space or a new line), so "http://", "10:30",
 *   "1:3", "a:b" and "x@y.com" never offer one. The longest emoticon wins: ">:(" over ":(".
 * - **Emoji to emoticon** ([retroBefore]): the text before the cursor ends with an emoji of the table,
 *   read as one whole character the user sees: with its variation selector (❤️), skin tone (🤷🏽) and a
 *   man or woman joined to it (🤷‍♂️). Other joined emoji (❤️‍🔥) are emoji of their own and offer nothing.
 *
 * Pure, so it is tested on the JVM.
 */
object Emoticons {

    /**
     * One line of the table: typing one of [texts] offers [emoji], best first. Going back, an emoji offers
     * the texts of the lines it leads first ([backFor]).
     */
    data class Row(val texts: List<String>, val emoji: List<String>)

    /** The table, in the order Help shows it. A text is in one row only (a test checks it). */
    val TABLE: List<Row> = listOf(
        Row(listOf(":)", ":-)", "=)"), listOf("🙂", "😊")),
        Row(listOf(":D", ":-D", "xD", "XD"), listOf("😀", "😄", "😆")),
        Row(listOf(":(", ":-("), listOf("🙁", "😞")),
        Row(listOf(":'("), listOf("😢")),
        Row(listOf(";)", ";-)"), listOf("😉")),
        Row(listOf(":P", ":-P", ":p"), listOf("😛")),
        Row(listOf(";P"), listOf("😜")),
        Row(listOf(":O", ":o", ":-O"), listOf("😮")),
        Row(listOf(":|", ":-|"), listOf("😐")),
        Row(listOf(":/", ":-/"), listOf("😕")),
        Row(listOf(":*", ":-*"), listOf("😘")),
        Row(listOf("<3"), listOf("❤️")),
        Row(listOf("</3"), listOf("💔")),
        Row(listOf("B)", "8)"), listOf("😎")),
        Row(listOf(">:("), listOf("😠")),
        Row(listOf(":S"), listOf("😖")),
        Row(listOf("O:)"), listOf("😇")),
        Row(listOf(">:)"), listOf("😈")),
        Row(listOf("^_^", "^^"), listOf("😊")),
        Row(listOf("-_-"), listOf("😑")),
        Row(listOf("o_O", "O_o"), listOf("😳")),
        Row(listOf("T_T"), listOf("😭")),
        Row(listOf(":3"), listOf("😺")),
        Row(listOf("¯\\_(ツ)_/¯"), listOf("🤷")),
        Row(listOf("(╯°□°)╯︵ ┻━┻"), listOf("😡", "🤬")),
        Row(listOf("( ͡° ͜ʖ ͡°)"), listOf("😏")),
    )

    /** At most this many text forms are offered for one emoji. */
    const val MAX_BACK = 2

    /** How much text before the cursor to read: the longest emoticon and the character before it. */
    val LOOKBACK: Int = TABLE.maxOf { row -> row.texts.maxOf { it.length } } + 1

    /** How much text before the cursor to read for an emoji: room for a long joined sequence. */
    const val EMOJI_LOOKBACK = 32

    /** How much text before the cursor [offerFor] needs. */
    val READ_BEFORE: Int = maxOf(LOOKBACK, EMOJI_LOOKBACK)

    /**
     * What the suggestion strip offers: one of [choices] (best first) in place of [original], which ends
     * right before [trailing] and the cursor. [toEmoji]: [original] is an emoticon and [choices] emoji;
     * else [original] is an emoji and [choices] its text forms.
     */
    data class Offer(val original: String, val trailing: String, val choices: List<String>, val toEmoji: Boolean) {
        /**
         * How the strip shows [choice]: a text form in a left-to-right isolate, so ":)" never reads "(:"
         * on a Hebrew keyboard. Only the label: the text put in is [choice] as it is.
         */
        fun labelOf(choice: String): String = if (toEmoji) choice else "$LRI$choice$PDI"
    }

    /** Left-to-right isolate and its end (Unicode bidi). */
    private const val LRI = '⁦'
    private const val PDI = '⁩'

    /**
     * The offer for [before], the text before the cursor ([fieldStart]: it begins at the start of the
     * field). [emojiJustPut]: the keyboard just put text in (an emoji, a paste) and nothing was typed
     * since, so an emoji there, alone or with the one space the suggestions add after it, offers its
     * text forms. Otherwise, or when there is none, an emoticon there offers its emoji. Null for neither.
     */
    fun offerFor(before: CharSequence, fieldStart: Boolean, emojiJustPut: Boolean): Offer? {
        if (emojiJustPut) {
            val trailing = if (before.endsWith(" ")) " " else ""
            retroBefore(before.subSequence(0, before.length - trailing.length))?.let {
                return Offer(it.emoji, trailing, it.texts, toEmoji = false)
            }
        }
        return emojiBefore(before, fieldStart)?.let { Offer(it.text, "", it.emoji, toEmoji = true) }
    }

    /** Every emoticon, longest first, with its row. */
    private val BY_LENGTH: List<Pair<String, Row>> =
        TABLE.flatMap { row -> row.texts.map { it to row } }.sortedByDescending { it.first.length }

    /** An emoticon right before the cursor, and the emoji it offers, best first. */
    data class Match(val text: String, val emoji: List<String>)

    /**
     * The emoticon [before] (the text before the cursor) ends with, or null. [fieldStart]: [before]
     * begins at the start of the field, so an emoticon right at its start starts a word.
     */
    fun emojiBefore(before: CharSequence, fieldStart: Boolean): Match? {
        for ((text, row) in BY_LENGTH) {
            if (!endsWith(before, text)) continue
            val at = before.length - text.length
            val startsWord = if (at == 0) fieldStart else before[at - 1].isWhitespace()
            if (startsWord) return Match(text, row.emoji)
        }
        return null
    }

    /**
     * [before] (the text before the cursor) ends with the start of an emoticon, or a whole one, that
     * starts a word ([emojiBefore] has the rule): "ok O:" may become "ok O:)". [fieldStart] as there.
     */
    fun startsEmoticonBefore(before: CharSequence, fieldStart: Boolean): Boolean = BY_LENGTH.any { (text, _) ->
        (text.length downTo 1).any { n ->
            val start = before.length - n
            start >= 0 && endsWith(before, text.substring(0, n)) &&
                (if (start == 0) fieldStart else before[start - 1].isWhitespace())
        }
    }

    /** Some emoticon starts with [prefix] (or is it): typing on may finish one. */
    fun startsEmoticon(prefix: String): Boolean = prefix.isNotEmpty() && BY_LENGTH.any { it.first.startsWith(prefix) }

    /** [text] is an emoticon of the table, exactly. */
    fun isEmoticon(text: String): Boolean = BY_LENGTH.any { it.first == text }

    // ------------------------------------------------------------------ emoji to emoticon

    /** An emoji right before the cursor ([emoji] as it is in the text, all of it) and its text forms, best first. */
    data class Retro(val emoji: String, val texts: List<String>)

    /**
     * The text forms of each emoji of the table: first the texts of the rows it leads (😊 leads "^_^"),
     * then of the rows where it is a second choice (😄 in the ":D" row). Spellings that differ only by a
     * nose or by case count once (":D", ":-D", "XD" and "xD" give ":D" and "xD"). At most [MAX_BACK].
     */
    val BACK: Map<String, List<String>> = run {
        val keys = LinkedHashSet<String>()
        TABLE.forEach { row -> row.emoji.forEach { keys += key(it) } }
        keys.associateWith { k ->
            val lead = TABLE.filter { key(it.emoji.first()) == k }
            val second = TABLE.filter { row -> row.emoji.drop(1).any { key(it) == k } }
            val seen = HashSet<String>()
            (lead + second).flatMap { it.texts }.filter { seen.add(it.lowercase().replace("-", "")) }.take(MAX_BACK)
        }
    }

    /** The text forms offered for [emoji] (any skin tone or variation of it); empty when it has none. */
    fun backFor(emoji: String): List<String> = BACK[key(emoji)].orEmpty()

    /** Each emoji of the table once, in table order, as the table writes it, with its text forms. */
    fun backTable(): List<Pair<String, List<String>>> {
        val seen = HashSet<String>()
        return TABLE.flatMap { it.emoji }.filter { seen.add(key(it)) }.map { it to backFor(it) }
    }

    /** The emoji [before] (the text before the cursor) ends with, when it has text forms; else null. */
    fun retroBefore(before: CharSequence): Retro? {
        val emoji = lastCluster(before) ?: return null
        val texts = backFor(emoji)
        return if (texts.isEmpty()) null else Retro(emoji, texts)
    }

    /**
     * The last character the user sees in [text], when it can be one emoji: a code point with what may
     * follow it (variation selectors, skin tones, a keycap, tags), and the parts joined to it by
     * zero-width joiners. Null for empty text or one that starts in the middle of a sequence.
     */
    internal fun lastCluster(text: CharSequence): String? {
        var i = text.length
        while (true) {
            while (i > 0 && isExtender(Character.codePointBefore(text, i))) i -= Character.charCount(Character.codePointBefore(text, i))
            if (i == 0) return null
            i -= Character.charCount(Character.codePointBefore(text, i))
            if (i > 0 && text[i - 1] == ZWJ) {
                i--
                if (i == 0) return null
                continue
            }
            return text.subSequence(i, text.length).toString()
        }
    }

    /**
     * [emoji] as the table is keyed: without variation selectors and skin tones, and without a man or
     * woman joined to it, so "❤️" and "❤", "🤷", "🤷🏽" and "🤷‍♂️" are the same emoji.
     */
    internal fun key(emoji: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < emoji.length) {
            val cp = emoji.codePointAt(i)
            val n = Character.charCount(cp)
            if (cp == ZWJ.code && i + n < emoji.length && isGender(emoji.codePointAt(i + n))) {
                i += n + Character.charCount(emoji.codePointAt(i + n))
                continue
            }
            if (!isExtender(cp)) out.appendCodePoint(cp)
            i += n
        }
        return out.toString()
    }

    private const val ZWJ = '‍'

    /** The female and male signs joined to a person emoji (🤷‍♀️, 🤷‍♂️). A function: [BACK] uses it while the object starts. */
    private fun isGender(cp: Int): Boolean = cp == 0x2640 || cp == 0x2642

    /** What follows an emoji as part of it: variation selectors, skin tones, the keycap mark, tags. */
    private fun isExtender(cp: Int): Boolean =
        cp == 0xFE0E || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || cp == 0x20E3 || cp in 0xE0020..0xE007F

    private fun endsWith(text: CharSequence, suffix: String): Boolean {
        if (text.length < suffix.length) return false
        val start = text.length - suffix.length
        for (k in suffix.indices) if (text[start + k] != suffix[k]) return false
        return true
    }
}
