package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Key vibration that feels like a real switch: a firm click when the key goes down and a lighter
 * one when it comes back up, both stronger for bigger keys (a space bar thuds, a letter ticks).
 */
class KeyHaptics(context: Context) {

    private val resolver = context.contentResolver

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }?.takeIf { it.hasVibrator() }

    /** Rich, short "click"/"tick" primitives (Android 11+ on phones with a good actuator). */
    private val primitives: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        vibrator?.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK,
        ) == true

    /** 0 turns vibration off, 100 is full strength. */
    var strengthPct: Int = 60
    /** Also vibrate when the key comes back up. */
    var onRelease: Boolean = true
    /** The width of a letter key, so other keys are rated against it. */
    var letterWidthPx: Int = 0

    /** A key of [widthPx] went down ([down]) or came back up. */
    fun key(down: Boolean, widthPx: Int) {
        if (!down && !onRelease) return
        val scale = scale(down, widthPx, letterWidthPx, strengthPct)
        if (scale > 0f) play(down, scale)
    }

    /** A light tick for repeats and slide steps (Backspace repeat, cursor steps). */
    fun tick() {
        val scale = strengthPct.coerceIn(0, 100) / 100f * TICK_FACTOR
        if (scale > 0f) play(down = false, scale)
    }

    /**
     * The phone's own "touch vibration" switch. performHapticFeedback() obeys it by itself, but
     * direct vibrator calls do not on every Android version, so check it here (Settings caches it).
     */
    private fun systemAllows(): Boolean =
        Settings.System.getInt(resolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0

    private fun play(down: Boolean, scale: Float) {
        val v = vibrator ?: return
        if (!systemAllows()) return
        try {
            if (primitives && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitive = if (down) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK
                v.vibrate(VibrationEffect.startComposition().addPrimitive(primitive, scale).compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ms = if (down) PRESS_MS else RELEASE_MS
                val amplitude = if (v.hasAmplitudeControl()) (scale * 255).roundToInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(if (down) PRESS_MS else RELEASE_MS)
            }
        } catch (_: SecurityException) {
            // No VIBRATE permission in this build: typing must go on silently.
        }
    }

    companion object {
        /** Press and release length on phones without click primitives (a plain motor pulse). */
        const val PRESS_MS = 20L
        const val RELEASE_MS = 10L
        /** A release is this much softer than the press, as a switch spring returning. */
        const val RELEASE_FACTOR = 0.6f
        /** Repeat and slide ticks, relative to the strength setting. */
        const val TICK_FACTOR = 0.7f

        /**
         * Strength 0..1 for a key [widthPx] wide. A letter key gets [strengthPct] itself, so 100% is
         * full strength for every key. Wider keys get up to 1/[BASE] times more, so in the middle of
         * the range the space bar (about [MAX_RATIO] letters wide) thuds deeper than a letter.
         */
        fun scale(down: Boolean, widthPx: Int, letterWidthPx: Int, strengthPct: Int): Float {
            if (strengthPct <= 0) return 0f
            val ratio = if (letterWidthPx > 0 && widthPx > 0) widthPx.toFloat() / letterWidthPx else 1f
            val size = (BASE + (1f - BASE) * (ln(ratio.coerceIn(1f, MAX_RATIO)) / ln(MAX_RATIO))).coerceIn(BASE, 1f)
            val s = (size / BASE * strengthPct.coerceIn(0, 100) / 100f).coerceAtMost(1f)
            return if (down) s else s * RELEASE_FACTOR
        }

        private const val BASE = 0.7f
        private const val MAX_RATIO = 5f
    }
}
