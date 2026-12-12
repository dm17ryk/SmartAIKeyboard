package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DumpScrubberTest {
    /** Words typed, shown or pasted: none may be left anywhere in a scrubbed dump. */
    private val words = listOf(
        "Zebrafis", "Zebrafish", "Привет", "שלום", "mysecret", "Quokka", "pastaword", "Margarita",
        "com.whatsapp", "🦘",
    )

    /** Events as DebugLog writes them, holding [words] in every field that can carry text. */
    private val events = listOf(
        """{"t":1000,"e":"key","k":"Z","mode":"ALPHA","dx":0.12,"dy":-0.3,"hold":85}""",
        """{"t":1001,"e":"key","k":"SPACE","mode":"ALPHA"}""",
        """{"t":1002,"e":"key","k":"7","mode":"NUM"}""",
        """{"t":1003,"e":"key","k":"?","mode":"ALPHA"}""",
        """{"t":1004,"e":"key","k":"DELETE_WORD","mode":"ALPHA"}""",
        """{"t":1005,"e":"key","k":"LANG","mode":"ALPHA"}""",
        """{"t":1006,"e":"word","typed":"Zebrafis","unmixed":"Zebrafish","context":["Привет"],"committed":"Zebrafish",""" +
            """"corrected":true,"why":"margin","checked":true,"known":false,"typedScore":-3.25,""" +
            """"candidates":[["Zebrafish","WORD",-1.5,2]],"ms":12,"lang":"en"}""",
        """{"t":1007,"e":"suggest","word":"Quokka","shown":["Quokka","mysecret"],"auto":"Quokka",""" +
            """"phrase":"pastaword","fragment":false,"lang":"ru"}""",
        """{"t":1008,"e":"text","why":"finish","app":"com.whatsapp","text":"שלום mysecret\nMargarita"}""",
        """{"t":1009,"e":"learn_revert","typed":"Margarita","corrected":"Margaritas","lang":"he"}""",
        """{"t":1010,"e":"learn_fix","typed":"Zebrafis","committed":"Zebrafish","final":"Margarita","corrected":true,"forgotten":false,"lang":"en"}""",
        """{"t":1011,"e":"undo_kept","restored":"pastaword","learned":"pastaword","lang":"en"}""",
        """{"t":1012,"e":"field","app":"com.whatsapp","inputType":131073,"imeOptions":1073741830,"restarting":false}""",
        """{"t":1013,"e":"emoji","typed":"Quokka","emoji":"🦘","lang":"en"}""",
        """{"t":1014,"e":"slow_key","k":"Q","ms":240}""",
        """{"t":1015,"e":"keys_back","shown":"TOOLS","panelOpen":true,"typing":false}""",
        """{"t":1016,"e":"new_event","word":"Zebrafish","count":3}""",
        """{"t":1017,"e":"llm_run","style":"FORMAL","translate":false,"chars":42,"thermal":"none","threads":4,"maxTokens":256}""",
    )

    /** The app's log, with words in error messages and in other code's lines. */
    private val log = listOf(
        "--------- beginning of main",
        "12-11 10:15:30.123  1234  1234 W ClipStore: clipboard history not read; trying again next time",
        "12-11 10:15:30.123  1234  1234 W ClipStore: org.json.JSONException: Unterminated string at character 12 of [{\"text\":\"mysecret",
        "12-11 10:15:30.123  1234  1234 W ClipStore: Margarita.Quokka: \"}]",
        "12-11 10:15:30.123  1234  1234 W ClipStore: \tat org.json.JSONTokener.syntaxError(JSONTokener.java:452)",
        "12-11 10:15:30.123  1234  1234 W ClipStore: \tat com.github.dm17ryk.smartaikeyboard.ime.ClipStore.read(ClipStore.kt:40)",
        "12-11 10:15:30.123  1234  1234 W ClipStore: Caused by: java.lang.IllegalStateException: Привет",
        "12-11 10:15:30.123  1234  1234 W ClipStore: \t... 12 more",
        "12-11 10:15:31.000  1234  1240 I chromium: [INFO:CONSOLE] \"Quokka\"",
        "12-11 10:15:31.001  1234  1234 D InputMethodManager: showSoftInput Zebrafish",
        "12-11 10:15:31.002  1234  1251 I TypegrainLlm: Loaded model.gguf on GPU with 4 threads in 812 ms",
    )

    private val state = listOf("process" to "keyboard", "debug mode" to "on", "incognito" to "off")

    private fun assertNoWords(text: String) {
        words.forEach { assertFalse("\"$it\" is left in:\n$text", text.contains(it)) }
    }

    @Test
    fun `a dump of events and log lines with words holds none of them, and keeps the numbers`() {
        val dump = CrashDump.format(state, DumpScrubber.events(events), DumpScrubber.log(log))
        val info = CrashInfo(CrashKind.JAVA, 1L, "1.0", "Google Pixel 8, Android 15 (API 35)", "keyboard", "X", "trace", dump)
        val sent = RelayPayload.json(info, null)!!

        listOf(dump, sent, CrashReport.text(info), CrashReport.serialize(info)).forEach(::assertNoWords)
        listOf("\"dx\":0.12", "\"dy\":-0.3", "\"hold\":85", "\"typedScore\":-3.25", "\"ms\":12", "\"inputType\":131073",
            "\"ms\":240", "\"chars\":42", "\"threads\":4", "\"maxTokens\":256", "\"t\":1017").forEach {
            assertTrue("$it is kept", dump.contains(it))
        }
    }

    @Test
    fun `each event keeps only the fields its allowlist names`() {
        val out = DumpScrubber.events(events)
        assertEquals("""{"t":1000,"e":"key","k":"letter","mode":"ALPHA","dx":0.12,"dy":-0.3,"hold":85}""", out[0])
        assertEquals(
            """{"t":1006,"e":"word","corrected":true,"why":"margin","checked":true,"known":false,"typedScore":-3.25,"ms":12,"lang":"en"}""",
            out[6],
        )
        assertEquals("""{"t":1007,"e":"suggest","fragment":false,"lang":"ru"}""", out[7])
        assertEquals("""{"t":1008,"e":"text","why":"finish"}""", out[8])
        assertEquals("""{"t":1009,"e":"learn_revert","lang":"he"}""", out[9])
        assertEquals("""{"t":1010,"e":"learn_fix","corrected":true,"forgotten":false,"lang":"en"}""", out[10])
        assertEquals("""{"t":1012,"e":"field","inputType":131073,"imeOptions":1073741830,"restarting":false}""", out[12])
        assertEquals("""{"t":1015,"e":"keys_back","shown":"TOOLS","panelOpen":true,"typing":false}""", out[15])
    }

    /** #328: an own instruction is kept as its length, never its words, even if a field held them. */
    @Test
    fun `an own instruction keeps only its length`() {
        assertEquals(
            """{"t":7,"e":"style_own","chars":15,"recent":true,"translate":false}""",
            DumpScrubber.event("""{"t":7,"e":"style_own","chars":15,"recent":true,"translate":false,"instruction":"make it shorter"}"""),
        )
    }

    @Test
    fun `a slow key keeps its steps and the phone's state (#292)`() {
        val line = """{"t":7,"e":"slow_key","k":"Q","ms":97,"wait":4,"ic_read":81,"commit":2,"session":0,"suggest":5,"draw":3,""" +
            """"log":1,"rest":4,"ic_reads":3,"ic_writes":4,"ic_max":40,"thermal":"moderate","powerSave":false,""" +
            """"importance":125,"foreground":true,"app":"com.whatsapp"}"""
        assertEquals(
            """{"t":7,"e":"slow_key","k":"letter","ms":97,"wait":4,"ic_read":81,"commit":2,"session":0,"suggest":5,"draw":3,""" +
                """"log":1,"rest":4,"ic_reads":3,"ic_writes":4,"ic_max":40,"thermal":"moderate","powerSave":false,""" +
                """"importance":125,"foreground":true}""",
            DumpScrubber.event(line),
        )
    }

    @Test
    fun `an event not on the list keeps only its time and name`() {
        assertEquals("""{"t":1016,"e":"new_event"}""", DumpScrubber.event(events[16]))
        assertEquals("""{"t":5,"e":"tool_translate"}""", DumpScrubber.event("""{"t":5,"e":"tool_translate"}"""))
    }

    @Test
    fun `a listed field whose value is not of its kind is dropped`() {
        assertEquals(
            """{"t":1,"e":"word","lang":"en"}""",
            DumpScrubber.event("""{"t":1,"e":"word","why":"two words","ms":"12","corrected":"yes","lang":"en"}"""),
        )
    }

    @Test
    fun `a pressed key is kept as its class only`() {
        assertEquals(
            listOf("letter", "space", "digit", "symbol", "delete", "LANG"),
            DumpScrubber.events(events.take(6)).map { Regex("\"k\":\"([^\"]*)\"").find(it)!!.groupValues[1] },
        )
        assertEquals("letter", DumpScrubber.keyClass("ש"))
        assertEquals("letter", DumpScrubber.keyClass("Ж"))
        assertEquals("symbol", DumpScrubber.keyClass(".com"))
        assertEquals("symbol", DumpScrubber.keyClass("🦘"))
        assertEquals("space", DumpScrubber.keyClass(" "))
        assertEquals("enter", DumpScrubber.keyClass("ENTER"))
        assertEquals("shift", DumpScrubber.keyClass("SHIFT"))
        assertEquals("delete", DumpScrubber.keyClass("DELETE_FORWARD"))
    }

    @Test
    fun `a line that is not one JSON object is dropped`() {
        assertNull(DumpScrubber.event("""{"t":1,"e":"key","k":"a"... (cut)"""))
        assertNull(DumpScrubber.event("not json"))
        assertNull(DumpScrubber.event("""{"t":1,"e":"Bad Name"}"""))
        assertNull(DumpScrubber.event("""{"t":1}"""))
    }

    @Test
    fun `only the app's own log lines are kept, and of an error only its class and frames`() {
        assertEquals(
            listOf(
                "12-11 10:15:30.123  1234  1234 W ClipStore: clipboard history not read; trying again next time",
                "12-11 10:15:30.123  1234  1234 W ClipStore: org.json.JSONException",
                "12-11 10:15:30.123  1234  1234 W ClipStore: \tat org.json.JSONTokener.syntaxError(JSONTokener.java:452)",
                "12-11 10:15:30.123  1234  1234 W ClipStore: \tat com.github.dm17ryk.smartaikeyboard.ime.ClipStore.read(ClipStore.kt:40)",
                "12-11 10:15:30.123  1234  1234 W ClipStore: Caused by: java.lang.IllegalStateException",
                "12-11 10:15:30.123  1234  1234 W ClipStore: \t... 12 more",
                "12-11 10:15:31.002  1234  1251 I TypegrainLlm: ${DumpScrubber.REMOVED}",
            ),
            DumpScrubber.log(log),
        )
    }

    @Test
    fun `a log tail that starts inside a message keeps none of its text`() {
        val head = "12-11 10:15:30.123  1234  1234 W ClipStore: "
        val tail = log.drop(3) // from "Margarita.Quokka", the rest of the JSONException's message
        val out = DumpScrubber.log(tail)

        assertNoWords(out.joinToString("\n"))
        // its frames do not follow a kept error, so they go too
        assertEquals(head + DumpScrubber.REMOVED, out.first())
        assertEquals(listOf("12-11 10:15:31.002  1234  1251 I TypegrainLlm: ${DumpScrubber.REMOVED}"), out.drop(1))
    }

    @Test
    fun `a log tail that starts inside a message in Russian, Hebrew or emoji keeps none of it`() {
        val head = "12-11 10:15:30.500  1234  1234 W ClipStore: "
        val tail = listOf(
            "${head}Привет, это mysecret",
            "${head}שלום Zebrafish",
            "${head}🦘 pastaword",
            "$head\tat org.json.JSONTokener.syntaxError(JSONTokener.java:452)",
            "${head}Caused by: java.lang.IllegalStateException: Margarita",
        )
        val out = DumpScrubber.log(tail)

        assertNoWords(out.joinToString("\n"))
        assertEquals(listOf(head + DumpScrubber.REMOVED), out)
    }

    @Test
    fun `an app log line with free text in its message keeps no text`() {
        val lines = listOf(
            "12-11 10:15:32.000  1234  1260 I DebugSync: Sent 3 of 4 files: Quokka",
            "12-11 10:15:32.001  1234  1260 E CorrectorRepository: cannot load corrector for Zebrafish",
            "12-11 10:15:32.002  1234  1261 W KeySounds: key sounds of Margarita not written",
            "12-11 10:15:32.002  1234  1261 W KeySounds: java.io.IOException: mysecret",
            "12-11 10:15:32.002  1234  1261 W KeySounds: \tat java.io.File.write(File.java:10)",
        )
        val out = DumpScrubber.log(lines)

        assertNoWords(out.joinToString("\n"))
        assertEquals(
            listOf(
                "12-11 10:15:32.000  1234  1260 I DebugSync: ${DumpScrubber.REMOVED}",
                "12-11 10:15:32.001  1234  1260 E CorrectorRepository: ${DumpScrubber.REMOVED}",
                "12-11 10:15:32.002  1234  1261 W KeySounds: ${DumpScrubber.REMOVED}",
            ),
            out,
        )
    }

    @Test
    fun `the app's fixed log texts are kept with their numbers`() {
        val lines = listOf(
            "12-11 10:15:33.000  1234  1270 I CorrectorRepository: corrector ru: 51234 words, 12 learned, 3 removed, context true, in 85 ms",
            "12-11 10:15:33.001  1234  1271 I TypegrainLlm: Stopping request 7: thermal status severe",
            "12-11 10:15:33.002  1234  1272 W TokenStore: Token decrypt failed: AEADBadTagException",
            "12-11 10:15:33.003  1234  1273 I CrashRelay: sent 2 crash reports",
        )
        assertEquals(lines, DumpScrubber.log(lines))
    }

    @Test
    fun `frames after a kept error are kept, its message is not`() {
        val head = "12-11 10:15:34.000  1234  1280 E CrashCatcher: "
        val lines = listOf(
            "${head}crash not recorded",
            "${head}java.lang.IllegalStateException: Quokka",
            "${head}Zebrafish on a second line",
            "$head\tat com.github.dm17ryk.smartaikeyboard.feedback.CrashStore.save(CrashStore.kt:12)",
            "${head}Caused by: java.io.IOException: שלום",
            "$head\tat java.io.File.write(File.java:10)",
            "$head\t... 3 more",
        )
        assertEquals(
            listOf(
                "${head}crash not recorded",
                "${head}java.lang.IllegalStateException",
                "$head\tat com.github.dm17ryk.smartaikeyboard.feedback.CrashStore.save(CrashStore.kt:12)",
                "${head}Caused by: java.io.IOException",
                "$head\tat java.io.File.write(File.java:10)",
                "$head\t... 3 more",
            ),
            DumpScrubber.log(lines),
        )
    }

    @Test
    fun `a dump kept before scrubbing loses its words when it is read`() {
        val old = CrashDump.format(state, events, log)
        val file = CrashReport.serialize(CrashInfo(CrashKind.JAVA, 1L, "1.0", "Phone", "keyboard", "X", "trace", old))
        val read = CrashReport.parse(file)!!

        assertNoWords(read.dump)
        assertTrue(read.dump.contains("${CrashDump.EVENTS_TITLE} (${events.size})"))
        assertTrue(read.dump.contains("${CrashDump.LOG_TITLE} (7)"))
        assertTrue(read.dump.startsWith("State\nprocess: keyboard"))
    }

    @Test
    fun `scrubbing twice changes nothing more`() {
        val once = DumpScrubber.dump(CrashDump.format(state, events, log))
        assertEquals(once, DumpScrubber.dump(once))
    }
}
