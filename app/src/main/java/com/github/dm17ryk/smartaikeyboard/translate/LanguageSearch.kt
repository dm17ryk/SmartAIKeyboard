package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.MenuItem
import java.text.Normalizer
import java.util.Locale

/**
 * The search field of the language lists (#198, #199): a language matches when the query is in its own
 * name ("Русский"), in its English name ("Russian") or at the start of its code ("ru"). Case and diacritics
 * do not count: "catala" finds "Català", "RUS" finds "русский" and "Russian".
 */
object LanguageSearch {
    /** The longest query the field takes. */
    const val MAX_QUERY = 40

    /** The text as the search compares it: lower case, without accents and other marks ("Català" → "catala"). */
    fun fold(text: String): String {
        val bare = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
        val lower = bare.lowercase(Locale.ROOT)
        val out = StringBuilder(lower.length)
        for (c in lower) out.append(LETTERS[c] ?: c)
        return out.toString()
    }

    /**
     * How well [query] (already [fold]ed, not blank) matches a language: 0 the code or a whole name, 1 the
     * start of the code or of a name, 2 the start of a word in a name, 3 inside a name; null for no match.
     */
    fun rank(query: String, code: String, names: List<String>): Int? {
        val c = fold(code)
        val folded = names.map { fold(it) }
        return when {
            c == query || folded.any { it == query } -> 0
            c.startsWith(query) || folded.any { it.startsWith(query) } -> 1
            folded.any { name -> name.split(WORD_GAP).any { it.startsWith(query) } } -> 2
            folded.any { it.contains(query) } -> 3
            else -> null
        }
    }

    /**
     * The [codes] that match [query], best first, and in their given order among equals. [names] gives a
     * language's names (its own and the English one). A blank query keeps them all, in order.
     */
    fun filter(query: String, codes: List<String>, names: (String) -> List<String>): List<String> {
        val q = fold(query).trim()
        if (q.isEmpty()) return codes
        return codes.mapNotNull { code -> rank(q, code, names(code))?.let { code to it } }
            .sortedBy { it.second } // stable: equal ranks keep the given order
            .map { it.first }
    }

    /**
     * A language menu (see [TranslateLogic.menu]) as the search shows it. An empty query keeps the whole
     * menu, recent pairs on top. Otherwise only the matching languages are left, best first; the recent
     * pairs and Detect go, since they are not one language.
     */
    fun menu(items: List<MenuItem>, query: String, names: (String) -> List<String>): List<MenuItem> {
        if (fold(query).isBlank()) return items
        val codes = items.filterIsInstance<MenuItem.Language>().map { it.code }
        return filter(query, codes, names).map { MenuItem.Language(it) }
    }

    /** Combining marks: accents, the Hebrew and Arabic vowel points, and the like. */
    private val MARKS = Regex("\\p{Mn}+")

    /** Between the words of a name: "Chinese (Simplified)", "Bokmål-norsk". */
    private val WORD_GAP = Regex("[^\\p{L}\\p{N}]+")

    /** Letters that keep their mark when decomposed, as people type them without it. */
    private val LETTERS = mapOf(
        'ł' to "l", 'ø' to "o", 'đ' to "d", 'ð' to "d", 'ħ' to "h", 'ı' to "i",
        'ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'ς' to "σ",
    )
}
