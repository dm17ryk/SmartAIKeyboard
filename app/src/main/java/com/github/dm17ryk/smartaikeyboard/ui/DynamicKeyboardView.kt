package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeySpec
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardSpec
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class DynamicKeyboardView(
    private val context: Context,
    private val onKey: (KeyEvent) -> Unit
) {
    enum class SpecialKey { SHIFT, LANG, SPACE, DELETE, ENTER, LANG_PREV, LANG_NEXT }
    data class KeyEvent(val text: String? = null, val special: SpecialKey? = null)

    // ---- popup & handler ----
    private val popup = KeyPopup(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hidePopupRunnable = Runnable { popup.hideAll() }

    // ---- haptics (системные) ----
    private fun hapticTap(v: View) = v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    private fun hapticLong(v: View) = v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)

    // ---- shift ----
    private enum class ShiftMode { OFF, ONE_SHOT, LOCKED }
    private var shiftMode = ShiftMode.OFF
    private fun isShiftActive() = shiftMode != ShiftMode.OFF
    private fun setShiftMode(m: ShiftMode) {
        if (shiftMode == m) return
        shiftMode = m; refreshLabels()
    }
    var isShift: Boolean
        get() = isShiftActive()
        set(v) { setShiftMode(if (v) ShiftMode.ONE_SHOT else ShiftMode.OFF) }

    // ---- язык на пробеле ----
    /** Короткая метка (если пригодится). */
    var langLabel: String = "EN"

    /** Полное имя текущего языка — показывается на ПРОБЕЛЕ. */
    var langName: String = "English"
        set(value) {
            field = value
            val b = specialTextButtons[SpecialKey.SPACE] ?: return
            b.text = "←  $value  →"
        }

    /** Провайдер подписи для пузыря на SPACE: (prev, curr, next). */
    var langPeekProvider: (() -> Triple<String, String, String>)? = null

    // ---- view refs ----
    private var root: LinearLayout? = null
    private val letterViews = mutableListOf<LetterViews>()
    private val specialTextButtons = mutableMapOf<SpecialKey, Button>()
    private val specialIconButtons = mutableMapOf<SpecialKey, AppCompatImageButton>()

    // ---- конфиги ----
    var defaultSinglePreviewDurationMs: Long = 500L

    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()
    private val locale: Locale = Locale.getDefault()
    private fun toUpper(s: String) = s.uppercase(locale)
    private fun toLower(s: String) = s.lowercase(locale)

    private data class LetterViews(
        val root: FrameLayout,
        val mainLabel: TextView,
        val altLabel: TextView?,
        val base: String,
        val altBase: String?,
        val spec: KeySpec
    )

    // ---------- Публичные сервисные методы ----------
    /** Вызывать ПЕРЕД пересборкой контейнера (например, при смене языка). */
    fun detachPopups() {
        popup.detachFromParent()
    }

    // ---------- Сборка ----------
    fun buildInto(container: LinearLayout, spec: KeyboardSpec) {
        // гарантированно убираем popup из старого контейнера
        detachPopups()

        container.removeAllViews()
        root = container
        letterViews.clear()
        specialTextButtons.clear()
        specialIconButtons.clear()

        // фон
        container.setBackgroundColor(0xFF111111.toInt())

        val rowTop = dp(6)
        val keyH = dp(48)
        val gap = dp(4)
        val halfGap = gap / 2

        // ряд цифр
        val row0 = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyH)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        spec.rows.first().keys.forEach { k ->
            val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = halfGap; rightMargin = halfGap
            }
            row0.addView(cell.root, lp)
            letterViews.add(cell)
        }
        container.addView(row0)

        // буквенные ряды
        val letterRows = spec.rows.drop(1)
        letterRows.forEachIndexed { idx, row ->
            val isLast = idx == letterRows.lastIndex
            val rowView = LinearLayout(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, keyH
                ).apply { topMargin = rowTop }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            if (isLast) {
                addShiftColumn(rowView, halfGap)
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp)
                    letterViews.add(cell)
                }
                addDeleteColumn(rowView, halfGap)
            } else {
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp)
                    letterViews.add(cell)
                }
            }
            container.addView(rowView)
        }

        // нижний ряд: SPACE (с длинным именем) + ENTER
        val bottom = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { topMargin = dp(8) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addSpecialWeightedText(bottom, SpecialKey.SPACE, "←  $langName  →", 1f, halfGap, halfGap)
        addSpecialFixedIcon(bottom, SpecialKey.ENTER, R.drawable.ic_enter_24, 64, halfGap, halfGap)
        container.addView(bottom)

        refreshLabels()
    }

    // ---------- Кнопки-буквы ----------
    private fun makeKeyCell(k: KeySpec, singlePreviewDurationMs: Long): LetterViews {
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
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        cell.addView(tvMain, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tvAlt?.let {
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                val m = dp(4); setMargins(m, m, m, m)
            }
            cell.addView(it, lp)
        }

        val longPressDelay = 300L
        var longTriggered = false
        var options: List<String> = emptyList()

        val longPressRunnable = Runnable {
            longTriggered = true
            val raw = optionsFrom(k)
            val baseAsOption = listOf(outputFor(k.label))
            val prepared = if (raw.isEmpty()) baseAsOption else raw
            options = prepared.map { displayAlt(it) }
            hapticLong(buttonBg)
            popup.showMulti(cell, options, 0)
        }

        val textForTap = { outputFor(k.label) }

        buttonBg.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hapticTap(buttonBg)
                    handler.removeCallbacks(hidePopupRunnable)
                    longTriggered = false
                    options = emptyList()
                    popup.showSingle(cell, textForTap())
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
                        onKey(KeyEvent(text = textForTap()))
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

    // ---------- Спец-клавиши ----------
    private fun addShiftColumn(row: LinearLayout, halfGap: Int) {
        val b = iconButton()
        applyShiftVisual(b)

        val longDelay = 250L
        var pressed = false
        var longFired = false
        val longRunnable = Runnable {
            if (!pressed) return@Runnable
            longFired = true
            hapticLong(b)
            setShiftMode(if (shiftMode == ShiftMode.LOCKED) ShiftMode.OFF else ShiftMode.LOCKED)
        }

        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hapticTap(b)
                    pressed = true; longFired = false
                    handler.postDelayed(longRunnable, longDelay)
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longRunnable)
                    if (!longFired) {
                        when (shiftMode) {
                            ShiftMode.OFF -> setShiftMode(ShiftMode.ONE_SHOT)
                            ShiftMode.ONE_SHOT, ShiftMode.LOCKED -> setShiftMode(ShiftMode.OFF)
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

        var down = false
        val repeater = object : Runnable {
            override fun run() {
                if (!down) return
                hapticTap(b)
                onKey(KeyEvent(special = SpecialKey.DELETE))
                handler.postDelayed(this, repeatDelay)
            }
        }

        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hapticTap(b)
                    down = true
                    onKey(KeyEvent(special = SpecialKey.DELETE))
                    handler.postDelayed(repeater, initialDelay)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    down = false
                    handler.removeCallbacks(repeater)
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

    private fun addSpecialFixedIcon(parent: LinearLayout, which: SpecialKey, resId: Int, fixedDp: Int, leftM: Int, rightM: Int) {
        val b = iconButton().apply {
            setImageResource(resId)
            setOnClickListener { onKey(KeyEvent(special = which)) }
            setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) hapticTap(v)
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
            var downX = 0f
            var downY = 0f
            var shownMulti = false
            val swipeThreshold = dp(36)

            b.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        hapticTap(v)
                        downX = e.rawX; downY = e.rawY
                        shownMulti = false
                        // показать текущее имя над пробелом
                        popup.showSingleAbove(v, langName)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!shownMulti && abs(dx) > swipeThreshold && abs(dx) > abs(dy)) {
                            shownMulti = true
                            val (prev, curr, next) = (langPeekProvider?.invoke()
                                ?: Triple("Prev", langName, "Next"))
                            popup.showMultiAboveFullWidth(v, listOf(prev, curr, next), 1)
                        }
                        if (shownMulti) popup.selectByTouchX(v, e.rawX)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!shownMulti) {
                            onKey(KeyEvent(special = SpecialKey.SPACE))
                            handler.postDelayed(hidePopupRunnable, 400L)
                        } else {
                            val idx = popup.selectByTouchX(v, e.rawX)
                            popup.hideAll()
                            when (idx) {
                                0 -> onKey(KeyEvent(special = SpecialKey.LANG_PREV))
                                1 -> { /* остаться */ }
                                2 -> onKey(KeyEvent(special = SpecialKey.LANG_NEXT))
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
        } else {
            b.setOnClickListener { onKey(KeyEvent(special = which)) }
            b.setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) hapticTap(v)
                false
            }
        }

        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
            leftMargin = leftM; rightMargin = rightM
        }
        parent.addView(b, lp)
        specialTextButtons[which] = b
    }

    // ---------- Виджеты ----------
    private fun styledKey(): Button = Button(context).apply {
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundColor(0xFF222222.toInt()) // тёмные спец-клавиши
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

    // ---------- Перерисовка ----------
    private fun refreshLabels() {
        letterViews.forEach { v ->
            v.mainLabel.text = displayMain(v.base)
            v.altLabel?.let { altTv ->
                val rawAlt = v.altBase
                if (!rawAlt.isNullOrEmpty()) altTv.text = displayAlt(rawAlt)
            }
        }
        specialIconButtons[SpecialKey.SHIFT]?.let { applyShiftVisual(it) }
        // пробел уже обновляется через setter langName
        specialTextButtons[SpecialKey.SPACE]?.text = "←  $langName  →"
    }

    private fun applyShiftVisual(shiftBtn: AppCompatImageButton) {
        when (shiftMode) {
            ShiftMode.OFF -> {
                shiftBtn.setImageResource(R.drawable.ic_shift_off_24); shiftBtn.alpha = 0.95f
            }
            ShiftMode.ONE_SHOT -> {
                shiftBtn.setImageResource(R.drawable.ic_shift_on_24); shiftBtn.alpha = 1f
            }
            ShiftMode.LOCKED -> {
                shiftBtn.setImageResource(R.drawable.ic_capslock_24); shiftBtn.alpha = 1f
            }
        }
    }

    // ---------- трансформации текста ----------
    private fun displayMain(text: String): String =
        if (isShiftActive()) toUpper(text) else toLower(text)

    private fun displayAlt(alt: String): String {
        if (!isShiftActive()) return alt
        val cp = alt.codePointCount(0, alt.length)
        if (cp == 1) {
            val ch = alt.codePointAt(0)
            if (Character.isLetter(ch)) return toUpper(alt)
        }
        return alt
    }

    private fun outputFor(base: String): String =
        if (isShiftActive()) toUpper(base) else base

    // ---------- ALT из XML ----------
    private fun hintFrom(k: KeySpec): String? =
        k.longPress?.split(',')?.map { it.trim() }?.firstOrNull()?.takeIf { it.isNotEmpty() }

    private fun optionsFrom(k: KeySpec): List<String> =
        k.longPress?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
}
