package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.engine.Corrector

/** The editor the keyboard types into (an InputConnection in the app, a fake in tests). */
interface TextTarget {
    /** Show [text] as the word being typed (underlined, still replaceable). */
    fun setComposing(text: CharSequence)
    /** Insert [text], replacing the word being typed if there is one. */
    fun commit(text: CharSequence)
    fun finishComposing()
    fun deleteBefore(count: Int)
    fun textBefore(count: Int): CharSequence?
}

/**
 * Typing logic between key presses and the editor, free of Android types.
 *
 * - Letters build the current word as composing text.
 * - Space and punctuation finish the word; the space may auto-correct it.
 * - An accidental space inside a word ("пр ивет") is undone when the next word finishes.
 * - Backspace right after an auto-correction restores what was typed and remembers that word.
 */
class AutocorrectSession(
    private val target: TextTarget,
    private val corrector: () -> Corrector?,
) {
    /** False in password, e-mail, URL and similar fields: type exactly what was pressed. */
    var correctionEnabled: Boolean = true

    /** Called whenever the word being typed changes (empty string = no word). */
    var onWordChanged: (String) -> Unit = {}

    private data class Undo(val committed: String, val original: String, val learnWord: String?)

    private val word = StringBuilder()
    /** Previous word as typed, when it was followed by exactly one space and nothing else since. */
    private var previousWord: String? = null
    private var undo: Undo? = null

    val currentWord: String get() = word.toString()

    fun onLetter(text: String) {
        undo = null
        word.append(text)
        target.setComposing(word)
        onWordChanged(currentWord)
    }

    fun onSpace() = finishWord(" ")

    /** Punctuation, digits, symbols: finish the word, then insert [text]. */
    fun onSeparator(text: String) {
        finishWord("")
        target.commit(text)
        previousWord = null
    }

    fun onEnter(sendEnter: () -> Unit) {
        finishWord("")
        previousWord = null
        undo = null
        sendEnter()
    }

    fun onBackspace(deleteOne: () -> Unit) {
        if (word.isNotEmpty()) {
            word.setLength(word.length - 1)
            target.setComposing(word)
            onWordChanged(currentWord)
            return
        }
        val u = undo
        undo = null
        previousWord = null
        if (u != null && target.textBefore(u.committed.length)?.toString() == u.committed) {
            target.deleteBefore(u.committed.length)
            target.commit(u.original)
            u.learnWord?.let { corrector()?.addUserWord(it) }
            return
        }
        deleteOne()
    }

    /** The user tapped a suggestion: it replaces the word being typed. */
    fun pick(suggestion: String) {
        word.setLength(0)
        target.commit("$suggestion ")
        previousWord = null
        undo = null
        onWordChanged("")
    }

    /** The cursor moved or the field changed: forget everything about the current word. */
    fun reset() {
        if (word.isNotEmpty()) target.finishComposing()
        word.setLength(0)
        previousWord = null
        undo = null
        onWordChanged("")
    }

    private fun finishWord(trailing: String) {
        if (word.isEmpty()) {
            if (trailing.isNotEmpty()) target.commit(trailing)
            previousWord = null
            undo = null
            return
        }
        val typed = currentWord
        word.setLength(0)
        onWordChanged("")
        val c = if (correctionEnabled) corrector() else null

        val prev = previousWord
        if (c != null && prev != null && mergeAccidentalSpace(c, prev, typed, trailing)) return

        val auto = c?.correct(typed)?.autoCorrection
        val out = auto ?: typed
        target.commit(out + trailing)
        undo = if (auto != null) Undo(out + trailing, typed, learnWord = typed) else null
        previousWord = if (trailing == " " && auto == null) typed else null
    }

    private fun mergeAccidentalSpace(c: Corrector, prev: String, typed: String, trailing: String): Boolean {
        val merged = c.tryMerge(prev, typed) ?: return false
        // The word being typed is still in the editor as composing text, right before the cursor.
        val expected = "$prev $typed"
        if (target.textBefore(expected.length)?.toString() != expected) return false
        target.setComposing("")
        target.deleteBefore(prev.length + 1)
        target.commit(merged + trailing)
        undo = Undo(merged + trailing, "$prev $typed", learnWord = null)
        previousWord = null
        return true
    }
}
