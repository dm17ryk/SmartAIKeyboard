package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.sound.SoundProfile
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * How the keyboard's entrance moves (#49), apart from Android so it can be tested. The plate with its
 * bare switches rises for [RISE_MS]; then the keycaps drop on, row after row ([ROW_MS] apart), each row
 * from its middle outwards, every cap in [CAP_MS] with a small bounce. All of it ends within 600 ms.
 */
object EntranceTiming {
    const val RISE_MS = 160L
    /** The first keycaps start a little before the plate has stopped. */
    const val CAPS_FROM_MS = 130L
    const val ROW_MS = 60L
    /** The keys at the ends of a row land this much after the one in the middle. */
    const val SPREAD_MS = 30L
    const val CAP_MS = 150L
    /** A keycap starts this much bigger, as if held above its switch. */
    const val CAP_LIFT = 0.18f
    /** How far above its place a keycap starts, in key heights. */
    const val DROP = 0.25f
    /** When in its drop a keycap seats on the switch (the snap sounds then), as a share of [CAP_MS]. */
    const val SEAT_AT = 0.55f
    /** How far the plate rises, as a share of the keyboard's height. */
    const val RISE_SHARE = 0.3f
    /** The share of [CAP_MS] in which a keycap fades in. */
    private const val FADE = 0.35f
    /** How far past its place a keycap bounces. */
    private const val TENSION = 2.5f

    /** When the keycap of [row] at [x] (0 at the left of the row, 1 at the right) starts to drop. */
    fun capDelayMs(row: Int, x: Float): Long =
        CAPS_FROM_MS + row * ROW_MS + (abs(x.coerceIn(0f, 1f) - 0.5f) * 2 * SPREAD_MS).roundToLong()

    /** How long the entrance of [rows] rows lasts. */
    fun totalMs(rows: Int): Long = capDelayMs(rows.coerceAtLeast(1) - 1, 0f) + CAP_MS

    /** When the middle keycap of [row] seats: that row's snap sounds then. */
    fun seatMs(row: Int): Long = capDelayMs(row, 0.5f) + (CAP_MS * SEAT_AT).roundToLong()

    /** A frame's snap: [seated] rows have seated by now, and [plays] says whether this frame sounds a snap. */
    data class Snap(val seated: Int, val plays: Boolean)

    /**
     * The snap of a frame at [t] ms, when [before] of the [rows] rows had seated by the frame before.
     * Every row seated by [t] counts as snapped, but a frame plays one snap at most: a late frame (a stall
     * on the main thread, or an animator jumping to its end) can seat several rows at once, and their
     * snaps must not stack into one loud burst.
     */
    fun snap(t: Float, rows: Int, before: Int): Snap {
        val seated = (0 until rows).count { t >= seatMs(it) }.coerceAtLeast(before)
        return Snap(seated, seated > before)
    }

    /** A keycap's look while it drops: [alpha], [scale], and [drop], the share of [DROP] it is still above its place. */
    data class Cap(val alpha: Float, val scale: Float, val drop: Float)

    /** A keycap [p] (0..1) of the way through its drop. */
    fun cap(p: Float): Cap {
        val t = p.coerceIn(0f, 1f)
        val e = overshoot(t)
        return Cap(alpha = (t / FADE).coerceAtMost(1f), scale = 1f + CAP_LIFT * (1f - e), drop = 1f - e)
    }

    /** How far the plate has risen (0..1) at [p] of its rise: fast first, then settling. */
    fun rise(p: Float): Float {
        val t = p.coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t)
    }

    /** 0 to 1, going a little past 1 before it settles (Android's overshoot curve). */
    private fun overshoot(t: Float): Float {
        val u = t - 1f
        return u * u * ((TENSION + 1) * u + TENSION) + 1f
    }

    /**
     * The color of the bare switches' stems: the switch the sound profile is named for (blue clicky,
     * brown tactile, red linear, cream for a thock board), else the theme's [accent].
     */
    fun stemColor(profile: SoundProfile, accent: Int): Int = when (profile) {
        SoundProfile.CLICKY -> 0xFF2F6FE0.toInt()
        SoundProfile.TACTILE -> 0xFF8A5A2E.toInt()
        SoundProfile.LINEAR -> 0xFFD7303A.toInt()
        SoundProfile.THOCK -> 0xFFE9E1C9.toInt()
        else -> accent
    }
}
