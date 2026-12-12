package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.github.dm17ryk.smartaikeyboard.ui.KeyboardSize
import kotlin.math.sin

/** The body around the keys, like the case of a desktop mechanical keyboard. */
enum class KeyboardCase(val title: String) {
    /** Just the deck color. */
    NONE("None"),
    /** A dark recessed plate the keys sit in, with a thin frame. */
    PLATE("Plate"),
    /** A brushed metal frame around a dark plate. */
    ALUMINIUM("Aluminium"),
    /** A soft molded frame with rounded corners. */
    PLASTIC("Plastic"),
    /** A wooden board with the keys standing right on it, like an old typewriter. */
    WOOD("Wood");

    /** Padding between the edge of the case and the keys, in dp. */
    val frameDp: Int get() = when (this) { NONE -> 0; PLATE -> 6; ALUMINIUM -> 10; PLASTIC -> 9; WOOD -> 8 }

    companion object {
        fun byName(name: String?): KeyboardCase = entries.firstOrNull { it.name == name } ?: NONE
    }
}

/** Draws a [KeyboardCase] in the theme's [deck] color: a lit frame around a recessed plate. */
class CaseDrawable(
    private val case: KeyboardCase,
    private val deck: Int,
    private val dark: Boolean,
    private val density: Float,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /**
     * The lowest px of the bounds that lie behind the navigation bar (#323): the case closes above
     * them, and they keep the keyboard's deck color, like its padding around the case.
     */
    var bottomInsetPx: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    /** Where the case is drawn: the bounds less the strip behind the navigation bar. */
    private val box = Rect()

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        box.set(bounds)
        box.bottom = KeyboardSize.caseBottomPx(bounds.top, bounds.bottom, bottomInsetPx)
        val b = box
        val frame = case.frameDp * density

        // The strip behind the navigation bar, then the space behind the case.
        paint.shader = null
        if (b.bottom < bounds.bottom) {
            paint.color = deck
            canvas.drawRect(bounds.left.toFloat(), b.bottom.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(), paint)
        }
        if (b.isEmpty) return
        paint.color = ThemeColors.darken(deck, 0.35f)
        canvas.drawRect(b, paint)
        if (case == KeyboardCase.WOOD) { drawWood(canvas); return }

        // Frame: lit from above, darker toward the front edge.
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val outer = when (case) { KeyboardCase.PLASTIC -> 18f; KeyboardCase.ALUMINIUM -> 12f; else -> 8f } * density
        val (topColor, bottomColor) = when (case) {
            KeyboardCase.ALUMINIUM -> ThemeColors.lighten(deck, if (dark) 0.22f else 0.35f) to ThemeColors.darken(deck, 0.25f)
            KeyboardCase.PLASTIC -> ThemeColors.lighten(deck, 0.10f) to ThemeColors.darken(deck, 0.15f)
            else -> deck to ThemeColors.darken(deck, 0.12f)
        }
        paint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, topColor, bottomColor, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, outer, outer, paint)
        paint.shader = null

        if (case == KeyboardCase.ALUMINIUM) drawBrushing(canvas, outer)

        // Highlight along the top edge of the frame.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = if (dark) 0x30FFFFFF else 0x90FFFFFF.toInt()
        rect.inset(density * 0.5f, density * 0.5f)
        canvas.drawRoundRect(rect, outer, outer, paint)
        paint.style = Paint.Style.FILL

        // Plate: recessed, with a shadow cast by the frame's top edge.
        rect.set(b.left + frame * 0.55f, b.top + frame * 0.55f, b.right - frame * 0.55f, b.bottom - frame * 0.55f)
        val inner = (outer - frame * 0.4f).coerceAtLeast(3 * density)
        paint.color = ThemeColors.darken(deck, if (case == KeyboardCase.PLASTIC) 0.18f else 0.32f)
        canvas.drawRoundRect(rect, inner, inner, paint)
        paint.shader = LinearGradient(0f, rect.top, 0f, rect.top + 10 * density, 0x55000000, 0x00000000, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, inner, inner, paint)
        paint.shader = null
    }

    private val grain = Path()

    /**
     * A wooden board: wavy grain along the keyboard, lit from above, with a darker front edge.
     * Walnut on a dark theme, maple on a light one.
     */
    private fun drawWood(canvas: Canvas) {
        val b = box
        val corner = WOOD_CORNER_DP * density
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val (top, bottom) = if (dark) WOOD_LIGHT to WOOD_DARK else MAPLE_LIGHT to MAPLE_DARK
        paint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, corner, corner, paint)
        paint.shader = null

        canvas.save()
        // Clip to the rounded board, so the grain does not spill into its corners.
        grain.reset()
        grain.addRoundRect(rect, corner, corner, Path.Direction.CW)
        canvas.clipPath(grain)
        paint.style = Paint.Style.STROKE
        val step = 6f * density
        var y0 = rect.top
        var i = 0
        while (y0 < rect.bottom) {
            // Stable pseudo-random look per line: the same grain on every draw.
            val k = ((i * 2654435761L) ushr 9).toInt() and 0xFFFF
            val amp = (0.6f + (k and 0xF) / 6f) * density
            val phase = (k ushr 4 and 0xFF) / 40f
            val period = (38f + (k ushr 12) * 4f) * density
            grain.reset()
            var x = rect.left
            grain.moveTo(x, y0)
            while (x <= rect.right + step) {
                x += step
                grain.lineTo(x, y0 + amp * sin(x / period + phase) + amp * 0.5f * sin(x / (period * 0.37f) + phase * 2f))
            }
            paint.strokeWidth = (0.5f + (k and 0x3) * 0.35f) * density
            paint.color = if (k and 0x10 == 0) (0x10 + k % 0x20) shl 24 else ((0x06 + k % 0x0C) shl 24) or 0xFFE0B0
            canvas.drawPath(grain, paint)
            y0 += (1.4f + (k and 0x7) * 0.35f) * density
            i++
        }
        canvas.restore()

        // Highlight along the top edge, a shadow along the front.
        paint.strokeWidth = density
        paint.color = 0x40FFE6C8
        rect.inset(density * 0.5f, density * 0.5f)
        canvas.drawRoundRect(rect, corner, corner, paint)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, rect.bottom - 6 * density, 0f, rect.bottom, 0x00000000, 0x55000000, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, corner, corner, paint)
        paint.shader = null
    }

    /** Fine horizontal streaks of brushed metal, the same on every draw (no random state). */
    private fun drawBrushing(canvas: Canvas, corner: Float) {
        val b = box
        paint.strokeWidth = density * 0.6f
        var y = b.top + corner * 0.3f
        var i = 0
        while (y < b.bottom - corner * 0.3f) {
            val k = ((i * 2654435761L) ushr 7).toInt() and 0xFF
            paint.color = if (k and 1 == 0) ((0x06 + k % 14) shl 24) or 0xFFFFFF else (0x06 + k % 12) shl 24
            canvas.drawLine(b.left + corner * 0.3f, y, b.right - corner * 0.3f, y, paint)
            y += density * 1.3f
            i++
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        const val WOOD_LIGHT = 0xFF7C4C2B.toInt()
        const val WOOD_DARK = 0xFF4B2C18.toInt()
        /** Maple, the board of a light theme (#311): walnut stays with the dark side. */
        const val MAPLE_LIGHT = 0xFFE3C79A.toInt()
        const val MAPLE_DARK = 0xFFC49A63.toInt()
        const val WOOD_CORNER_DP = 10f
    }
}
