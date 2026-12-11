package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Edit
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Field
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Pick
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Scope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RewriteEditTest {
    /** A field holding [text] with the cursor or selection at [start]..[end]. */
    private fun field(text: String, start: Int, end: Int = start) =
        Field(text.substring(0, start), text.substring(start, end), text.substring(end), start, end)

    /** Applies [edit] to [text] the way the editor does. */
    private fun apply(text: String, edit: Edit) = text.substring(0, edit.start) + edit.replacement + text.substring(edit.end)

    @Test
    fun `without a selection the whole field is rewritten, without the spaces around it`() {
        val pick = RewriteEdit.pick(field("  Hello there \n", 3))
        assertEquals(Pick.Ok(Scope(2, 13, "Hello there")), pick)
    }

    @Test
    fun `a selection is rewritten on its own`() {
        val text = "First line. Second line."
        val pick = RewriteEdit.pick(field(text, 12, 24))
        assertEquals(Pick.Ok(Scope(12, 24, "Second line.")), pick)
    }

    @Test
    fun `positions stay absolute when only part of the field was read`() {
        // The editor gave 4 characters before a cursor at 100: the text starts at 96.
        val f = Field("abcd", "", " efg", 100, 100)
        assertEquals(Pick.Ok(Scope(96, 104, "abcd efg")), RewriteEdit.pick(f))
    }

    @Test
    fun `an empty field or a selection of spaces has nothing to rewrite`() {
        assertEquals(Pick.Empty, RewriteEdit.pick(field("", 0)))
        assertEquals(Pick.Empty, RewriteEdit.pick(field("a   b", 1, 4)))
    }

    @Test
    fun `text longer than the limit asks for a selection`() {
        val long = "x".repeat(RewriteEdit.MAX_CHARS + 1)
        assertEquals(Pick.TooLong, RewriteEdit.pick(field(long, 0)))
        assertEquals(Pick.TooLong, RewriteEdit.pick(field(long, 0, long.length)))
        assertTrue(RewriteEdit.pick(field("x".repeat(RewriteEdit.MAX_CHARS), 0)) is Pick.Ok)
    }

    @Test
    fun `a field cut at the reading window counts as too long even when the cut part is short`() {
        val f = Field("y".repeat(RewriteEdit.WINDOW), "", "", RewriteEdit.WINDOW + 50, RewriteEdit.WINDOW + 50)
        assertEquals(Pick.TooLong, RewriteEdit.pick(f))
    }

    @Test
    fun `insert replaces the text, and undo brings it back`() {
        val text = "Say: hi there!"
        val scope = Scope(5, 14, "hi there!")
        val edit = RewriteEdit.insert(scope, " Good day to you. ")
        val after = apply(text, edit)
        assertEquals("Say: Good day to you.", after)

        val undo = RewriteEdit.undo(edit, RewriteEdit.replaced(scope, edit))
        assertEquals(text, apply(after, undo))
    }

    @Test
    fun `tidy trims a one-line answer and keeps the rows of a several-line one lined up`() {
        assertEquals("Good day.", RewriteEdit.tidy("  Good day. \n"))
        assertEquals("", RewriteEdit.tidy(" \n \t\n"))
        // ASCII art (#217): only the blank lines before and the whitespace after go.
        val art = "  _   _\n | |_| |\n |_| |_|"
        assertEquals(art, RewriteEdit.tidy("\n \n$art   \n\n"))
        assertEquals("line one\n  line two", RewriteEdit.tidy("line one\n  line two\n"))
    }

    @Test
    fun `insert keeps an ASCII-art answer's first row indented`() {
        val art = "  _   _\n | |_| |\n |_| |_|"
        val edit = RewriteEdit.insert(Scope(0, 2, "hi"), "\n$art\n")
        assertEquals(art, edit.replacement)
        assertEquals("hi\n$art", apply("hi", RewriteEdit.add(Scope(0, 2, "hi"), art)))
    }

    @Test
    fun `add puts the answer after the text with a space, and undo removes it`() {
        val text = "Hello world"
        val scope = Scope(0, 11, text)
        val edit = RewriteEdit.add(scope, "Привет, мир")
        val after = apply(text, edit)
        assertEquals("Hello world Привет, мир", after)
        assertEquals(text, apply(after, RewriteEdit.undo(edit, RewriteEdit.replaced(scope, edit))))
    }

    @Test
    fun `a second insert of the same answer changes nothing, so it keeps the first undo`() {
        val scope = Scope(5, 14, "hi there!")
        val first = RewriteEdit.insert(scope, "Good day.")
        assertFalse(RewriteEdit.changesNothing(scope, first))
        // After the first Insert the answer is the text the panel works on.
        val inserted = Scope(first.start, first.start + first.replacement.length, first.replacement)
        assertTrue(RewriteEdit.changesNothing(inserted, RewriteEdit.insert(inserted, "Good day.")))
        // Add always changes the field.
        assertFalse(RewriteEdit.changesNothing(inserted, RewriteEdit.add(inserted, "Good day.")))
    }

    @Test
    fun `add starts a new line when the text has several lines`() {
        val scope = Scope(0, 9, "One\nTwo 3")
        assertEquals("\nУно\nДва", RewriteEdit.add(scope, "Уно\nДва").replacement)
    }

    @Test
    fun `an answer is written only while the field still holds the text it was made from`() {
        val scope = Scope(4, 9, "hello")
        assertTrue(RewriteEdit.stillHolds(field("Say hello!", 10), scope))
        // A paste over the text since the panel read it.
        assertFalse(RewriteEdit.stillHolds(field("Say PASTED TEXT!", 16), scope))
    }

    @Test
    fun `undo of a long answer reads far enough back to see all of it`() {
        val answer = "z".repeat(RewriteEdit.MAX_CHARS + 500)
        val text = "Start: $answer"
        val edit = Edit(7, 7 + answer.length, answer)
        val window = RewriteEdit.windowFor(answer.length)
        assertTrue(window > answer.length)
        // The cursor sits after the answer; read [window] characters before it, as the panel does.
        val read = Field(text.takeLast(window), "", "", text.length, text.length)
        assertTrue(RewriteEdit.canUndo(read, edit))
    }

    @Test
    fun `undo is offered only while the field still holds the answer`() {
        val edit = Edit(4, 8, "abcd")
        assertTrue(RewriteEdit.canUndo(field("xyz abcd!", 9), edit))
        assertFalse(RewriteEdit.canUndo(field("xyz abXd!", 9), edit))
        assertFalse(RewriteEdit.canUndo(field("xyz ab", 6), edit))
        // Only part of the field was read, and the answer starts before that part.
        assertFalse(RewriteEdit.canUndo(Field("cd!", "", "", 9, 9), edit))
    }
}
