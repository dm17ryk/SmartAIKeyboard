package com.github.dm17ryk.smartaikeyboard.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * A grid of round color swatches ([colors], [COLUMNS] per row); tapping one calls [onPick] with its index.
 * The [chosen] one wears a ring; -1 marks none (the color comes from somewhere else).
 */
@SuppressLint("ViewConstructor")
class SwatchGridView(
    context: Context,
    private val colors: List<Int>,
    private val onPick: (Int) -> Unit,
) : View(context) {

    var chosen = -1
        set(value) { if (field != value) { field = value; invalidate() } }

    /** Ring color of the chosen swatch (the theme's accent reads well on the settings page). */
    var ringColor = 0xFF888888.toInt()
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rows get() = (colors.size + COLUMNS - 1) / COLUMNS

    init {
        contentDescription = "Pressed-key color"
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val cell = w / COLUMNS
        setMeasuredDimension(w, cell * rows)
    }

    override fun onDraw(canvas: Canvas) {
        val cell = width / COLUMNS.toFloat()
        val r = min(cell / 2f - 5 * density, MAX_RADIUS_DP * density)
        colors.forEachIndexed { i, c ->
            val cx = (i % COLUMNS + 0.5f) * cell
            val cy = (i / COLUMNS + 0.5f) * cell
            fill.color = c
            canvas.drawCircle(cx, cy, r, fill)
            // A faint outline so white and cream stand out on a light page.
            ring.color = OUTLINE
            ring.strokeWidth = density
            canvas.drawCircle(cx, cy, r, ring)
            if (i == chosen && isEnabled) {
                ring.color = ringColor
                ring.strokeWidth = 2.5f * density
                canvas.drawCircle(cx, cy, r + 3.5f * density, ring)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val cell = width / COLUMNS.toFloat()
            val col = (event.x / cell).toInt().coerceIn(0, COLUMNS - 1)
            val row = (event.y / cell).toInt().coerceIn(0, rows - 1)
            val i = row * COLUMNS + col
            if (i < colors.size) {
                chosen = i
                onPick(i)
            }
        }
        return true
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        invalidate()
    }

    private companion object {
        const val COLUMNS = 8
        const val MAX_RADIUS_DP = 16f
    }
}
