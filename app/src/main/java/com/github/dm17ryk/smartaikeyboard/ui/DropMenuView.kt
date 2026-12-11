package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R

/**
 * A drop-down list for a panel (#207): a header with the title, an optional search field and Close, and
 * a scrolling list of lines, some of them group headings. It opens over the middle of the panel, like the
 * Translate panel's language menu (#165, #198). Lines start at the start side, so the list reads right in
 * a right-to-left layout too. It only shows things; the panel's controller decides. It is also the list
 * of the shared drop-down control ([DropDown], #236).
 */
class DropMenuView(context: Context) : LinearLayout(context) {

    /** One line: a [heading] is a group title that cannot be picked; an [indent]ed line sits under one. */
    data class Line(val label: String, val heading: Boolean = false, val indent: Boolean = false)

    /** A line was tapped, by its index in the list given to [show]. */
    var onPick: (Int) -> Unit = {}
    var onClose: () -> Unit = {}
    /** The search field was tapped: the keys type the query. */
    var onSearch: () -> Unit = {}
    var onSearchClear: () -> Unit = {}
    var feedback: (View) -> Unit = {}

    private var textColor = 0xFFE0E0E0.toInt()
    private var hintColor = 0xFF9E9E9E.toInt()
    private var accent = 0xFF4FC3F7.toInt()
    private var accentText = 0xFF000000.toInt()

    private val title = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPaddingRelative(dp(12), 0, dp(8), 0)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
    }
    /** Looks like a text field; the keys type into it through the typing line, never into the app's field. */
    private val search = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textAlignment = TEXT_ALIGNMENT_VIEW_START
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPaddingRelative(dp(10), 0, dp(10), 0)
        contentDescription = context.getString(R.string.translate_search_desc)
        isFocusable = false
        setOnClickListener { feedback(it); onSearch() }
    }
    private val spacer = View(context)
    private val clear = button("✕", context.getString(R.string.translate_search_clear)) { onSearchClear() }
    private val close = button(context.getString(R.string.menu_close), context.getString(R.string.menu_close_desc)) { onClose() }
    private var query: String? = null
    private val list = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply {
        overScrollMode = OVER_SCROLL_NEVER
        addView(list, ViewGroup.LayoutParams(MATCH, WRAP))
    }
    private val rows = ArrayList<TextView>()
    private var lines = emptyList<Line>()
    private var selected = -1

    init {
        orientation = VERTICAL
        // Over the text under it: touches between the lines must not reach it.
        isClickable = true
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LayoutParams(WRAP, MATCH))
            addView(search, LayoutParams(0, MATCH, 1f).apply { setMargins(0, dp(4), 0, dp(4)) })
            addView(spacer, LayoutParams(0, MATCH, 1f))
            addView(clear, LayoutParams(WRAP, MATCH))
            addView(close, LayoutParams(WRAP, MATCH))
        }, LayoutParams(MATCH, dp(HEADER_DP)))
        addView(scroll, LayoutParams(MATCH, 0, 1f))
    }

    /**
     * Shows [lines] under [title], [selected] marked and in sight. [query] is what the search field holds;
     * null: the list has no search field. A search with no line left says so.
     */
    fun show(title: String, lines: List<Line>, selected: Int, query: String?) {
        this.title.text = title
        this.query = query
        this.lines = lines
        this.selected = selected
        search.visibility = if (query == null) GONE else VISIBLE
        spacer.visibility = if (query == null) VISIBLE else GONE
        clear.visibility = if (query.isNullOrEmpty()) GONE else VISIBLE
        paintSearch()
        list.removeAllViews()
        rows.clear()
        if (lines.isEmpty() && !query.isNullOrEmpty()) {
            list.addView(text(context.getString(R.string.translate_search_none, query), START_DP, hintColor), LayoutParams(MATCH, dp(ROW_DP)))
        }
        lines.forEachIndexed { i, line ->
            val row = if (line.heading) heading(line.label) else item(line, i)
            rows += row
            list.addView(row, LayoutParams(MATCH, dp(if (line.heading) HEADING_DP else ROW_DP)))
        }
        paintRows()
        scroll.post {
            val target = rows.getOrNull(selected) ?: return@post scroll.scrollTo(0, 0)
            scroll.scrollTo(0, maxOf(0, target.top - dp(ROW_DP)))
        }
    }

    fun applyColors(text: Int, hint: Int, accent: Int, accentText: Int) {
        textColor = text
        hintColor = hint
        this.accent = accent
        this.accentText = accentText
        title.setTextColor(hint)
        clear.setTextColor(text)
        close.setTextColor(text)
        paintSearch()
        paintRows()
    }

    /** The search field: the query, or its hint. */
    private fun paintSearch() {
        val q = query.orEmpty()
        search.text = if (q.isEmpty()) "🔍  " + context.getString(R.string.translate_search_hint) else "🔍  $q"
        search.setTextColor(if (q.isEmpty()) hintColor else textColor)
        search.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), hintColor)
        }
    }

    private fun paintRows() {
        rows.forEachIndexed { i, row ->
            val line = lines.getOrNull(i) ?: return@forEachIndexed
            if (line.heading) {
                row.setTextColor(hintColor)
                return@forEachIndexed
            }
            row.setTextColor(if (i == selected) accentText else textColor)
            row.background = if (i == selected) GradientDrawable().apply { setColor(accent) } else null
        }
    }

    private fun heading(label: String) = text(label, START_DP, hintColor).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.BOTTOM or Gravity.START
        setPaddingRelative(dp(START_DP), 0, dp(START_DP), dp(4))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    private fun item(line: Line, index: Int) = text(line.label, if (line.indent) INDENT_DP else START_DP, textColor).apply {
        isFocusable = false
        setOnClickListener { feedback(it); onPick(index) }
    }

    private fun text(label: String, startDp: Int, color: Int) = TextView(context).apply {
        text = label
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textAlignment = TEXT_ALIGNMENT_VIEW_START
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPaddingRelative(dp(startDp), 0, dp(START_DP), 0)
    }

    private fun button(label: String, description: String, onTap: () -> Unit) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(12), 0, dp(12), 0)
        maxLines = 1
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); onTap() }
    }

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()

    private companion object {
        /** The header and the lines are at least as high as a finger needs (#236). */
        const val HEADER_DP = 48
        const val ROW_DP = 48
        const val HEADING_DP = 32
        const val START_DP = 16
        const val INDENT_DP = 32
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
