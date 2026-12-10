package com.github.dm17ryk.smartaikeyboard.engine

import java.io.BufferedReader

/**
 * Common misspellings of one language and their right spelling (#205): "вобщем" is "в общем",
 * "сдесь" is "здесь", "alot" is "a lot". The dictionaries come from subtitles and list such
 * spellings as words; the words of this table are taken out of the dictionary when it is loaded
 * ([Lexicon.load]), so they are never suggested, and the corrector puts in their right form.
 *
 * Read from assets/misspell/<lang>.txt, one "wrong<TAB>right" line per word; the right form may
 * hold a space. "#" starts a comment. Lines that do not parse are skipped.
 */
class Misspellings(fixes: Map<String, String>) {

    private val fixes: Map<String, String> = fixes.mapKeys { it.key.lowercase() }

    /** The misspelled words (lower case), to take out of the dictionary. */
    val words: Set<String> get() = fixes.keys

    val size: Int get() = fixes.size

    /** The right spelling of [word] (lower case, may hold a space); null when it is not in the table. */
    fun fixOf(word: String): String? = fixes[word.lowercase()]

    companion object {
        val EMPTY = Misspellings(emptyMap())

        fun load(reader: BufferedReader): Misspellings = Misspellings(
            reader.lineSequence()
                .map { it.substringBefore('#').trim() }
                .mapNotNull { line ->
                    val parts = line.split('\t').map(String::trim)
                    if (parts.size != 2 || parts.any { it.isEmpty() }) null else parts[0] to parts[1].lowercase()
                }
                .toMap(),
        )
    }
}
