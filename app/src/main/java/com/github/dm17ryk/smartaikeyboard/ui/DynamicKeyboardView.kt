package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeySpec
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardSpec
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class DynamicKeyboardView(
    private val context: Context,
    private val onKey: (KeyEvent) -> Unit
) {
    enum class SpecialKey { SHIFT, LANG, SPACE, DELETE, ENTER, LANG_PREV, LANG_NEXT }
    data class KeyEvent(val text: String? = null, val special: SpecialKey? = null)

    /** Поставщик подписей языков для бабла: Triple(prev, current, next) */
    var langPeekProvider: (() -> Triple<String, String, String>)? = null

    // ---------- Haptics ----------
    var hapticsEnabled: Boolean = true

    private fun doHapticTap(v: View) {
        if (!hapticsEnabled) return
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun doHapticLong(v: View) {
        if (!hapticsEnabled) return
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    // ---------- Shift state ----------
    private enum class ShiftMode { OFF, ONE_SHOT, LOCKED }
    private var shiftMode: ShiftMode = ShiftMode.OFF

    private fun setShiftMode(newMode: ShiftMode) {
        if (shiftMode == newMode) return
        shiftMode = newMode
        refreshLabels()
    }
    private fun isShiftActive(): Boolean = shiftMode != ShiftMode.OFF

    // совместимость со старым кодом (true == ONE_SHOT)
    var isShift: Boolean
        get() = isShiftActive()
        set(value) { setShiftMode(if (value) ShiftMode.ONE_SHOT else ShiftMode.OFF) }

    /** Текущая метка языка: отображается на ПРОБЕЛЕ */
    var langLabel: String = "EN"
        set(value) {
            field = value
            specialTextButtons[SpecialKey.SPACE]?.text = value
        }

    private var root: LinearLayout? = null

    private data class LetterViews(
        val root: FrameLayout,
        val mainLabel: TextView,
        val altLabel: TextView?,
        val base: String,
        val altBase: String?,
        val spec: KeySpec
    )
    private val letterViews = mutableListOf<LetterViews>()
    private val specialTextButtons = mutableMapOf<SpecialKey, Button>()
    private val specialIconButtons = mutableMapOf<SpecialKey, AppCompatImageButton>()

    // popup для символов
    private val popup = KeyPopup(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hidePopupRunnable = Runnable { popup.hideAll() }

    // задержка превью
    var defaultSinglePreviewDurationMs: Long = 500L

    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()

    // ---------- регистр/трансформация ----------
    private val locale: Locale = Locale.getDefault()

    private fun toUpper(s: String) = s.uppercase(locale)
    private fun toLower(s: String) = s.lowercase(locale)

    /** основной текст на кнопке */
    private fun displayMain(text: String): String =
        if (isShiftActive()) toUpper(text) else toLower(text)

    /** ALT-символ в подсказке (верхний правый) и в попапе. Шифтуем только буквенные. */
    private fun displayAlt(alt: String): String {
        if (!isShiftActive()) return alt
        val cp = alt.codePointCount(0, alt.length)
        if (cp == 1) {
            val ch = alt.codePointAt(0)
            if (Character.isLetter(ch)) return toUpper(alt)
        }
        return alt
    }

    /** выходной текст для печати по короткому тапу */
    private fun outputFor(base: String): String =
        if (isShiftActive()) toUpper(base) else base

    // ---------- API ----------
    fun buildInto(container: LinearLayout, spec: KeyboardSpec) {
        container.removeAllViews()
        root = container
        letterViews.clear()
        specialTextButtons.clear()
        specialIconButtons.clear()

        // общий фон темнее
        container.setBackgroundColor(0xFF111111.toInt())

        val rowTop = dp(6)
        val keyH = dp(48)
        val gap = dp(4)
        val halfGap = gap / 2

        // числа (первая строка spec.rows)
        val numbers = spec.rows.first()
        val row0 = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, keyH
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        numbers.keys.forEach { k ->
            val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = halfGap; rightMargin = halfGap
            }
            row0.addView(cell.root, lp)
            letterViews.add(cell)
        }
        container.addView(row0)

        // буквенные ряды — динамически по XML (последний ряд с ⇧ и ⌫)
        val letterRows = spec.rows.drop(1)
        letterRows.forEachIndexed { idx, row ->
            val isLastRow = (idx == letterRows.lastIndex)
            val rowView = LinearLayout(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, keyH
                ).apply { topMargin = rowTop }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            if (isLastRow) {
                val lettersCount = row.keys.size
                val targetCols = lettersCount + 2 // shift + letters + delete
                val extra = targetCols - lettersCount - 2
                val padL = max(0, extra / 2)
                val padR = max(0, extra - padL)

                addShiftColumn(rowView, halfGap)
                repeat(padL) { addSpacer(rowView, halfGap) }
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp)
                    letterViews.add(cell)
                }
                repeat(padR) { addSpacer(rowView, halfGap) }
                addDeleteColumn(rowView, halfGap)
            } else {
                val lettersCount = row.keys.size
                val targetCols = lettersCount
                val extra = targetCols - lettersCount
                val padL = max(0, extra / 2)
                val padR = max(0, extra - padL)

                repeat(padL) { addSpacer(rowView, halfGap) }
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp)
                    letterViews.add(cell)
                }
                repeat(padR) { addSpacer(rowView, halfGap) }
            }

            container.addView(rowView)
        }

        // нижний ряд: [ SPACE(label=lang) ] [ ENTER ]
        val bottom = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { topMargin = dp(8) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addSpecialWeightedText(bottom, SpecialKey.SPACE, langLabel, 1f, leftM = halfGap, rightM = halfGap)
        addSpecialFixedIcon(bottom, SpecialKey.ENTER, R.drawable.ic_enter_24, fixedDp = 64, leftM = halfGap, rightM = halfGap)
        container.addView(bottom)

        refreshLabels()
    }

    // ---------- буква ----------
    private fun makeKeyCell(
        k: KeySpec,
        singlePreviewDurationMs: Long
    ): LetterViews {
        val altHintRaw = hintFrom(k)
        val altHint = altHintRaw?.let { displayAlt(it) }

        val buttonBg = styledButtonBg()
        val cell = FrameLayout(context)
        val tvMain = TextView(context).apply {
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            text = k.label
            gravity = Gravity.CENTER
        }
        val tvAlt = altHint?.let {
            TextView(context).apply {
                setTextColor(0xFF4FC3F7.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                text = it
            }
        }

        cell.addView(buttonBg, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        cell.addView(tvMain, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        tvAlt?.let {
            val lpAlt = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                val m = dp(4)
                setMargins(m, m, m, m)
            }
            cell.addView(it, lpAlt)
        }

        val longPressDelay = 300L
        var longTriggered = false
        var options: List<String> = emptyList()

        val longPressRunnable = Runnable {
            val raw = optionsFrom(k)
            longTriggered = true
            val baseAsOption = listOf(outputFor(k.label))
            val prepared = if (raw.isEmpty()) baseAsOption else raw
            options = prepared.map { displayAlt(it) }
            doHapticLong(buttonBg)
            popup.showMulti(cell, options, 0)
        }

        val labelForTap = { outputFor(k.label) }

        buttonBg.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    doHapticTap(buttonBg)
                    handler.removeCallbacks(hidePopupRunnable)
                    longTriggered = false
                    options = emptyList()
                    popup.showSingle(cell, labelForTap())
                    handler.postDelayed(longPressRunnable, longPressDelay)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (longTriggered && options.isNotEmpty()) {
                        popup.selectByTouchX(cell, ev.rawX)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    if (longTriggered && options.isNotEmpty()) {
                        popup.getSelected()?.let { onKey(KeyEvent(text = it)) }
                        popup.hideAll()
                        if (shiftMode == ShiftMode.ONE_SHOT) setShiftMode(ShiftMode.OFF)
                    } else {
                        onKey(KeyEvent(text = labelForTap()))
                        if (shiftMode == ShiftMode.ONE_SHOT) setShiftMode(ShiftMode.OFF)
                        handler.postDelayed(hidePopupRunnable, singlePreviewDurationMs)
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(hidePopupRunnable)
                    popup.hideAll()
                }
            }
            true
        }

        return LetterViews(cell, tvMain, tvAlt, base = k.label, altBase = altHintRaw, spec = k)
    }

    // ---------- спец-клавиши ----------
    private fun addShiftColumn(row: LinearLayout, halfGap: Int) {
        val b = iconButton()
        applyShiftVisual(b)

        val longDelay = 250L
        var pressed = false
        var longFired = false

        val longRunnable = Runnable {
            if (!pressed) return@Runnable
            longFired = true
            doHapticLong(b)
            setShiftMode(if (shiftMode == ShiftMode.LOCKED) ShiftMode.OFF else ShiftMode.LOCKED)
        }

        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    doHapticTap(b)
                    pressed = true
                    longFired = false
                    handler.postDelayed(longRunnable, longDelay)
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longRunnable)
                    if (!longFired) {
                        when (shiftMode) {
                            ShiftMode.OFF -> setShiftMode(ShiftMode.ONE_SHOT)
                            ShiftMode.ONE_SHOT -> setShiftMode(ShiftMode.OFF)
                            ShiftMode.LOCKED -> setShiftMode(ShiftMode.OFF)
                        }
                    }
                    pressed = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longRunnable)
                    pressed = false
                }
            }
            true
        }

        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
            leftMargin = halfGap; rightMargin = halfGap
        }
        row.addView(b, lp)
        specialIconButtons[SpecialKey.SHIFT] = b
    }

    private fun addDeleteColumn(row: LinearLayout, halfGap: Int) {
        val b = iconButton().apply { setImageResource(R.drawable.ic_backspace_24) }
        val initialDelay = 350L
        val repeatDelay = 60L

        var isDown = false
        val repeatRunnable = object : Runnable {
            override fun run() {
                if (!isDown) return
                // вибрация на каждый тик
                doHapticTap(b)
                onKey(KeyEvent(special = SpecialKey.DELETE))
                handler.postDelayed(this, repeatDelay)
            }
        }

        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    doHapticTap(b)
                    isDown = true
                    onKey(KeyEvent(special = SpecialKey.DELETE))
                    handler.postDelayed(repeatRunnable, initialDelay)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDown = false
                    handler.removeCallbacks(repeatRunnable)
                }
            }
            true
        }

        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
            leftMargin = halfGap; rightMargin = halfGap
        }
        row.addView(b, lp)
        specialIconButtons[SpecialKey.DELETE] = b
    }

    private fun addSpacer(row: LinearLayout, halfGap: Int) {
        val v = View(context)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
            leftMargin = halfGap; rightMargin = halfGap
        }
        row.addView(v, lp)
    }

    // нижний ряд helpers
    private fun addSpecialFixedIcon(parent: LinearLayout, which: SpecialKey, resId: Int, fixedDp: Int, leftM: Int, rightM: Int) {
        val b = iconButton().apply {
            setImageResource(resId)
            setOnClickListener { onKey(KeyEvent(special = which)) }
            setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) doHapticTap(v)
                false
            }
        }
        val lp = LinearLayout.LayoutParams(dp(fixedDp), ViewGroup.LayoutParams.MATCH_PARENT).apply {
            leftMargin = leftM; rightMargin = rightM
        }
        parent.addView(b, lp)
        specialIconButtons[which] = b
    }

    private fun addSpecialWeightedText(parent: LinearLayout, which: SpecialKey, label: String, weight: Float, leftM: Int, rightM: Int) {
        val b = styledKey().apply { text = label }
        if (which == SpecialKey.SPACE) {
            // Свайп по пробелу: влево — предыдущий язык, вправо — следующий
            var downX = 0f
            var downY = 0f
            var swiping = false
            val swipeStepPx = dp(48) // порог перелистывания
            val langBubble = LangSwipeBubble(context)

            fun refreshBubble() {
                val triple = langPeekProvider?.invoke()
                if (triple != null) {
                    langBubble.setLabels("◀  ${triple.first}", triple.second, "${triple.third}  ▶")
                } else {
                    langBubble.setLabels("◀", langLabel, "▶")
                }
            }

            b.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        doHapticTap(v)
                        downX = e.rawX
                        downY = e.rawY
                        swiping = false
                        refreshBubble()
                        langBubble.showAbove(v)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        // немного двигаем центральный лейбл за пальцем (‑0.5..0.5 ширины)
                        val px = max(-langBubble.maxShift(), min(langBubble.maxShift(), dx.toInt()))
                        langBubble.offsetCenter(px)

                        if (abs(dx) > abs(dy)) {
                            val steps = (dx / swipeStepPx).toInt()
                            if (steps != 0) {
                                // перелистываем пачками, сбрасывая базовую точку
                                repeat(abs(steps)) {
                                    if (steps > 0) onKey(KeyEvent(special = SpecialKey.LANG_NEXT))
                                    else           onKey(KeyEvent(special = SpecialKey.LANG_PREV))
                                    doHapticLong(v)
                                    refreshBubble()
                                }
                                swiping = true
                                // заново отсчитываем от текущей позиции
                                downX = e.rawX
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        langBubble.dismiss()
                        if (!swiping) {
                            onKey(KeyEvent(special = SpecialKey.SPACE))
                        }
                        swiping = false
                        true
                    }
                    else -> false
                }
            }
        } else {
            b.setOnClickListener { onKey(KeyEvent(special = which)) }
            b.setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) doHapticTap(v)
                false
            }
        }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
            leftMargin = leftM; rightMargin = rightM
        }
        parent.addView(b, lp)
        specialTextButtons[which] = b
    }

    // ---------- виджеты ----------
    private fun styledKey(): Button = Button(context).apply {
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundColor(0xFF222222.toInt()) // спец-клавиши
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        stateListAnimator = null
        setPadding(0, 0, 0, 0)
    }

    private fun styledButtonBg(): Button = Button(context).apply {
        text = ""
        setBackgroundColor(0xFF444444.toInt()) // буквенные
        stateListAnimator = null
        setPadding(0, 0, 0, 0)
    }

    private fun iconButton(): AppCompatImageButton = AppCompatImageButton(context).apply {
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setBackgroundColor(0xFF222222.toInt())
        imageTintList = null
        setPadding(dp(6), dp(6), dp(6), dp(6))
        setImageResource(R.drawable.ic_shift_off_24)
    }

    // ---------- перерисовка ----------
    private fun refreshLabels() {
        letterViews.forEach { v ->
            v.mainLabel.text = displayMain(v.base)
            v.altLabel?.let { altTv ->
                val rawAlt = v.altBase
                if (!rawAlt.isNullOrEmpty()) altTv.text = displayAlt(rawAlt)
            }
        }
        specialIconButtons[SpecialKey.SHIFT]?.let { applyShiftVisual(it) }
        // обновление надписи на пробеле — через setter langLabel
        specialTextButtons[SpecialKey.SPACE]?.text = langLabel
    }

    private fun applyShiftVisual(shiftBtn: AppCompatImageButton) {
        when (shiftMode) {
            ShiftMode.OFF -> {
                shiftBtn.setImageResource(R.drawable.ic_shift_off_24)
                shiftBtn.alpha = 0.95f
            }
            ShiftMode.ONE_SHOT -> {
                shiftBtn.setImageResource(R.drawable.ic_shift_on_24)
                shiftBtn.alpha = 1.0f
            }
            ShiftMode.LOCKED -> {
                shiftBtn.setImageResource(R.drawable.ic_capslock_24)
                shiftBtn.alpha = 1.0f
            }
        }
    }

    // ---------- alt из XML ----------
    private fun hintFrom(k: KeySpec): String? =
        k.longPress?.split(',')?.map { it.trim() }?.firstOrNull()?.takeIf { it.isNotEmpty() }

    private fun optionsFrom(k: KeySpec): List<String> =
        k.longPress?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    // ---------- Bubble выбора языка ----------
    private class LangSwipeBubble(ctx: Context) {
        private val tvPrev = TextView(ctx).apply {
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            alpha = 0.85f
            setPadding(0, 0, 0, 0)
            gravity = Gravity.CENTER
        }
        private val tvCurr = TextView(ctx).apply {
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 0)
            gravity = Gravity.CENTER
        }
        private val tvNext = TextView(ctx).apply {
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            alpha = 0.85f
            setPadding(0, 0, 0, 0)
            gravity = Gravity.CENTER
        }

        private val row = LinearLayout(ctx).apply {
            setBackgroundResource(android.R.color.transparent)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = (ctx.resources.displayMetrics.density * 12).toInt()
            setPadding(pad, pad, pad, pad)
            addView(tvPrev, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tvCurr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tvNext, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        private val root = FrameLayout(ctx).apply {
            setBackgroundColor(0xCC333333.toInt())
            val pad = (ctx.resources.displayMetrics.density * 6).toInt()
            setPadding(pad, pad, pad, pad)
            addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        private val popup = PopupWindow(
            root,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        )

        fun setLabels(prev: String, current: String, next: String) {
            tvPrev.text = prev
            tvCurr.text = current
            tvNext.text = next
        }

        fun showAbove(anchor: View) {
            if (popup.isShowing) return
            // показать прямо над пробелом
            val yOff = - (anchor.height + (anchor.resources.displayMetrics.density * 8).toInt())
            popup.showAsDropDown(anchor, 0, yOff)
        }

        fun dismiss() {
            if (popup.isShowing) popup.dismiss()
        }

        fun maxShift(): Int = (root.measuredWidth.takeIf { it > 0 } ?: 300) / 3

        fun offsetCenter(px: Int) {
            // смещаем центральный текст относительно контейнера
            tvCurr.translationX = px.toFloat()
            tvPrev.translationX = px.toFloat()
            tvNext.translationX = px.toFloat()
        }
    }
}
