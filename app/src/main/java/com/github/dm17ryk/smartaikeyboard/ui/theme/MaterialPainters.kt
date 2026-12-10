package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Draws one background (#163) point by point: [at] gives the color at ([x], [y]), where y runs
 * from 0 (top) to 1 (bottom) of the keyboard and x from 0 to [w], the keyboard's width over its
 * height. Sizes are in keyboard heights, so a thumbnail looks like the full background.
 */
fun interface BackdropPainter {
    fun at(x: Float, y: Float, w: Float): Int
}

/** Materials: wood, carbon fibre, metal, leather, felt, stone and paper, all drawn by us in code. */
internal object Materials {
    /** Scratch for [Noise.worley]'s second distance, one per thread (thumbnails may render in parallel). */
    private val cells = object : ThreadLocal<FloatArray>() { override fun initialValue() = FloatArray(1) }

    /**
     * Boards of wood lying along the keyboard: growth rings warped by noise, fine fibres and pores
     * along the grain, a seam between boards, and each board a little different.
     */
    fun wood(light: Int, mid: Int, dark: Int, seed: Int) = BackdropPainter { x, y, _ ->
        val boardH = 1f / 3f
        val board = floor(y / boardH).toInt()
        val inBoard = y / boardH - board
        val s = seed + board * 31
        val warp = Noise.fbm(x * 1.1f + board * 5f, y * 2.6f, 4, s)
        val v = y * 8.5f + warp * 2.4f + 0.35f * sin(x * 0.7f + board * 2.1f) + board * 3.7f
        val ring = (0.5f + 0.5f * sin(v * 2f * PI.toFloat())).pow(2.4f)
        var c = Col.mix(light, mid, ring)
        // Late wood: a thin darker line at the edge of each ring.
        val late = Col.smooth(0.9f, 1f, ring) * 0.35f
        c = Col.mix(c, dark, late)
        // Fibres run along the board: barely change along x, fast across.
        val fibre = Noise.value(x * 1.6f, y * 190f, s + 1) * 0.6f + Noise.value(x * 6f, y * 520f, s + 2) * 0.4f
        c = Col.scale(c, 0.9f + 0.2f * fibre)
        // Open pores: short dark dashes.
        val pore = Noise.value(x * 45f, y * 340f, s + 3)
        if (pore > 0.8f) c = Col.mix(c, dark, (pore - 0.8f) * 2.2f)
        c = Col.scale(c, 0.94f + 0.12f * Noise.rand(board, 0, seed + 9))
        // The seam: a dark groove with a soft lit edge under it.
        val seam = inBoard.coerceAtMost(1f - inBoard)
        if (board > 0 || inBoard > 0.5f) c = Col.mix(c, dark, Col.gauss(seam, 0.008f) * 0.85f)
        c = Col.add(c, light, Col.gauss(inBoard - 0.03f, 0.02f) * 0.08f)
        c
    }

    /** A 2x2 twill weave of black carbon tows under a glossy clear coat. */
    val CARBON = BackdropPainter { x, y, w ->
        val s = 0.03f
        val gx = x / s; val gy = y / s
        val bx = floor(gx).toInt(); val by = floor(gy).toInt()
        val fx = gx - bx; val fy = gy - by
        val horizontal = Math.floorMod(bx + by, 4) < 2
        val across = if (horizontal) fy else fx
        val along = if (horizontal) fx else fy
        val round = (0.5f - 0.5f * cos(across * 2f * PI.toFloat())).pow(0.7f)
        val strands = 0.8f + 0.2f * Noise.value(along * 3f + bx * 7f, across * 16f, 11)
        val catchLight = if (horizontal) 1f else 0.55f
        var lum = (0.05f + 0.2f * round * catchLight) * strands
        // The clear coat reflects a soft diagonal band of light.
        lum += 0.07f * Col.gauss(x / w * 0.9f - y * 0.7f - 0.15f, 0.22f)
        Col.rgb(lum * 0.93f, lum * 0.98f, lum * 1.08f)
    }

    /** Fine streaks of brushed metal along the keyboard and the soft bands of light it reflects. */
    fun brushed(base: Int, shine: Float, streaks: Float, seed: Int) = BackdropPainter { x, y, _ ->
        val streak = Noise.value(x * 2.5f, y * 520f, seed) * 0.6f + Noise.value(x * 9f, y * 1400f, seed + 1) * 0.4f
        var k = 0.9f + 0.12f * (1f - y) + (streak - 0.5f) * streaks
        k *= 0.95f + 0.1f * Noise.fbm(x * 1.4f, y * 1.4f, 2, seed + 3)
        var c = Col.scale(base, k)
        c = Col.add(c, 0xFFFFFFFF.toInt(), shine * (Col.gauss(y - 0.28f, 0.16f) + 0.5f * Col.gauss(y - 0.8f, 0.09f)))
        c
    }

    /** Pebbled leather: rounded grains split by fine creases, with a soft color drift. */
    fun leather(light: Int, dark: Int, seed: Int) = BackdropPainter { x, y, _ ->
        val cell = cells.get()!!
        val f1 = Noise.worley(x * 34f, y * 34f, seed, cell)
        val edge = cell[0] - f1
        val crease = 1f - Col.smooth(0f, 0.16f, edge)
        val dome = (1f - f1 * 1.3f).coerceIn(0f, 1f)
        val drift = Noise.fbm(x * 2f, y * 2f, 3, seed + 1)
        var c = Col.mix(dark, light, 0.35f + 0.5f * drift)
        c = Col.scale(c, 0.86f + 0.16f * dome - 0.32f * crease)
        val pore = Noise.value(x * 260f, y * 260f, seed + 2)
        if (pore > 0.86f) c = Col.scale(c, 0.85f)
        c
    }

    /** Felt: a dense mat of short fibres, a few lighter ones on top. */
    fun felt(base: Int, seed: Int) = BackdropPainter { x, y, _ ->
        val mat = Noise.fbm(x * 70f, y * 70f, 3, seed)
        var c = Col.scale(base, 0.86f + 0.26f * mat)
        val f1 = Noise.value(x * 420f, y * 55f, seed + 1)
        val f2 = Noise.value(x * 55f, y * 420f, seed + 2)
        val fibre = Col.smooth(0.86f, 0.98f, maxOf(f1, f2))
        c = Col.mix(c, Col.scale(base, 1.45f), fibre * 0.5f)
        Col.scale(c, 0.93f + 0.07f * Noise.fbm(x * 1.5f, y * 1.5f, 2, seed + 3))
    }

    /** White marble: a cloudy body with grey veins that wander and branch. */
    val MARBLE = BackdropPainter { x, y, _ ->
        val cloud = Noise.fbm(x * 3f, y * 3f, 3, 41)
        var c = Col.mix(0xFFF3F2EF.toInt(), 0xFFE1E0DC.toInt(), cloud)
        val t = Noise.fbm(x * 2.2f, y * 2.2f, 5, 42)
        val vein = (1f - abs(sin((x * 1.5f + y * 2.4f + t * 5.5f) * PI.toFloat()))).pow(12f)
        val t2 = Noise.fbm(x * 5f, y * 5f, 4, 43)
        val thin = (1f - abs(sin((x * 3.6f - y * 1.3f + t2 * 4f) * PI.toFloat()))).pow(30f)
        c = Col.mix(c, 0xFF8F9297.toInt(), vein * 0.6f + thin * 0.3f)
        c
    }

    /** Smooth cast concrete: patchy shade, fine grit and small air holes. */
    val CONCRETE = BackdropPainter { x, y, _ ->
        val patch = Noise.fbm(x * 3.5f, y * 3.5f, 5, 51)
        var c = Col.scale(0xFFB9B6AF.toInt(), 0.84f + 0.28f * patch)
        val grit = Noise.value(x * 380f, y * 380f, 52)
        c = Col.scale(c, 0.95f + 0.1f * grit)
        val cell = cells.get()!!
        val f1 = Noise.worley(x * 26f, y * 26f, 53, cell)
        val size = 0.05f + 0.1f * Noise.rand(floor(x * 26f).toInt(), floor(y * 26f).toInt(), 54)
        if (f1 < size) c = Col.scale(c, 0.72f + 0.2f * f1 / size)
        c
    }

    /** Warm writing paper: soft fibres, a faint tooth and slightly darker edges. */
    val PAPER = BackdropPainter { x, y, w ->
        val fibres = Noise.value(x * 9f + y * 3f, y * 110f - x * 22f, 61) * 0.5f + Noise.value(x * 110f - y * 30f, y * 8f + x * 3f, 62) * 0.5f
        var c = Col.scale(0xFFF5F0E5.toInt(), 0.975f + 0.04f * fibres)
        c = Col.scale(c, 0.985f + 0.03f * Noise.value(x * 300f, y * 300f, 63))
        val edge = minOf(x, w - x, y * 1.5f, (1f - y) * 1.5f)
        Col.mix(0xFFE6DDCB.toInt(), c, Col.smooth(0f, 0.25f, edge))
    }
}
