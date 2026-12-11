package com.github.dm17ryk.smartaikeyboard.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import androidx.core.view.doOnPreDraw
import com.github.dm17ryk.smartaikeyboard.sound.KeySound
import com.github.dm17ryk.smartaikeyboard.sound.KeySoundPlayer

/**
 * The keyboard's entrance (#49): the plate rises with bare switches on it, and the keycaps snap onto
 * them row by row with a small bounce and a snap sound per row (see [EntranceTiming]).
 *
 * Only the keys' drawing moves: their frames ([GapFrame]) stay in place, and a touch on any key calls
 * [finish] before it is handled, so the keyboard is whole at once and the touched key types as usual.
 * Nothing plays when the system's animations are off.
 */
class EntranceAnimator(private val sounds: KeySoundPlayer) {

    private class Key(val view: View, val row: Int)

    private var host: LinearLayout? = null
    private var keys: List<Key> = emptyList()
    private var plate: SwitchPlate? = null
    private var savedBackground: Drawable? = null
    private var animator: ValueAnimator? = null
    /** Bumped by every play and finish, so a late start of an older entrance does nothing. */
    private var generation = 0
    /** Set while [finish] jumps to the end: the rows not yet landed make no snap. */
    private var quiet = false

    /**
     * Told when an entrance did not end by itself in time ([limitMs]) and was ended there: [phase] is
     * `noFrame` when its first frame never came, `noEnd` when it started but never finished (#286).
     */
    var onStalled: ((phase: String, keys: Int) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private val watchdog = Runnable {
        if (host == null) return@Runnable
        onStalled?.invoke(if (animator == null) "noFrame" else "noEnd", keys.size)
        finish()
    }

    /** Whether an entrance is under way: asked to play and not yet ended. */
    val playing: Boolean get() = host != null

    /**
     * Plays the entrance on the keys in [container] (rows of [GapFrame]s), with stems in [stemColor].
     *
     * The keys stay as they are until the entrance's first frame: they are hidden only then, just before
     * it is drawn. A first frame that never comes (the keyboard's first show after its process started,
     * #286) must not leave them hidden, and an entrance that has not ended in time ([limitMs]) is ended there.
     */
    fun play(container: LinearLayout, stemColor: Int) {
        finish()
        if (!animationsOn(container.context)) return
        val rows = keyRows(container)
        if (rows.isEmpty()) return
        val gen = ++generation
        host = container
        keys = rows.flatMapIndexed { r, row -> row.map { Key(it, r) } }
        main.postDelayed(watchdog, limitMs(EntranceTiming.totalMs(rows.size), durationScale(container.context)))
        // The keys may not be laid out yet: measure them just before the first frame.
        container.doOnPreDraw { if (gen == generation) start(container, stemColor, rows.size) }
    }

    /** Ends the entrance at once, with every keycap in place; does nothing when none is playing. */
    fun finish() {
        generation++
        main.removeCallbacks(watchdog)
        val a = animator
        if (a != null) {
            quiet = true
            a.end() // the last frame puts every key in place; the end listener cleans up
        } else if (host != null) {
            cleanUp()
        }
    }

    private fun start(container: LinearLayout, stemColor: Int, rowCount: Int) {
        // Hidden only now, right before the first frame draws them: bare switches on a rising plate.
        keys.forEach { it.view.alpha = 0f }
        val p = SwitchPlate(stemColor)
        plate = p
        savedBackground = container.background
        container.background = LayerDrawable(arrayOf(savedBackground ?: ColorDrawable(0), p))
        val rect = Rect()
        val delays = LongArray(keys.size)
        p.keys = keys.mapIndexed { i, k ->
            rect.set(0, 0, k.view.width, k.view.height)
            container.offsetDescendantRectToMyCoords(k.view, rect)
            val rowView = rowOf(k.view, container)
            val x =if (rowView != null && rowView.width > 0) (rect.exactCenterX() - rowView.left) / rowView.width else 0.5f
            delays[i] = EntranceTiming.capDelayMs(k.row, x)
            RectF(rect)
        }
        val total = EntranceTiming.totalMs(rowCount)
        var seated = 0
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = total
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedFraction * total
                frame(t, p, delays)
                // One snap per frame at most, however many rows seated since the last one.
                val snap = EntranceTiming.snap(t, rowCount, seated)
                seated = snap.seated
                if (snap.plays && !quiet) sounds.play(KeySound.SNAP, SNAP_GAIN)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = cleanUp()
            })
            start()
        }
    }

    private fun frame(t: Float, p: SwitchPlate, delays: LongArray) {
        p.rise = EntranceTiming.rise(t / EntranceTiming.RISE_MS)
        keys.forEachIndexed { i, k ->
            val c = EntranceTiming.cap((t - delays[i]) / EntranceTiming.CAP_MS)
            k.view.alpha = c.alpha
            k.view.scaleX = c.scale
            k.view.scaleY = c.scale
            k.view.translationY = -EntranceTiming.DROP * k.view.height * c.drop
        }
    }

    private fun cleanUp() {
        main.removeCallbacks(watchdog)
        keys.forEach { k ->
            k.view.alpha = 1f
            k.view.scaleX = 1f
            k.view.scaleY = 1f
            k.view.translationY = 0f
        }
        host?.let { restoreBackground(it) }
        host = null
        keys = emptyList()
        plate = null
        animator = null
        quiet = false
    }

    /** Puts back the background the keys had, unless the keyboard has set a new one meanwhile. */
    private fun restoreBackground(h: LinearLayout) {
        val layers = h.background as? LayerDrawable
        if (layers != null && layers.numberOfLayers == 2 && layers.getDrawable(1) === plate) h.background = savedBackground
        savedBackground = null
    }

    /** The row [view] sits in: the direct child of [container] that holds it. */
    private fun rowOf(view: View, container: ViewGroup): View? {
        var v: View = view
        while (true) {
            val parent = v.parent as? View ?: return null
            if (parent === container) return v
            v = parent
        }
    }

    companion object {
        /**
         * The key views in [container], row by row: the views inside each row's [GapFrame]s. Anything else
         * (a panel shown in place of the keys) is not a key, so its views are never hidden (#200).
         */
        fun keyRows(container: ViewGroup): List<List<View>> =
            (0 until container.childCount).mapNotNull { r ->
                val row = container.getChildAt(r) as? ViewGroup ?: return@mapNotNull null
                (0 until row.childCount).mapNotNull { i -> (row.getChildAt(i) as? GapFrame)?.getChildAt(0) }
                    .takeIf { it.isNotEmpty() }
            }

        /** The snaps are softer than typing: one per row, and five rows in half a second. */
        const val SNAP_GAIN = 0.6f

        /** How long past its own length an entrance may take (its first frame may come late) before it is ended. */
        const val LIMIT_MARGIN_MS = 1000L

        /**
         * When an entrance [totalMs] long, played at the system's animator [scale], is ended if it has
         * not ended by itself: its length at that scale, and [LIMIT_MARGIN_MS] for a late first frame.
         */
        fun limitMs(totalMs: Long, scale: Float): Long = (totalMs * scale.coerceAtLeast(1f)).toLong() + LIMIT_MARGIN_MS

        private fun durationScale(context: Context): Float =
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

        /**
         * Whether the system plays animations. "Remove animations" turns the duration scale to 0. On
         * Android 8+ Battery Saver and some makers' power modes turn app animators off and leave the
         * scale alone; only [ValueAnimator.areAnimatorsEnabled] tells. An animator would then jump to its
         * end at once, so there is no entrance to play.
         */
        fun animationsOn(context: Context): Boolean =
            durationScale(context) > 0f &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled())
    }
}
