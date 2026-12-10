package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.max
import kotlin.math.min

/** The main color of an app icon (#47, #48): a small hue histogram of its colorful pixels. Pure Kotlin. */
object IconColor {
    private const val BINS = 24
    /** Pixels less colorful, darker or lighter than this are background, outline or shine. */
    private const val MIN_CHROMA = 0.2f
    private const val MIN_LIGHT = 0.12f
    private const val MAX_LIGHT = 0.92f
    /** A hue (with its two neighbours) must cover at least this share of the icon's opaque pixels to win. */
    private const val MIN_SHARE = 0.04f

    /**
     * The dominant color of an icon's ARGB [pixels], opaque, or null when it has hardly any color
     * (a black-and-white icon). The most colorful pixels count most.
     */
    fun dominant(pixels: IntArray): Int? {
        val weight = FloatArray(BINS)
        val red = FloatArray(BINS); val green = FloatArray(BINS); val blue = FloatArray(BINS)
        var opaque = 0
        val count = IntArray(BINS)
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            opaque++
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
            val chroma = (hi - lo) / 255f
            val light = (hi + lo) / 510f
            if (chroma < MIN_CHROMA || light < MIN_LIGHT || light > MAX_LIGHT) continue
            val bin = (PressColors.hsl(p).first / 360f * BINS).toInt().coerceIn(0, BINS - 1)
            weight[bin] += chroma
            red[bin] += r * chroma; green[bin] += g * chroma; blue[bin] += b * chroma
            count[bin]++
        }
        if (opaque == 0) return null
        // The best hue with its two neighbours, so a gradient across a bin edge is not split in two. Only hues
        // covering enough of the icon compete: a small vivid detail must not hide a larger, softer color.
        val minCount = opaque * MIN_SHARE
        var best = -1
        var bestWeight = 0f
        for (i in 0 until BINS) {
            val n = count[i] + count[(i + 1) % BINS] + count[(i + BINS - 1) % BINS]
            if (n < minCount) continue
            val w = weight[i] + weight[(i + 1) % BINS] + weight[(i + BINS - 1) % BINS]
            if (w > bestWeight) { bestWeight = w; best = i }
        }
        if (best < 0) return null
        var w = 0f; var r = 0f; var g = 0f; var b = 0f
        for (d in -1..1) {
            val i = (best + d + BINS) % BINS
            w += weight[i]; r += red[i]; g += green[i]; b += blue[i]
        }
        if (w <= 0f) return null
        return (0xFF shl 24) or ((r / w).toInt().coerceIn(0, 255) shl 16) or ((g / w).toInt().coerceIn(0, 255) shl 8) or (b / w).toInt().coerceIn(0, 255)
    }
}
