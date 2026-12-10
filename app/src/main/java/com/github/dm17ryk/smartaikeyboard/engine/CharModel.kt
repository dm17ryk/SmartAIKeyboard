package com.github.dm17ryk.smartaikeyboard.engine

import kotlin.math.ln

/**
 * Letter n-gram model ("does this look like a word of the language?").
 *
 * Trained on dictionary word types, so it scores how word-like a string is: real but unseen
 * words ("лабиринтов", "כשחוצים") follow the language's spelling patterns, typos usually do not.
 * Order-[ORDER] Witten-Bell interpolation down to a uniform distribution over the alphabet.
 *
 * N-grams are packed into Longs ([CHAR_BITS] bits per char after a length marker) and kept in
 * open-addressing maps, so the model stays small enough for a keyboard process.
 */
class CharModel private constructor(
    private val ngramCount: LongIntMap,
    private val historyCount: LongIntMap,
    private val historyTypes: LongIntMap,
    private val alphabetSize: Int,
) {
    /** Natural-log probability of [word] (lower-case) including the end-of-word symbol. */
    fun logProb(word: String): Double {
        var lp = 0.0
        val padded = START.toString().repeat(ORDER - 1) + word + END
        for (i in ORDER - 1 until padded.length) lp += ln(prob(padded, i, ORDER - 1))
        return lp
    }

    /** P(padded[i] | previous [historyLen] chars), interpolated with shorter histories. */
    private fun prob(padded: String, i: Int, historyLen: Int): Double {
        if (historyLen < 0) return 1.0 / (alphabetSize + 1)
        val lower = prob(padded, i, historyLen - 1)
        val history = pack(padded, i - historyLen, i)
        val hCount = historyCount[history]
        if (hCount == 0) return lower
        val types = historyTypes[history]
        val count = ngramCount[pack(padded, i - historyLen, i + 1)]
        return (count + types * lower) / (hCount + types).toDouble()
    }

    companion object {
        const val ORDER = 4
        private const val START = '\u0002'
        private const val END = '\u0003'

        fun train(words: Iterable<String>): CharModel {
            val ngrams = LongIntMap()
            val alphabet = HashSet<Char>()
            for (w in words) {
                alphabet.addAll(w.toList())
                val padded = START.toString().repeat(ORDER - 1) + w + END
                for (i in ORDER - 1 until padded.length) {
                    for (h in 0 until ORDER) ngrams.increment(pack(padded, i - h, i + 1))
                }
            }
            val historyCount = LongIntMap()
            val historyTypes = LongIntMap()
            ngrams.forEach { key, count ->
                val history = key ushr CHAR_BITS // drop the last char; unigrams get the empty history (1L)
                historyCount.add(history, count)
                historyTypes.add(history, 1)
            }
            return CharModel(ngrams, historyCount, historyTypes, alphabet.size)
        }

        /**
         * Chars [from, to) packed into a Long, [CHAR_BITS] each, after a leading 1 that keeps the
         * length: ORDER * CHAR_BITS + 1 must fit in 63 bits. Chars above the 15-bit range (none of
         * the supported alphabets) share the top code.
         */
        private fun pack(s: String, from: Int, to: Int): Long {
            var key = 1L
            for (k in from until to) key = (key shl CHAR_BITS) or minOf(s[k].code, CHAR_MASK).toLong()
            return key
        }

        private const val CHAR_BITS = 15
        private const val CHAR_MASK = (1 shl CHAR_BITS) - 1
    }
}

/** Minimal open-addressing Long -> Int map (no boxing). Missing keys read as 0. */
internal class LongIntMap(initialCapacity: Int = 1 shl 12) {
    private var keys = LongArray(initialCapacity)
    private var values = IntArray(initialCapacity)
    private var used = BooleanArray(initialCapacity)
    private var size = 0

    operator fun get(key: Long): Int {
        var i = slot(key, keys.size)
        while (used[i]) {
            if (keys[i] == key) return values[i]
            i = (i + 1) and (keys.size - 1)
        }
        return 0
    }

    fun increment(key: Long) = add(key, 1)

    fun add(key: Long, delta: Int) {
        if ((size + 1) * 2 > keys.size) grow()
        var i = slot(key, keys.size)
        while (used[i]) {
            if (keys[i] == key) { values[i] += delta; return }
            i = (i + 1) and (keys.size - 1)
        }
        used[i] = true; keys[i] = key; values[i] = delta; size++
    }

    fun forEach(action: (Long, Int) -> Unit) {
        for (i in keys.indices) if (used[i]) action(keys[i], values[i])
    }

    private fun grow() {
        val oldKeys = keys; val oldValues = values; val oldUsed = used
        keys = LongArray(oldKeys.size * 2); values = IntArray(oldKeys.size * 2); used = BooleanArray(oldKeys.size * 2)
        size = 0
        for (i in oldKeys.indices) if (oldUsed[i]) add(oldKeys[i], oldValues[i])
    }

    private fun slot(key: Long, capacity: Int): Int {
        var h = key * -0x61c8864680b583ebL
        h = h xor (h ushr 29)
        return (h.toInt() and Int.MAX_VALUE) and (capacity - 1)
    }
}
