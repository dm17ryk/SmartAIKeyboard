package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.roundToInt
import androidx.core.graphics.drawable.toDrawable

class LangSwipeBubble(private val context: Context) {

    // dp() опирается на context, чтобы не падать до инициализации root
    private val dm = context.resources.displayMetrics
    private fun dp(value: Float): Int = (value * dm.density).roundToInt()

    private val popup = PopupWindow(context)
    private val root: LinearLayout
    private val left: TextView
    private val center: TextView
    private val right: TextView

    init {
        root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            // отступы внутри бабла
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            // фон как у обычных баблов
            background = GradientDrawable().apply {
                setColor(0xCC2B2B2B.toInt())
                cornerRadius = dp(12f).toFloat()
            }
        }

        fun mkLabel(sizeSp: Float, alpha: Float, bold: Boolean) = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            textSize = sizeSp
            setTextColor(Color.WHITE)
            this.alpha = alpha
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }

        left = mkLabel(18f, 0.85f, false)
        center = mkLabel(22f, 1.00f, true)
        right = mkLabel(18f, 0.85f, false)

        root.addView(left)
        root.addView(center)
        root.addView(right)

        popup.contentView = root
        popup.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        popup.isFocusable = false
        popup.isOutsideTouchable = false
        // ВАЖНО: чтобы можно было центрировать бабл шириной > anchor.width
        popup.isClippingEnabled = false
        popup.inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
        popup.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        popup.width = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.height = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.elevation = dp(2f).toFloat()
    }

    fun setLabels(prev: String, current: String, next: String) {
        // В бабле стрелки НЕ нужны — можно передавать чистые имена.
        // Сейчас не запрещаю — вы их добавляете в refreshBubble(), оставим как есть для шага 1.
        left.text = prev
        center.text = current
        right.text = next
    }

    /**
     * Показ бабла строго НАД клавишей пробела.
     * Ширина — по ширине корня клавиатуры (anchor.rootView).
     * Позиционирование — через showAsDropDown(anchor, xOff, yOff), как в KeyPopup.
     */
    fun showAboveCentered(anchor: View) {
        val keyboardRoot = anchor.rootView

        // 1) ширина бабла = ширине клавиатуры
        val width = when {
            keyboardRoot.width > 0 -> keyboardRoot.width
            keyboardRoot.measuredWidth > 0 -> keyboardRoot.measuredWidth
            else -> context.resources.displayMetrics.widthPixels
        }

        // 2) заранее измеряем контент на нужную ширину, чтобы получить реальную высоту
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        root.measure(wSpec, hSpec)
        val height = root.measuredHeight

        // 3) вычисляем смещения относительно anchor, чтобы левый край бабла совпал с левым краем клавиатуры
        val anchorXY = IntArray(2)
        val rootXY = IntArray(2)
        anchor.getLocationOnScreen(anchorXY)
        keyboardRoot.getLocationOnScreen(rootXY)

        // левый край бабла = левому краю клавиатуры
        val xOff = (rootXY[0] - anchorXY[0])
        // НАД anchor: -(высота anchor + высота бабла + небольшой зазор)
        val yOff = -(anchor.height + height + dp(6f))

        if (!popup.isShowing) {
            popup.width = width
            popup.height = ViewGroup.LayoutParams.WRAP_CONTENT
            // showAsDropDown — как в KeyPopup.showAboveAnchor(...)
            popup.showAsDropDown(anchor, xOff, yOff)
        } else {
            popup.update(anchor, xOff, yOff, width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    /**
     * Горизонтальная «прокрутка» внутри фиксированного бабла.
     * Бабл остаётся на месте; двигаем содержимое.
     */
    fun offsetCenter(dx: Float) {
        left.translationX = dx
        center.translationX = dx
        right.translationX = dx
    }

    fun dismiss() {
        if (popup.isShowing) {
            popup.dismiss()
            left.translationX = 0f
            center.translationX = 0f
            right.translationX = 0f
        }
    }

    val isShowing: Boolean get() = popup.isShowing
}
