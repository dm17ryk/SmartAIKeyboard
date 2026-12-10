package com.github.dm17ryk.smartaikeyboard.engine

import java.io.BufferedReader

/**
 * Known abbreviations of one language and how they are written (#139): "usa" is "USA", "сша" is
 * "США", and Hebrew, which has no capitals, puts gershayim before the last letter: "צהל" is "צה״ל".
 *
 * Read from assets/abbrev/<lang>.txt, one written form per line. "#" starts a comment. A form
 * followed by " ?" is also an ordinary word ("US" and "us", "IT" and "it"): it is only offered as a
 * suggestion, never put in by itself.
 */
class Abbreviations(val entries: List<Entry>) {

    data class Entry(val form: String, val ambiguous: Boolean) {
        /** How it is typed without its capitals and marks: "usa" for "USA", "צהל" for "צה״ל". */
        val typed: String get() = keyOf(form)
    }

    private val byKey: Map<String, Entry> = entries.associateBy { keyOf(it.form) }

    val size: Int get() = byKey.size

    /**
     * The abbreviation [typed] spells, whatever its case or marks; null if none. A Hebrew word typed
     * with a final letter ("בעם", "in a people") is a word of its own, not the abbreviation "בע״מ".
     */
    fun lookup(typed: String): Entry? = byKey[keyOf(typed)]

    companion object {
        val EMPTY = Abbreviations(emptyList())

        /** The marks a written form has and a typed one may lack: periods, geresh, gershayim, quotes. */
        private const val MARKS = ".'\"׳״"
        private const val AMBIGUOUS = "?"

        internal fun keyOf(word: String): String = word.lowercase().filterNot { it in MARKS }

        fun load(reader: BufferedReader): Abbreviations = Abbreviations(
            reader.lineSequence()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .map { line ->
                    val parts = line.split(Regex("\\s+"))
                    Entry(parts[0], ambiguous = parts.getOrNull(1) == AMBIGUOUS)
                }
                .toList(),
        )
    }
}
