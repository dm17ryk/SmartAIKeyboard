package com.github.dm17ryk.smartaikeyboard.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChangeNotesTest {

    private val good = """
        title: Draw me: a word becomes an emoji drawn as ASCII art
        issue: 217
        pr: 221
        events: draw_me, tool_draw_me
        tested: 2026-12-11
        ---
        Type a word and tap Draw me:
        the keyboard draws an emoji with characters.

        Test:
        - Type a word and tap Draw me.
        - Change the width.

        Watch for:
        - Broken lines in a chat app.
    """.trimIndent()

    private fun errors(text: String, id: String = "217-draw-me") = ChangeNotes.parse(id, text).errors

    private fun assertError(fragment: String, text: String, id: String = "217-draw-me") {
        val errors = errors(text, id)
        assertTrue("expected an error with '$fragment', got $errors", errors.any { fragment in it })
    }

    @Test
    fun `a good note is read whole`() {
        val parsed = ChangeNotes.parse("217-draw-me", good)
        assertEquals(emptyList<String>(), parsed.errors)
        val note = parsed.note!!
        assertEquals("Draw me: a word becomes an emoji drawn as ASCII art", note.title)
        assertEquals(listOf(217), note.issues)
        assertEquals(221, note.pr)
        assertEquals(listOf("draw_me", "tool_draw_me"), note.events)
        assertEquals("2026-12-11", note.testedOn)
        assertEquals("Type a word and tap Draw me: the keyboard draws an emoji with characters.", note.summary)
        assertEquals(listOf("Type a word and tap Draw me.", "Change the width."), note.steps)
        assertEquals(listOf("Broken lines in a chat app."), note.watchFor)
    }

    @Test
    fun `optional parts may be left out, and Windows line ends are fine`() {
        val text = "title: Fix\r\npr: 99\r\n---\r\nA fix.\r\nTest:\r\n- Try it.\r\n"
        val note = ChangeNotes.parse("99-fix", text).note!!
        assertEquals(emptyList<Int>(), note.issues)
        assertEquals(99, note.pr)
        assertEquals(emptyList<String>(), note.events)
        assertNull(note.testedOn)
        assertEquals(emptyList<String>(), note.watchFor)
    }

    @Test
    fun `several issues are allowed`() {
        assertEquals(listOf(193, 194), ChangeNotes.parse("193-ties", good.replace("issue: 217", "issue: 193, 194")).note!!.issues)
    }

    @Test
    fun `a missing title fails`() = assertError("no title", good.replace("title: Draw me: a word becomes an emoji drawn as ASCII art\n", ""))

    @Test
    fun `a title too long fails`() = assertError("longer than", good.replace("Draw me: a word", "x".repeat(100)))

    @Test
    fun `no Test steps fails`() =
        assertError("no 'Test:' steps", good.replace("- Type a word and tap Draw me.\n- Change the width.\n", ""))

    @Test
    fun `no Test heading at all fails`() = assertError("no 'Test:' steps", good.substringBefore("Test:"))

    @Test
    fun `a bad issue number fails`() {
        assertError("is not a number", good.replace("issue: 217", "issue: #217"))
        assertError("is not a number", good.replace("issue: 217", "issue: twelve"))
        assertError("is not a number", good.replace("issue: 217", "issue: 0"))
        assertError("issue: empty", good.replace("issue: 217", "issue:"))
    }

    @Test
    fun `two pr numbers fail`() = assertError("one number", good.replace("pr: 221", "pr: 221, 222"))

    @Test
    fun `neither issue nor pr fails`() = assertError("no issue or pr", good.replace("issue: 217\npr: 221\n", ""))

    @Test
    fun `an unknown key fails`() = assertError("unknown key 'author'", good.replace("pr: 221", "pr: 221\nauthor: me"))

    @Test
    fun `a key given twice fails`() = assertError("given twice", good.replace("pr: 221", "pr: 221\npr: 222"))

    @Test
    fun `a bad event name fails`() = assertError("not an event name", good.replace("draw_me, tool", "Draw-Me, tool"))

    @Test
    fun `a bad tested day fails`() {
        assertError("is not a day", good.replace("2026-12-11", "11.12.2026"))
        assertError("is not a day", good.replace("2026-12-11", "2026-13-01"))
    }

    @Test
    fun `a merge time in UTC is allowed`() {
        val text = good.replace("pr: 221", "pr: 221\nmerged: 2026-12-07T20:33:23Z")
        assertEquals(emptyList<String>(), errors(text))
    }

    @Test
    fun `a bad merge time fails`() {
        for (bad in listOf("2026-12-07", "2026-12-07 20:33:23", "2026-12-07T20:33:23+02:00", "2026-12-07T24:00:00Z", "2026-13-07T20:33:23Z", "")) {
            assertError("is not a UTC time", good.replace("pr: 221", "pr: 221\nmerged: $bad"))
        }
    }

    @Test
    fun `no separator fails`() = assertError("no '---'", good.replace("---\n", ""))

    @Test
    fun `no summary fails`() = assertError("no summary", good.replace("Type a word and tap Draw me:\nthe keyboard draws an emoji with characters.\n", ""))

    @Test
    fun `a step that is not a list item fails`() = assertError("must start with '- '", good.replace("- Change the width.", "Change the width."))

    @Test
    fun `Watch for before Test fails`() =
        assertError("after 'Test:'", good.replace("Test:", "Watch for:\n- x\nTest:").replace("\nWatch for:\n- Broken", "\n- Broken"))

    @Test
    fun `an empty Watch for fails`() = assertError("has no '- ' lines", good.replace("- Broken lines in a chat app.", ""))

    @Test
    fun `a bad file name fails`() = assertError("file name", good, id = "217_Draw me")

    /** Tests run from the app module; the folder is tried from there and from the repository root. */
    private fun notesDir(): File =
        listOf("../changes", "changes").map(::File).firstOrNull { it.isDirectory }
            ?: error("changes/ not found from ${File(".").absolutePath}")

    @Test
    fun `every change note in the repository is valid`() {
        val files = notesDir().listFiles().orEmpty().filter { it.name.endsWith(".md") && it.name != "README.md" }
        assertTrue("no change notes found", files.isNotEmpty())
        val problems = files.sortedBy { it.name }.flatMap { file ->
            ChangeNotes.parse(file.name.removeSuffix(".md"), file.readText()).errors.map { "${file.name}: $it" }
        }
        assertTrue("malformed change notes (see changes/README.md):\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `the change notes folder holds only notes and its README`() {
        val others = notesDir().listFiles().orEmpty().filterNot { it.isFile && it.name.endsWith(".md") }
        assertEquals(emptyList<File>(), others)
    }
}
