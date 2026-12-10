package com.github.dm17ryk.smartaikeyboard.engine

import kotlin.math.exp
import kotlin.random.Random

/** Synthetic, geometry-based typing errors for the offline evaluations. */
internal object Typos {

    enum class Op { NEIGHBOUR, OMIT, INSERT, TRANSPOSE, DOUBLE, EXTRA_SPACE, MISSING_SPACE }

    /** Share of each error kind, in percent. */
    val OP_WEIGHTS = listOf(
        Op.NEIGHBOUR to 45, Op.OMIT to 15, Op.INSERT to 12, Op.TRANSPOSE to 10,
        Op.DOUBLE to 6, Op.EXTRA_SPACE to 6, Op.MISSING_SPACE to 6,
    )

    /** In-word errors only (no space errors), with the same relative weights. */
    val IN_WORD_WEIGHTS = OP_WEIGHTS.filter { it.first != Op.EXTRA_SPACE && it.first != Op.MISSING_SPACE }

    fun pickOp(rnd: Random, weights: List<Pair<Op, Int>> = OP_WEIGHTS): Op {
        var x = rnd.nextInt(weights.sumOf { it.second })
        for ((op, weight) in weights) { if (x < weight) return op; x -= weight }
        return Op.NEIGHBOUR
    }

    /** One typing error of the given kind, or null when it cannot be applied to [word]. */
    fun typo(word: String, op: Op, g: KeyGeometry, letters: List<Char>, rnd: Random): String? {
        val i = rnd.nextInt(word.length)
        val sb = StringBuilder(word)
        when (op) {
            Op.NEIGHBOUR -> sb.setCharAt(i, neighbour(word[i], g, letters, rnd) ?: return null)
            Op.OMIT -> sb.deleteCharAt(i)
            Op.INSERT -> sb.insert(i + 1, neighbour(word[i], g, letters, rnd) ?: return null)
            Op.TRANSPOSE -> {
                if (i == word.lastIndex || word[i] == word[i + 1]) return null
                sb.setCharAt(i, word[i + 1]); sb.setCharAt(i + 1, word[i])
            }
            Op.DOUBLE -> sb.insert(i, word[i])
            else -> return null
        }
        return sb.toString()
    }

    /** A key near [ch], more likely the closer it is. */
    private fun neighbour(ch: Char, g: KeyGeometry, letters: List<Char>, rnd: Random): Char? {
        val near = letters.mapNotNull { other ->
            val d = g.distance(ch, other) ?: return@mapNotNull null
            if (other == ch || d > 1.7) null else other to exp(-d * d / 0.8)
        }
        if (near.isEmpty()) return null
        var x = rnd.nextDouble() * near.sumOf { it.second }
        for ((c, w) in near) { if (x < w) return c; x -= w }
        return near.last().first
    }
}
