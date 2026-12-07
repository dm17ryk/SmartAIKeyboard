package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** The body around the keys, like the case of a desktop mechanical keyboard. */
enum class KeyboardCase(val title: String) {
    /** Just the deck color. */
    NONE("None"),
    /** A dark recessed plate the keys sit in, with a thin frame. */
    PLATE("Plate"),
    /** A brushed metal frame around a dark plate. */
    ALUMINIUM("Aluminium"),
    /** A soft molded frame with rounded corners. */
    PLASTIC("Plastic");

    /** Padding between the edge of the case and the keys, in dp. */
    val frameDp: Int get() = when (this) { NONE -> 0; PLATE -> 6; ALUMINIUM -> 10; PLASTIC -> 9 }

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

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val frame = case.frameDp * density

        // The space behind the case.
        paint.shader = null
        paint.color = ThemeColors.darken(deck, 0.35f)
        canvas.drawRect(b, paint)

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

    /** Fine horizontal streaks of brushed metal, the same on every draw (no random state). */
    private fun drawBrushing(canvas: Canvas, corner: Float) {
        val b = bounds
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
}
