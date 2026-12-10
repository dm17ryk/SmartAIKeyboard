package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.roundToInt

/**
 * Key colors that match a background (#163): tinted glass keys that let the background show
 * through, with legends that stay readable on it. The keys are as clear as the background allows:
 * the glass gets just thick enough that the legend keeps [TARGET] contrast over the background's
 * brightest (light legends) or darkest (dark legends) color, taken channel by channel so no pixel
 * can be worse, also where the glass lies over the key's own side.
 */
object BackdropKeys {
    const val PREFIX = "backdrop_"
    const val PHOTO_ID = PREFIX + "photo"

    /** Above the 4.5:1 minimum: the full-size background has finer detail than the sample it is built from. */
    private const val TARGET = ThemeColors.MIN_CONTRAST + 0.5
    /** The size the built-in backgrounds are sampled at to find their colors. */
    private const val SAMPLE_W = 120
    private const val SAMPLE_H = 72
    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    private val cache = HashMap<Backdrop, KeyboardTheme>()

    /** Matching keys of a built-in background (computed once per background). */
    @Synchronized
    fun forBackdrop(b: Backdrop): KeyboardTheme = cache.getOrPut(b) {
        val pixels = b.render(SAMPLE_W, SAMPLE_H) + b.highlights
        build(PREFIX + b.name, b.title, Range.of(pixels), b.accent)
    }

    /**
     * Matching keys of the user's photo, from its average color [tint] and the dimming [dimPct]. Any
     * photo may have pure white and black in it: only the dimming is known to darken its brightest part.
     */
    fun forPhoto(tint: Int, dimPct: Int): KeyboardTheme {
        val dim = dimPct.coerceIn(0, 100) / 100f
        val brightest = ThemeColors.mix(WHITE, BLACK, dim)
        return build(PHOTO_ID, "Your photo", Range(BLACK, brightest, ThemeColors.mix(tint or BLACK, BLACK, dim)), PHOTO_ACCENT)
    }

    /** The matching theme for a stored theme [id], or null when it is not a background's. */
    fun byId(id: String?, photoTint: Int, photoDimPct: Int): KeyboardTheme? = when {
        id == null || !id.startsWith(PREFIX) -> null
        id == PHOTO_ID -> forPhoto(photoTint, photoDimPct)
        else -> Backdrop.entries.firstOrNull { PREFIX + it.name == id && it.builtIn }?.let(::forBackdrop)
    }

    /** Channel by channel the darkest and brightest colors of a background, and its average. */
    class Range(val darkest: Int, val brightest: Int, val mean: Int) {
        companion object {
            fun of(pixels: IntArray): Range {
                val lo = intArrayOf(255, 255, 255); val hi = IntArray(3); val sum = LongArray(3)
                for (p in pixels) for (i in 0..2) {
                    val v = (p shr (16 - 8 * i)) and 0xFF
                    if (v < lo[i]) lo[i] = v
                    if (v > hi[i]) hi[i] = v
                    sum[i] += v.toLong()
                }
                fun argb(c: IntArray) = (0xFF shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
                val mean = IntArray(3) { (sum[it] / pixels.size).toInt() }
                return Range(argb(lo), argb(hi), argb(mean))
            }
        }
    }

    /** [over] [bg] at [alpha]: what the eye sees through glass of color [over]. */
    fun over(over: Int, alpha: Float, bg: Int): Int = ThemeColors.mix(bg, over, alpha)

    private class Glass(val top: Int, val side: Int, val legend: Int, val alpha: Float, val worst: Int)

    /**
     * The clearest glass of [top] (with [side] under it) on which [legend] keeps [TARGET] over
     * [worst], or null if even solid glass is not enough.
     */
    private fun glass(top: Int, side: Int, legend: Int, worst: Int): Glass? {
        var a = 0.25f
        while (a <= 1.001f) {
            val face = over(top, a, worst)
            val layered = over(top, a, over(side, a, worst))
            if (ThemeColors.contrast(legend, face) >= TARGET && ThemeColors.contrast(legend, layered) >= TARGET) {
                return Glass(top, side, legend, a, worst)
            }
            a += 0.05f
        }
        return null
    }

