package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayPayloadTest {
    private val java = CrashInfo(
        kind = CrashKind.JAVA,
        time = 1_765_454_400_000,
        version = "1.2.3 (build 10203)",
        device = "samsung SM-S938B, Android 16 (API 36)",
        process = "app",
        title = "IllegalStateException",
        trace = "java.lang.IllegalStateException\n    at a.B.c(B.kt:1)",
        dump = "State\ndebug mode: off",
    )

    private fun body(info: CrashInfo, installId: String? = null) = RelayPayload.json(info, installId)!!

    @Test
    fun `a crash becomes schema 1 with every required field`() {
        assertEquals(
            "{\"schema\":1,\"kind\":\"java\",\"time\":1765454400000,\"appVersion\":\"1.2.3 (build 10203)\"," +
                "\"maker\":\"samsung\",\"model\":\"SM-S938B\",\"android\":\"16 (API 36)\",\"process\":\"app\"," +
                "\"stack\":\"java.lang.IllegalStateException\\n    at a.B.c(B.kt:1)\",\"dump\":\"State\\ndebug mode: off\"}",
            body(java),
        )
    }

    @Test
    fun `a freeze is not sent through the relay`() {
        assertNull(RelayPayload.json(java.copy(kind = CrashKind.ANR)))
        assertNull(RelayPayload.relayKind(CrashKind.ANR))
    }

    @Test
    fun `a native crash carries its signal`() {
        val native = java.copy(kind = CrashKind.NATIVE, title = "signal 11 (SIGSEGV)", trace = "Native crash in the llm process, signal 11 (SIGSEGV)")
        val json = body(native)
        assertTrue(json.contains("\"kind\":\"native\""))
        assertTrue(json.contains("\"signal\":11"))
    }

    @Test
    fun `a signal the relay would refuse is left out`() {
        assertNull(RelayPayload.signal(java.copy(kind = CrashKind.NATIVE, title = "signal 99")))
        assertNull(RelayPayload.signal(java.copy(title = "signal 11 (SIGSEGV)")))
    }

    @Test
    fun `the install id goes only when given, and only in the shape the relay takes`() {
        assertFalse(body(java).contains("installId"))
        assertTrue(body(java, "0f8fad5b-d9cb-469f-a165-70867728950e").contains("\"installId\":\"0f8fad5b-d9cb-469f-a165-70867728950e\""))
        assertFalse(body(java, "no spaces allowed").contains("installId"))
    }

    @Test
    fun `no dump field when the crash has no dump`() {
        assertFalse(body(java.copy(dump = "")).contains("\"dump\""))
    }

    @Test
    fun `the phone line splits into maker, model and Android version`() {
        assertEquals(RelayPayload.Phone("Google", "Pixel 8 Pro", "15 (API 35)"), RelayPayload.Phone.parse("Google Pixel 8 Pro, Android 15 (API 35)"))
    }

    @Test
    fun `a phone line that cannot be split still fills every field`() {
        val json = body(java.copy(device = ""))
        assertTrue(json.contains("\"maker\":\"unknown\",\"model\":\"unknown\",\"android\":\"unknown\""))
    }

    @Test
    fun `one-line fields lose control and invisible characters and stay within the cap`() {
        assertEquals("a b", RelayPayload.line("a​\nb"))
        assertEquals(RelayPayload.MAX_FIELD_CHARS, RelayPayload.line("x".repeat(500)).length)
        assertEquals("unknown", RelayPayload.line("‮ "))
    }

    @Test
    fun `quotes, backslashes and control characters are escaped`() {
        assertEquals("{\"a\":\"q\\\"b\\\\c\\u0001\\t\"}", RelayPayload.objectOf(listOf("a" to "q\"b\\c\u0001\t")))
    }

    @Test
    fun `a lone surrogate is replaced, a pair is kept`() {
        assertEquals("{\"a\":\"�😀\"}", RelayPayload.objectOf(listOf("a" to "\uD800😀")))
    }

    @Test
    fun `a stack of too many lines keeps the head and says how many are gone`() {
        val trace = (1..2_000).joinToString("\n") { "    at a.B.f$it(B.kt:$it)" }
        val stack = RelayPayload.stack(trace)
        val lines = stack.split('\n')
        assertEquals(RelayPayload.MAX_STACK_LINES, lines.size)
        assertEquals("    at a.B.f1(B.kt:1)", lines.first())
        assertEquals("... ${2_000 - (RelayPayload.MAX_STACK_LINES - 1)} more lines", lines.last())
    }

    @Test
    fun `a stack never exceeds the character and line-length caps`() {
        val trace = (1..500).joinToString("\n") { "x".repeat(5_000) }
        val stack = RelayPayload.stack(trace)
        assertTrue(stack.length <= RelayPayload.MAX_STACK_CHARS)
        assertTrue(stack.split('\n').all { it.length <= RelayPayload.MAX_LINE_CHARS })
        assertTrue(stack.split('\n').size <= RelayPayload.MAX_STACK_LINES)
        assertTrue(stack.endsWith("more lines"))
    }

    @Test
    fun `a stack loses carriage returns and invisible characters, keeps tabs`() {
        assertEquals("a\n\tb\nc", RelayPayload.stack("a\r\n\tb‏\rc\u0007"))
    }

    @Test
    fun `an empty trace is sent as no trace, because the relay needs one`() {
        assertEquals(RelayPayload.NO_TRACE, RelayPayload.stack(" \n "))
    }

    @Test
    fun `a dump over the cap is cut to it, head first`() {
        val dump = RelayPayload.dump("State\n" + "y".repeat(RelayPayload.MAX_DUMP_CHARS * 2))
        assertEquals(RelayPayload.MAX_DUMP_CHARS, dump.length)
        assertTrue(dump.startsWith("State\n"))
        assertTrue(dump.endsWith(RelayPayload.CUT))
    }

    @Test
    fun `a body that would pass the byte cap loses dump until it fits`() {
        // Three-byte characters and escaped ones: the dump's characters fit its cap, its bytes do not fit the body's.
        val big = java.copy(dump = "中\u0001".repeat(RelayPayload.MAX_DUMP_CHARS / 2), trace = "x.E\n" + "    at 中\n".repeat(500))
        val json = body(big)
        assertTrue(RelayPayload.utf8Length(json) <= RelayPayload.MAX_BODY_BYTES)
        assertEquals(json.toByteArray(Charsets.UTF_8).size, RelayPayload.utf8Length(json))
        assertTrue(json.contains("\"dump\":\"中\\u0001"))
        assertTrue(json.endsWith("${RelayPayload.CUT}\"}"))
    }

    @Test
    fun `the body of a largest crash stays within every cap`() {
        val huge = java.copy(
            version = "v".repeat(300),
            trace = (1..3_000).joinToString("\n") { "\u0001".repeat(2_000) + "z" },
            dump = "\u0002".repeat(RelayPayload.MAX_DUMP_CHARS * 3),
        )
        val json = body(huge)
        assertNotNull(json)
        assertTrue(json.toByteArray(Charsets.UTF_8).size <= RelayPayload.MAX_BODY_BYTES)
    }
}
