package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.View.MeasureSpec
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * Единый стиль пузыря:
 * - "таблетка" с горизонтальным рядом вариантов (даже если вариант один)
 * - позиционирование: ровно над нажатой клавишей
 * - размеры: по измеренному контенту, с ограничением по ширине экрана
 * - отключён клиппинг, чтобы ничего не обрезалось у краёв IME окна
 */
class KeyPopup(private val context: Context) {

    // ---- общие утилиты ----
    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()

    private var background = 0xFF333333.toInt()
    private var textColor = 0xFFFFFFFF.toInt()

    /** Colors of the bubble and its text (from the keyboard theme). */
    fun setColors(background: Int, text: Int) {
        this.background = background
        textColor = text
    }

    private fun bubbleBg(): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(10).toFloat()
        setColor(background)
    }

    private fun buildRow(options: List<String>, selectedIdx: Int): Pair<LinearLayout, List<TextView>> {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = bubbleBg()
        }
        val items = options.mapIndexed { i, s ->
            TextView(context).apply {
                text = s
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(textColor)
                val padH = dp(12); val padV = dp(10)
                setPadding(padH, padV, padH, padV)
                alpha = if (i == selectedIdx) 1f else 0.65f
            }.also { row.addView(it) }
        }
        return row to items
    }

    private fun calcPopupSize(anchor: View, content: View): Pair<Int, Int> {
        // замеряем контент без ограничений
        content.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        val screen = Rect().also { anchor.getWindowVisibleDisplayFrame(it) }
        val maxW = screen.width() - dp(16)
        val w = min(max(content.measuredWidth, anchor.width), maxW)
        val h = (anchor.height * 1.6f).toInt().coerceAtLeast(anchor.height)
        return w to h
    }

    private fun showAboveAnchor(pw: PopupWindow, anchor: View, w: Int, h: Int) {
        val xOff = (anchor.width - w) / 2
        val yOff = -(anchor.height + h)
        pw.showAsDropDown(anchor, xOff, yOff)
    }

    // ---- состояние ----
    private var popup: PopupWindow? = null
    private var rowView: LinearLayout? = null
    private var itemViews: List<TextView> = emptyList()
    private var selectedIndex = 0

    // ---- API ----

    /** Short tap preview — тот же формат, что и long-press: одна "плитка" */
    fun showSingle(anchor: View, text: String) {
        hideAll()
        selectedIndex = 0
        val (row, items) = buildRow(listOf(text), selectedIndex)
        rowView = row
        itemViews = items

        val (w, h) = calcPopupSize(anchor, row)
        val pw = PopupWindow(row, w, h, false).apply {
            isClippingEnabled = false
            isOutsideTouchable = false
            elevation = dp(4).toFloat()
        }
        popup = pw
        showAboveAnchor(pw, anchor, w, h)
    }

    /** Если нужно — обновить текст одиночного превью (оставит формат прежним) */
    /*fun updateSingle(text: String) {
        if (itemViews.size == 1) itemViews[0].text = text
    }*/

    /** Long-press: полоса вариантов (если список пуст — показываем "один" из базового символа) */
    fun showMulti(anchor: View, optionsIn: List<String>, initialIndex: Int = 0) {
        hideAll()
        val options = if (optionsIn.isEmpty()) listOf("") else optionsIn
        selectedIndex = initialIndex.coerceIn(0, options.lastIndex)

        val (row, items) = buildRow(options, selectedIndex)
        rowView = row
        itemViews = items

        val (w, h) = calcPopupSize(anchor, row)
        val pw = PopupWindow(row, w, h, false).apply {
            isClippingEnabled = false
            isOutsideTouchable = false
            elevation = dp(4).toFloat()
        }
        popup = pw
        showAboveAnchor(pw, anchor, w, h)
    }

    /** дергать из ACTION_MOVE при long-press: подсветит ближайший айтем и вернёт индекс */
    fun selectByTouchX(anchor: View, rawX: Float): Int {
        val row = rowView ?: return selectedIndex
        val loc = IntArray(2); row.getLocationOnScreen(loc)
        val xLocal = (rawX - loc[0]).coerceIn(0f, row.width.toFloat())

        var best = selectedIndex
        var bestDist = Float.MAX_VALUE
        itemViews.forEachIndexed { idx, tv ->
            val cx = tv.left + tv.width / 2f
            val d = kotlin.math.abs(cx - xLocal)
            if (d < bestDist) { bestDist = d; best = idx }
        }
        itemViews.forEachIndexed { idx, tv -> tv.alpha = if (idx == best) 1f else 0.65f }
        selectedIndex = best
        return best
    }

    fun getSelected(): String? = itemViews.getOrNull(selectedIndex)?.text?.toString()

    fun hideAll() {
        popup?.dismiss(); popup = null
        rowView = null; itemViews = emptyList()
    }
}
