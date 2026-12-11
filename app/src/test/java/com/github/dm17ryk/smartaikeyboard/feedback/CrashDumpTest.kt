package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashDumpTest {

    private val state = listOf("process" to "com.example:llm", "keyboard language" to "en", "incognito" to "off")

    @Test
    fun `the dump lists the state, then the events and the log, oldest first`() {
        val dump = CrashDump.format(state, listOf("{\"e\":\"key\"}", "{\"e\":\"pick\"}"), listOf("line 1", "line 2"))
        assertEquals(
            "State\n" +
                "process: com.example:llm\n" +
                "keyboard language: en\n" +
                "incognito: off\n" +
                "\n" +
                "Debug events, oldest first (2)\n" +
                "{\"e\":\"key\"}\n" +
                "{\"e\":\"pick\"}\n" +
                "\n" +
                "App log, oldest first (2)\n" +
                "line 1\n" +
                "line 2",
            dump,
        )
    }

    @Test
    fun `without Debug mode the parts say why they are empty`() {
        val dump = CrashDump.format(state, emptyList(), emptyList())
        assertTrue(dump.contains("Debug events, oldest first: none (kept only in Debug mode, never in private fields or incognito)"))
        assertTrue(dump.contains("App log, oldest first: none (read only in Debug mode)"))
    }

    @Test
    fun `a crash seen at a later start has only its state`() {
        val dump = CrashDump.format(listOf("memory at exit" to "12 MB PSS"), events = null, log = null)
        assertEquals("State\nmemory at exit: 12 MB PSS", dump)
    }

    @Test
    fun `a value with line breaks stays on its line`() {
        val dump = CrashDump.format(listOf("odd" to "a\nb"), null, null)
        assertEquals("State\nodd: a b", dump)
    }

    @Test
    fun `only the newest events are kept`() {
        val events = (1..CrashDump.MAX_EVENTS + 50).map { "event $it" }
        val kept = CrashDump.newest(events, CrashDump.MAX_EVENTS)
        assertEquals(CrashDump.MAX_EVENTS, kept.size)
        assertEquals("event 51", kept.first())
        assertEquals("event ${CrashDump.MAX_EVENTS + 50}", kept.last())
    }

    @Test
    fun `a part is cut to its size limit, keeping the newest lines`() {
        val lines = (1..1000).map { "line $it " + "x".repeat(200) }
        val kept = CrashDump.newest(lines, maxLines = 1000)
        assertTrue(kept.sumOf { it.length + 1 } <= CrashDump.MAX_PART_CHARS)
        assertEquals(lines.last(), kept.last())
        assertTrue(kept.size < 1000)
    }

    @Test
    fun `a very long line is cut and kept on one line`() {
        val long = "a\n" + "b".repeat(CrashDump.MAX_LINE_CHARS * 2)
        val kept = CrashDump.newest(listOf(long), maxLines = 10).single()
        assertFalse(kept.contains('\n'))
        assertTrue(kept.endsWith("... (cut)"))
        assertEquals(CrashDump.MAX_LINE_CHARS + "... (cut)".length, kept.length)
    }

    @Test
    fun `the whole dump stays within its limits`() {
        val events = (1..5000).map { "{\"e\":\"key\",\"n\":$it,\"pad\":\"${"p".repeat(300)}\"}" }
        val log = (1..5000).map { "12-11 10:00:00.000 1 2 I Tag: ${"l".repeat(300)}" }
        val dump = CrashDump.format(state, events, log)
        assertTrue(dump.length <= 2 * CrashDump.MAX_PART_CHARS + 1_000)
    }

    @Test
    fun `head keeps the first lines and says when it cut`() {
        assertEquals("a\nb", CrashDump.head("a\nb", 5, 100))
        assertEquals("a\nb\n... (cut)", CrashDump.head("a\nb\nc", 2, 100))
        assertEquals("aaaa\n... (cut)", CrashDump.head("aaaa\nbbbb", 5, 7))
    }

    @Test
    fun `sizes and durations read plainly`() {
        assertEquals("512 MB", CrashDump.size(512L * 1024 * 1024))
        assertEquals("1.5 GB", CrashDump.size(1536L * 1024 * 1024))
        assertEquals("12 s", CrashDump.duration(12_000))
        assertEquals("5 min 3 s", CrashDump.duration(303_000))
        assertEquals("2 h 5 min", CrashDump.duration((2 * 3600 + 5 * 60) * 1000L))
    }
}
