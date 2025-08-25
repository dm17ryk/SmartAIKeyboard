package com.github.dm17ryk.smartaikeyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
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
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import java.util.Locale

class DynamicKeyboardView(
    private val context: Context,
    private val onKey: (KeyEvent) -> Unit
) {
    // ВАЖНО: существующий порядок НЕ меняю, новые ключи ДОБАВЛЕНЫ В КОНЕЦ
    enum class SpecialKey { SHIFT, LANG, SPACE, DELETE, ENTER, LANG_PREV, LANG_NEXT,
        // Новые режимные клавиши (добавлены в конец, чтобы дифф был чистым)
        MODE_NUM, MODE_SYM, MODE_ALPHA
    }
    data class KeyEvent(val text: String? = null, val special: SpecialKey? = null)

    /** Поставщик подписей языков для бабла: Triple(prev, current, next) */
    var langPeekProvider: (() -> Triple<String, String, String>)? = null

    // ---------- настройки режима (минимальные поля, без изменения моделей) ----------
    /** Нижний левый переключатель: текст и спецключ (обычно "123" или "ABC") */
    var bottomModeLabel: String = "123"
    var bottomModeToggle: SpecialKey = SpecialKey.MODE_NUM

    /** Замена шифта в последней строке: текст и спецключ (обычно "{&=" или "123") */
    var leftEdgeLabel: String? = null
    var leftEdgeToggle: SpecialKey? = null

    // ---------- Haptics ----------
    var hapticsEnabled: Boolean = true
    private fun doHapticTap(v: View) { if (hapticsEnabled) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    private fun doHapticLong(v: View) { if (hapticsEnabled) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

    // ---------- Shift ----------
    private enum class ShiftMode { OFF, ONE_SHOT, LOCKED }
    private var shiftMode: ShiftMode = ShiftMode.OFF
    private fun setShiftMode(newMode: ShiftMode) { if (shiftMode != newMode) { shiftMode = newMode; refreshLabels() } }
    private fun isShiftActive(): Boolean = shiftMode != ShiftMode.OFF

    /** Метка языка — теперь отображается в кастомном SpaceBarView */
    var langLabel: String = "En"
        set(value) {
            field = value
            spaceBar?.setLanguageName(value)
            specialTextButtons[SpecialKey.SPACE]?.text = value // на случай, если SpaceBarView ещё не создан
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

    // Space бабл (языки)
    private val langBubble by lazy { LangSwipeBubble(context) }

    // задержка превью
    var defaultSinglePreviewDurationMs: Long = 50L

    private fun dp(v: Int) = (context.resources.displayMetrics.density * v).toInt()

    // ---------- регистр ----------
    private val locale: Locale = Locale.getDefault()
    private fun toUpper(s: String) = s.uppercase(locale)
    private fun toLower(s: String) = s.lowercase(locale)
    private fun displayMain(text: String): String = if (isShiftActive()) toUpper(text) else toLower(text)
    private fun displayAlt(alt: String): String {
        if (!isShiftActive()) return alt
        val cp = alt.codePointCount(0, alt.length)
        if (cp == 1) {
            val ch = alt.codePointAt(0)
            if (Character.isLetter(ch)) return toUpper(alt)
        }
        return alt
    }
    private fun outputFor(base: String): String = if (isShiftActive()) toUpper(base) else base

    // ---------- UI build ----------
    private var spaceBar: SpaceBarView? = null

    fun buildInto(container: LinearLayout, spec: KeyboardSpec) {
        container.removeAllViews()
        root = null
        root = container
        letterViews.clear()
        specialTextButtons.clear()
        specialIconButtons.clear()
        spaceBar = null

        // тёмный фон, чтобы спец‑клавиши не сливались
        container.setBackgroundColor(0xFF0E0E0E.toInt())

        val rowTop = dp(6)
        val keyH = dp(48)
        val gap = dp(4)
        val halfGap = gap / 2

        // Ряд 0 (цифры) — как в текущей логике проекта: это spec.rows.first()
        if (spec.rows.isNotEmpty()) {
            val numbers = spec.rows.first()
            val row0 = LinearLayout(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyH)
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            numbers.keys.forEach { k ->
                val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    leftMargin = halfGap; rightMargin = halfGap
                }
                row0.addView(cell.root, lp); letterViews.add(cell)
            }
            container.addView(row0)
        }

        // Остальные ряды: последняя строка может иметь Shift или замену (leftEdgeToggle)
        val letterRows = if (spec.rows.size > 1) spec.rows.drop(1) else emptyList()
        letterRows.forEachIndexed { idx, row ->
            val isLastRow = (idx == letterRows.lastIndex)
            val rowView = LinearLayout(context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyH).apply { topMargin = rowTop }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            if (isLastRow) {
                // либо {&=}/123 (toggle), либо стандартный Shift
                if (leftEdgeToggle != null && !leftEdgeLabel.isNullOrEmpty()) {
                    addModeEdgeButton(rowView, halfGap, leftEdgeToggle!!, leftEdgeLabel!!)
                } else {
                    addShiftColumn(rowView, halfGap)
                }
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp); letterViews.add(cell)
                }
                addDeleteColumn(rowView, halfGap)
            } else {
                row.keys.forEach { k ->
                    val cell = makeKeyCell(k, defaultSinglePreviewDurationMs)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        leftMargin = halfGap; rightMargin = halfGap
                    }
                    rowView.addView(cell.root, lp); letterViews.add(cell)
                }
            }
            container.addView(rowView)
        }

        // Нижний ряд: [ 123/ABC ] [ SPACE ] [ ENTER ]
        val bottom = LinearLayout(context).apply {
            layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(8) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addModeBottomButton(bottom, bottomModeToggle, bottomModeLabel, fixedDp = 64, leftM = halfGap, rightM = halfGap)
        addSpecialComa(bottom, fixedDp = 32, leftM = halfGap, rightM = halfGap, 14, 0xFF4FC3F7.toInt())
        addSpaceBar(bottom, weight = 1f, leftM = halfGap, rightM = halfGap)
        addSpecialDot(bottom, fixedDp = 32, leftM = halfGap, rightM = halfGap)
        addSpecialFixedIcon(bottom, SpecialKey.ENTER, R.drawable.ic_enter_24, fixedDp = 64, leftM = halfGap, rightM = halfGap)
        container.addView(bottom)

        refreshLabels()
    }

    // ---------- буквы ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun makeKeyCell(k: KeySpec, singlePreviewDurationMs: Long): LetterViews {
        val altHintRaw = hintFrom(k)
        val altHint = altHintRaw?.let { displayAlt(it) }

        val buttonBg = styledButtonBg()
        val cell = FrameLayout(context)
        val tvMain = TextView(context).apply {
            setTextColor(0xFFFFFFFF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD; text = k.label; gravity = Gravity.CENTER
        }
        val tvAlt = altHint?.let {
            TextView(context).apply {
                setTextColor(0xFF4FC3F7.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD; text = it
            }
        }

        cell.addView(buttonBg, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        cell.addView(tvMain, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tvAlt?.let {
            val lpAlt = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.END; val m = dp(4); setMargins(m, m, m, m)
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
                    longTriggered = false; options = emptyList()
                    popup.showSingle(cell, labelForTap())
                    handler.postDelayed(longPressRunnable, longPressDelay)
                }
                MotionEvent.ACTION_MOVE -> { if (longTriggered && options.isNotEmpty()) popup.selectByTouchX(cell, ev.rawX) }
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

    // ---------- спец‑клавиши ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun addShiftColumn(row: LinearLayout, halfGap: Int) {
        val b = iconButton()
        applyShiftVisual(b)
        val longDelay = 250L
        var pressed = false; var longFired = false
        val longRunnable = Runnable {
            if (!pressed) return@Runnable
            longFired = true; doHapticLong(b)
            setShiftMode(if (shiftMode == ShiftMode.LOCKED) ShiftMode.OFF else ShiftMode.LOCKED)
        }
        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { doHapticTap(b); pressed = true; longFired = false; handler.postDelayed(longRunnable, longDelay) }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longRunnable)
                    if (!longFired) when (shiftMode) {
                        ShiftMode.OFF -> setShiftMode(ShiftMode.ONE_SHOT)
                        ShiftMode.ONE_SHOT, ShiftMode.LOCKED -> setShiftMode(ShiftMode.OFF)
                    }
                    pressed = false
                }
                MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(longRunnable); pressed = false }
            }; true
        }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = halfGap; rightMargin = halfGap }
        row.addView(b, lp); specialIconButtons[SpecialKey.SHIFT] = b
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addModeEdgeButton(row: LinearLayout, halfGap: Int, which: SpecialKey, label: String) {
        val b = Button(context).apply {
            text = label
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = false
            stateListAnimator = null
            setBackgroundColor(0xFF222222.toInt())
        }
        b.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { doHapticTap(v); popup.showSingle(b, label) }
                MotionEvent.ACTION_UP -> { popup.hideAll(); onKey(KeyEvent(special = which)) }
                MotionEvent.ACTION_CANCEL -> popup.hideAll()
            }
            true
        }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = halfGap; rightMargin = halfGap }
        row.addView(b, lp)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addDeleteColumn(row: LinearLayout, halfGap: Int) {
        val b = iconButton().apply { setImageResource(R.drawable.ic_backspace_24) }
        val initialDelay = 350L; val repeatDelay = 60L
        var isDown = false
        val repeatRunnable = object : Runnable {
            override fun run() {
                if (!isDown) return
                doHapticTap(b); onKey(KeyEvent(special = SpecialKey.DELETE))
                handler.postDelayed(this, repeatDelay)
            }
        }
        b.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { doHapticTap(b); isDown = true; onKey(KeyEvent(special = SpecialKey.DELETE)); handler.postDelayed(repeatRunnable, initialDelay) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { isDown = false; handler.removeCallbacks(repeatRunnable) }
            }; true
        }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = halfGap; rightMargin = halfGap }
        row.addView(b, lp); specialIconButtons[SpecialKey.DELETE] = b
    }

    /**
     * Кастомный пробел со стрелками «◀ … ▶» и центровым label, который двигается между стрелками.
     */
    private fun addSpaceBar(parent: LinearLayout, weight: Float, leftM: Int, rightM: Int) {
        spaceBar = null
        spaceBar = SpaceBarView(context).also { it.setLanguageName(langLabel) }

        val controller = SpaceSwipeController(
            spaceView = spaceBar as View,
            langBubble = langBubble,
            peekProvider = { langPeekProvider?.invoke() },
            onSwitchLang = { step ->
                when (step) {
                    -1 -> onKey(KeyEvent(special = SpecialKey.LANG_PREV))
                    +1 -> onKey(KeyEvent(special = SpecialKey.LANG_NEXT))
                    else -> Unit
                }
            },
            onSendSpace = { onKey(KeyEvent(special = SpecialKey.SPACE)) },
            onSpaceLabelOffset = { /* dx -> spaceBar?.offsetLabel(dx) */ },    // <-- float
            onSpaceLabelReset  = { /* spaceBar?.resetOffset() */ }
        )
        controller.attach()

        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
            leftMargin = leftM; rightMargin = rightM
        }
        parent.addView(spaceBar, lp)
        // на случай старых обращений по карте:
        specialTextButtons[SpecialKey.SPACE] = Button(context).apply { text = langLabel }
    }

    // нижний ряд helpers
    @SuppressLint("ClickableViewAccessibility")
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

    @SuppressLint("ClickableViewAccessibility")
    private fun addModeBottomButton(parent: LinearLayout, which: SpecialKey, label: String, fixedDp: Int, leftM: Int, rightM: Int) {
        val b = Button(context).apply {
            text = label
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = false
            stateListAnimator = null
            setBackgroundColor(0xFF222222.toInt())
        }
        b.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { doHapticTap(v); popup.showSingle(b, label) }
                MotionEvent.ACTION_UP -> { popup.hideAll(); onKey(KeyEvent(special = which)) }
                MotionEvent.ACTION_CANCEL -> popup.hideAll()
            }
            true
        }
        val lp = LinearLayout.LayoutParams(dp(fixedDp), ViewGroup.LayoutParams.MATCH_PARENT).apply {
            leftMargin = leftM; rightMargin = rightM
        }
        parent.addView(b, lp)
        specialTextButtons[which] = b
    }

    fun addSpecialDot(
        parent: LinearLayout,
        fixedDp: Int,
        leftM: Int,
        rightM: Int
    ) {
        val layout = KeyboardLoader.load(context, R.xml.special_dot)
        val key = layout.rows.firstOrNull()?.keys?.firstOrNull()
        val cell = key?.let { makeKeyCell(it, defaultSinglePreviewDurationMs) }
        parent.addView(cell?.root, fixedLp(parent.context, fixedDp, leftM, rightM))
    }

    fun addSpecialComa(
        parent: LinearLayout,
        fixedDp: Int,
        leftM: Int,
        rightM: Int,
        altIconDp: Int,          // размер иконки (dp)
        altTint: Int?            // цвет tint для иконки (Int из ContextCompat.getColor)
    ) {
        // 1) Берём key из маленького layout'а (аналогично addSpecialDot).
        val layout = KeyboardLoader.load(context, R.xml.special_comma)
        val key = layout.rows.firstOrNull()?.keys?.firstOrNull() ?: return

        // 2) Делаем нормальную ячейку вашей фабрикой (даёт tap/preview/bubble как обычно).
        val cell = makeKeyCell(key, defaultSinglePreviewDurationMs)

        // 3) Оборачиваем в FrameLayout и кладём туда иконку микрофона как alt-индикатор.
        val container = FrameLayout(parent.context).apply {
            // сама клавиша
            addView(
                cell.root,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            // alt-иконка микрофона (визуальный хинт alt-функции; логики пока нет)
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_mic_24)
                    // компактный размер + аккуратная посадка
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    // Если передали цвет — красим «как alt»
                    if (altTint != null) {
                        imageTintList = ColorStateList.valueOf(altTint)
                    }
                    // лёгкая прозрачность, чтобы не спорила с лейблом
                    alpha = 0.9f
                },
                FrameLayout.LayoutParams(
                    dp(altIconDp),
                    dp(altIconDp),
                    Gravity.END or Gravity.TOP
                ).apply {
                    val m = dp(4)
                    leftMargin = m
                    topMargin = m
                }
            )

            // Long-press — заглушка: ничего не делаем (не перехватываем),
            // вся базовая логика остаётся у makeKeyCell.
            isHapticFeedbackEnabled = true
        }

        // 4) Вставляем фиксированной шириной, как просили.
        parent.addView(
            container,
            LinearLayout.LayoutParams(dp(fixedDp), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                leftMargin = leftM
                rightMargin = rightM
            }
        )
    }

    /* ---------- Вспомогательные мини-утилиты (локально, без влияния на проект) ---------- */

    private fun fixedLp(context: Context, fixedDp: Int, leftM: Int, rightM: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(context, fixedDp), ViewGroup.LayoutParams.MATCH_PARENT).apply {
            leftMargin = leftM
            rightMargin = rightM
        }

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()

    // ---------- виджеты ----------
    private fun styledButtonBg(): Button = Button(context).apply {
        text = ""; setBackgroundColor(0xFF444444.toInt()); stateListAnimator = null; setPadding(0, 0, 0, 0)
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
            v.altLabel?.let { altTv -> v.altBase?.takeIf { it.isNotEmpty() }?.let { altTv.text = displayAlt(it) } }
        }
        specialIconButtons[SpecialKey.SHIFT]?.let { applyShiftVisual(it) }
        spaceBar?.setLanguageName(langLabel)
    }
    private fun applyShiftVisual(shiftBtn: AppCompatImageButton) {
        when (shiftMode) {
            ShiftMode.OFF -> { shiftBtn.setImageResource(R.drawable.ic_shift_off_24); shiftBtn.alpha = 0.95f }
            ShiftMode.ONE_SHOT -> { shiftBtn.setImageResource(R.drawable.ic_shift_on_24); shiftBtn.alpha = 1.0f }
            ShiftMode.LOCKED -> { shiftBtn.setImageResource(R.drawable.ic_capslock_24); shiftBtn.alpha = 1.0f }
        }
    }

    // ---------- alt из XML ----------
    private fun hintFrom(k: KeySpec): String? =
        k.longPress?.map{ it.toString() }?.firstOrNull()?.takeIf { it.isNotEmpty() }

    private fun optionsFrom(k: KeySpec?): List<String> =
        k?.longPress?.map{ it.toString() } ?: emptyList()
}
