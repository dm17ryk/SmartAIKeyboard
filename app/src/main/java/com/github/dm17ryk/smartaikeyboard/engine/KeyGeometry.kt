package com.github.dm17ryk.smartaikeyboard.engine

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Approximate key centres of one letter layout, in key-width units.
 *
 * Mirrors how DynamicKeyboardView lays keys out: every letter row stretches across the full
 * width with equal-weight keys, except the last letter row, which sits between Shift and Delete.
 * The space bar is below the last letter row, roughly in the middle half.
 *
 * Pure Kotlin (no Android types) so the engine can be tested and evaluated on the JVM.
 */
class KeyGeometry(letterRows: List<List<String>>) {

    private data class Pos(val x: Double, val y: Double)

    private val positions: Map<Char, Pos>
    private val spaceLeft: Double
    private val spaceRight: Double
    private val spaceY: Double

    init {
        val rows = letterRows.map { row -> row.mapNotNull { it.singleOrNull()?.lowercaseChar() } }
            .filter { it.isNotEmpty() }
        require(rows.isNotEmpty()) { "layout has no single-letter keys" }
        val widest = rows.maxOf { it.size }.toDouble()
        val map = HashMap<Char, Pos>()
        rows.forEachIndexed { r, row ->
            val isLast = r == rows.lastIndex && rows.size > 1
            // Shift and Delete take about 1.5 key widths each on the last letter row.
            val left = if (isLast) EDGE_KEYS_WIDTH else 0.0
            val keyWidth = (widest - 2 * left) / row.size
            row.forEachIndexed { i, ch -> map[ch] = Pos(left + (i + 0.5) * keyWidth, r * ROW_HEIGHT) }
        }
        positions = map
        spaceLeft = widest * SPACE_START
        spaceRight = widest * SPACE_END
        spaceY = rows.size * ROW_HEIGHT + SPACE_ROW_EXTRA
    }

    fun contains(ch: Char): Boolean = positions.containsKey(ch)

    /** Distance between two key centres in key widths; null when either key is not on the layout. */
    fun distance(a: Char, b: Char): Double? {
        val pa = positions[a] ?: return null
        val pb = positions[b] ?: return null
        return hypot(pa.x - pb.x, pa.y - pb.y)
    }

    /** Centre of the key of [ch] (x, y) in key widths; null when the key is not on the layout. */
    fun center(ch: Char): Pair<Double, Double>? = positions[ch]?.let { it.x to it.y }

    /** Distance from a letter key centre to the nearest point of the space bar. */
    fun spaceDistance(ch: Char): Double? {
        val p = positions[ch] ?: return null
        val nearestX = min(max(p.x, spaceLeft), spaceRight)
        return hypot(p.x - nearestX, p.y - spaceY)
    }

    private companion object {
        const val ROW_HEIGHT = 1.35        // key height + gap, measured in key widths
        const val EDGE_KEYS_WIDTH = 1.5
        const val SPACE_START = 0.27       // space bar spans this fraction of the width
        const val SPACE_END = 0.73
        const val SPACE_ROW_EXTRA = 0.1
    }
}
