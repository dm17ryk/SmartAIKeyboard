package com.github.dm17ryk.smartaikeyboard.sim

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Names for the move of a finger from its previous key, shared by the fit and the simulator:
 * a direction of eight ("E", "SE", ... with y pointing down) and a length class, in key widths.
 */
internal object Moves {
    /** No previous key (the first press after a pause, a mode or a language switch). */
    const val START = "start"
    /** The same key again. */
    const val SAME = "same"

    private val SECTORS = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")
    private const val SAME_MAX = 0.01
    private const val NEAR_MAX = 1.5
    private const val MID_MAX = 3.5

    fun sector(dx: Double, dy: Double): String {
        val k = (atan2(dy, dx) / (Math.PI / 4)).roundToInt()
        return SECTORS[(k + SECTORS.size) % SECTORS.size]
    }

    /** "same", "near", "mid" or "far". */
    fun distance(d: Double): String = when {
        d < SAME_MAX -> SAME
        d < NEAR_MAX -> "near"
        d < MID_MAX -> "mid"
        else -> "far"
    }

    /** "start", "same", or direction and length, such as "SW/near". */
    fun name(move: Pair<Double, Double>?): String {
        if (move == null) return START
        val d = hypot(move.first, move.second)
        return if (d < SAME_MAX) SAME else "${sector(move.first, move.second)}/${distance(d)}"
    }
}
