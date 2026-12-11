package com.github.dm17ryk.smartaikeyboard.ui

import kotlin.math.abs

/**
 * The values a panel slider ([PanelSlider]) stops at, in order (#236): position 0 is the first value,
 * [lastPosition] the last. A position off the ends is taken as the nearest end; a value not offered as
 * the nearest value offered, so an old or odd value still puts the thumb somewhere sensible.
 */
class SliderSteps(val values: List<Int>) {

    init {
        require(values.isNotEmpty()) { "a slider needs at least one value" }
    }

    /** The slider's last position (a SeekBar's max). */
    val lastPosition: Int get() = values.size - 1

    /** The value at [position]; positions off the ends give the first or the last value. */
    fun valueAt(position: Int): Int = values[position.coerceIn(0, lastPosition)]

    /** The position of [value], or of the value offered nearest to it (the first of two as near). */
    fun positionOf(value: Int): Int = values.indices.minBy { abs(values[it] - value) }

    companion object {
        /** Every whole number of [range], one a step. */
        fun of(range: IntRange): SliderSteps = SliderSteps(range.toList())
    }
}
