package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * The Translate & style panel shown in place of the keys (#127, #133, #137): a row of target languages,
 * a row of tasks (Fix errors, Punctuation, then the styles; a tap selects one), the answer as it streams
 * in, where it runs, and a bottom bar with ABC, Undo, Add, Insert and the main action (Translate / Fix /
 * Rewrite, Stop while running). The panel only shows things; StylePanelController decides.
 */
class StylePanelView(context: Context) : LinearLayout(context) {

    var onAbc: () -> Unit = {}
    var onTarget: (Int) -> Unit = {}
    var onStyle: (Int) -> Unit = {}
    /** The main button: run the chosen task, or stop it while it runs. */
    var onAction: () -> Unit = {}
    var onUndo: () -> Unit = {}
    var onAdd: () -> Unit = {}
    var onInsert: () -> Unit = {}
    /** Plays the tap vibration if the keyboard's vibration is on. */
    var feedback: (View) -> Unit = {}

    private var textColor = 0xFFE0E0E0.toInt()
    private var hintColor = 0xFF9E9E9E.toInt()
    private var accent = 0xFF4FC3F7.toInt()
    private var accentText = 0xFF000000.toInt()

    private val targetRow = chipRow()
    private val styleRow = chipRow()
    private val targetChips = ArrayList<TextView>()
    private val styleChips = ArrayList<TextView>()
    private var selectedTarget = 0
    private var selectedStyle = -1

    private val answer = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setPadding(dp(12), dp(6), dp(12), dp(6))
    }
    private var answerIsHint = true
    private val answerScroll = ScrollView(context).apply {
        overScrollMode = OVER_SCROLL_NEVER
        addView(answer, ViewGroup.LayoutParams(MATCH, WRAP))
    }
    private val status = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(12), 0, dp(12), 0)
        gravity = Gravity.CENTER_VERTICAL
    }

    private val abc = barButton("ABC", "Back to letters") { onAbc() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private val action = barButton("Fix", "Fix") { onAction() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private val undo = barButton("Undo", "Undo the last insert") { onUndo() }
    private val add = barButton("Add", "Add the answer after the text") { onAdd() }
    private val insert = barButton("Insert", "Replace the text with the answer") { onInsert() }

    init {
        orientation = VERTICAL
        addView(scroller(targetRow), LayoutParams(MATCH, dp(ROW_DP)))
        addView(scroller(styleRow), LayoutParams(MATCH, dp(ROW_DP)))
        addView(answerScroll, LayoutParams(MATCH, 0, 1f))
        addView(status, LayoutParams(MATCH, dp(STATUS_DP)))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(abc, LayoutParams(dp(56), MATCH))
            addView(View(context), LayoutParams(0, MATCH, 1f))
            for (b in listOf(undo, add, insert, action)) addView(b, LayoutParams(WRAP, MATCH))
        }
        addView(bar, LayoutParams(MATCH, dp(BAR_DP)))
        setActions(running = false, actionLabel = "Fix", canApply = false, canUndo = false)
    }

    fun setTargets(labels: List<String>, selected: Int) {
        fillChips(targetRow, targetChips, labels) { onTarget(it) }
        selectTarget(selected)
    }

    fun setStyles(labels: List<String>, selected: Int) {
        fillChips(styleRow, styleChips, labels) { onStyle(it) }
        selectStyle(selected)
    }

    fun selectTarget(index: Int) {
        selectedTarget = index
        refreshChips()
    }

    fun selectStyle(index: Int) {
        selectedStyle = index
        refreshChips()
    }

    /** The answer so far; [hint] shows a note in the hint color instead (what will be rewritten, a problem). */
    fun showAnswer(text: String, hint: Boolean = false) {
        answerIsHint = hint
        answer.text = text
        answer.setTextColor(if (hint) hintColor else textColor)
        if (hint) answerScroll.scrollTo(0, 0) else answerScroll.post { answerScroll.fullScroll(View.FOCUS_DOWN) }
    }

    fun showStatus(text: String) {
        status.text = text
    }

    /**
     * Which bar buttons work now. The main button shows [actionLabel] (Translate, Fix or Rewrite), or Stop
     * while the model writes; Undo shows only when it can work.
     */
    fun setActions(running: Boolean, actionLabel: String, canApply: Boolean, canUndo: Boolean) {
        action.text = if (running) "Stop" else actionLabel
        action.contentDescription = action.text
        enable(add, canApply && !running)
        enable(insert, canApply && !running)
        enable(undo, canUndo && !running)
        undo.visibility = if (canUndo) VISIBLE else GONE
    }

    fun applyTheme(theme: KeyboardTheme) {
        setBackgroundColor(theme.deck)
        textColor = theme.stripText
        hintColor = theme.hint
        accent = theme.accent.top
        accentText = theme.accent.legend
        answer.setTextColor(if (answerIsHint) hintColor else textColor)
        status.setTextColor(hintColor)
        for (b in listOf(abc, undo, add, insert)) b.setTextColor(textColor)
        // The main action is the one filled button, so it is clear what to press.
        action.setTextColor(accentText)
        action.background = InsetDrawable(
            GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(accent) },
            dp(4), dp(5), dp(6), dp(5),
        )
        refreshChips()
    }

    private fun fillChips(row: LinearLayout, chips: MutableList<TextView>, labels: List<String>, action: (Int) -> Unit) {
        row.removeAllViews()
        chips.clear()
        labels.forEachIndexed { i, label ->
            val chip = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(12), 0, dp(12), 0)
                isFocusable = false
                setOnClickListener { feedback(it); action(i) }
            }
            chips += chip
            row.addView(chip, LayoutParams(WRAP, MATCH))
        }
    }

    private fun refreshChips() {
        targetChips.forEachIndexed { i, c -> paintChip(c, i == selectedTarget) }
        styleChips.forEachIndexed { i, c -> paintChip(c, i == selectedStyle) }
    }

    private fun paintChip(chip: TextView, on: Boolean) {
        chip.setTextColor(if (on) accentText else textColor)
        chip.background = InsetDrawable(
            GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                if (on) setColor(accent) else setStroke(dp(1), hintColor)
            },
            dp(3), dp(5), dp(3), dp(5),
        )
    }

    private fun enable(b: TextView, on: Boolean) {
        b.isEnabled = on
        b.alpha = if (on) 1f else DISABLED_ALPHA
    }

    private fun chipRow() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), 0, dp(6), 0)
    }

    private fun scroller(row: LinearLayout) = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(row, ViewGroup.LayoutParams(WRAP, MATCH))
    }

    private fun barButton(label: String, description: String, onTap: () -> Unit) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(12), 0, dp(12), 0)
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); onTap() }
    }

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()

    private companion object {
        const val ROW_DP = 40
        const val STATUS_DP = 20
        const val BAR_DP = 44
        const val DISABLED_ALPHA = 0.35f
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
