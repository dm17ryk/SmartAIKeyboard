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
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * Type for the Translate panel (#149): while the user types a new text on the keys, this line above them
 * shows it, in place of the suggestions. The field is not touched. Cancel goes back to the panel with the
 * old text; Translate (or Enter) goes back and translates the typed one.
 */
class TranslateInputBar(context: Context) : LinearLayout(context) {

    var onCancel: () -> Unit = {}
    var onDone: () -> Unit = {}
    var feedback: (View) -> Unit = {}

    private var textColor = 0xFFE0E0E0.toInt()
    private var hintColor = 0xFF9E9E9E.toInt()

    private val cancel = button("✕", "Cancel typing") { onCancel() }
    private val pair = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        setPadding(0, 0, dp(8), 0)
    }
    private val text = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        // The end of the text, where the user types, stays in sight.
        ellipsize = TextUtils.TruncateAt.START
    }
    private val done = button("Translate", "Translate the typed text") { onDone() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private var typed = ""

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // Over the suggestions: it takes the touches meant for them.
        isClickable = true
        addView(cancel, LayoutParams(dp(40), MATCH))
        addView(pair, LayoutParams(WRAP, MATCH))
        addView(text, LayoutParams(0, MATCH, 1f))
        addView(done, LayoutParams(WRAP, MATCH))
        show("", "")
    }

    /** The typed text with a cursor at its end, and the pair it is for ("EN → RU"). */
    fun show(typed: String, pairLabel: String) {
        this.typed = typed
        pair.text = pairLabel
        text.text = if (typed.isEmpty()) "Type the text to translate" else "$typed▏"
        text.setTextColor(if (typed.isEmpty()) hintColor else textColor)
    }

    fun applyTheme(theme: KeyboardTheme) {
        setBackgroundColor(theme.deck)
        textColor = theme.stripText
        hintColor = theme.hint
        cancel.setTextColor(textColor)
        pair.setTextColor(hintColor)
        done.setTextColor(theme.accent.legend)
        done.background = InsetDrawable(
            GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(theme.accent.top) },
            dp(4), dp(4), dp(4), dp(4),
        )
        text.setTextColor(if (typed.isEmpty()) hintColor else textColor)
    }

    private fun button(label: String, description: String, onTap: () -> Unit) = TextView(context).apply {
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
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
