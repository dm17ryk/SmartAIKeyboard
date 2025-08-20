package com.github.dm17ryk.smartaikeyboard.ui

import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Свайп по пробелу с подтверждением на отпускании:
 * - MOVE: только визуальное превью (никакой смены языка)
 * - UP/CANCEL: финально решаем -1/0/+1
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
    private val onSpaceLabelOffset: (Float) -> Unit,
    private val onSpaceLabelReset: () -> Unit,
    private val startSwipeThresholdPx: Int = dp(spaceView, 6f),
    private val switchThresholdPx: Int = dp(spaceView, 48f),
) {
    private var downX = 0f
    private var downY = 0f
    private var totalDx = 0f
    private var swiping = false

    fun attach() {
        spaceView.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    totalDx = 0f
                    swiping = false

                    // Показ бабла (без смены языка)
                    peekProvider.invoke()?.let { (prev, cur, next) ->
                        langBubble.setLabels(prev, cur, next)
                    } ?: langBubble.setLabels("", "", "")
                    langBubble.showAboveCentered(v)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY

                    if (!swiping && abs(dx) > abs(dy) && abs(dx) >= startSwipeThresholdPx) {
                        swiping = true
                    }

                    if (swiping) {
                        totalDx = dx

                        // Сдвиг подписи на пробеле (защита от NPE внутри вашей реализации)
                        try {
                            onSpaceLabelOffset(dx)
                        } catch (_: Throwable) {
                            // игнорируем, чтобы не падать — бабл останется работать
                        }

                        // "прокрутка" в бабле: при |dx| == порогу соседний язык визуально по центру
                        val bubbleWidth = v.rootView.width.takeIf { it > 0 }?.toFloat()
                            ?: v.resources.displayMetrics.widthPixels.toFloat()
                        val slotWidth = bubbleWidth / 3f
                        val progress = (dx / switchThresholdPx)
                            .coerceIn(-1f, 1f) // -1..+1
                        val translatePx = progress * slotWidth
                        langBubble.offsetCenter(translatePx)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (langBubble.isShowing) langBubble.dismiss()

                    try { onSpaceLabelReset() } catch (_: Throwable) { /* no-op */ }

                    if (swiping) {
                        val step = when {
                            totalDx >= switchThresholdPx -> -1   // вправо => prev
                            totalDx <= -switchThresholdPx -> +1  // влево => next
                            else -> 0
                        }
                        if (step != 0) onSwitchLang(step)
                    } else {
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
