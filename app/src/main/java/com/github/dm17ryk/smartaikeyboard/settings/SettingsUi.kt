package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider

// Small view builders shared by the settings pages. Everything is built in code, no XML.

internal fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** A vertical column, the body of every page. */
internal fun Context.column(build: LinearLayout.() -> Unit = {}) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    build()
}

internal fun Context.title(text: String) = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
    setPadding(0, 0, 0, dp(12))
}

internal fun Context.section(text: String) = TextView(this).apply {
    this.text = text.uppercase()
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    letterSpacing = 0.08f
    setPadding(0, dp(24), 0, dp(8))
}

/** A smaller heading inside a section. */
internal fun Context.subheading(text: String) = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    setPadding(0, dp(10), 0, dp(6))
}

/** A short explanation under a setting. */
internal fun Context.note(text: String) = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    alpha = 0.75f
    setPadding(0, dp(2), 0, dp(8))
}

internal fun Context.row(vararg views: View) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    views.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }) }
}

internal fun Context.button(text: String, onClick: () -> Unit) = MaterialButton(this).apply {
    this.text = text
    setOnClickListener { onClick() }
}

internal fun Context.switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = MaterialSwitch(this).apply {
    text = label
    isChecked = checked
    setOnCheckedChangeListener { _, c -> onChange(c) }
}

internal fun Context.slider(label: String, range: IntRange, value: Int, unit: String, onChange: (Int) -> Unit): View {
    val caption = TextView(this)
    fun show(v: Int) { caption.text = "$label: $v$unit" }
    show(value)
    val slider = Slider(this).apply {
        valueFrom = range.first.toFloat()
        valueTo = range.last.toFloat()
        stepSize = 1f
        this.value = value.toFloat()
        addOnChangeListener { _, v, fromUser -> show(v.toInt()); if (fromUser) onChange(v.toInt()) }
    }
    return column {
        addView(caption)
        addView(slider)
    }
}

/** Moves a [slider] made above to [value] without calling its onChange (e.g. after a reset). */
internal fun View.setSlider(value: Int) {
    val slider = (this as? ViewGroup)?.getChildAt(1) as? Slider ?: return
    slider.value = value.toFloat().coerceIn(slider.valueFrom, slider.valueTo)
}

/** A row of exclusive choices; the picked one is filled. */
internal fun Context.choiceRow(labels: List<String>, selected: Int, onPick: (Int) -> Unit) = MaterialButtonToggleGroup(this).apply {
    isSingleSelection = true
    isSelectionRequired = true
    labels.forEachIndexed { i, label ->
        val b = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = label
            isAllCaps = false
        }
        addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (i == selected) check(b.id)
    }
    addOnButtonCheckedListener { _, id, checked -> if (checked) onPick(indexOfChild(findViewById(id))) }
}

/** A thin rounded outline, readable on light and dark backgrounds. */
internal fun Context.outline(color: Int = OUTLINE, widthDp: Int = 1) = GradientDrawable().apply {
    cornerRadius = dp(14).toFloat()
    setStroke(dp(widthDp), color)
}

/** Two cells per row; an odd last cell keeps its half width. */
internal fun Context.twoColumns(cells: List<View>) = column {
    cells.chunked(2).forEach { pair ->
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        pair.forEach { row.addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }) }
        if (pair.size == 1) row.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}

/** Mid-grey with low alpha: visible on both the light and the dark system theme. */
internal const val OUTLINE = 0x40888888
