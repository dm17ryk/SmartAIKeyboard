package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * The Picture to art panel (#217), shown in place of the keys once a picture is picked: the mode (Braille,
 * Classic, Blocks), Invert and Contrast on the first row; the width (20, 30, 40, 60 columns) and "Code
 * block" on the second; then a live preview of the art and a status line; at the bottom ABC, Picture (pick
 * another), Copy and Insert. The panel only shows things; PictureArtPanelController decides.
 */
class PictureArtPanelView(context: Context) : LinearLayout(context) {

    var onAbc: () -> Unit = {}
    var onMode: (PictureArt.Mode) -> Unit = {}
    var onWidth: (Int) -> Unit = {}
    var onInvert: () -> Unit = {}
    var onContrast: () -> Unit = {}
    var onCodeBlock: () -> Unit = {}
    var onPicture: () -> Unit = {}
    var onCopy: () -> Unit = {}
    var onInsert: () -> Unit = {}
    /** Plays the tap vibration if the keyboard's vibration is on. */
    var feedback: (View) -> Unit = {}

    private var textColor = 0xFFE0E0E0.toInt()
    private var hintColor = 0xFF9E9E9E.toInt()
    private var accent = 0xFF4FC3F7.toInt()
    private var accentText = 0xFF000000.toInt()

    private val modes = PictureArt.Mode.entries.associateWith { mode ->
        chip(mode.label, "Draw with ${mode.label.lowercase()}") { onMode(mode) }
    }
    private val invert = chip("Invert", "Invert: light parts drawn dark, for dark chat backgrounds") { onInvert() }
    private val contrast = chip("", "Contrast. Tap for the next step") { onContrast() }
    private val widths = PictureArt.WIDTHS.associateWith { w -> chip("$w", "$w columns wide") { onWidth(w) } }
    private val codeBlock = chip("``` Code block", "Wrap in a code block, so chat apps show it in a monospace font") { onCodeBlock() }

    private var selectedMode = PictureArt.DEFAULT_MODE
    private var selectedWidth = PictureArt.DEFAULT_WIDTH
    private var inverted = false
    private var wrapped = false

