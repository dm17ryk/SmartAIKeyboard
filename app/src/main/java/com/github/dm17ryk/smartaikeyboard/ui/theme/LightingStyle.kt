package com.github.dm17ryk.smartaikeyboard.ui.theme

/**
 * How the keys are lit besides the RGB effects: the legend backlight and the function-key legend
 * strength (#161). Part of [KeyboardStyle]; [toMap] and [fromMap] store it next to the other style keys.
 */
data class LightingStyle(
    /** Legend backlight: 50 is the theme's own legends, up makes them whiter with a glow, down dims them. */
    val backlightPct: Int = Backlight.NEUTRAL,
    /** How strong the legends of Shift, Delete, Enter and the page keys are; lower blends them into the key. */
    val functionLegendPct: Int = 100,
) {
    fun toMap(): Map<String, String> = mapOf(
        BACKLIGHT to backlightPct.toString(),
        FUNCTION_LEGEND to functionLegendPct.toString(),
    )

    companion object {
        const val BACKLIGHT = "backlight_pct"
        const val FUNCTION_LEGEND = "fn_legend_pct"

        val PCT_RANGE = 0..100

        /** Missing or broken values fall back to the defaults (settings saved before #161 look as they did). */
        fun fromMap(m: Map<String, String?>): LightingStyle {
            val d = LightingStyle()
            fun int(key: String, range: IntRange, default: Int) = m[key]?.toIntOrNull()?.coerceIn(range) ?: default
            return LightingStyle(
                backlightPct = int(BACKLIGHT, PCT_RANGE, d.backlightPct),
                functionLegendPct = int(FUNCTION_LEGEND, PCT_RANGE, d.functionLegendPct),
            )
        }
    }
}
