package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * The row above the keys while no word is being typed: emoji, settings and hide-keyboard buttons.
 * While a word is typed the suggestion strip takes its place.
 */
class ToolbarView(context: Context) : LinearLayout(context) {

    var onEmoji: () -> Unit = {}
    var onSettings: () -> Unit = {}
    var onHide: () -> Unit = {}
    /** Plays the tap vibration if the keyboard's vibration is on. */
    var feedback: (View) -> Unit = {}

    private var iconColor = 0xFFE0E0E0.toInt()
    private var accent = 0xFF4FC3F7.toInt()
    private var accentIcon = 0xFF000000.toInt()
    private var emojiActive = false

    private val emoji = button(R.drawable.ic_tb_emoji, "Emoji") { onEmoji() }
    private val settings = button(R.drawable.ic_tb_settings, "Keyboard settings") { onSettings() }
    private val hide = button(R.drawable.ic_tb_hide, "Hide keyboard") { onHide() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
        addView(emoji, buttonParams())
        addView(settings, buttonParams())
        addView(View(context), LayoutParams(0, 1, 1f))
        addView(hide, buttonParams())
        refresh()
    }

    fun applyTheme(theme: KeyboardTheme) {
        setBackgroundColor(theme.deck)
        iconColor = theme.stripText
        accent = theme.accent.top
        accentIcon = theme.accent.legend
        refresh()
    }

    /** Highlights the emoji button while the emoji panel is open. */
    fun setEmojiActive(active: Boolean) {
        emojiActive = active
        refresh()
    }

    private fun refresh() {
        for (b in listOf(emoji, settings, hide)) {
            val on = b === emoji && emojiActive
            b.imageTintList = ColorStateList.valueOf(if (on) accentIcon else iconColor)
            b.background = if (on) InsetDrawable(
                GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(accent) }, dp(2), dp(5), dp(2), dp(5),
            ) else null
        }
    }

    private fun button(icon: Int, description: String, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); action() }
    }

    private fun buttonParams() = LayoutParams(dp(52), LayoutParams.MATCH_PARENT)

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()
}
