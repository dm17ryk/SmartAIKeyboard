package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider

// Small view builders shared by the settings pages. Everything is built in code, no XML.

internal fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** The phone's language runs right to left (Hebrew, Arabic, Persian...): the screen is mirrored. */
internal val Context.isRtl: Boolean get() = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

/**
 * A field the user types in. The rest of the screen runs the way the phone's language does (see
 * SettingsActivity), but typed text runs the way its own first letter does, so English typed on a
 * Hebrew phone keeps its period at the end; without a letter, it follows the screen. Like the rest of
 * the screen, it starts at the screen's start side.
 */
internal fun <T : EditText> T.typedText(): T = apply {
    textDirection = View.TEXT_DIRECTION_FIRST_STRONG
    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
}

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

/** A tappable row: glyph, title, one-line description and a chevron (settings categories, help links). */
internal fun Context.navRow(glyph: String, title: String, description: String, onClick: () -> Unit): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(12))
    background = outline()
    foreground = TypedValue().let {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        context.getDrawable(it.resourceId)
    }
    addView(TextView(context).apply {
        text = glyph
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
    }, LinearLayout.LayoutParams(dp(44), WRAP_CONTENT).apply { marginEnd = dp(12) })
    addView(column {
        addView(TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        addView(TextView(context).apply {
            text = description
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            alpha = 0.7f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    addView(TextView(context).apply {
        // Points the way the row leads, to the screen's end side: left on a right-to-left screen.
        // Pinned left to right, so the glyph is never mirrored a second time by the text's direction.
        text = if (context.isRtl) "‹" else "›"
        textDirection = View.TEXT_DIRECTION_LTR
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        alpha = 0.5f
    })
    contentDescription = "$title. $description"
    setOnClickListener { onClick() }
}

/** Full width with a gap under it, for a list of [navRow]s. */
internal fun navRowParams(ctx: Context) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = ctx.dp(8) }

/** Mid-grey with low alpha: visible on both the light and the dark system theme. */
internal const val OUTLINE = 0x40888888
