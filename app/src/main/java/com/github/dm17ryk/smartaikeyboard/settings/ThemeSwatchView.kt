package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyPalette
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/** A miniature keyboard in a theme's colors, for the theme gallery: the side the mode shows (#311). */
class ThemeSwatchView(context: Context, theme: KeyboardTheme) : View(context) {

    var theme: KeyboardTheme = theme
        set(value) { if (field != value) { field = value; invalidate() } }

    var chosen = false
        set(value) { if (field != value) { field = value; invalidate() } }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val corner = 10 * density
        rect.set(0f, 0f, w, h)
        paint.style = Paint.Style.FILL
        paint.color = theme.deck
        canvas.drawRoundRect(rect, corner, corner, paint)

        val pad = 6 * density
        val gap = 2.5f * density
        val rowH = (h - 2 * pad - 3 * gap) / 4
        for (row in 0 until 3) {
            val keys = ROW_KEYS[row]
            val keyW = (w - 2 * pad - (keys - 1) * gap) / keys
            val top = pad + row * (rowH + gap)
            for (i in 0 until keys) {
                val left = pad + i * (keyW + gap)
                key(canvas, left, top, keyW, rowH, theme.letterAt(row + 1, (i + 0.5f) / keys))
            }
        }
        // Bottom row: function, space, accent.
        val top = pad + 3 * (rowH + gap)
        val side = (w - 2 * pad) * 0.18f
        key(canvas, pad, top, side, rowH, theme.function)
        key(canvas, pad + side + gap, top, w - 2 * pad - 2 * (side + gap), rowH, theme.letter)
        key(canvas, w - pad - side, top, side, rowH, theme.accent)

        if (chosen) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * density
            paint.color = theme.accent.top
            rect.set(1.5f * density, 1.5f * density, w - 1.5f * density, h - 1.5f * density)
            canvas.drawRoundRect(rect, corner, corner, paint)
        }
    }

    private fun key(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, p: KeyPalette) {
        val r = 2 * density
        paint.style = Paint.Style.FILL
        if (theme.morph) {
            // Soft UI: a light edge up-left and a shadow down-right, as the keyboard draws it.
            val o = density
            paint.color = if (theme.dark) 0x18FFFFFF else 0xB0FFFFFF.toInt()
            rect.set(left - o, top - o, left + w - o, top + h - o)
            canvas.drawRoundRect(rect, r, r, paint)
            paint.color = if (theme.dark) 0x80000000.toInt() else 0x30000000
            rect.set(left + o, top + o, left + w + o, top + h + o)
            canvas.drawRoundRect(rect, r, r, paint)
        } else {
            paint.color = p.side
            rect.set(left, top + density, left + w, top + h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.color = p.top
        rect.set(left, top, left + w, top + h - if (theme.morph) 0f else density)
        canvas.drawRoundRect(rect, r, r, paint)
    }

    private companion object {
        val ROW_KEYS = intArrayOf(10, 9, 7)
    }
}
