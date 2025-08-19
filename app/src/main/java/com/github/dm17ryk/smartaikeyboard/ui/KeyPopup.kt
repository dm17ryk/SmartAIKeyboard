package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R

/**
 * Лёгкий popup-оверлей БЕЗ PopupWindow — рисуем прям в контейнере клавиатуры.
 * - Никаких NPE из Window/DecorView.
 * - Точное позиционирование НАД якорем.
 * - Ширина может быть равна ширине всей клавиатуры.
 * - Оверлей не перехватывает тачи.
 */
class KeyPopup(private val context: Context) {

    private var overlayRoot: FrameLayout? = null
    private var bubbleView: View? = null

    private var options: List<String> = emptyList()
    private var selectionViews: List<TextView> = emptyList()
    private var selectedIdx: Int = 0

    fun hideAll() {
        val parent = overlayRoot
        bubbleView?.let { parent?.removeView(it) }
        bubbleView = null
        options = emptyList()
        selectionViews = emptyList()
        parent?.visibility = View.GONE
    }

    /** Полная очистка при пересборке контейнера. */
    fun detachFromParent() {
        hideAll()
        (overlayRoot?.parent as? ViewGroup)?.removeView(overlayRoot)
        overlayRoot = null
    }

    /** Узкий одиночный bubble над anchor. */
    fun showSingle(anchor: View, text: String) {
        val container = resolveContainer(anchor) ?: return
        ensureOverlay(container)

        container.post {
            val tv = TextView(context).apply {
                this.text = text
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(8), dp(16), dp(10))
                setBackgroundColor(0xEE222222.toInt())
            }
            tv.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.UNSPECIFIED
            )
            placeAboveAnchor(container, anchor, tv, tv.measuredWidth)
        }
    }

    /** Одиночный bubble во всю ширину клавиатуры, над anchor. */
    fun showSingleAbove(anchor: View, text: String) {
        val container = resolveContainer(anchor) ?: return
        ensureOverlay(container)

        container.post {
            val width = container.width.takeIf { it > 0 } ?: anchor.width
            val row = buildSingleRow(text, width)
            placeAboveAnchor(container, anchor, row, width)
        }
    }

    /** Три подписи (prev|curr|next) во всю ширину клавиатуры, над anchor. */
    fun showMultiAboveFullWidth(anchor: View, opts: List<String>, sel: Int) {
        val container = resolveContainer(anchor) ?: return
        ensureOverlay(container)

        options = opts
        selectedIdx = sel

        container.post {
            val width = container.width.takeIf { it > 0 } ?: anchor.width
            val row = buildMultiRow(opts, sel, width)
            placeAboveAnchor(container, anchor, row, width)
        }
    }

    /** Узкая multi-версия (совместимость). */
    fun showMulti(anchor: View, opts: List<String>, sel: Int) {
        val container = resolveContainer(anchor) ?: return
        ensureOverlay(container)

        options = opts
        selectedIdx = sel

        container.post {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setBackgroundColor(0xEE222222.toInt())
            }
            selectionViews = opts.mapIndexed { i, s ->
                TextView(context).apply {
                    text = s
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(18), dp(8), dp(18), dp(10))
                    setTextColor(if (i == sel) Color.WHITE else 0x88FFFFFF.toInt())
                    alpha = if (i == sel) 1.0f else 0.73f
                }.also {
                    row.addView(it, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ))
                }
            }
            row.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.UNSPECIFIED
            )
            placeAboveAnchor(container, anchor, row, row.measuredWidth)
        }
    }

    /** Выделение по X — равные зоны по ширине. */
    fun selectByTouchX(anchor: View, rawX: Float): Int {
        if (selectionViews.isEmpty()) return selectedIdx
        val container = resolveContainer(anchor)
        val width = (container?.width ?: anchor.width).coerceAtLeast(1)

        val contLoc = IntArray(2)
        (container ?: anchor).getLocationOnScreen(contLoc)
        val localX = rawX - contLoc[0]

        val zone = width / selectionViews.size
        val idx = (localX / zone).toInt().coerceIn(0, selectionViews.size - 1)
        setSelected(idx)
        return idx
    }

    fun setSelected(idx: Int) {
        if (selectionViews.isEmpty()) return
        selectedIdx = idx
        selectionViews.forEachIndexed { i, v ->
            v.setTextColor(if (i == idx) Color.WHITE else 0x88FFFFFF.toInt())
            v.alpha = if (i == idx) 1.0f else 0.73f
        }
    }

    fun getSelected(): String? = options.getOrNull(selectedIdx)

    // ---------- вёрстка ----------

    private fun buildSingleRow(text: String, width: Int): View {
        val tv = TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(12))
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xEE222222.toInt())
            layoutParams = LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ))
        }
    }

    private fun buildMultiRow(opts: List<String>, sel: Int, width: Int): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xEE222222.toInt())
            layoutParams = LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        selectionViews = opts.mapIndexed { i, s ->
            TextView(context).apply {
                text = s
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(18), dp(10), dp(18), dp(12))
                setTextColor(if (i == sel) Color.WHITE else 0x88FFFFFF.toInt())
                alpha = if (i == sel) 1.0f else 0.73f
            }.also {
                row.addView(it, LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ))
            }
        }
        return row
    }

    private fun placeAboveAnchor(container: ViewGroup, anchor: View, bubble: View, width: Int) {
        // измеряем, чтобы знать высоту
        bubble.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.UNSPECIFIED
        )
        val bubbleH = bubble.measuredHeight

        val contLoc = IntArray(2); container.getLocationOnScreen(contLoc)
        val anchLoc = IntArray(2); anchor.getLocationOnScreen(anchLoc)
        val anchorTopInContainer = anchLoc[1] - contLoc[1]
        val y = (anchorTopInContainer - bubbleH - dp(4)).coerceAtLeast(0)

        ensureOverlay(container)
        val overlay = overlayRoot ?: return
        overlay.visibility = View.VISIBLE

        bubbleView?.let { overlay.removeView(it) }
        bubbleView = bubble

        val lp = FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
            topMargin = y
            marginStart = 0
            marginEnd = 0
        }
        overlay.addView(bubble, lp)
    }

    private fun ensureOverlay(container: ViewGroup) {
        if (overlayRoot?.parent != container) {
            (overlayRoot?.parent as? ViewGroup)?.removeView(overlayRoot)
            overlayRoot = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
                setBackgroundColor(Color.TRANSPARENT)
                elevation = dp(12).toFloat()
            }
            container.addView(overlayRoot)
        }
        overlayRoot?.visibility = View.GONE
    }

    /** Ищем именно контейнер клавиатуры (R.id.keyboard_container). */
    private fun resolveContainer(anchor: View): ViewGroup? {
        val root = anchor.rootView
        (root.findViewById<View>(R.id.keyboard_container) as? ViewGroup)?.let { return it }

        var p = anchor.parent
        while (p is ViewGroup) {
            if (p.id == R.id.keyboard_container) return p
            p = p.parent
        }
        return anchor.parent as? ViewGroup
    }

    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()
}
