package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Moods: gradients, skies, water, light and soft color, all drawn by us in code (#163). */
internal object Moods {
    private val cells = object : ThreadLocal<FloatArray>() { override fun initialValue() = FloatArray(1) }

    /**
     * A smooth diagonal gradient along [stops]: [down] is how much the top-to-bottom direction counts
     * against left-to-right (0..1); [rising] runs it from the bottom up. A fine grain keeps it from banding.
     */
    fun gradient(stops: IntArray, down: Float, rising: Boolean, seed: Int) = BackdropPainter { x, y, w ->
        val v = if (rising) 1f - y else y
        val t = x / w * (1f - down) + v * down
        val wave = 0.04f * (Noise.fbm(x * 1.5f, y * 1.5f, 2, seed + 1) - 0.5f)
        val c = Col.ramp(stops, t + wave)
        Col.scale(c, 0.985f + 0.03f * Noise.rand((x * 900).toInt(), (y * 900).toInt(), seed))
    }

    /** Embers: a deep glow rising from below the middle of the keyboard. */
    val EMBER = BackdropPainter { x, y, w ->
        val dx = (x - w * 0.5f) / w
        val d = sqrt(dx * dx * 2.2f + (y - 1.35f) * (y - 1.35f))
        val c = Col.ramp(intArrayOf(0xFFE0601C.toInt(), 0xFF9C2A0C.toInt(), 0xFF4A1208.toInt(), 0xFF160604.toInt()), (d - 0.35f) / 1.1f)
        Col.scale(c, 0.98f + 0.04f * Noise.fbm(x * 6f, y * 6f, 2, 71))
    }

    /** Stars: a star in a cell of [size] with [chance]; its place and brightness vary. Returns 0..1. */
    private fun stars(x: Float, y: Float, size: Float, chance: Float, seed: Int): Float {
        val cx = floor(x / size).toInt(); val cy = floor(y / size).toInt()
        if (Noise.rand(cx, cy, seed) > chance) return 0f
        val px = (cx + 0.15f + 0.7f * Noise.rand(cx, cy, seed + 1)) * size
        val py = (cy + 0.15f + 0.7f * Noise.rand(cx, cy, seed + 2)) * size
        val bright = Noise.rand(cx, cy, seed + 3).pow(3f)
        val d = sqrt((x - px) * (x - px) + (y - py) * (y - py))
        return Col.gauss(d, 0.0022f + 0.003f * bright) * (0.35f + 0.65f * bright)
    }

    /** Night sky: deep blue fading up to black, a faint milky band and many stars. */
    val STARRY_NIGHT = BackdropPainter { x, y, w ->
        var c = Col.ramp(intArrayOf(0xFF04061A.toInt(), 0xFF0B1638.toInt(), 0xFF1C2A58.toInt()), y)
        val band = y - (0.85f - 0.5f * x / w)
        val milky = Col.gauss(band, 0.2f) * (0.4f + 0.6f * Noise.fbm(x * 3f, y * 3f, 4, 81))
        c = Col.add(c, 0xFF5D6CA3.toInt(), milky * 0.35f)
        val s = stars(x, y, 0.035f, 0.45f, 82) + stars(x, y, 0.09f, 0.35f, 83) * 1.2f
        Col.add(c, 0xFFF2F4FF.toInt(), s)
    }

    /** Northern lights: green curtains with violet tops over a night sky with a few stars. */
    val AURORA = BackdropPainter { x, y, w ->
        var c = Col.ramp(intArrayOf(0xFF030816.toInt(), 0xFF061A2C.toInt(), 0xFF0A2733.toInt()), y)
        c = Col.add(c, 0xFFE8F0FF.toInt(), stars(x, y, 0.04f, 0.3f, 91) * 0.8f)
        for (layer in 0..1) {
            val base = 0.5f + layer * 0.16f
            val line = base + 0.13f * sin(x * (1.2f + layer * 0.5f) + layer * 2f) + 0.18f * (Noise.fbm(x * 0.8f, layer * 3f, 3, 92 + layer) - 0.5f)
            val d = y - line
            // A curtain hangs up from its bright lower edge.
            val glow = if (d < 0) Col.gauss(d, 0.2f) else Col.gauss(d, 0.035f)
            val rays = 0.45f + 0.55f * Noise.value(x * 16f + layer * 9f, y * 0.7f, 94 + layer)
            val high = Col.smooth(0f, 0.25f, -d)
            val color = Col.mix(0xFF35F5A6.toInt(), 0xFF9A5CFF.toInt(), high)
            c = Col.add(c, color, glow * rays * (0.75f - layer * 0.3f))
        }
        c
    }

    /** Sunset over the sea: a warm sky, a low sun, dark hills, and the sun's path on the water. */
    val SUNSET = BackdropPainter { x, y, w ->
        val horizon = 0.64f
        val sunX = w * 0.68f; val sunY = horizon - 0.03f
        val dSun = sqrt((x - sunX) * (x - sunX) + (y - sunY) * (y - sunY))
        if (y < horizon) {
            var c = Col.ramp(intArrayOf(0xFF2A1748.toInt(), 0xFF6E2C68.toInt(), 0xFFD9607A.toInt(), 0xFFF7A36A.toInt()), y / horizon)
            c = Col.add(c, 0xFFFFB878.toInt(), Col.gauss(dSun, 0.28f) * 0.45f)
            if (dSun < 0.11f) c = Col.mix(c, 0xFFFFE6B0.toInt(), Col.smooth(0.11f, 0.095f, dSun))
            val hill = horizon - 0.05f - 0.045f * sin(x * 2.3f + 1f) - 0.04f * Noise.fbm(x * 3f, 0.5f, 3, 101)
            if (y > hill && x < w * 0.55f) c = Col.mix(c, 0xFF2B1636.toInt(), Col.smooth(hill, hill + 0.004f, y))
            c
        } else {
            val depth = (y - horizon) / (1f - horizon)
            var c = Col.mix(0xFF4A2350.toInt(), 0xFF140A22.toInt(), depth)
            val ripple = sin((y - horizon) * 170f + Noise.value(x * 9f, y * 30f, 102) * 5f)
            val path = Col.gauss(x - sunX, 0.06f + depth * 0.1f) * Col.smooth(0.3f, 0.9f, ripple) * (1f - depth)
            c = Col.add(c, 0xFFFFC489.toInt(), path * 0.75f)
            Col.add(c, 0xFFF7A36A.toInt(), Col.gauss(y - horizon, 0.025f) * 0.35f)
        }
    }

    /** Under the sea: light rays from the surface, dancing caustics near the top, blue fading to the deep. */
    val OCEAN = BackdropPainter { x, y, _ ->
        var c = Col.ramp(intArrayOf(0xFF0F6A8A.toInt(), 0xFF08425E.toInt(), 0xFF03182B.toInt()), y)
        val cell = cells.get()!!
        val f1 = Noise.worley(x * 7f + 0.3f * sin(y * 9f), y * 7f, 111, cell)
        val net = (1f - Col.smooth(0f, 0.16f, cell[0] - f1)).pow(3f)
        c = Col.add(c, 0xFF8EEBFF.toInt(), net * (1f - y).pow(1.6f) * 0.45f)
        val r = 0.5f + 0.5f * sin((x - y * 0.35f) * 17f + Noise.fbm(x * 2f, 0.3f, 2, 112) * 6f)
        Col.add(c, 0xFFB5F2FF.toInt(), r.pow(8f) * (1f - y) * 0.22f)
    }

    private class Light(val u: Float, val v: Float, val r: Float, val color: Int, val a: Float)

    private val BOKEH_COLORS = intArrayOf(0xFFFFC46B.toInt(), 0xFFFF6FA8.toInt(), 0xFF6FE3FF.toInt(), 0xFFB58CFF.toInt(), 0xFFFFE9A8.toInt())
    private val LIGHTS = List(34) { i ->
        Light(Noise.rand(i, 0, 121), Noise.rand(i, 1, 121), 0.035f + 0.11f * Noise.rand(i, 2, 121),
            BOKEH_COLORS[(Noise.rand(i, 3, 121) * BOKEH_COLORS.size).toInt().coerceAtMost(BOKEH_COLORS.size - 1)],
            0.1f + 0.22f * Noise.rand(i, 4, 121))
    }

    /** City lights out of focus: soft discs with brighter rims over a dark violet night. */
    val BOKEH = BackdropPainter { x, y, w ->
        var c = Col.ramp(intArrayOf(0xFF140E26.toInt(), 0xFF1E1236.toInt(), 0xFF0B1426.toInt()), (x / w + y) / 2f)
        for (l in LIGHTS) {
            val dx = x - l.u * w; val dy = y - (l.v * 1.1f - 0.05f)
            val d = sqrt(dx * dx + dy * dy)
            if (d >= l.r) continue
            val disc = Col.smooth(l.r, l.r * 0.93f, d)
            val rim = 1f + 0.5f * Col.smooth(l.r * 0.7f, l.r * 0.93f, d)
            c = Col.add(c, l.color, l.a * disc * rim)
        }
        c
    }

    /** A night drive: a striped sun on the horizon and a glowing grid running to it. */
    val NEON_GRID = BackdropPainter { x, y, w ->
        val horizon = 0.5f
        val cx = w / 2f
        if (y < horizon) {
            var c = Col.ramp(intArrayOf(0xFF0B0320.toInt(), 0xFF2A0A4D.toInt(), 0xFF5C1163.toInt()), y / horizon)
            val d = sqrt((x - cx) * (x - cx) + (y - horizon) * (y - horizon))
            val r = 0.3f
            if (d < r) {
                val t = (y - (horizon - r)) / r
                val gap = t > 0.45f && sin(y * 95f) > 1.1f - t * 0.9f
                if (!gap) c = Col.mix(c, Col.mix(0xFFFFD23F.toInt(), 0xFFFF2E88.toInt(), t), Col.smooth(r, r * 0.97f, d))
            }
            Col.add(c, 0xFFFF2E88.toInt(), Col.gauss(y - horizon, 0.05f) * 0.5f)
        } else {
            val dy = y - horizon
            var c = Col.mix(0xFF1A0530.toInt(), 0xFF07010F.toInt(), dy / (1f - horizon))
            val z = 0.11f / (dy + 0.004f)
            val gx = (x - cx) * z * 2.2f
            val fx = Col.fract(gx); val fz = Col.fract(z * 0.9f)
            val lineX = Col.gauss(minOf(fx, 1f - fx), 0.03f * z.coerceAtLeast(1f))
            val lineZ = Col.gauss(minOf(fz, 1f - fz), 0.04f * z.coerceAtLeast(1f))
            val fade = Col.smooth(0f, 0.1f, dy)
            c = Col.add(c, 0xFFFF2BD6.toInt(), maxOf(lineX, lineZ) * fade * 0.9f)
            Col.add(c, 0xFFFF2E88.toInt(), Col.gauss(dy, 0.035f) * 0.6f)
        }
    }

    private class Blob(val u: Float, val v: Float, val r: Float, val color: Int)
    private val BLOBS = listOf(
        Blob(0.12f, 0.15f, 0.55f, 0xFFFFC9DA.toInt()),
        Blob(0.55f, 0.95f, 0.6f, 0xFFC6E2FF.toInt()),
        Blob(0.92f, 0.25f, 0.5f, 0xFFD3F4D3.toInt()),
        Blob(0.35f, 0.55f, 0.4f, 0xFFFFF0C2.toInt()),
        Blob(0.75f, 0.7f, 0.45f, 0xFFE5D3FF.toInt()),
    )

    /** Soft pastel: patches of pink, sky, mint, butter and lilac melting into each other. */
    val PASTEL = BackdropPainter { x, y, w ->
        var r = 0.97f; var g = 0.95f; var b = 0.98f; var total = 1f
        for (blob in BLOBS) {
            val dx = (x - blob.u * w) / w * 1.6f; val dy = y - blob.v
            val k = Col.gauss(sqrt(dx * dx + dy * dy), blob.r) * 2.2f
            r += Col.r(blob.color) * k; g += Col.g(blob.color) * k; b += Col.b(blob.color) * k
            total += k
        }
        val c = Col.rgb(r / total, g / total, b / total)
        Col.scale(c, 0.99f + 0.02f * Noise.rand((x * 700).toInt(), (y * 700).toInt(), 131))
    }
}
