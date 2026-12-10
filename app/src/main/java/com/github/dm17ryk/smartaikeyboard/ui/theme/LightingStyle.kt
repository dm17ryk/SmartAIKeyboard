package com.github.dm17ryk.smartaikeyboard.ui.theme

/** Where the pressed-key color comes from (#48). */
enum class PressFrom {
    /** One of [PressColors.SWATCHES]. */
    SWATCH,
    /** The theme's accent color (the Enter key). */
    ACCENT,
    /** The color of the app being typed in, from its icon; the accent when it has none. */
    APP;

    companion object {
        fun byName(name: String?): PressFrom = entries.firstOrNull { it.name == name } ?: SWATCH
    }
}

/**
 * How the keys are lit besides the RGB effects: the legend backlight and function-key legend
 * strength (#161), reflections between keys and the pressed-key color (#48). Part of
 * [KeyboardStyle]; [toMap] and [fromMap] store it next to the other style keys.
 */
data class LightingStyle(
    /** Legend backlight: 50 is the theme's own legends, up makes them whiter with a glow, down dims them. */
    val backlightPct: Int = Backlight.NEUTRAL,
    /** How strong the legends of Shift, Delete, Enter and the page keys are; lower blends them into the key. */
    val functionLegendPct: Int = 100,
    /** Colored and lit keys cast their color onto the keys next to them. */
    val reflections: Boolean = true,
    val reflectionPct: Int = 50,
    /** A pressed key lights up in [pressFrom]'s color and fades out after release. */
    val pressColor: Boolean = false,
    val pressFrom: PressFrom = PressFrom.SWATCH,
    /** Index into [PressColors.SWATCHES] when [pressFrom] is [PressFrom.SWATCH]. */
    val pressSwatch: Int = PressColors.DEFAULT_SWATCH,
    /** Shift stays in the pressed-key color while it is on. */
    val keepShiftLit: Boolean = true,
) {
    /** Whether the keyboard needs the color of the app being typed in. */
    val usesAppColor: Boolean get() = pressColor && pressFrom == PressFrom.APP

    /** Reflection strength 0..1; 0 when reflections are off. */
    val reflectionStrength: Float get() = if (reflections) reflectionPct / 100f else 0f

    fun toMap(): Map<String, String> = mapOf(
        BACKLIGHT to backlightPct.toString(),
        FUNCTION_LEGEND to functionLegendPct.toString(),
        REFLECTIONS to reflections.toString(),
        REFLECTION_PCT to reflectionPct.toString(),
        PRESS_COLOR to pressColor.toString(),
        PRESS_FROM to pressFrom.name,
        PRESS_SWATCH to pressSwatch.toString(),
        KEEP_SHIFT_LIT to keepShiftLit.toString(),
    )

    companion object {
        const val BACKLIGHT = "backlight_pct"
        const val FUNCTION_LEGEND = "fn_legend_pct"
        const val REFLECTIONS = "reflections"
        const val REFLECTION_PCT = "reflection_pct"
        const val PRESS_COLOR = "press_color"
        const val PRESS_FROM = "press_from"
        const val PRESS_SWATCH = "press_swatch"
        const val KEEP_SHIFT_LIT = "keep_shift_lit"

        val PCT_RANGE = 0..100

        /** Missing or broken values fall back to the defaults (settings saved before #48 and #161 look as they did). */
        fun fromMap(m: Map<String, String?>): LightingStyle {
            val d = LightingStyle()
            fun int(key: String, range: IntRange, default: Int) = m[key]?.toIntOrNull()?.coerceIn(range) ?: default
            fun bool(key: String, default: Boolean) = m[key]?.toBooleanStrictOrNull() ?: default
            return LightingStyle(
                backlightPct = int(BACKLIGHT, PCT_RANGE, d.backlightPct),
                functionLegendPct = int(FUNCTION_LEGEND, PCT_RANGE, d.functionLegendPct),
                reflections = bool(REFLECTIONS, d.reflections),
                reflectionPct = int(REFLECTION_PCT, PCT_RANGE, d.reflectionPct),
                pressColor = bool(PRESS_COLOR, d.pressColor),
                pressFrom = PressFrom.byName(m[PRESS_FROM]),
                pressSwatch = int(PRESS_SWATCH, PressColors.SWATCHES.indices, d.pressSwatch),
                keepShiftLit = bool(KEEP_SHIFT_LIT, d.keepShiftLit),
            )
        }
    }
}
