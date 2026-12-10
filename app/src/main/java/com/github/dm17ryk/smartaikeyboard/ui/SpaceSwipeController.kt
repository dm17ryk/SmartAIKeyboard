package com.github.dm17ryk.smartaikeyboard.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.HapticFeedbackConstants
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Свайп по пробелу с подтверждением на отпускании:
 * - MOVE: только визуальное превью (никакой смены языка)
 * - UP/CANCEL: финально решаем -1/0/+1 и вызываем onSwitchLang один раз
 *
 * Бабл показывается ТОЛЬКО после того, как движение стало свайпом (превысило порог и доминирует по X).
 *
 * Направление:
 *  - ВПРАВО  => prev (step = -1)
 *  - ВЛЕВО   => next (step = +1)
 */
class SpaceSwipeController(
    private val spaceView: View,
    private val langBubble: LangSwipeBubble,
    private val peekProvider: () -> Triple<String, String, String>?,
    private val onSwitchLang: (Int) -> Unit,
    private val onSendSpace: () -> Unit,
    /** Plays a gesture vibration ([HapticFeedbackConstants]); the keyboard decides whether it may. */
    private val feedback: (View, Int) -> Unit = { v, kind -> v.performHapticFeedback(kind) },
    /** Hold, then slide: moves the cursor by this many characters (negative = left). Null turns it off. */
    private val onMoveCursor: ((Int) -> Unit)? = null,
    private val onSpaceLabelOffset: (Float) -> Unit,
    private val onSpaceLabelReset: () -> Unit,
    private val startSwipeThresholdPx: Int = dp(spaceView, 6f),
    private val switchThresholdPx: Int = dp(spaceView, 48f),
    private val cursorStepPx: Int = dp(spaceView, 11f),
) {
    /** Set when the hold turned into cursor control; the slide then moves the cursor, not the language. */
    private var cursorMode = false
    private var cursorAnchorX = 0f
    private var cursorMoved = false
    private var lastX = 0f
    private var downX = 0f
    private var downY = 0f
    private var totalDx = 0f
    private var swiping = false
    private var finished = false // гарантируем 1 завершение на жест

    // Добавлены поля для управления тактильной отдачей
    private val longPressDelay = 300L
    private var longTriggered = false
    private val longPressRunnable = Runnable {
        longTriggered = true
        feedback(spaceView, HapticFeedbackConstants.LONG_PRESS)
        if (onMoveCursor != null && !swiping) {
            cursorMode = true
            cursorAnchorX = lastX
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        spaceView.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    finished = false
                    v.isPressed = true // sinks the keycap
                    downX = e.rawX
                    downY = e.rawY
                    lastX = e.rawX
                    cursorMode = false
                    cursorMoved = false
                    totalDx = 0f
                    swiping = false
                    // Сброс флага и вибрация при коротком нажатии
                    longTriggered = false
                    // The press vibration comes from the keycap (KeyHaptics).
                    // Запуск таймера для вибрации долгого нажатия
                    spaceView.postDelayed(longPressRunnable, longPressDelay)
                    // ВАЖНО: на DOWN бабл НЕ показываем
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (finished) return@setOnTouchListener true

                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    lastX = e.rawX

                    if (cursorMode) {
                        val steps = ((e.rawX - cursorAnchorX) / cursorStepPx).toInt()
                        if (steps != 0) {
                            cursorAnchorX += steps * cursorStepPx
                            cursorMoved = true
                            feedback(v, HapticFeedbackConstants.CLOCK_TICK)
                            onMoveCursor?.invoke(steps)
                        }
                        return@setOnTouchListener true
                    }

                    // Решаем, это "наш" горизонтальный свайп?
                    if (!swiping && abs(dx) > abs(dy) && abs(dx) >= startSwipeThresholdPx) {
                        swiping = true
                        if (!longTriggered) {
                            // Отменяем вибрацию долгого нажатия, т.к. жест стал свайпом
                            spaceView.removeCallbacks(longPressRunnable)
                        }
                        // Теперь, когда жест стал свайпом — показываем бабл и заполняем его
                        peekProvider.invoke()?.let { (prev, cur, next) ->
                            langBubble.setLabels(prev, cur, next) // без стрелок
                        } ?: langBubble.setLabels("", "", "")
                        langBubble.showAboveCentered(v)
                    }

                    if (swiping) {
                        totalDx = dx

                        // 1) Сдвиг подписи языка на пробеле (безопасно)
                        try { onSpaceLabelOffset(dx) } catch (_: Throwable) { /* no-op */ }

                        // 2) "Прокрутка" в бабле — визуально доводим соседний язык к центру у порога
                        val bubbleWidth = v.rootView.width.takeIf { it > 0 }?.toFloat()
                            ?: v.resources.displayMetrics.widthPixels.toFloat()
                        val slotWidth = bubbleWidth / 3f
                        val progress = (dx / switchThresholdPx).coerceIn(-1f, 1f)
                        val translatePx = progress * slotWidth
                        langBubble.offsetCenter(translatePx)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    if (finished) return@setOnTouchListener true
                    finished = true
                    // Отменяем отложенную вибрацию (если ещё не сработала)
                    spaceView.removeCallbacks(longPressRunnable)

                    if (langBubble.isShowing) langBubble.dismiss()
                    try { onSpaceLabelReset() } catch (_: Throwable) { /* no-op */ }

                    if (cursorMode) {
                        // A hold without sliding is still a space.
                        if (!cursorMoved && e.actionMasked == MotionEvent.ACTION_UP) onSendSpace()
                    } else if (swiping) {
                        val step = when {
                            totalDx >= switchThresholdPx -> -1   // вправо => prev
                            totalDx <= -switchThresholdPx -> +1  // влево => next
                            else -> 0
                        }
                        if (step != 0 && !longTriggered) {
                            // Короткая вибрация на отпускании после свайпа
                            feedback(v, HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                        if (step != 0) {
                            // ВАЖНО: откладываем смену языка в очередь UI, чтобы не ребилдить layout в середине dispatch'а
                            spaceView.post { onSwitchLang(step) }
                        }
                        // step == 0 → остались на текущем, ничего не делаем
                    } else {
                        // Не было свайпа → обычный пробел
                        onSendSpace()
                    }
                    true
                }

                else -> false
            }
        }
    }

    companion object {
        private fun dp(view: View, value: Float): Int =
            (value * view.resources.displayMetrics.density).roundToInt()
    }
}