    private val preview = TextView(context).apply {
        typeface = Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, MAX_PREVIEW_SP)
        setHorizontallyScrolling(true)
        includeFontPadding = false
        setLineSpacing(0f, 1f)
        setPadding(dp(10), dp(6), dp(10), dp(6))
    }
    private var previewIsHint = true
    private val previewScroll = ScrollView(context).apply {
        overScrollMode = OVER_SCROLL_NEVER
        addView(preview, ViewGroup.LayoutParams(MATCH, WRAP))
    }

    private val status = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(12), 0, dp(12), 0)
        gravity = Gravity.CENTER_VERTICAL
    }

    private val abc = barButton("ABC", "Back to letters") { onAbc() }.apply { typeface = Typeface.DEFAULT_BOLD }
    private val picture = barButton("Picture", "Pick another picture") { onPicture() }
    private val copy = barButton("Copy", "Copy the art") { onCopy() }
    private val insert = barButton("Insert", "Put the art in at the cursor") { onInsert() }
        .apply { typeface = Typeface.DEFAULT_BOLD }

    init {
        orientation = VERTICAL
        addView(chipRow(modes.values + listOf(invert, contrast)), LayoutParams(MATCH, dp(ROW_DP)))
        addView(chipRow(widths.values + listOf(codeBlock)), LayoutParams(MATCH, dp(ROW_DP)))
        addView(previewScroll, LayoutParams(MATCH, 0, 1f))
        addView(status, LayoutParams(MATCH, dp(STATUS_DP)))
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(abc, LayoutParams(dp(56), MATCH))
            addView(View(context), LayoutParams(0, MATCH, 1f))
            for (b in listOf(picture, copy, insert)) addView(b, LayoutParams(WRAP, MATCH))
        }, LayoutParams(MATCH, dp(BAR_DP)))
        setActions(canUse = false)
    }

    /** The choices on the chips: the selected mode and width are filled, and so are Invert and Code block when on. */
    fun setChoices(mode: PictureArt.Mode, width: Int, invert: Boolean, contrast: Float, codeBlock: Boolean) {
        selectedMode = mode
        selectedWidth = width
        inverted = invert
        wrapped = codeBlock
        this.contrast.text = "Contrast ${contrastLabel(contrast)}"
        paintChips()
    }

    /** The art as it goes in, in a font small enough for its widest row to fit; [hint] shows a note instead. */
    fun showArt(text: String, hint: Boolean = false) {
        previewIsHint = hint
        preview.text = text
        preview.setTextColor(if (hint) hintColor else textColor)
        preview.typeface = if (hint) Typeface.DEFAULT else Typeface.MONOSPACE
        if (hint) {
            preview.setHorizontallyScrolling(false)
            preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, HINT_SP)
        } else {
            preview.setHorizontallyScrolling(true)
            previewScroll.post { fitPreview(text) }
        }
        previewScroll.scrollTo(0, 0)
    }

    fun showStatus(text: String) {
        status.text = text
    }

    /** Copy and Insert work only while there is art. */
    fun setActions(canUse: Boolean) {
        enable(copy, canUse)
        enable(insert, canUse)
    }

    fun applyTheme(theme: KeyboardTheme) {
        setBackgroundColor(theme.deck)
        textColor = theme.stripText
        hintColor = theme.hint
        accent = theme.accent.top
        accentText = theme.accent.legend
        preview.setTextColor(if (previewIsHint) hintColor else textColor)
        status.setTextColor(hintColor)
        for (b in listOf(abc, picture, copy)) b.setTextColor(textColor)
        // Insert is the one filled button: it is what the panel is for.
        insert.setTextColor(accentText)
        insert.background = InsetDrawable(
            GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(accent) },
            dp(4), dp(5), dp(6), dp(5),
        )
        paintChips()
    }

    /** The preview's text size: the widest row fills the preview's width, up to [MAX_PREVIEW_SP]. */
    private fun fitPreview(text: String) {
        val room = previewScroll.width - preview.paddingLeft - preview.paddingRight
        if (room <= 0 || text.isEmpty()) return
        val paint = TextPaint(preview.paint).apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MAX_PREVIEW_SP, resources.displayMetrics)
        }
        val widest = text.split('\n').maxOf { paint.measureText(it) }
        val scale = if (widest > room) room / widest else 1f
        preview.setTextSize(TypedValue.COMPLEX_UNIT_PX, paint.textSize * scale)
    }

    private fun paintChips() {
        for ((mode, chip) in modes) paintChip(chip, mode == selectedMode)
        for ((w, chip) in widths) paintChip(chip, w == selectedWidth)
        paintChip(invert, inverted)
        paintChip(contrast, false)
        paintChip(codeBlock, wrapped)
    }

    private fun paintChip(chip: TextView, on: Boolean) {
        chip.isSelected = on // TalkBack reads the choice's state
        chip.setTextColor(if (on) accentText else textColor)
        chip.background = InsetDrawable(
            GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                if (on) setColor(accent) else setStroke(dp(1), hintColor)
            },
            dp(3), dp(6), dp(3), dp(6),
        )
    }

    /** A row of chips that scrolls sideways when the keyboard is narrow (one-handed mode). */
    private fun chipRow(chips: List<TextView>) = HorizontalScrollView(context).apply {
        overScrollMode = OVER_SCROLL_NEVER
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            for (c in chips) addView(c, LayoutParams(WRAP, MATCH))
        }, ViewGroup.LayoutParams(WRAP, MATCH))
    }

    private fun chip(label: String, description: String, onTap: () -> Unit) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(dp(12), 0, dp(12), 0)
        maxLines = 1
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); onTap() }
    }

    private fun barButton(label: String, description: String, onTap: () -> Unit) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(12), 0, dp(12), 0)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        contentDescription = description
        isFocusable = false
        setOnClickListener { feedback(it); onTap() }
    }

    private fun enable(v: View, on: Boolean) {
        v.isEnabled = on
        v.alpha = if (on) 1f else DISABLED_ALPHA
    }

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()

    private companion object {
        const val ROW_DP = 40
        const val STATUS_DP = 20
        const val BAR_DP = 44
        const val MAX_PREVIEW_SP = 14f
        const val HINT_SP = 14f
        const val DISABLED_ALPHA = 0.35f
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        /** "1×", "1.5×", "0.7×". */
        fun contrastLabel(contrast: Float): String {
            val whole = contrast.toInt()
            return if (contrast == whole.toFloat()) "$whole×" else "$contrast×"
        }
    }
}
