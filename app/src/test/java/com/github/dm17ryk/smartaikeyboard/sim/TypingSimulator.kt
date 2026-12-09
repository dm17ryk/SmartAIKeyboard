package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.Touch
import com.github.dm17ryk.smartaikeyboard.ime.AutocorrectSession
import com.github.dm17ryk.smartaikeyboard.ime.TextTarget

/** One key event as the keyboard service hands it to [AutocorrectSession]. */
internal sealed interface Stroke {
    data class Letter(val text: String, val touch: Touch?) : Stroke
    data object Space : Stroke
    data class Mark(val text: String) : Stroke
}

/**
 * Types sentences the way a person would ([Typist]) and runs the key events through the real typing
 * path ([AutocorrectSession] and [Corrector]) with an editor that behaves like InputConnection.
 */
internal object TypingSimulator {

    /** The key events of typing [sentence]; a final space finishes the last word. */
    fun strokes(sentence: String, keyboard: SimKeyboard, typist: Typist): List<Stroke> = buildList {
        for (c in sentence) when {
            c == ' ' -> typist.pressSpace().forEach { (x, y) -> stroke(keyboard.hit(x, y), upper = false)?.let(::add) }
            keyboard.center(c) != null ->
                typist.pressKey(c).forEach { (x, y) -> stroke(keyboard.hit(x, y), c.isUpperCase())?.let(::add) }
            // Not on the letter layout (digits, punctuation, long-press letters such as ё): typed exactly.
            isWordPart(c) -> add(Stroke.Letter(c.toString(), null))
            else -> add(Stroke.Mark(c.toString()))
        }
        add(Stroke.Space)
    }

    private fun stroke(hit: SimKeyboard.Hit, upper: Boolean): Stroke? = when (hit) {
        is SimKeyboard.Hit.Key -> {
            val text = if (upper) hit.ch.uppercase() else hit.ch.toString()
            if (isWordPart(hit.ch)) Stroke.Letter(text, hit.touch) else Stroke.Mark(text)
        }
        SimKeyboard.Hit.Space -> Stroke.Space
        SimKeyboard.Hit.Off -> null
    }

    /** What LlmKeyboardService sends to [AutocorrectSession.onLetter] rather than onSeparator. */
    private fun isWordPart(c: Char) = c.isLetter() || c == '-' || c in AutocorrectSession.HEBREW_MARKS

    class Outcome(val text: String, val finishNanos: List<Long>)

    /** The text the editor ends up with, and how long each space or punctuation press took. */
    fun replay(strokes: List<Stroke>, corrector: Corrector, correct: Boolean): Outcome {
        val editor = SimEditor()
        val session = AutocorrectSession(editor) { corrector }.apply {
            correctionEnabled = correct
            learningEnabled = false
        }
        val times = ArrayList<Long>()
        fun timed(block: () -> Unit) {
            val t0 = System.nanoTime()
            block()
            times += System.nanoTime() - t0
        }
        for (s in strokes) when (s) {
            is Stroke.Letter -> session.onLetter(s.text, s.touch)
            Stroke.Space -> timed { session.onSpace() }
            is Stroke.Mark -> timed { session.onSeparator(s.text) }
        }
        return Outcome(editor.toString().trim(), times)
    }

    /**
     * For each word of [reference], the word of [output] it lines up with in a word-level
     * edit-distance alignment, or null when it was dropped.
     */
    fun align(reference: List<String>, output: List<String>): List<String?> {
        val n = reference.size
        val m = output.size
        val d = Array(n + 1) { i -> IntArray(m + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..n) for (j in 1..m) {
            val same = if (reference[i - 1] == output[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j - 1] + same, d[i - 1][j] + 1, d[i][j - 1] + 1)
        }
        val aligned = arrayOfNulls<String>(n)
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            val same = if (reference[i - 1] == output[j - 1]) 0 else 1
            when (d[i][j]) {
                d[i - 1][j - 1] + same -> { aligned[i - 1] = output[j - 1]; i--; j-- }
                d[i - 1][j] + 1 -> i--
                else -> j--
            }
        }
        return aligned.toList()
    }

    fun words(text: String): List<String> = text.split(' ', '\n').filter { it.isNotEmpty() }

    /**
     * An editor with the cursor at the end and an optional composing region, like InputConnection.
     * [textAfter] keeps the interface default (null), which the session reads as "cursor at the end".
     */
    private class SimEditor : TextTarget {
        private val text = StringBuilder()
        private var composingStart = -1

        override fun setComposing(text: CharSequence) {
            clearComposing()
            composingStart = if (text.isEmpty()) -1 else this.text.length
            this.text.append(text)
        }
        override fun commit(text: CharSequence) { clearComposing(); this.text.append(text) }
        override fun finishComposing() { composingStart = -1 }
        override fun deleteBefore(count: Int) { text.setLength(maxOf(0, text.length - count)) }
        override fun textBefore(count: Int): CharSequence = text.substring(maxOf(0, text.length - count))

        private fun clearComposing() {
            if (composingStart >= 0) text.setLength(composingStart)
            composingStart = -1
        }
        override fun toString() = text.toString()
    }
}
