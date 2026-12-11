package com.github.dm17ryk.smartaikeyboard.engine

import com.github.dm17ryk.smartaikeyboard.emoji.Emoji

/**
 * Finds emoji for a typed code (":rose", ":смех", ":לב", #42): by the words of their English names
 * in the emoji list and by the emoji words of the current language ([EmojiHints]), so the search
 * works in every language that has a word list, and in English everywhere.
 *
 * A key matches exactly when it is the query (a stem of the language list also with its endings,
 * as in [EmojiHints.lookup]), or by prefix when it starts with the query. Every exact match comes
 * before every prefix match; among them, emoji the user used recently come first, then the language
 * list, then a whole name, then a word of a name. Each emoji is found once, by its best key.
 */
class EmojiSearch(catalog: List<Emoji>, hints: EmojiHints = EmojiHints.EMPTY) {

    /** A searchable word: [text] finds [emoji]; [order] keeps the lists' own order on ties. */
    private class Key(val text: String, val emoji: Emoji, val source: Source, val stem: Boolean, val words: Int, val order: Int)

    /** Where a key comes from, best first when two keys match the same way. */
    private enum class Source { LANGUAGE, NAME, NAME_WORD }

    private val keys = ArrayList<Key>()
    /** Each emoji and each of its skin tones -> its catalog entry, to know a recent (toned) emoji. */
    private val byText = HashMap<String, Emoji>()

    init {
        for (e in catalog) {
            byText.putIfAbsent(e.base, e)
            byText.putIfAbsent(plain(e.base), e)
            for (v in e.variants) byText.putIfAbsent(v, e)
        }
        var order = 0
        for ((word, emoji) in hints.entries) {
            val stem = word.endsWith(EmojiHints.STEM)
            val text = (if (stem) word.dropLast(EmojiHints.STEM.length) else word).lowercase()
            for (e in emoji) {
                // An emoji the catalog left out (this phone cannot draw it) is not offered.
                val entry = byText[e] ?: byText[plain(e)] ?: if (catalog.isEmpty()) Emoji(e, "") else null
                if (entry != null) keys += Key(text, entry, Source.LANGUAGE, stem, words = 1, order = order++)
            }
        }
        for (e in catalog) {
            val name = e.name.lowercase()
            val words = name.split(NOT_WORD).filter { it.isNotEmpty() }
            if (words.size == 1) {
                keys += Key(words[0], e, Source.NAME, stem = false, words = 1, order = order++)
            } else {
                for (w in words.distinct()) keys += Key(w, e, Source.NAME_WORD, stem = false, words = words.size, order = order++)
            }
        }
    }

    /**
     * Up to [limit] emoji for [query] (the letters after the colon), best first; empty when the
     * query is shorter than [MIN_QUERY]. [recent]: the user's recent emoji, most recent first.
     */
    fun find(query: String, recent: List<String> = emptyList(), limit: Int = LIMIT): List<Emoji> {
        if (query.length < MIN_QUERY || limit <= 0) return emptyList()
        val q = query.lowercase()
        val recentRank = HashMap<String, Int>()
        recent.forEachIndexed { i, r -> byText[r]?.let { recentRank.putIfAbsent(it.base, i) } }
        val best = HashMap<String, Rank>()
        for (key in keys) {
            val exact = when {
                key.stem -> stemMatches(key.text, q)
                else -> key.text == q
            }
            if (!exact && !key.text.startsWith(q)) continue
            val rank = Rank(
                prefix = !exact,
                recent = recentRank[key.emoji.base] ?: Int.MAX_VALUE,
                source = key.source.ordinal,
                extra = if (exact) 0 else key.text.length - q.length,
                words = key.words,
                order = key.order,
                emoji = key.emoji,
            )
            val old = best[key.emoji.base]
            if (old == null || rank < old) best[key.emoji.base] = rank
        }
        return best.values.sorted().take(limit).map { it.emoji }
    }

    /** How good a match is; smaller is better, field by field. */
    private data class Rank(
        val prefix: Boolean,
        val recent: Int,
        val source: Int,
        /** Letters the key has beyond the query: "rose" is closer to "ros" than "rosette". */
        val extra: Int,
        /** Words in the emoji's name: fewer is a closer fit ("heart suit" before "heart with arrow"). */
        val words: Int,
        val order: Int,
        val emoji: Emoji,
    ) : Comparable<Rank> {
        override fun compareTo(other: Rank): Int = compareValuesBy(
            this, other, Rank::prefix, Rank::recent, Rank::source, Rank::extra, Rank::words, Rank::order,
        )
    }

    /** A code being typed: [query] is its letters, [length] how many characters before the cursor it takes (colon included). */
    data class Code(val query: String, val length: Int)

    companion object {
        /**
         * Letters needed after the colon before anything is searched: one letter would match
         * hundreds of emoji, and ":D", ":P", ":O" are smileys typed as they are.
         */
        const val MIN_QUERY = 2

        /** As many emoji as the suggestion strip has slots. */
        const val LIMIT = 3

        /** Characters that may come right before the colon of a code, besides whitespace: "(:rose". */
        private const val OPENERS = "([{«„“‘\"'"

        private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

        private const val VARIATION_SELECTOR = "️"

        /** [emoji] without the variation selector, so "☺" and "☺️" are the same emoji. */
        private fun plain(emoji: String) = emoji.replace(VARIATION_SELECTOR, "")

        /** Like [EmojiHints.lookup]: [query] is the stem with an ending of up to [EmojiHints.MAX_ENDING] letters. */
        private fun stemMatches(stem: String, query: String): Boolean =
            stem.length >= EmojiHints.MIN_STEM && query.startsWith(stem) && query.length - stem.length <= EmojiHints.MAX_ENDING

        /**
         * The code at the end of [text] (the text before the cursor): letters right after a colon
         * that itself starts a word, at the start of the field ([fieldStart]: [text] begins there),
         * after whitespace or after an opening bracket or quote. Null for anything else: "10:30",
         * "http://", "word:rose" and a colon with no letters after it are not codes.
         */
        fun codeBefore(text: CharSequence, fieldStart: Boolean): Code? {
            var start = text.length
            while (start > 0 && text[start - 1].isLetter()) start--
            if (start == text.length) return null
            val colon = start - 1
            if (colon < 0 || text[colon] != ':') return null
            val before = text.getOrNull(colon - 1)
            val startsWord = if (before == null) fieldStart else before.isWhitespace() || before in OPENERS
            if (!startsWord) return null
            return Code(text.substring(start), text.length - colon)
        }
    }
}
