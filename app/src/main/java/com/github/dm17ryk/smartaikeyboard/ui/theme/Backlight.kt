package com.github.dm17ryk.smartaikeyboard.ui.theme

/**
 * The legend backlight (#161), like a backlit keyboard: at [NEUTRAL] the legends are the theme's own;
 * up they get whiter and glow softly; down they dim into the key until they look switched off.
 * Pure color math on ARGB ints.
 */
object Backlight {
    const val NEUTRAL = 50
    private const val WHITE = 0xFFFFFFFF.toInt()
    /** At 0% the legend is this far along the way to the key's own color: a faint trace stays. */
    private const val OFF_BLEND = 0.85f
    /** At 100% the legend is this far along the way to white (then kept readable). */
    private const val WHITE_BLEND = 0.8f
    /** Function-key legends at 0% strength keep this share of their contrast. */
    private const val MIN_STRENGTH = 0.15f
    /** Strongest glow around a legend, as alpha 0..1, and its radius in dp. */
    private const val GLOW_ALPHA = 0.75f
    private const val GLOW_MIN_DP = 1.5f
    private const val GLOW_MAX_DP = 5f

    /** The legend on a key whose top is [top] with the backlight at [pct]. Above [NEUTRAL] it stays readable. */
    fun legend(top: Int, legend: Int, pct: Int): Int {
        val p = pct.coerceIn(0, 100)
        return when {
            p < NEUTRAL -> ThemeColors.mix(legend, top, OFF_BLEND * (NEUTRAL - p) / NEUTRAL)
            p == NEUTRAL -> legend
            else -> ThemeColors.legendOn(top, ThemeColors.mix(legend, WHITE, WHITE_BLEND * up(p)))
        }
    }

    /**
     * A function key's legend: the backlit [legend] blended into the key by [strengthPct]
     * (100 keeps it whole). The strength is applied last, so a bright backlight cannot undo it.
     */
    fun functionLegend(top: Int, legend: Int, strengthPct: Int, backlightPct: Int): Int =
        weaken(top, legend(top, legend, backlightPct), strengthPct)

    /** [legend] blended into [face] by a function key's [strengthPct]; 100 (letters) keeps it whole. */
    fun weaken(face: Int, legend: Int, strengthPct: Int): Int {
        if (strengthPct >= 100) return legend
        val s = strengthPct.coerceAtLeast(0) / 100f
        return ThemeColors.mix(face, legend, MIN_STRENGTH + (1 - MIN_STRENGTH) * s)
    }

    /**
     * The soft glow around a [legend] on [top] at [pct]: ARGB with its strength as alpha, or 0 for none.
     * Only above [NEUTRAL], and only on dark keys: on light plastic a glow cannot be seen, only smudges.
     */
    fun glow(top: Int, legend: Int, pct: Int): Int {
        val p = pct.coerceIn(0, 100)
        if (p <= NEUTRAL || ThemeColors.isLight(top)) return 0
        val a = (GLOW_ALPHA * up(p) * 255).toInt()
        return if (a == 0) 0 else (legend and 0x00FFFFFF) or (a shl 24)
    }

    /** Radius of [glow] in dp at [pct]: 0 at or below [NEUTRAL], where there is no glow. */
    fun glowRadiusDp(pct: Int): Float {
        val p = pct.coerceIn(0, 100)
        return if (p <= NEUTRAL) 0f else GLOW_MIN_DP + (GLOW_MAX_DP - GLOW_MIN_DP) * up(p)
    }

    /** How far above [NEUTRAL] the backlight is, 0..1. */
    private fun up(p: Int) = ((p - NEUTRAL) / (100f - NEUTRAL)).coerceIn(0f, 1f)
}

/** The letter legend for [palette] with this style's backlight. */
fun KeyboardStyle.letterLegend(palette: KeyPalette): Int = Backlight.legend(palette.top, palette.legend, lighting.backlightPct)

/** A corner symbol ([hint]) on [palette], dimmed or brightened with the letters. */
fun KeyboardStyle.hintLegend(palette: KeyPalette, hint: Int): Int = Backlight.legend(palette.top, hint, lighting.backlightPct)

/** The legend of a function key (Shift, Delete, Enter, page keys) drawn with [palette]. */
fun KeyboardStyle.functionLegend(palette: KeyPalette): Int =
    Backlight.functionLegend(palette.top, palette.legend, lighting.functionLegendPct, lighting.backlightPct)
