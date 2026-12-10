package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.max
import kotlin.math.min

/** The pressed-key color (#48): which color, how strongly a key glows in it, and when Shift keeps it. */
object PressColors {
    /** How long a released key takes to fade out. */
    const val FADE_MS = 450L
    private const val HUES = 20

    /**
     * Our own palette: a hue wheel in [HUES] steps from red, then white, two pinks and cream.
     * Bright enough to read as light on any key.
     */
    val SWATCHES: List<Int> = List(HUES) { ThemeColors.hsl(it * 360f / HUES, 0.9f, 0.58f) } + listOf(
        0xFFFFFFFF.toInt(), // white
        0xFFFF9CCB.toInt(), // soft pink
        0xFFFF4F9A.toInt(), // hot pink
        0xFFFFEFC4.toInt(), // cream
    )

    /** What TalkBack reads for each of [SWATCHES], in the same order. */
    val SWATCH_NAMES: List<String> = listOf(
        "Red", "Red orange", "Orange", "Amber", "Yellow", "Chartreuse", "Lime", "Green", "Emerald", "Spring green",
        "Cyan", "Sky blue", "Azure", "Blue", "Indigo", "Violet", "Purple", "Magenta", "Fuchsia", "Rose",
        "White", "Soft pink", "Hot pink", "Cream",
    )

    /** A sky blue. */
    const val DEFAULT_SWATCH = 11

    /**
     * The pressed-key color, opaque: a swatch as it is, or the [accent] / [app] color made bright enough to
     * read as light (a dark accent would only darken the key). [app] is null when the app has no color.
     */
    fun choose(from: PressFrom, swatch: Int, accent: Int, app: Int?): Int = when (from) {
        PressFrom.SWATCH -> SWATCHES[swatch.coerceIn(SWATCHES.indices)]
        PressFrom.ACCENT -> vivid(accent)
        PressFrom.APP -> vivid(app ?: accent)
    }

    /** [color] as a light: greys become a soft white, colors get enough saturation and a middle lightness. */
    fun vivid(color: Int): Int {
        val (h, s, l) = hsl(color)
        return if (s < GREY) ThemeColors.hsl(h, s, max(l, 0.82f)) else ThemeColors.hsl(h, max(s, 0.6f), l.coerceIn(0.5f, 0.68f))
    }

    /**
     * How strongly a key glows in the pressed-key color at [now], 0..1: fully while [lit] (held down,
     * or Shift kept lit), then fading out over [FADE_MS] from [releasedAt] (0 = never pressed).
     */
    fun level(lit: Boolean, releasedAt: Long, now: Long): Float {
        if (lit) return 1f
        if (releasedAt <= 0L) return 0f
        val left = 1f - (now - releasedAt).toFloat() / FADE_MS
        return if (left <= 0f) 0f else left * left
    }

    /** Whether a key is fading out at [now] (so the lights must keep drawing). */
    fun fading(lit: Boolean, releasedAt: Long, now: Long) = !lit && releasedAt > 0L && now - releasedAt in 0 until FADE_MS

    /** Whether Shift stays lit: it is on ([shiftOn]) and the user asked to keep it lit. */
    fun keepsShiftLit(keepShiftLit: Boolean, shiftOn: Boolean) = keepShiftLit && shiftOn

    /** Below this saturation a color counts as grey. */
    private const val GREY = 0.18f

    /** Hue 0..360, saturation and lightness 0..1 of an ARGB color. */
    fun hsl(color: Int): Triple<Float, Float, Float> {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
        val l = (hi + lo) / 2f
        val d = hi - lo
        if (d < 1e-4f) return Triple(0f, 0f, l)
        val s = d / (1f - kotlin.math.abs(2f * l - 1f))
        val h = when (hi) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        return Triple((h + 360f) % 360f, s.coerceIn(0f, 1f), l)
    }
}
