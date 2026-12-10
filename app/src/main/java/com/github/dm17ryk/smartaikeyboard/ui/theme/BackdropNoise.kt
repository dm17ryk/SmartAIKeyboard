package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Deterministic noise for the built-in backgrounds (#163): the same input always gives the same
 * value, on the phone and on the JVM, so a background looks the same every time and can be tested.
 * Pure Kotlin, no Android types, no random state.
 */
internal object Noise {
    fun hash(x: Int, y: Int, seed: Int): Int {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }

    /** A value in 0..1 for a lattice point. */
    fun rand(x: Int, y: Int, seed: Int): Float = (hash(x, y, seed) and 0xFFFFFF) / 16777216f

    private fun fade(t: Float) = t * t * (3f - 2f * t)

    /** Smooth value noise in 0..1, one feature per unit. */
    fun value(x: Float, y: Float, seed: Int): Float {
        val fx = floor(x); val fy = floor(y)
        val ix = fx.toInt(); val iy = fy.toInt()
        val tx = fade(x - fx); val ty = fade(y - fy)
        val a = rand(ix, iy, seed); val b = rand(ix + 1, iy, seed)
        val c = rand(ix, iy + 1, seed); val d = rand(ix + 1, iy + 1, seed)
        val top = a + (b - a) * tx
        val bottom = c + (d - c) * tx
        return top + (bottom - top) * ty
    }

    /** Fractal noise in about 0..1: [octaves] layers, each twice as fine and half as strong. */
    fun fbm(x: Float, y: Float, octaves: Int, seed: Int): Float {
        var sum = 0f; var amp = 0.5f; var f = 1f; var norm = 0f
        for (o in 0 until octaves) {
            sum += value(x * f, y * f, seed + o * 101) * amp
            norm += amp
            amp *= 0.5f; f *= 2.03f
        }
        return sum / norm
    }

    /**
     * Cellular noise: one random point per unit cell. Returns the distance to the nearest point
     * (F1) and stores the second nearest (F2) in [out] index 0.
     */
    fun worley(x: Float, y: Float, seed: Int, out: FloatArray): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        var f1 = 9f; var f2 = 9f
        for (j in -1..1) for (i in -1..1) {
            val cx = ix + i; val cy = iy + j
            val px = cx + rand(cx, cy, seed); val py = cy + rand(cx, cy, seed + 7)
            val dx = px - x; val dy = py - y
            val d = sqrt(dx * dx + dy * dy)
            if (d < f1) { f2 = f1; f1 = d } else if (d < f2) f2 = d
        }
        out[0] = f2
        return f1
    }
}

/** Small color helpers for the painters, on ARGB ints (always opaque). */
internal object Col {
    fun r(c: Int) = ((c shr 16) and 0xFF) / 255f
    fun g(c: Int) = ((c shr 8) and 0xFF) / 255f
    fun b(c: Int) = (c and 0xFF) / 255f

    fun rgb(r: Float, g: Float, b: Float): Int {
        fun ch(v: Float) = (v.coerceIn(0f, 1f) * 255f).roundToInt()
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return rgb(r(a) + (r(b) - r(a)) * k, g(a) + (g(b) - g(a)) * k, b(a) + (b(b) - b(a)) * k)
    }

    /** Brightness times [k] (0 black, 1 unchanged, above 1 brighter). */
    fun scale(c: Int, k: Float) = rgb(r(c) * k, g(c) * k, b(c) * k)

    /** Adds [light] at strength [t], as light adds up (clipped at white). */
    fun add(c: Int, light: Int, t: Float) = rgb(r(c) + r(light) * t, g(c) + g(light) * t, b(c) + b(light) * t)

    /** A color along [stops] spread evenly over 0..1. */
    fun ramp(stops: IntArray, t: Float): Int {
        val p = t.coerceIn(0f, 1f) * (stops.size - 1)
        val i = p.toInt().coerceAtMost(stops.size - 2)
        return mix(stops[i], stops[i + 1], p - i)
    }

    fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun gauss(d: Float, width: Float) = exp(-(d / width) * (d / width))

    fun fract(v: Float) = v - floor(v)
}