    /** Light legends on smoky glass, or dark legends on frosted glass: whichever lets more background through. */
    private fun bestGlass(range: Range): Glass {
        val m = range.mean
        val lightLegend = ThemeColors.mix(WHITE, m, 0.06f)
        val smoky = solidEnough(m, BLACK, lightLegend)
        val dark = glass(smoky, ThemeColors.darken(smoky, 0.3f), lightLegend, range.brightest)
        val darkLegend = ThemeColors.mix(BLACK, m, 0.12f)
        val frosted = solidEnough(m, WHITE, darkLegend)
        val light = glass(frosted, ThemeColors.mix(frosted, m, 0.25f), darkLegend, range.darkest)
        return listOfNotNull(dark, light).minByOrNull { it.alpha }
            ?: Glass(smoky, ThemeColors.darken(smoky, 0.3f), lightLegend, 1f, range.brightest)
    }

    /** [base] pushed toward [toward] until [legend] reads on it with room to spare when solid. */
    private fun solidEnough(base: Int, toward: Int, legend: Int): Int {
        var t = 0.5f
        while (t < 1f) {
            val c = ThemeColors.mix(base, toward, t)
            if (ThemeColors.contrast(legend, c) >= TARGET + 2) return c
            t += 0.05f
        }
        return toward
    }

    private fun withAlpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((a * 255).roundToInt().coerceIn(0, 255) shl 24)

    fun build(id: String, name: String, range: Range, accent: Int): KeyboardTheme {
        val g = bestGlass(range)
        val lightLegends = ThemeColors.luminance(g.legend) > 0.5
        // Glass: the keycap adds no shading or gloss, so what is checked here is what is drawn.
        val letter = KeyPalette(withAlpha(g.top, g.alpha), withAlpha(g.side, g.alpha), g.legend, glass = true)
        // Function keys: the same glass a little thicker and deeper, so they stand apart from letters.
        val fnTop = if (lightLegends) ThemeColors.darken(g.top, 0.25f) else ThemeColors.mix(g.top, range.mean, 0.2f)
        val fnAlpha = (g.alpha + 0.15f).coerceAtMost(1f)
        val fnLegend = if (ThemeColors.contrast(g.legend, over(fnTop, fnAlpha, g.worst)) >= TARGET) g.legend
            else ThemeColors.legendOn(fnTop, g.legend)
        val function = KeyPalette(withAlpha(fnTop, fnAlpha), withAlpha(ThemeColors.darken(fnTop, 0.3f), fnAlpha), fnLegend, glass = true)
        val enter = ThemeColors.key(accent or BLACK)
        val popup = over(g.top, maxOf(g.alpha, 0.92f), range.mean)
        return KeyboardTheme(
            id = id, name = name, dark = lightLegends,
            deck = range.mean or BLACK,
            letter = letter, function = function, accent = enter,
            hint = hint(g, range),
            stripText = ThemeColors.legendOn(range.mean or BLACK),
            popup = popup, popupText = ThemeColors.legendOn(popup),
            collection = "Backgrounds",
        )
    }

    /** The corner symbol: as soft as it can be while it still reads over the worst background, layered or not. */
    private fun hint(g: Glass, range: Range): Int {
        val face = over(g.top, g.alpha, g.worst)
        val layered = over(g.top, g.alpha, over(g.side, g.alpha, g.worst))
        var t = 0.45f
        while (t > 0f) {
            val c = ThemeColors.mix(g.legend, range.mean or BLACK, t)
            if (ThemeColors.contrast(c, face) >= TARGET && ThemeColors.contrast(c, layered) >= TARGET) return c
            t -= 0.05f
        }
        return g.legend
    }

    private const val PHOTO_ACCENT = 0xFF2563EB.toInt()
}
