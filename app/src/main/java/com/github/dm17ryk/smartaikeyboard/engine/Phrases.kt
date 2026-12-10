package com.github.dm17ryk.smartaikeyboard.engine

import java.io.BufferedReader

/**
 * Common phrases of one language, offered whole while their first words are typed (#140):
 * "доб" offers "доброе утро", "как д" offers "дела?", "good m" offers "morning".
 *
 * Read from assets/phrases/<lang>.txt: one phrase per line, most common first, "#" starts a comment.
 * Phrases are written as they look in the middle of a sentence ("как дела?", "how are you?", "I miss you");
 * a capital typed at the start of the word carries over to what is offered.
 */
class Phrases(lines: List<String>) {

    private val phrases: List<List<String>> =
        lines.map { line -> line.split(' ').filter { it.isNotEmpty() } }.filter { it.size >= 2 }

    val size: Int get() = phrases.size

    /**
     * What a tap should put in place of [typed], the word being typed, to finish a phrase; null when
     * no phrase fits. [before] are the words typed before it in this sentence, oldest first (see
     * [wordsBefore]). A phrase that matches more of those words wins over one that matches fewer,
     * then the order of the list decides. A phrase is offered from its first word only once
     * [MIN_FIRST] letters are typed, so "i" or "no" alone does not bring up a phrase.
     */
    fun complete(before: List<String>, typed: String): String? {
        if (typed.isEmpty()) return null
        val lower = fold(typed)
        for (k in minOf(before.size, MAX_BEFORE) downTo 0) {
            if (k == 0 && typed.length < MIN_FIRST) return null
            val typedWords = before.takeLast(k).map(::fold)
            for (phrase in phrases) {
                if (phrase.size <= k || !startsWith(phrase, typedWords)) continue
                if (!bare(phrase[k]).startsWith(lower)) continue
                val rest = phrase.drop(k).joinToString(" ")
                if (fold(rest) == lower) continue // nothing to add
                return if (typed[0].isUpperCase()) rest.replaceFirstChar { it.uppercaseChar() } else rest
            }
        }
        return null
    }

    private fun startsWith(phrase: List<String>, typedWords: List<String>): Boolean =
        typedWords.indices.all { i -> typedWords[i] == bare(phrase[i]) }

    companion object {
        val EMPTY = Phrases(emptyList())

        /** Letters of a phrase's first word to type before the phrase is offered. */
        const val MIN_FIRST = 3

        /** The most words before the one being typed that a phrase can match: phrases have at most five words. */
        const val MAX_BEFORE = 4

        /** Characters to read before the word being typed: enough for [MAX_BEFORE] words. */
        const val CONTEXT_CHARS = 64

        /** Punctuation that ends a word of a phrase ("дела?", "привет,"); it is not typed as part of the word. */
        private const val TRAILING = "?!.,"

        /** A sentence ends here: the words before it do not belong to the phrase being typed. */
        private const val SENTENCE_END = ".!?\n"

        /** A word as compared: lowercase, "ё" as "е" (often typed without the dots), one kind of apostrophe. */
        private fun fold(word: String) = word.lowercase().replace('ё', 'е').replace('’', '\'')

        /** A phrase's word as compared, without the punctuation that ends it. */
        private fun bare(word: String) = fold(word).trimEnd { it in TRAILING }

        /**
         * The words of the current sentence in [text], the text right before the word being typed,
         * oldest first and at most [MAX_BEFORE]. Only the words after the last comma or other mark are
         * kept, since a phrase does not run across one. [cutOff]: [text] may begin in the middle of a
         * word, so its first word is dropped. Null when the word being typed continues letters already
         * in the text ("any|thing"): it is not the start of a word.
         */
        fun wordsBefore(text: String, cutOff: Boolean): List<String>? {
            if (text.lastOrNull()?.isLetter() == true) return null
            val end = text.indexOfLast { it in SENTENCE_END }
            val sentence = text.substring(end + 1)
            if (sentence.isNotEmpty() && !sentence.last().isWhitespace()) return emptyList()
            var words = sentence.split(' ', '\t').filter { it.isNotEmpty() }
            if (cutOff && end < 0) words = words.drop(1)
            return words.takeLastWhile { w -> w.all { it.isLetter() || it in WORD_INNER } }.takeLast(MAX_BEFORE)
        }

        /** Characters inside a word besides letters: apostrophes ("don't"), hyphens, Hebrew geresh and gershayim. */
        private const val WORD_INNER = "'’-׳״"

        fun load(reader: BufferedReader): Phrases = Phrases(
            reader.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList(),
        )
    }
}
