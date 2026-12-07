package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Three suggestion slots above the keys. The highlighted slot is what the space key will commit.
 * With no word being typed it can show a short status line instead (for example while loading).
 */
class SuggestionStripView(context: Context) : LinearLayout(context) {

    data class Item(val text: String, val label: String = text, val highlighted: Boolean = false)

    var onPick: (Item) -> Unit = {}

    private val slots: List<TextView>
    private val dividers = ArrayList<View>()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(BACKGROUND)
        slots = (0 until SLOTS).map { i ->
            if (i > 0) {
                val divider = View(context).apply { setBackgroundColor(DIVIDER) }
                dividers += divider
                addView(divider, LayoutParams(dp(1), dp(20)))
            }
            TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(dp(4), 0, dp(4), 0)
                isFocusable = false
            }.also { addView(it, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)) }
        }
        show(emptyList())
    }

    fun show(items: List<Item>) {
        slots.forEachIndexed { i, tv ->
            val item = items.getOrNull(i)
            tv.text = item?.label ?: ""
            tv.setTextColor(if (item?.highlighted == true) ACCENT else TEXT)
            tv.typeface = if (item?.highlighted == true) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            if (item != null) tv.setOnClickListener { onPick(item) } else tv.setOnClickListener(null)
            tv.isClickable = item != null
        }
        dividers.forEach { it.visibility = if (items.size > 1) VISIBLE else INVISIBLE }
    }

    /** A single informational line in the middle of the strip (not clickable). */
    fun showStatus(text: String) {
        slots.forEach { it.text = ""; it.setOnClickListener(null); it.isClickable = false }
        slots[1].text = text
        slots[1].setTextColor(STATUS)
        slots[1].typeface = Typeface.DEFAULT
        dividers.forEach { it.visibility = INVISIBLE }
    }

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()

    private companion object {
        const val SLOTS = 3
        const val BACKGROUND = 0xFF161616.toInt()
        const val DIVIDER = 0xFF3A3A3A.toInt()
        const val TEXT = 0xFFE0E0E0.toInt()
        const val ACCENT = 0xFF4FC3F7.toInt()
        const val STATUS = 0xFF9E9E9E.toInt()
    }
}
