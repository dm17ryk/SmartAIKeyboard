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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * The Fix & style panel shown in place of the keys (#127, #133, #137): two drop-down buttons at the top,
 * the answer language and the style (#207), each opening its menu over the rest of the panel; under
 * them the answer as it streams in, where it runs, and a bottom bar with ABC, Undo, Add, Insert and the
 * main action (Translate / Fix / Rewrite, Stop while running). An open menu closes on its Close, on its
 * button tapped again, and on Back. The panel only shows things; StylePanelController decides.
 */
class StylePanelView(context: Context) : LinearLayout(context) {

    /** Which drop-down is open. */
    enum class Menu { LANGUAGE, STYLE }

    var onAbc: () -> Unit = {}
    /** A drop-down button was tapped: it opens its menu, or closes it when open. */
    var onMenuButton: (Menu) -> Unit = {}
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

    private val languageButton = dropButton(context.getString(R.string.style_language_desc)) { onMenuButton(Menu.LANGUAGE) }
    private val styleButton = dropButton(context.getString(R.string.style_style_desc)) { onMenuButton(Menu.STYLE) }

    /** The menu the controller fills; open over the answer. */
    val menu = DropMenuView(context).also { m ->
        m.visibility = GONE
        m.feedback = { feedback(it) }
    }
    /** Which menu is open; null when none is. */
    var openMenu: Menu? = null
        private set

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

    /** The answer, the status line and the bar: under an open menu. */
    private val content = LinearLayout(context).apply { orientation = VERTICAL }

    private val abc = barButton("ABC", "Back to letters") { onAbc() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private val action = barButton("Fix", "Fix") { onAction() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private val undo = barButton("Undo", "Undo the last insert") { onUndo() }
    private val add = barButton("Add", "Add the answer after the text") { onAdd() }
    private val insert = barButton("Insert", "Replace the text with the answer") { onInsert() }

    init {
        orientation = VERTICAL
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            addView(languageButton, LayoutParams(0, MATCH, 1f))
            addView(styleButton, LayoutParams(0, MATCH, 1f))
        }, LayoutParams(MATCH, dp(ROW_DP)))
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(abc, LayoutParams(dp(56), MATCH))
            addView(View(context), LayoutParams(0, MATCH, 1f))
            for (b in listOf(undo, add, insert, action)) addView(b, LayoutParams(WRAP, MATCH))
        }
        content.addView(answerScroll, LayoutParams(MATCH, 0, 1f))
        content.addView(status, LayoutParams(MATCH, dp(STATUS_DP)))
        content.addView(bar, LayoutParams(MATCH, dp(BAR_DP)))
        // An open menu takes everything under the buttons, so it shows as many lines as it can.
        addView(FrameLayout(context).apply {
            addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(menu, FrameLayout.LayoutParams(MATCH, MATCH))
        }, LayoutParams(MATCH, 0, 1f))
        setActions(running = false, actionLabel = "Fix", canApply = false, canUndo = false)
    }

    /** The two buttons: "Same language ▾", "Fix errors ▾". */
    fun setChoices(languageLabel: String, styleLabel: String) {
        languageButton.text = "$languageLabel  ▾"
        styleButton.text = "$styleLabel  ▾"
    }

    /** Opens [which] over the answer; the controller has filled [menu] just before. */
    fun showMenu(which: Menu) {
        openMenu = which
        menu.visibility = VISIBLE
        content.visibility = INVISIBLE
        paintButtons()
    }

    fun hideMenu() {
        openMenu = null
        menu.visibility = GONE
        content.visibility = VISIBLE
        paintButtons()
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
        menu.applyColors(textColor, hintColor, accent, accentText)
        paintButtons()
    }

    /** A drop-down button: outlined; the one whose menu is open in the accent color. */
    private fun paintButtons() {
        for ((button, which) in listOf(languageButton to Menu.LANGUAGE, styleButton to Menu.STYLE)) {
            val open = openMenu == which
            button.setTextColor(textColor)
            button.background = InsetDrawable(
                GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(if (open) 2 else 1), if (open) accent else hintColor)
                },
                dp(3), dp(5), dp(3), dp(5),
            )
        }
    }

    private fun enable(b: TextView, on: Boolean) {
        b.isEnabled = on
        b.alpha = if (on) 1f else DISABLED_ALPHA
    }

    private fun dropButton(description: String, onTap: () -> Unit) = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(10), 0, dp(10), 0)
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); onTap() }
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
        const val ROW_DP = 44
        const val STATUS_DP = 20
        const val BAR_DP = 44
        const val DISABLED_ALPHA = 0.35f
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
