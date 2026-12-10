package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.engine.BigramModel
import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.Touch
import com.github.dm17ryk.smartaikeyboard.layout.Accents

/** The editor the keyboard types into (an InputConnection in the app, a fake in tests). */
interface TextTarget {
    /** Show [text] as the word being typed (underlined, still replaceable). */
    fun setComposing(text: CharSequence)
    /** Insert [text], replacing the word being typed if there is one. */
    fun commit(text: CharSequence)
    fun finishComposing()
    fun deleteBefore(count: Int)
    fun textBefore(count: Int): CharSequence?
    /** Up to [count] characters after the cursor; null when the editor cannot tell. */
    fun textAfter(count: Int): CharSequence? = null
}

/**
 * Typing logic between key presses and the editor, free of Android types.
 *
 * - Letters build the current word as composing text.
 * - Space and punctuation finish the word; the space may auto-correct it.
 * - An accidental space inside a word ("пр ивет") is undone when the next word finishes, and a
 *   space or a dash typed for a hyphen ("кто то", "кто–то") becomes the dictionary's hyphen.
 * - Backspace right after an auto-correction restores what was typed and remembers that word.
 * - The word before the current one (read from the editor) is passed to the corrector as context.
 */
class AutocorrectSession(
    private val target: TextTarget,
    private val corrector: () -> Corrector?,
) {
    /** False in password, e-mail, URL and similar fields: type exactly what was pressed. */
    var correctionEnabled: Boolean = true

    /** False in private (incognito) fields: nothing typed there is learned or remembered. */
    var learningEnabled: Boolean = true

    /** False when the user turned autocorrect off: words are never replaced, suggestions still show. */
    var autoCorrectEnabled: Boolean = true

    /** Receives every decision (debug mode): an event name and its fields. */
    var trace: (event: String, fields: List<Pair<String, Any?>>) -> Unit = { _, _ -> }

    /** Called whenever the word being typed changes (empty string = no word). */
    var onWordChanged: (String) -> Unit = {}

    /** Every word the keyboard put into the editor, for learning from what the user keeps or fixes. */
    var onCommitted: (CommittedWord) -> Unit = {}

    /** The last auto-correction was undone: [restored] is what the user had typed. */
    var onUndone: (restored: String) -> Unit = {}

    private data class Undo(val committed: String, val original: String, val learnWord: String?)

    /** A finished word followed by exactly one space: what was typed and what ended up in the editor. */
    private data class Previous(val typed: String, val committed: String)

    private val word = StringBuilder()
    /** Where each letter of [word] was touched; null for letters that came without a touch. */
    private val touches = ArrayList<Touch?>()
    /** Up to two previous words, each followed by exactly one space, with nothing else typed since. */
    private var previousWords: List<Previous> = emptyList()
    private var undo: Undo? = null

    /**
     * A word finished by an apostrophe, whose correction waits for the rest of the word: "o'm" is
     * "i'm", but "o'clock" and "y'all" are words of their own (see [finishContraction]).
     */
    private class Head(val typed: String, val corrected: String, val apostrophe: String)
    private var head: Head? = null
    /**
     * The word being typed continues letters already in the editor ("an" + "ything"): only part of
     * the word is known, so it is neither corrected nor merged.
     */
    private var attached = false
    /** A comma (or ; ! ?) was just typed right after a word: a letter now gets a space first. */
    private var spaceDue = false

    val currentWord: String get() = word.toString()

    /** The word being typed continues letters already in the editor: [currentWord] is only part of it. */
    val continuesText: Boolean get() = word.isNotEmpty() && attached

    /** A copy of where each letter of the current word was touched (the corrector's input with it). */
    fun currentTouches(): List<Touch?> = touches.toList()

    /**
     * True while the keyboard relies on the cursor staying where it left it: a backspace may still
     * undo the last correction, or the next word may still be merged with the previous ones.
     */
    val hasPendingEdit: Boolean get() = undo != null || previousWords.isNotEmpty() || spaceDue || head != null

    /** The cursor moved away from where the keyboard left it: forget the undo and the previous words. */
    fun onCursorMoved() {
        spaceDue = false
        undo = null
        head = null
        previousWords = emptyList()
    }

    /**
     * The word before the one being typed, read from the editor: [BigramModel.START] after a sentence
     * end or at the start of the field, null when it cannot be told (digits, symbols, long words cut off).
     */
    fun contextWord(): String? {
        val typed = currentWord
        val before = target.textBefore(CONTEXT_CHARS + typed.length)?.toString() ?: return null
        if (!before.endsWith(typed)) return null
        val atFieldStart = before.length < CONTEXT_CHARS + typed.length
        return previousWordOf(before.substring(0, before.length - typed.length), atFieldStart)
    }

    fun onLetter(text: String, touch: Touch? = null) {
        undo = null
        if (spaceDue && word.isEmpty()) {
            target.commit(" ")
            trace("space_after_punct", emptyList())
        }
        spaceDue = false
        if (word.isEmpty()) attached = target.textBefore(1)?.lastOrNull()?.let { isWordChar(it) || it in APOSTROPHES } == true
        word.append(text)
        repeat(text.length) { touches.add(if (text.length == 1) touch else null) }
        target.setComposing(word)
        onWordChanged(currentWord)
    }

    fun onSpace() {
        spaceDue = false
        finishWord(" ")
    }

    /** Punctuation, digits, symbols: finish the word, then insert [text]. */
    fun onSeparator(text: String) {
        // "ли ." -> "ли.": the space before closing punctuation goes, whoever typed it. A colon or
        // semicolon only takes the space the keyboard added after a word: " :)" stays a smiley.
        // Never in the middle of text: "hello |world" must keep the space between the words.
        val glueable = correctionEnabled && word.isEmpty() && text in CLOSING_PUNCT &&
            (text !in SMILEY_START || previousWords.isNotEmpty()) && cursorAtTextEnd()
        val spaces = if (glueable) spacesToGlue() else 0
        if (spaces > 0) {
            target.deleteBefore(spaces)
            trace("punct_glue", listOf("punct" to text, "spaces" to spaces))
        }
        finishWord("", apostrophe = text.takeIf { it.length == 1 && it[0] in APOSTROPHES })
        target.commit(text)
        previousWords = emptyList()
        val before = target.textBefore(2)?.toString()
        spaceDue = correctionEnabled && text in SPACE_AFTER && before != null && before.length == 2 && isWordChar(before[0])
    }

    /**
     * How many spaces (one or two) end the text after a letter, digit or closing mark ("word ",
     * "100% ", "(да)  "), so punctuation can take their place; 0 when nothing should be glued.
     */
    private fun spacesToGlue(): Int {
        val before = target.textBefore(MAX_GLUED_SPACES + 1)?.toString() ?: return 0
        val spaces = before.takeLastWhile { it == ' ' }.length.coerceAtMost(MAX_GLUED_SPACES)
        if (spaces == 0) return 0
        val mark = before.getOrNull(before.length - spaces - 1) ?: return 0
        return if (mark.isLetterOrDigit() || isMark(mark) || mark in GLUE_AFTER) spaces else 0
    }

    /** Nothing but whitespace (or nothing) after the cursor, or the editor cannot tell. */
    private fun cursorAtTextEnd(): Boolean {
        val after = target.textAfter(1) ?: return true
        return after.isEmpty() || after[0].isWhitespace()
    }

    fun onEnter(sendEnter: () -> Unit) {
        spaceDue = false
        finishWord("")
        previousWords = emptyList()
        undo = null
        sendEnter()
    }

    fun onBackspace(deleteOne: () -> Unit) {
        spaceDue = false
        if (word.isNotEmpty()) {
            // Editing the letters after an apostrophe keeps the waiting correction ("o'mm" -> "o'm").
            word.setLength(word.length - 1)
            if (touches.isNotEmpty()) touches.removeAt(touches.lastIndex)
            target.setComposing(word)
            onWordChanged(currentWord)
            return
        }
        val u = undo
        undo = null
        head = null // the apostrophe or text before it is being deleted
        previousWords = emptyList()
        if (u != null && target.textBefore(u.committed.length)?.toString() == u.committed) {
            target.deleteBefore(u.committed.length)
            target.commit(u.original)
            trace("undo", listOf("committed" to u.committed, "restored" to u.original, "learned" to u.learnWord))
            if (learningEnabled) u.learnWord?.let { corrector()?.addUserWord(it) }
            onUndone(u.original)
            return
        }
        deleteOne()
    }

    /** The user tapped a suggestion: it replaces the word being typed. */
    fun pick(suggestion: String) {
        val typed = currentWord
        val touched = touches.toList()
        word.setLength(0)
        touches.clear()
        target.commit("$suggestion ")
        previousWords = emptyList()
        undo = null
        head = null
        onWordChanged("")
        if (correctionEnabled && typed.isNotEmpty()) {
            onCommitted(CommittedWord(typed, suggestion, corrected = false, touches = touched, picked = true))
        }
    }

    /**
     * The user tapped the emoji suggested for the word being typed (#42), or a phrase it starts
     * (#140): [text] takes the word's place, followed by a space. Unlike [pick] this is not a
     * spelling fix, so nothing is learned from it.
     */
    fun replaceWord(text: String) {
        spaceDue = false
        word.setLength(0)
        touches.clear()
        target.commit("$text ")
        previousWords = emptyList()
        undo = null
        head = null
        onWordChanged("")
    }

    /**
     * The cursor moved or the field changed: forget everything about the current word. The word
     * stays in the editor as typed, so it is reported as committed (for learning) like any other.
     */
    fun reset() {
        spaceDue = false
        if (word.isNotEmpty()) {
            target.finishComposing()
            val typed = currentWord
            if (correctionEnabled && !attached && typed.none(::isMark)) {
                onCommitted(CommittedWord(typed, typed, corrected = false, touches = touches.toList()))
            }
        }
        word.setLength(0)
        touches.clear()
        previousWords = emptyList()
        undo = null
        head = null
        onWordChanged("")
    }

    /**
     * Finishes the word being typed and commits it with [trailing]. [apostrophe]: the word ends at
     * this apostrophe, so its correction waits for what follows ([head]).
     */
    private fun finishWord(trailing: String, apostrophe: String? = null) {
        val pending = head
        head = null
        if (word.isEmpty()) {
            // "dpgs' " -> "dogs' ": nothing after the apostrophe.
            if (pending != null && finishContraction(pending, "", trailing)) return
            if (trailing.isNotEmpty()) target.commit(trailing)
            previousWords = emptyList()
            undo = null
            return
        }
        val typed = currentWord
        if (pending != null && attached && finishContraction(pending, typed, trailing)) return
        // Acronyms and transliterations ("צה״ל", "צ׳רלי") and letters chosen with a stress mark or
        // dagesh ("за́мок", "בּ") are not in the dictionary: keep them as typed.
        val correctable = correctionEnabled && !attached && typed.none(::isMark)
        val context = if (correctable) contextWord() else null
        val touched = touches.toList()
        word.setLength(0)
        touches.clear()
        onWordChanged("")
        val c = if (correctable) corrector() else null
        if (!correctable) previousWords = emptyList()

        if (c != null && autoCorrectEnabled && mergeAccidentalSpaces(c, typed, trailing)) return
        if (c != null && autoCorrectEnabled && joinWrongDash(c, typed, trailing)) return

        val started = System.nanoTime()
        val result = c?.correct(typed, context, touched)
        val correctMs = (System.nanoTime() - started) / NANOS_PER_MS
        val suggested = result?.autoCorrection?.takeIf { autoCorrectEnabled }
        if (apostrophe != null && suggested != null) head = Head(typed, suggested, apostrophe)
        val auto = suggested?.takeIf { apostrophe == null }
        val out = auto ?: typed
        trace("word", listOf(
            "typed" to typed,
            "context" to context,
            "committed" to out,
            "corrected" to (auto != null),
            "checked" to (c != null),
            "known" to result?.typedIsKnown,
            "typedScore" to result?.typedScore,
            "candidates" to result?.suggestions?.map { listOf(it.text, it.kind.name, it.score, it.cost) },
            // Time the space bar waited for the corrector (0 when the suggestions already had it).
            "ms" to correctMs,
        ))
        target.commit(out + trailing)
        if (correctable) onCommitted(CommittedWord(typed, out, corrected = auto != null, touches = touched))
        undo = if (auto != null) Undo(out + trailing, typed, learnWord = typed) else null
        previousWords = if (trailing == " " && correctable) (previousWords + Previous(typed, out)).takeLast(MAX_MERGED - 1) else emptyList()
    }

    /**
     * The word after an apostrophe is finished: when it is a contraction ending ("m", "ve", "ll") or
     * nothing ("dogs'"), the word before the apostrophe gets its waiting correction ("o'm" -> "i'm").
     * A longer [rest] is a word of its own ("o'clock"), and both parts stay as typed.
     */
    private fun finishContraction(head: Head, rest: String, trailing: String): Boolean {
        if (rest.length > CONTRACTION_END_MAX) return false
        val typed = head.typed + head.apostrophe + rest
        if (target.textBefore(typed.length)?.toString() != typed) return false
        val fixed = head.corrected + head.apostrophe + rest
        word.setLength(0)
        touches.clear()
        onWordChanged("")
        target.setComposing("")
        target.deleteBefore(head.typed.length + head.apostrophe.length)
        target.commit(fixed + trailing)
        trace("contraction", listOf("typed" to typed, "committed" to fixed))
        // Replaces the head's journal entry, which recorded it as typed.
        onCommitted(CommittedWord(head.typed, head.corrected, corrected = true, touches = null, replaces = 1))
        undo = Undo(fixed + trailing, typed, learnWord = head.typed)
        previousWords = emptyList()
        return true
    }

    /**
     * Joins the word being finished with the previous one or two words when the spaces between them
     * were accidents ("пр ивет", "при в ет", "бол шое" with the space hit instead of "ь").
     */
    private fun mergeAccidentalSpaces(c: Corrector, typed: String, trailing: String): Boolean {
        for (n in previousWords.size downTo 1) { // the longest run first
            val parts = previousWords.takeLast(n)
            // The word being typed is still in the editor as composing text, right before the cursor.
            val expected = parts.joinToString(" ") { it.committed } + " " + typed
            val before = target.textBefore(CONTEXT_CHARS + expected.length)?.toString() ?: continue
            if (!before.endsWith(expected)) continue
            // "didn't he": the "t" is glued to an apostrophe, it is not a fragment of "the".
            val start = before.length - expected.length
            if (start > 0 && !before[start - 1].isWhitespace()) continue
            val context = previousWordOf(
                before.substring(0, before.length - expected.length),
                atFieldStart = before.length < CONTEXT_CHARS + expected.length,
            )
            // Judge what was typed: "пр ивет" is "привет" even if "пр" was already corrected to "по".
            val merged = c.tryMerge(parts.map { it.typed } + typed, context) ?: continue
            trace("merge", listOf("parts" to (parts.map { it.typed } + typed), "context" to context, "merged" to merged))
            target.setComposing("")
            target.deleteBefore(expected.length - typed.length)
            target.commit(merged + trailing)
            undo = Undo(merged + trailing, parts.joinToString(" ") { it.typed } + " " + typed, learnWord = null)
            onCommitted(CommittedWord(parts.joinToString(" ") { it.typed } + " " + typed, merged, corrected = true, touches = null, replaces = n))
            previousWords = emptyList()
            return true
        }
        return false
    }

    /**
     * "кто–то": a dash typed in place of a hyphen (an en or em dash, a minus sign) between the word
     * before and the one being finished, when the dictionary has them as one hyphenated word (#177).
     */
    private fun joinWrongDash(c: Corrector, typed: String, trailing: String): Boolean {
        val before = target.textBefore(CONTEXT_CHARS + typed.length)?.toString() ?: return false
        if (!before.endsWith(typed)) return false
        val head = before.substring(0, before.length - typed.length)
        if (head.length < 2 || head.last() !in WRONG_DASHES) return false
        var start = head.length - 1
        while (start > 0 && head[start - 1].isLetter()) start--
        // The word may be cut off by the start of what the editor returned.
        if (start == 0 && before.length == CONTEXT_CHARS + typed.length) return false
        val first = head.substring(start, head.length - 1)
        if (first.isEmpty()) return false
        val word = c.hyphenWord(listOf(first, typed)) ?: return false
        val original = first + head.last() + typed
        trace("dash_join", listOf("typed" to original, "joined" to word))
        target.setComposing("")
        target.deleteBefore(first.length + 1)
        target.commit(word + trailing)
        undo = Undo(word + trailing, original, learnWord = null)
        // Replaces the journal entry of the word before the dash.
        onCommitted(CommittedWord(original, word, corrected = true, touches = null, replaces = 1))
        previousWords = emptyList()
        return true
    }

    companion object {
        private const val CONTEXT_CHARS = 48
        /** Dashes typed where a word's hyphen belongs: figure, en and em dash, horizontal bar, minus. */
        private const val WRONG_DASHES = "‒–—―−"
        private const val NANOS_PER_MS = 1_000_000L
        /** At most this many tokens are joined into one word. */
        private const val MAX_MERGED = 3
        /** The typewriter apostrophe and the typographic one. */
        private const val APOSTROPHES = "'’"
        /** The longest contraction ending: "m", "s", "t", "d", "re", "ve", "ll". */
        private const val CONTRACTION_END_MAX = 2
        /** Hebrew geresh and gershayim: part of a word, like a letter. */
        const val HEBREW_MARKS = "׳״"

        /** A mark inside a word: geresh, gershayim, or a combining mark (stress mark, dagesh). */
        internal fun isMark(c: Char): Boolean = c in HEBREW_MARKS || Accents.isCombiningMark(c)

        /** A character that belongs to a word: a letter or a mark inside a word ([isMark]). */
        internal fun isWordChar(c: Char): Boolean = c.isLetter() || isMark(c)
        /** Punctuation that sticks to the word before it. */
        private val CLOSING_PUNCT = setOf(".", ",", "!", "?", ";", ":", "…")
        /** Punctuation followed by a space when a letter comes next ("a,b" -> "a, b"); not "." ("site.com"). */
        private val SPACE_AFTER = setOf(",", ";", "!", "?")
        /** Closing marks that punctuation sticks to, like a letter: "(да) ." -> "(да)." */
        private const val GLUE_AFTER = ")]}»\"'%" + HEBREW_MARKS
        private const val MAX_GLUED_SPACES = 2
        /** Punctuation that also starts a smiley (":)", ";)"), so a space typed before it stays. */
        private val SMILEY_START = setOf(":", ";")
        private const val SENTENCE_END =".!?\n"

        /** Last word of [text] (the text before the current word); see [contextWord]. */
        internal fun previousWordOf(text: String, atFieldStart: Boolean): String? {
            val trimmed = text.trimEnd(' ')
            if (trimmed.isEmpty()) return if (atFieldStart) BigramModel.START else null
            val last = trimmed.last()
            if (last in SENTENCE_END) return BigramModel.START
            if (!last.isLetter()) return null
            var start = trimmed.length
            while (start > 0 && trimmed[start - 1].isLetter()) start--
            if (start == 0 && !atFieldStart) return null // the word may be cut off
            return trimmed.substring(start)
        }
    }
}
