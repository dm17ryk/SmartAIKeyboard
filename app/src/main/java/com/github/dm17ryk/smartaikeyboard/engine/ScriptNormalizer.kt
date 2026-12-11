package com.github.dm17ryk.smartaikeyboard.engine

import java.lang.Character.UnicodeScript

/**
 * Words typed across a language switch (#245): "shооt" with two Cyrillic "о" looks like "shoot" but
 * is not that word for search, links or spell checkers. When a run of letters mixes Latin and
 * Cyrillic and every letter of the smaller alphabet has a look-alike in the larger one, the
 * look-alikes take their place. A word that really mixes alphabets, or mixes in Hebrew, stays as typed.
 */
object ScriptNormalizer {

    /** Cyrillic letters and the Latin letters they look like. */
    private val CYRILLIC_TO_LATIN: Map<Char, Char> = mapOf(
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'с' to 'c', 'р' to 'p', 'х' to 'x', 'у' to 'y', 'к' to 'k',
        'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H', 'О' to 'O', 'Р' to 'P',
        'С' to 'C', 'Т' to 'T', 'Х' to 'X',
    )
    private val LATIN_TO_CYRILLIC: Map<Char, Char> = CYRILLIC_TO_LATIN.entries.associate { (cyrillic, latin) -> latin to cyrillic }

    private fun scriptOf(c: Char): UnicodeScript = UnicodeScript.of(c.code)

    /**
     * [word] with each run of letters in one alphabet when its Latin and Cyrillic letters allow it.
     * Runs are split at anything but a letter: in "SMS-ку" or "iPhone'а" the alphabets meet at a
     * hyphen or an apostrophe on purpose, and each part stays in its own.
     */
    fun normalize(word: String, preferred: UnicodeScript? = null): String {
        val out = StringBuilder(word.length)
        var start = 0
        while (start < word.length) {
            var end = start
            val letters = word[start].isLetter()
            while (end < word.length && word[end].isLetter() == letters) end++
            val part = word.substring(start, end)
            out.append(if (letters) normalizeRun(part, preferred) else part)
            start = end
        }
        return out.toString()
    }

    /**
     * [run] (letters only) in one alphabet, or [run] as it is. The alphabet with more letters wins;
     * a tie goes to [preferred] (the alphabet on the keys).
     */
    private fun normalizeRun(run: String, preferred: UnicodeScript?): String {
        val counts = run.groupingBy(::scriptOf).eachCount()
        if (counts.keys != setOf(UnicodeScript.LATIN, UnicodeScript.CYRILLIC)) return run
        val latin = counts.getValue(UnicodeScript.LATIN)
        val cyrillic = counts.getValue(UnicodeScript.CYRILLIC)
        val main = when {
            latin > cyrillic -> UnicodeScript.LATIN
            cyrillic > latin -> UnicodeScript.CYRILLIC
            else -> preferred?.takeIf { it in counts } ?: return run
        }
        val lookAlikes = if (main == UnicodeScript.LATIN) CYRILLIC_TO_LATIN else LATIN_TO_CYRILLIC
        val out = StringBuilder(run.length)
        for (c in run) out.append(if (scriptOf(c) == main) c else lookAlikes[c] ?: return run)
        return out.toString()
    }

    /** The alphabet most of [keys] are written in (a layout's letter keys); null when they hold no letter. */
    fun mainScript(keys: List<String>): UnicodeScript? = keys.asSequence()
        .flatMap { it.asSequence() }
        .filter(Char::isLetter)
        .groupingBy(::scriptOf)
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
}
