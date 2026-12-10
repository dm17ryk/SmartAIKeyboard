package com.github.dm17ryk.smartaikeyboard.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * The bare switches under the keycaps, drawn behind the keys during the entrance (#49): for each key a
 * switch housing with a cross-shaped stem in [stem] color, and on long keys the two stabilizers too.
 * [keys] are the keys' bounds in this drawable's coordinates; [rise] (0..1) lifts the plate into place.
 */
class SwitchPlate(private val stem: Int) : Drawable() {

    var keys: List<RectF> = emptyList()
        set(value) { field = value; invalidateSelf() }

    var rise: Float = 0f
        set(value) { field = value; invalidateSelf() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun draw(canvas: Canvas) {
        if (keys.isEmpty() || rise <= 0f) return
        val dy = (1f - rise) * bounds.height() * EntranceTiming.RISE_SHARE
        val alpha = (rise * 255).toInt().coerceIn(0, 255)
        for (k in keys) drawSwitch(canvas, k, dy, alpha)
    }

    private fun drawSwitch(canvas: Canvas, k: RectF, dy: Float, alpha: Int) {
        val s = min(k.width(), k.height()) * HOUSING
        val cx = k.centerX()
        val cy = k.centerY() + dy
        housing(canvas, cx, cy, s, s, alpha)
        cross(canvas, cx, cy, s * STEM, alpha)
        // A long key rides on two stabilizers as well, near its ends.
        if (k.width() > k.height() * LONG_KEY) {
            val off = k.width() / 2 - s * 0.6f
            for (x in listOf(cx - off, cx + off)) {
                housing(canvas, x, cy, s * 0.4f, s * 0.55f, alpha)
                cross(canvas, x, cy, s * 0.2f, alpha)
            }
        }
    }

    /** A housing [w] x [h] centred on ([cx], [cy]): dark sides and a lighter top. */
    private fun housing(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, alpha: Int) {
        r.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        paint.color = SIDES
        paint.alpha = alpha
        canvas.drawRoundRect(r, w * 0.14f, w * 0.14f, paint)
        r.inset(w * 0.12f, h * 0.12f)
        paint.color = TOP
        paint.alpha = alpha
        canvas.drawRoundRect(r, w * 0.1f, w * 0.1f, paint)
    }

    /** A cross-shaped stem [size] across. */
    private fun cross(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Int) {
        val t = size * 0.28f
        paint.color = stem
        paint.alpha = alpha
        r.set(cx - size / 2, cy - t / 2, cx + size / 2, cy + t / 2)
        canvas.drawRoundRect(r, t / 3, t / 3, paint)
        r.set(cx - t / 2, cy - size / 2, cx + t / 2, cy + size / 2)
        canvas.drawRoundRect(r, t / 3, t / 3, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        /** A housing's size, as a share of the key's shorter side. */
        const val HOUSING = 0.56f
        /** The stem's size, as a share of the housing. */
        const val STEM = 0.46f
        /** Keys this many times wider than tall get stabilizers. */
        const val LONG_KEY = 2.2f
        const val SIDES = 0xFF24262B.toInt()
        const val TOP = 0xFF40434B.toInt()
    }
}
