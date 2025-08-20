package com.github.dm17ryk.smartaikeyboard.ui

import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Контроллер свайпа по пробелу для переключения языка с подтверждением НА ОТПУСКАНИИ.
 *
 * Поведение:
 * - ACTION_DOWN: показываем бабл над пробелом с (prev, current, next).
 * - ACTION_MOVE: двигаем метку на пробеле и "прокручиваем" содержимое бабла (без смены языка).
 * - ACTION_UP/CANCEL: считаем финальный шаг [-1,0,+1] и вызываем onSwitchLang(step). Если свайпа нет — отправляем обычный SPACE.
 *
 * Направление:
 * - Свайп ВПРАВО => выбирается ЛЕВЫЙ (previous) язык => step = -1
 * - Свайп ВЛЕВО  => выбирается ПРАВЫЙ (next)     язык => step = +1
 */
class SpaceSwipeController(
    private val spaceView: View,
    private val langBubble: LangSwipeBubble,
    /** Возвращает Triple(prev, current, next). Если null — покажем пустые строки. */
    private val peekProvider: () -> Triple<String, String, String>?,
    /** Коллбэк финального выбора языка: -1 (prev), 0 (stay), +1 (next) */
    private val onSwitchLang: (Int) -> Unit,
    /** Коллбэк обычного пробела, если свайпа нет */
    private val onSendSpace: () -> Unit,
    /** Смещение подписи языка на пробеле (в пикселях), можно просто пробрасывать dx */
    private val onSpaceLabelOffset: (Float) -> Unit,
    /** Сброс смещения подписи языка на пробеле (вернуть по центру) */
    private val onSpaceLabelReset: () -> Unit,
    /** Порог начала свайпа (чтобы не реагировать на микродвижения), по умолчанию 6dp */
    private val startSwipeThresholdPx: Int = dp(spaceView, 6f),
    /** Порог подтверждения перехода к соседнему языку, по умолчанию 48dp */
    private val switchThresholdPx: Int = dp(spaceView, 48f),
) {

    private var downX = 0f
    private var downY = 0f
    private var totalDx = 0f
    private var swiping = false

    /** Подключает контроллер как onTouchListener к spaceView */
    fun attach() {
        spaceView.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    totalDx = 0f
                    swiping = false

                    // Показать бабл с тройкой языков (без смены текущего!)
                    val triple = peekProvider.invoke()
                    if (triple != null) {
                        langBubble.setLabels(triple.first, triple.second, triple.third)
                    } else {
                        langBubble.setLabels("", "", "")
                    }
                    langBubble.showAboveCentered(v)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY

                    // Решаем, это "наш" горизонтальный свайп?
                    if (!swiping && abs(dx) > abs(dy) && abs(dx) >= startSwipeThresholdPx) {
                        swiping = true
                    }

                    if (swiping) {
                        totalDx = dx

                        // 1) Сдвиг подписи языка на самой клавише пробела
                        onSpaceLabelOffset(dx)

                        // 2) Горизонтальная "прокрутка" в бабле:
                        // хотим, чтобы при |dx| == switchThresholdPx центральную позицию занял соседний язык.
                        val bubbleWidth = v.rootView.width.toFloat().coerceAtLeast(1f)
                        val slotWidth = bubbleWidth / 3f
                        val progress = (dx / switchThresholdPx).coerceIn(-1f, 1f) // -1..+1
                        val translatePx = progress * slotWidth
                        langBubble.offsetCenter(translatePx)
                    }

                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Убираем бабл и сбрасываем подпись пробела
                    if (langBubble.isShowing) langBubble.dismiss()
                    onSpaceLabelReset()

                    if (swiping) {
                        // Финальное решение по dx: -1 (prev), 0 (stay), +1 (next)
                        val step = when {
                            totalDx >= switchThresholdPx -> -1   // свайп вправо => prev
                            totalDx <= -switchThresholdPx -> +1  // свайп влево => next
                            else -> 0
                        }
                        if (step != 0) onSwitchLang(step)
                        // если 0 — просто ничего не делаем (остались на текущем)
                    } else {
                        // Это не свайп — обычный пробел
                        onSendSpace()
                    }

                    swiping = false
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
