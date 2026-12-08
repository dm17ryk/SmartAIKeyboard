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
 * Key vibration that feels like a real switch: a firm pulse when the key goes down and a shorter,
 * lighter one when it comes back up, both stronger for bigger keys (a space bar thuds, a letter ticks).
 */
class KeyHaptics(context: Context) {

    private val resolver = context.contentResolver

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }?.takeIf { it.hasVibrator() }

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

    /**
     * A motor pulse whose length and amplitude both follow [scale]. The system "click" primitives
     * were too soft on some phones (Samsung) even at full scale, so keys use plain pulses.
     */
    private fun play(down: Boolean, scale: Float) {
        val v = vibrator ?: return
        if (!systemAllows()) return
        val ms = pulseMs(down, scale)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amplitude = if (v.hasAmplitudeControl()) amplitude(scale) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (_: SecurityException) {
            // No VIBRATE permission in this build: typing must go on silently.
        }
    }

    /** Ways to vibrate, for the test buttons on the Debug page; tells which one a phone plays well. */
    enum class Sample(val label: String) {
        CLICK("Click"), HEAVY_CLICK("Heavy click"), THUD("Thud"),
        PULSE_SHORT("Pulse 20 ms"), PULSE_LONG("Pulse 35 ms"), PULSE_TOUCH("Pulse as touch"),
    }

    /** Plays [sample] at full strength; returns why it could not play, or null. */
    fun test(sample: Sample): String? {
        val v = vibrator ?: return "This phone has no vibrator"
        val api = Build.VERSION.SDK_INT
        return try {
            when (sample) {
                Sample.CLICK -> if (api >= Build.VERSION_CODES.R) {
                    v.vibrate(VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f).compose()); null
                } else "Needs Android 11"
                Sample.HEAVY_CLICK -> if (api >= Build.VERSION_CODES.Q) {
                    v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)); null
                } else "Needs Android 10"
                Sample.THUD -> if (api >= Build.VERSION_CODES.S && v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)) {
                    v.vibrate(VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f).compose()); null
                } else "Not supported on this phone"
                Sample.PULSE_SHORT -> pulse(v, 20L)
                Sample.PULSE_LONG -> pulse(v, 35L)
                Sample.PULSE_TOUCH -> if (api >= Build.VERSION_CODES.TIRAMISU) {
                    v.vibrate(VibrationEffect.createOneShot(20L, 255), android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH)); null
                } else "Needs Android 13"
            }
        } catch (_: SecurityException) {
            "No permission to vibrate"
        }
    }

    private fun pulse(v: Vibrator, ms: Long): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE)); null
        } else "Needs Android 8"

    companion object {
        /** Pulse length at full strength; weaker presses are shorter, down to [MIN_MS]. */
        const val PRESS_MS = 30L
        const val RELEASE_MS = 15L
        const val MIN_MS = 6L

        /** Pulse length for a press or release of [scale] 0..1. */
        fun pulseMs(down: Boolean, scale: Float): Long {
            val max = if (down) PRESS_MS else RELEASE_MS
            return (MIN_MS + (max - MIN_MS) * scale.coerceIn(0f, 1f)).roundToInt().toLong()
        }

        /** Motor amplitude 1..255 for [scale] 0..1. */
        fun amplitude(scale: Float): Int = (scale.coerceIn(0f, 1f) * 255).roundToInt().coerceIn(1, 255)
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
