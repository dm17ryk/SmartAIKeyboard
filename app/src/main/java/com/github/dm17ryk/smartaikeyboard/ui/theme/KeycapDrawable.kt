package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.min

/**
 * A keycap drawn in code: a shadow, the side (skirt) and the top surface shaded by [KeyShape.surface].
 * Pressing sinks the top surface into the skirt; releasing lets it spring back in
 * [KeyboardStyle.releaseMs]. Set the view's pressed state to drive it (the drawable is stateful).
 *
 * [onFaceMoved] reports how far the center of the top surface is from the center of the bounds,
 * so labels drawn by other views can sit on the surface and sink with it.
 */
class KeycapDrawable(
    private val palette: KeyPalette,
    private val shape: KeyShape,
    private val darkTheme: Boolean,
    private val density: Float,
    private val releaseMs: Long,
) : Drawable() {

    var onFaceMoved: ((dy: Float) -> Unit)? = null

    /** 0 = resting, 1 = fully pressed. */
    private var press = 0f
    private var pressed = false
    private var animator: ValueAnimator? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lip = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val face = RectF()
    private var shaderKey: Any? = null

    private val depth get() = shape.depthDp * density
    private val inset get() = shape.insetDp * density
    private val shadow get() = if (shape.depthDp > 0f) SHADOW_DP * density else 0f

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val shift = depth * PRESS_TRAVEL * press
        val skirtBottom = b.bottom - shadow

        if (shadow > 0f) {
            rect.set(b.left + density, b.top + shift + shadow, b.right - density, b.bottom.toFloat())
            fill.shader = null
            fill.color = if (darkTheme) 0x66000000 else 0x33000000
            canvas.drawRoundRect(rect, radius(rect), radius(rect), fill)
        }
        if (depth > 0f) {
            rect.set(b.left.toFloat(), b.top + shift, b.right.toFloat(), skirtBottom)
            fill.color = palette.side
            canvas.drawRoundRect(rect, radius(rect), radius(rect), fill)
        }

        face.set(b.left + inset, b.top + shift + inset * 0.5f, b.right - inset, skirtBottom - (depth - shift))
        val r = radius(face)
        fill.color = ColorUtils.blendARGB(palette.top, palette.side, PRESS_DARKEN * press)
        canvas.drawRoundRect(face, r, r, fill)
        surfaceShader()?.let { shade.shader = it; canvas.drawRoundRect(face, r, r, shade) }
        if (shape.surface == Surface.GLOSS) drawGloss(canvas, r)

        lip.strokeWidth = density
        lip.color = if (darkTheme) 0x1AFFFFFF else 0x80FFFFFF.toInt()
        canvas.drawRoundRect(face, r, r, lip)
    }

    private fun radius(r: RectF) = shape.cornerRatio * min(r.width(), r.height())

    /** A translucent overlay over the face, cached per face size. */
    private fun surfaceShader(): Shader? {
        val key = Triple(face.width().toInt(), face.height().toInt(), face.top.toInt())
        if (key == shaderKey) return shade.shader
        shaderKey = key
        val dark = ColorUtils.setAlphaComponent(palette.side, 0x50)
        val clear = ColorUtils.setAlphaComponent(palette.top, 0)
        val light = 0x33FFFFFF
        return when (shape.surface) {
            Surface.FLAT, Surface.GLOSS -> null
            Surface.CYLINDRICAL ->
                LinearGradient(0f, face.top, 0f, face.bottom, intArrayOf(dark, clear, clear), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            Surface.SPHERICAL ->
                RadialGradient(face.centerX(), face.centerY(), max(face.width(), face.height()) * 0.6f,
                    intArrayOf(dark, clear), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            Surface.CONVEX ->
                LinearGradient(0f, face.top, 0f, face.bottom, intArrayOf(light, clear, dark), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }.also { shade.shader = it }
    }

    private fun drawGloss(canvas: Canvas, r: Float) {
        rect.set(face.left + density, face.top + density, face.right - density, face.top + face.height() * 0.5f)
        fill.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0x73FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, r, r, fill)
        fill.shader = null
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        shaderKey = null
        reportFace()
    }

    private fun reportFace() {
        val b = bounds
        if (b.isEmpty) return
        val shift = depth * PRESS_TRAVEL * press
        val top = b.top + shift + inset * 0.5f
        val bottom = b.bottom - shadow - (depth - shift)
        onFaceMoved?.invoke((top + bottom) / 2f - b.exactCenterY())
    }

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val now = state.contains(android.R.attr.state_pressed)
        if (now == pressed) return false
        pressed = now
        animateTo(if (now) 1f else 0f, if (now) PRESS_MS else releaseMs)
        return true
    }

    private fun animateTo(target: Float, durationMs: Long) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(press, target).apply {
            duration = durationMs
            interpolator = if (target > press) LinearInterpolator() else DecelerateInterpolator(1.6f)
            addUpdateListener {
                press = it.animatedValue as Float
                shaderKey = null
                reportFace()
                invalidateSelf()
            }
            start()
        }
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        const val SHADOW_DP = 1.5f
        /** Share of the depth the top surface sinks when pressed. */
        const val PRESS_TRAVEL = 0.75f
        const val PRESS_DARKEN = 0.12f
        const val PRESS_MS = 35L
    }
}
