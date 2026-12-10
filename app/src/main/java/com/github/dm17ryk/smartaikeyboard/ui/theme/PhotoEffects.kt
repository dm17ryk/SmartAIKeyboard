package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.roundToInt

/**
 * What the dim and blur sliders do to the user's photo behind the keys (#163), on ARGB pixels row by
 * row. Pure Kotlin, so it is tested on the JVM.
 */
object PhotoEffects {
    /** A soft blur of [radius] pixels: three box blurs in a row look like a Gaussian one. In place. */
    fun blur(pixels: IntArray, w: Int, h: Int, radius: Int) {
        if (radius < 1 || w < 2 || h < 2) return
        val tmp = IntArray(pixels.size)
        repeat(3) {
            boxPass(pixels, tmp, w, h, radius, horizontal = true)
            boxPass(tmp, pixels, w, h, radius, horizontal = false)
        }
    }

    /** One running-sum box blur along rows or columns; edges repeat the border pixel. */
    private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val span = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val k = i.coerceIn(0, len - 1)
                return if (horizontal) src[line * w + k] else src[k * w + line]
            }
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) { val c = at(i); sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF }
            for (i in 0 until len) {
                val out = (0xFF shl 24) or ((sr / span) shl 16) or ((sg / span) shl 8) or (sb / span)
                if (horizontal) dst[line * w + i] = out else dst[i * w + line] = out
                val add = at(i + r + 1); val drop = at(i - r)
                sr += ((add shr 16) and 0xFF) - ((drop shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((drop shr 8) and 0xFF)
                sb += (add and 0xFF) - (drop and 0xFF)
            }
        }
    }

    /** Darkens every pixel toward black by [pct] percent. In place. */
    fun dim(pixels: IntArray, pct: Int) {
        val keep = (100 - pct.coerceIn(0, 100))
        if (keep == 100) return
        for (i in pixels.indices) {
            val c = pixels[i]
            pixels[i] = (0xFF shl 24) or
                ((((c shr 16) and 0xFF) * keep / 100) shl 16) or
                ((((c shr 8) and 0xFF) * keep / 100) shl 8) or
                ((c and 0xFF) * keep / 100)
        }
    }

    /**
     * The part of a [photoW] x [photoH] photo shown behind a keyboard of [outW] x [outH]: at 100%
     * [zoomPct] the largest piece of the keyboard's shape, more zoom shows less of it. [xPct] and
     * [yPct] put a point of the photo at the centre, as far as the photo reaches.
     * Returns left, top, width and height in photo pixels.
     */
    fun crop(photoW: Int, photoH: Int, outW: Int, outH: Int, zoomPct: Int, xPct: Int, yPct: Int): IntArray {
        val aspect = outW.toFloat() / outH.coerceAtLeast(1)
        val zoom = zoomPct.coerceAtLeast(100) / 100f
        var w = minOf(photoW.toFloat(), photoH * aspect) / zoom
        var h = w / aspect
        w = w.coerceIn(1f, photoW.toFloat()); h = h.coerceIn(1f, photoH.toFloat())
        val cx = photoW * xPct.coerceIn(0, 100) / 100f
        val cy = photoH * yPct.coerceIn(0, 100) / 100f
        val left = (cx - w / 2).coerceIn(0f, photoW - w)
        val top = (cy - h / 2).coerceIn(0f, photoH - h)
        return intArrayOf(left.toInt(), top.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
    }

    /**
     * The power-of-two step that brings a [w] x [h] picture down to about [maxSide] without going
     * under it; 1 for a picture already small enough or of unknown size.
     */
    fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        while (maxSide > 0 && maxOf(w, h) / (s * 2) >= maxSide) s *= 2
        return s
    }

    /**
     * The size of a [w] x [h] picture shrunk, in its own proportions, so its longest side is at most
     * [maxSide]: the same size when it already fits. Each side is at least 1 pixel.
     */
    fun fitWithin(w: Int, h: Int, maxSide: Int): IntArray {
        val longest = maxOf(w, h)
        if (maxSide <= 0 || longest <= maxSide) return intArrayOf(w, h)
        val scale = maxSide.toFloat() / longest
        return intArrayOf((w * scale).roundToInt().coerceIn(1, maxSide), (h * scale).roundToInt().coerceIn(1, maxSide))
    }

    /**
     * How a picture stored with an EXIF orientation is made upright: turned clockwise by [degrees],
     * then mirrored left to right if [mirror]. Below Android 9 the decoder leaves this to us.
     */
    data class Upright(val degrees: Int, val mirror: Boolean) {
        /** The upright picture is as tall as the stored one is wide. */
        val swapsSides: Boolean get() = degrees % 180 != 0

        companion object {
            val NONE = Upright(0, false)

            /** For EXIF orientation values 1 to 8; anything else is taken as already upright. */
            fun of(exif: Int): Upright = when (exif) {
                2 -> Upright(0, true) // flipped left to right
                3 -> Upright(180, false)
                4 -> Upright(180, true) // flipped top to bottom
                5 -> Upright(90, true) // transposed
                6 -> Upright(90, false)
                7 -> Upright(270, true) // transversed
                8 -> Upright(270, false)
                else -> NONE
            }
        }
    }

    /**
     * [pixels] of a [w] x [h] picture made [upright], the way [BackdropPhoto] does it with a Matrix
     * (turn, then mirror). Returns the new pixels and size; for tests.
     */
    internal fun apply(pixels: IntArray, w: Int, h: Int, upright: Upright): Triple<IntArray, Int, Int> {
        val nw = if (upright.swapsSides) h else w
        val nh = if (upright.swapsSides) w else h
        val out = IntArray(pixels.size)
        for (y in 0 until h) for (x in 0 until w) {
            var (tx, ty) = when (upright.degrees) {
                90 -> (h - 1 - y) to x
                180 -> (w - 1 - x) to (h - 1 - y)
                270 -> y to (w - 1 - x)
                else -> x to y
            }
            if (upright.mirror) tx = nw - 1 - tx
            out[ty * nw + tx] = pixels[y * w + x]
        }
        return Triple(out, nw, nh)
    }

    /** The average color, opaque. */
    fun mean(pixels: IntArray): Int = BackdropKeys.Range.of(pixels).mean

    /** The blur radius in pixels for the slider's [pct] on a picture [h] pixels tall. */
    fun blurRadius(pct: Int, h: Int): Int = (pct.coerceIn(0, 100) * h * MAX_BLUR_SHARE / 100f).toInt()

    /** At full blur the radius is this share of the keyboard's height. */
    private const val MAX_BLUR_SHARE = 0.06f
}
