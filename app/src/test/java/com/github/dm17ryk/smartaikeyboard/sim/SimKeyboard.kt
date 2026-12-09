package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.Touch
import kotlin.math.floor

/**
 * Key rectangles of one letter layout, in key widths, laid out like
 * [com.github.dm17ryk.smartaikeyboard.engine.KeyGeometry] and DynamicKeyboardView: every letter row
 * spans the full width, the last letter row sits between Shift and Delete, and the space bar takes
 * the middle of the row below. Row y is the row's centre; rows are [ROW_HEIGHT] apart.
 */
internal class SimKeyboard(letterRows: List<List<String>>) {

    sealed interface Hit {
        /**
         * A letter key, with where on it the finger landed: the offset from its centre in widths of
         * that key, as DynamicKeyboardView reports it.
         */
        data class Key(val ch: Char, val touch: Touch) : Hit
        data object Space : Hit
        /** Shift, Delete, the digit row or a key beside the space bar: no letter, no space. */
        data object Off : Hit
    }

    private val rows: List<List<Char>> = letterRows
        .map { row -> row.mapNotNull { it.singleOrNull()?.lowercaseChar() } }
        .filter { it.isNotEmpty() }

    val width: Double = rows.maxOf { it.size }.toDouble()

    private val centers: Map<Char, Pair<Double, Double>> = buildMap {
        rows.forEachIndexed { r, row ->
            val left = left(r)
            val keyWidth = keyWidth(r)
            row.forEachIndexed { i, ch -> put(ch, (left + (i + 0.5) * keyWidth) to r * ROW_HEIGHT) }
        }
    }

    /** Centre of the space bar. */
    val space: Pair<Double, Double> = width / 2 to rows.size * ROW_HEIGHT + SPACE_ROW_EXTRA

    fun center(ch: Char): Pair<Double, Double>? = centers[ch.lowercaseChar()]

    fun hit(x: Double, y: Double): Hit {
        val r = floor(y / ROW_HEIGHT + 0.5).toInt()
        return when {
            r < 0 -> Hit.Off
            // The space row is the bottom edge of the keyboard: a press that overshoots down still lands on it.
            r >= rows.size -> if (x >= width * SPACE_START && x <= width * SPACE_END) Hit.Space else Hit.Off
            else -> {
                val keyWidth = keyWidth(r)
                val i = floor((x - left(r)) / keyWidth).toInt()
                val ch = rows[r].getOrNull(i) ?: return Hit.Off
                val (cx, cy) = centers.getValue(ch)
                Hit.Key(ch, Touch(((x - cx) / keyWidth).toFloat(), ((y - cy) / keyWidth).toFloat()))
            }
        }
    }

    private fun isLast(r: Int) = r == rows.lastIndex && rows.size > 1
    private fun left(r: Int) = if (isLast(r)) EDGE_KEYS_WIDTH else 0.0
    private fun keyWidth(r: Int) = (width - 2 * left(r)) / rows[r].size

    companion object {
        // The same numbers as KeyGeometry.
        const val ROW_HEIGHT = 1.35
        const val EDGE_KEYS_WIDTH = 1.5
        const val SPACE_START = 0.27
        const val SPACE_END = 0.73
        const val SPACE_ROW_EXTRA = 0.1
    }
}
