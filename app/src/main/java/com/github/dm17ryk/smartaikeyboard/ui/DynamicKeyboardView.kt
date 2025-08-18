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
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeySpec
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardSpec
import java.util.Locale
import kotlin.math.max

class DynamicKeyboardView(
    private val context: Context,
    private val onKey: (KeyEvent) -> Unit
) {
    enum class SpecialKey { SHIFT, LANG, SPACE, DELETE, ENTER }
    data class KeyEvent(val text: String? = null, val special: SpecialKey? = null)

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

    var langLabel: String = "EN"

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

    // popup
    private val popup = KeyPopup(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hidePopupRunnable = Runnable { popup.hideAll() }

    // задержка превью
    var defaultSinglePreviewDurationMs: Long = 150L

    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()

    // ---------- регистр/трансформация ----------
    private val locale: Locale = Locale.getDefault()

    private fun toUpper(s: String) = s.uppercase(locale)
    private fun toLower(s: String) = s.lowercase(locale)

    /** основной текст на кнопке */
    private fun displayMain(text: String): String =
        if (isShiftActive()) toUpper(text) else toLower(text)

    /**
     * ALT-символ в подсказке (верхний правый) и в попапе.
     * Шифтуем **только буквенные** (один юникод-символ).
     */
    private fun displayAlt(alt: String): String {
        if (!isShiftActive()) return alt
        val cp = alt.codePointCount(0, alt.length)
        if (cp == 1) {
            val ch = alt.codePointAt(0)
            if (Character.isLetter(ch)) {
                return toUpper(alt)
            }
        }
        return alt
    }

    /** выходной текст для печати по короткому тапу */
    private fun outputFor(base: String): String =
        if (isShiftActive()) toUpper(base) else base

    // ---------- ПЕРЕРИСОВКА ПОДПИСЕЙ (ВОЗВРАЩЁННАЯ ФУНКЦИЯ) ----------
    private fun refreshLabels() {
        // Обновляем буквы на всех клавишах с учётом текущего шифта
        letterViews.forEach { v ->
            // основной символ
            v.mainLabel.text = displayMain(v.base)

            // подсказка ALT в правом верхнем (если она буквенная — тоже шифтуем)
            v.altLabel?.let { altTv ->
                val rawAlt = v.altBase
                if (!rawAlt.isNullOrEmpty()) {
                    altTv.text = displayAlt(rawAlt)
                }
            }
        }

        // Иконка шифта (OFF / ONE_SHOT / LOCKED)
        specialIconButtons[SpecialKey.SHIFT]?.let { applyShiftVisual(it) }

        // Текст на кнопке языка
        specialTextButtons[SpecialKey.LANG]?.text = langLabel
    }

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

        // числа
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

        // Буквенные ряды (остальные строки)
        val letterRows = spec.rows.drop(1)  // все строки кроме первой с цифрами
        letterRows.forEachIndexed { idx, row ->
            val isLastRow = (idx == letterRows.lastIndex)
            // Если это последняя буквенная строка – учитываем 2 спец-клавиши (Shift, Delete)
            val targetCols = if (isLastRow) row.keys.size + 2 else row.keys.size

            val rowView = LinearLayout(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, keyH
                ).apply { topMargin = rowTop }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            if (isLastRow) {
                // Последний ряд: добавляем Shift, затем буквы, затем Delete, с равномерным отступом
                val lettersCount = row.keys.size
                val extra = targetCols - lettersCount - 2  // свободные колонки для выравнивания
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
                // Обычный буквенный ряд (без Shift/Delete)
                val lettersCount = row.keys.size
                val extra = targetCols - lettersCount  // свободные колонки для выравнивания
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

        // нижний ряд
        val bottom = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { topMargin = dp(8) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addSpecialFixedText(bottom, SpecialKey.LANG, spec.label, fixedDp = 64, leftM = halfGap, rightM = halfGap)
        addSpecialWeightedText(bottom, SpecialKey.SPACE, "␣", 1f, leftM = halfGap, rightM = halfGap)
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
            // если альтернатив нет — показываем базовую (с учётом шифта)
            val baseAsOption = listOf(outputFor(k.label))
            val prepared = if (raw.isEmpty()) baseAsOption else raw
            // ШИФТУЕМ АЛЬТЫ для отображения/выхода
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
                // Вибрация на каждый тик автоповтора
                doHapticTap(b)
                onKey(KeyEvent(special = SpecialKey.DELETE))
                handler.postDelayed(this, repeatDelay)
            }
        }

        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    doHapticTap(b) // первый тик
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
    private fun addSpecialFixedText(parent: LinearLayout, which: SpecialKey, label: String, fixedDp: Int, leftM: Int, rightM: Int) {
        val b = styledKey().apply {
            text = label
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
        specialTextButtons[which] = b
    }

    private fun addSpecialWeightedText(parent: LinearLayout, which: SpecialKey, label: String, weight: Float, leftM: Int, rightM: Int) {
        val b = styledKey().apply {
            text = label
            setOnClickListener { onKey(KeyEvent(special = which)) }
            setOnTouchListener { v, ev ->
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

    private fun isRuLayout(spec: KeyboardSpec): Boolean {
        val row1 = spec.rows.getOrNull(1) ?: return false
        return row1.keys.size > 10
    }
}
