package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Клавиша пробела с левой/правой стрелкой и центральной меткой языка.
 * Смещение метки — через translationX (никаких .z / getZ()).
 */
class SpaceBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val dm = resources.displayMetrics
    private fun dp(v: Float) = (v * dm.density).roundToInt()

    private val left = TextView(context).apply {
        text = "◀"
        setTextColor(0xFF84C1FF.toInt())
        textSize = 16f
        gravity = Gravity.CENTER
        setSingleLine(true)
    }
    private val center = TextView(context).apply {
        text = "" // метка языка придёт снаружи
        setTextColor(Color.WHITE)
        textSize = 18f
        gravity = Gravity.CENTER
        setSingleLine(true)
        isAllCaps = false
    }
    private val right = TextView(context).apply {
        text = "▶"
        setTextColor(0xFF84C1FF.toInt())
        textSize = 16f
        gravity = Gravity.CENTER
        setSingleLine(true)
    }

    // «охранные поля» под стрелки, чтобы центр не заезжал на них
    private val guardPx = dp(18f)
    private var maxOffset = 0f

    init {
        isClickable = true
        isFocusable = false
        clipToPadding = false
        clipChildren = false
        // Расположение: стрелки по краям, центр — между ними c маргинами
        addView(left, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.START or Gravity.CENTER_VERTICAL))
        addView(right, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.END or Gravity.CENTER_VERTICAL))
        addView(center, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER).apply {
            leftMargin = guardPx
            rightMargin = guardPx
        })
        post { recomputeMaxOffset() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeMaxOffset()
    }

    private fun recomputeMaxOffset() {
        // Доступная ширина без «охранных полей» слева/справа
        val usable = (width - paddingLeft - paddingRight - guardPx * 2).coerceAtLeast(0)
        // Смещение ограничим половиной usable, чуть меньше, чтобы не упираться
        maxOffset = usable * 0.45f
    }

    /** Установить полное имя языка в центр */
    fun setLanguageName(name: String) {
        center.text = name
    }

    /** Смещение метки языка (px), безопасно — только translationX */
    fun offsetLabel(dx: Float) {
        val clamped = dx.coerceIn(-maxOffset, maxOffset)
        center.translationX = clamped
    }

    /** Перегрузка на Int для совместимости со старым кодом */
    fun offsetLabel(dx: Int) = offsetLabel(dx.toFloat())

    /** Сброс метки в центр */
    fun resetOffset() {
        center.translationX = 0f
    }

    /** Показать/скрыть стрелки (если когда-то понадобится) */
    fun setArrowsVisible(visible: Boolean) {
        val v = if (visible) View.VISIBLE else View.INVISIBLE
        left.visibility = v
        right.visibility = v
    }
}
