package com.github.dm17ryk.smartaikeyboard.engine

import java.io.BufferedReader

/**
 * Emoji for typed words in one language (#42): "кот" -> 🐱, "love" -> ❤️.
 *
 * Read from assets/emoji/<lang>.txt: a word, then one or more emoji, separated by spaces; "#" starts a
 * comment. A word ending in "*" is a stem: it also matches the word with up to [MAX_ENDING] more
 * letters ("люб*" matches "любовь", "люблю"), so inflected forms need no line of their own.
 */
class EmojiHints(
    /** The list as read: a word (a stem ends in [STEM]) and its emoji, best first, in file order. */
    val entries: List<Pair<String, List<String>>>,
) {

    private val exact = HashMap<String, List<String>>()
    private val stems = HashMap<String, List<String>>()

    init {
        for ((key, emoji) in entries) {
            if (key.endsWith(STEM)) stems[key.dropLast(1)] = emoji else exact[key] = emoji
        }
    }

    val size: Int get() = exact.size + stems.size

    /** Emoji for [word], best first; empty when none fits. A whole word wins over a stem, a longer stem over a shorter. */
    fun lookup(word: String): List<String> {
        val w = word.lowercase()
        exact[w]?.let { return it }
        for (len in w.length downTo maxOf(MIN_STEM, w.length - MAX_ENDING)) {
            stems[w.substring(0, len)]?.let { return it }
        }
        return emptyList()
    }

    companion object {
        val EMPTY = EmojiHints(emptyList())

        /** Ends a stem in the list ("люб*"). */
        const val STEM = "*"
        /** The longest ending a stem takes: Russian case and verb endings ("ами", "ешь"). */
        const val MAX_ENDING = 3
        /** Shorter stems would match too many unrelated words. */
        const val MIN_STEM = 3

        fun load(reader: BufferedReader): EmojiHints = EmojiHints(
            reader.lineSequence()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size < 2) null else parts[0].lowercase() to parts.drop(1)
                }
                .toList(),
        )
    }
}
