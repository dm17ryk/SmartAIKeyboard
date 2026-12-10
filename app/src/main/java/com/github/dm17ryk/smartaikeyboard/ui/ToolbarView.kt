package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.ime.Tool
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * The row above the keys while no word is being typed (#80): the tools button (a grid, opens every tool,
 * #24), the tools pinned to the bar, the last copied text as a chip to paste, and the hide-keyboard
 * button. While a word is typed the suggestion strip takes its place.
 */
class ToolbarView(context: Context) : LinearLayout(context) {

    /** The grid button: open or close the tools panel. */
    var onTools: () -> Unit = {}
    /** A pinned tool was tapped. */
    var onTool: (Tool) -> Unit = {}
    var onHide: () -> Unit = {}
    /** The clipboard chip was tapped: paste the last copied text. */
    var onPasteClip: () -> Unit = {}
    /** Plays the tap vibration if the keyboard's vibration is on. */
    var feedback: (View) -> Unit = {}

    private var iconColor = 0xFFE0E0E0.toInt()
    private var accent = 0xFF4FC3F7.toInt()
    private var accentIcon = 0xFF000000.toInt()

    private var pinned = emptyList<Tool>()
    /** The tool whose panel is open (highlighted), or null. */
    private var active: Tool? = null
    private var toolsOpen = false
    private var aiVisible = true

    private val tools = button(R.drawable.ic_tb_tools, "All tools") { onTools() }
    private val pins = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val pinButtons = HashMap<Tool, ImageView>()
    private val hide = button(R.drawable.ic_tb_hide, "Hide keyboard") { onHide() }

    /** The last copied text, in the middle; one tap pastes it. Hidden when there is none. */
    private val clip = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(12), 0, dp(12), 0)
        isFocusable = false
        visibility = INVISIBLE
        setOnClickListener { feedback(it); onPasteClip() }
    }

    /** The emoji for the word just typed (#42), before Hide; one tap puts it after the word. Gone when there is none. */
    private val emoji = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        isFocusable = false
        visibility = GONE
        setOnClickListener { feedback(it); onEmoji(text.toString()) }
    }

    /** The emoji chip was tapped. */
    var onEmoji: (String) -> Unit = {}

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
        addView(tools, buttonParams())
        addView(pins, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(clip, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(emoji, buttonParams())
        addView(hide, buttonParams())
        refresh()
    }

    /** Shows [text] as the emoji chip for the word just typed, or takes it away when null. */
    fun showEmoji(text: String?) {
        emoji.text = text.orEmpty()
        emoji.contentDescription = text?.let { "Add emoji $it" }
        emoji.visibility = if (text == null) GONE else VISIBLE
    }

    /** The tools pinned to the bar, in their order. */
    fun setPinned(tools: List<Tool>) {
        if (tools == pinned) return
        pinned = tools
        pins.removeAllViews()
        pinButtons.clear()
        for (tool in tools) {
            val b = button(tool.icon, tool.label) { onTool(tool) }
            pinButtons[tool] = b
            pins.addView(b, buttonParams())
        }
        refresh()
    }

    /** Highlights the pinned [tool] whose panel is open (or none), and the grid button while the tools panel is open. */
    fun setActive(tool: Tool?, toolsPanelOpen: Boolean) {
        active = tool
        toolsOpen = toolsPanelOpen
        refresh()
    }

    /** Hides the AI tools (styles, Translate) in password and private fields: their text never goes to them. */
    fun setAiVisible(visible: Boolean) {
        aiVisible = visible
        refresh()
    }

    fun applyTheme(theme: KeyboardTheme) {
        setBackgroundColor(theme.deck)
        iconColor = theme.stripText
        accent = theme.accent.top
        accentIcon = theme.accent.legend
        refresh()
    }

    /** Shows the clipboard chip with [label], or hides it when [label] is null. */
    fun showClip(label: String?) {
        clip.text = label.orEmpty()
        clip.contentDescription = label?.let { "Paste: $it" }
        clip.visibility = if (label == null) INVISIBLE else VISIBLE
    }

    private fun refresh() {
        clip.setTextColor(iconColor)
        clip.background = InsetDrawable(
            GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), accent)
            },
            dp(4), dp(7), dp(4), dp(7),
        )
        for ((tool, b) in pinButtons) if (tool.ai) b.visibility = if (aiVisible) VISIBLE else GONE
        paint(tools, toolsOpen)
        paint(hide, false)
        for ((tool, b) in pinButtons) paint(b, tool == active)
    }

    private fun paint(b: ImageView, on: Boolean) {
        b.imageTintList = ColorStateList.valueOf(if (on) accentIcon else iconColor)
        b.background = if (on) InsetDrawable(
            GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(accent) }, dp(2), dp(5), dp(2), dp(5),
        ) else null
    }

    private fun button(icon: Int, description: String, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); action() }
    }

    /**
     * Buttons are [BUTTON_DP] wide when there is room. On a narrow screen with every pin in use they
     * share what is left after [MIN_CLIP_DP] for the clipboard chip, so the chip and Hide always fit.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val buttons: List<View> = listOf(tools, hide, emoji, *pinButtons.values.toTypedArray()).filter { it.visibility != GONE }
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight - dp(MIN_CLIP_DP)
        val unbounded = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
        val width = if (unbounded) dp(BUTTON_DP) else minOf(dp(BUTTON_DP), room / buttons.size).coerceAtLeast(1)
        // Set in place, without a new layout request: the measure below reads it right away.
        for (b in buttons) b.layoutParams.width = width
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun buttonParams() = LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT)

    private companion object {
        const val BUTTON_DP = 52
        /** The narrowest the clipboard chip gets: room for a few letters of the copied text. */
        const val MIN_CLIP_DP = 64
    }

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()
}
