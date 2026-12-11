package com.github.dm17ryk.smartaikeyboard.sim

import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/**
 * How one kind of typist misses keys. All distances are in key widths.
 *
 * The numbers are first guesses from touch-typing studies. [FittedTypist] is calibrated from the
 * dx/dy/hold records of Debug mode (#250); these profiles stay for comparison.
 */
internal data class TypistProfile(
    val name: String,
    /** Spread of the touch around the aimed point for a press that needs no travel. */
    val aim: Double,
    /** Extra spread per key width the finger travelled from its previous press. */
    val travel: Double,
    /** Overshoot along the direction of travel, per key width travelled (up to [MAX_TRAVEL]). */
    val overshoot: Double,
    /** Fingers land a little below the key centre; thumbs more so. */
    val low: Double,
    /** Chance that a press does not register at all. */
    val lost: Double,
    /** Chance that a press registers twice. */
    val double: Double,
    /** Two thumbs: each side of the keyboard keeps its own previous position. */
    val twoThumbs: Boolean = false,
) {
    companion object {
        const val MAX_TRAVEL = 4.0
        val CAREFUL = TypistProfile("careful", aim = 0.14, travel = 0.010, overshoot = 0.02, low = 0.05, lost = 0.002, double = 0.002)
        val NORMAL = TypistProfile("normal", aim = 0.17, travel = 0.015, overshoot = 0.03, low = 0.08, lost = 0.004, double = 0.003)
        val FAST = TypistProfile("fast", aim = 0.22, travel = 0.025, overshoot = 0.05, low = 0.10, lost = 0.010, double = 0.006)
        val THUMBS = TypistProfile("thumbs", aim = 0.20, travel = 0.020, overshoot = 0.04, low = 0.15, lost = 0.006, double = 0.004, twoThumbs = true)
        val ALL = listOf(CAREFUL, NORMAL, FAST, THUMBS)
    }
}

/**
 * The touch points of one press: [primary] is the touch aimed at the key (null when the press was
 * lost); [before] and [after] are extra touches that register before or after it (a neighbouring key
 * brushed, the same key registered twice). [points] is the order they register in.
 */
internal data class Touches(
    val primary: Pair<Double, Double>?,
    val before: List<Pair<Double, Double>> = emptyList(),
    val after: List<Pair<Double, Double>> = emptyList(),
) {
    val points: List<Pair<Double, Double>> get() = before + listOfNotNull(primary) + after
    val extras: List<Pair<Double, Double>> get() = before + after

    companion object {
        val LOST = Touches(null)
    }
}

/** A simulated person: turns the keys they aim at into touch points on a [SimKeyboard]. */
internal interface SimTypist {
    val name: String

    /** The touches of a press of the key of [ch]: lost, one, or with extra touches (registered twice, or an extra key). */
    fun pressKey(ch: Char): Touches

    /** The touches of a press of the space bar. */
    fun pressSpace(): Touches

    /**
     * The letters of [run] (letters next to each other on the layout) in the order the fingers press
     * them: [run] with some neighbouring letters swapped, no letter in two swaps.
     */
    fun order(run: String): String = run
}

/**
 * The guessed typist of #98: turns aimed presses into touch points for one [profile], reproducibly
 * from [rnd]. [FittedTypist] is the one fitted to real typing; this one stays for comparison.
 */
internal class Typist(private val keyboard: SimKeyboard, private val profile: TypistProfile, private val rnd: Random) : SimTypist {

    override val name: String get() = profile.name

    private val previous = arrayOfNulls<Pair<Double, Double>>(2)

    override fun pressKey(ch: Char): Touches {
        val (x, y) = keyboard.center(ch) ?: error("'$ch' is not on the layout")
        return press(x, y)
    }

    /**
     * Touch points for a press of the space bar, aimed somewhere around its middle. It is never
     * registered twice: the app turns two quick spaces into ". ", which is not a typing slip.
     */
    override fun pressSpace(): Touches {
        val (x, y) = keyboard.space
        return press(x + (rnd.nextDouble() * 2 - 1) * SPACE_AIM, y, canDouble = false)
    }

    private fun press(tx: Double, ty: Double, canDouble: Boolean = true): Touches {
        val side = if (profile.twoThumbs && tx >= keyboard.width / 2) 1 else 0
        val from = previous[side]
        previous[side] = tx to ty
        if (rnd.nextDouble() < profile.lost) return Touches.LOST
        val travel = from?.let { hypot(tx - it.first, ty - it.second) } ?: 0.0
        var biasX = 0.0
        var biasY = 0.0
        if (from != null && travel > 0) {
            val k = profile.overshoot * min(travel, TypistProfile.MAX_TRAVEL) / travel
            biasX = (tx - from.first) * k
            biasY = (ty - from.second) * k
        }
        val spread = profile.aim + profile.travel * min(travel, TypistProfile.MAX_TRAVEL)
        val point = (tx + biasX + gauss() * spread) to (ty + biasY + profile.low + gauss() * spread * VERTICAL_SPREAD)
        return if (rnd.nextDouble() < profile.double && canDouble) Touches(point, after = listOf(point)) else Touches(point)
    }

    /** Standard normal sample (Box-Muller). */
    private fun gauss(): Double {
        val u = 1.0 - rnd.nextDouble()
        val v = rnd.nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
    }

    private companion object {
        /** Space presses land anywhere within this many key widths of the bar's middle. */
        const val SPACE_AIM = 1.2
        /** Vertical spread relative to the horizontal one. */
        const val VERTICAL_SPREAD = 0.9
    }
}
