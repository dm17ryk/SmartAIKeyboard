package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.engine.TestData
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The typist fit of #250 on small synthetic Debug-mode logs (never real ones). */
class TypistFitterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val layouts = SimTools.phoneLayouts()

    /** Writes Debug-mode log lines the way the app does: one JSON object per line. */
    private class LogWriter {
        val lines = ArrayList<String>()
        var t = 1_796_000_000_000L
        var letters = 0

        /** A key press; letters and [touch] keys (such as the Hebrew ׳) carry their touch point. */
        fun key(k: String, dx: Double = 0.0, dy: Double = 0.0, after: Long = 200, touch: Boolean = false) {
            t += after
            val letter = k.length == 1 && k[0].isLetter()
            if (letter) letters++
            lines += if (letter || touch) {
                String.format(Locale.ROOT, """{"e":"key","k":"%s","mode":"ALPHA","dx":%.2f,"dy":%.2f,"hold":80,"t":%d}""", k, dx, dy, t)
            } else {
                """{"e":"key","k":"$k","mode":"ALPHA","t":$t}"""
            }
        }

        fun event(json: String) { t += 5; lines += json.replace("}", ""","t":$t}""") }

        fun word(typed: String, committed: String = typed, corrected: Boolean = false) =
            event("""{"e":"word","typed":"$typed","committed":"$committed","corrected":$corrected,"lang":"en"}""")
    }

    /**
     * A synthetic typist: lands 0.2 key widths right of and 0.1 below the centre (spreads 0.15 and
     * 0.2), types random words, and makes four known slips, one of them taken back.
     */
    private fun syntheticLogs(): Pair<File, LogWriter> {
        val log = LogWriter()
        val rnd = Random(7)
        val letters = "qwertyuiopasdfghjkl"
        fun gauss() = java.util.Random(rnd.nextLong()).nextGaussian()
        repeat(150) {
            val w = String(CharArray(4) { letters[rnd.nextInt(letters.length)] })
            for (c in w) {
                val dx = 0.2 + 0.15 * gauss()
                log.key(c.toString(), dx - round(dx), (0.1 + 0.2 * gauss()).coerceIn(-0.67, 0.67), after = 150L + rnd.nextInt(150))
            }
            log.key("SPACE")
            log.word(w)
        }
        // A neighbour hit and fixed by hand: "s" for "a", deleted, then "at".
        listOf("c", "s", "DELETE", "a", "t", "SPACE").forEach { log.key(it) }
        log.word("cat")
        // Two letters swapped, fixed by tapping a suggestion: the pick commits it with its own space,
        // so no Space key comes before the next word.
        listOf("t", "e", "h").forEach { log.key(it) }
        log.event("""{"e":"pick","typed":"teh","picked":"the","lang":"en"}""")
        // A lost press the keyboard put back, with a long time where it was lost.
        log.key("h"); log.key("l", after = 400); log.key("l", after = 150); log.key("o", after = 150); log.key("SPACE")
        log.word("hllo", "hello", corrected = true)
        // Corrections the typist took back: not slips. An undo logs the committed text with what followed it.
        listOf("a", "b", "c", "SPACE").forEach { log.key(it) }
        log.word("abc", "abd", corrected = true)
        log.event("""{"e":"undo","committed":"abd ","restored":"abc","lang":"en"}""")
        listOf("x", "y", "z", ",").forEach { log.key(it) }
        log.word("xyz", "xaz", corrected = true)
        log.event("""{"e":"undo","committed":"xaz, ","restored":"xyz","lang":"en"}""")
        val dir = tmp.newFolder("logs", "2026-12-10")
        File(dir, "a.jsonl").writeText(log.lines.joinToString("\n") + "\n", Charsets.UTF_8)
        return tmp.root.resolve("logs") to log
    }

    @Test
    fun `the fit finds the synthetic typist's offsets, slips and lost-press gap`() {
        val (dir, log) = syntheticLogs()
        val model = TypistFitter(layouts).fit(TypistFitter.readLogs(dir))
        assertEquals(0.2, model.global.mx, 0.04)
        assertEquals(0.1, model.global.my, 0.04)
        assertEquals(0.15, model.global.sx, 0.04)
        assertEquals(0.2, model.global.sy, 0.05)
        assertEquals(log.letters, model.source["letterPresses"])
        assertEquals(1, model.slips.getValue(SlipKind.NEIGHBOUR).count)
        assertEquals(1, model.slips.getValue(SlipKind.OMISSION).count)
        assertEquals(1, model.slips.getValue(SlipKind.TRANSPOSITION).count)
        for (k in listOf(SlipKind.OTHER_SUBSTITUTION, SlipKind.DOUBLING, SlipKind.INSERTION)) assertEquals(k.json, 0, model.slips.getValue(k).count)
        // The lost press comes right after a picked suggestion: its word is tracked on its own, with its times.
        assertEquals(400.0 / 150, model.lostGapRatio!!, 0.01)
        assertEquals(1, model.lost.sumOf { it.lost })
        assertEquals(mapOf("E" to 1), model.substitutionDirections)
        assertTrue(model.interval.getValue("all").p50 in 150.0..300.0)
    }

    @Test
    fun `the fit is statistics only and reads back the same`() {
        val (dir, _) = syntheticLogs()
        val json = Json.write(TypistFitter(layouts).fit(TypistFitter.readLogs(dir)).toJson())
        assertEquals(emptyList<String>(), FitPrivacy.problems(Json.parse(json)))
        for (word in listOf("hllo", "hello", "teh", "abd", "xaz", "cat")) assertFalse(word, json.contains("\"$word\""))
        @Suppress("UNCHECKED_CAST")
        val again = Json.write(TypistModel.fromJson(Json.parse(json) as Map<String, Any?>).toJson())
        assertEquals(json, again)
    }

    /**
     * A log made of [steps]: typed keys ('<' Delete, '_' Space), a special key by name ("[SHIFT]"),
     * or an event ("{...}"). It shows [slips], [timed] lost presses with their key times, and
     * [spaceInWord] spaces typed inside a word.
     */
    private class Repair(val steps: List<String>, val slips: Map<SlipKind, Int>, val timed: Int = 0, val spaceInWord: Int = 0) {
        constructor(keys: String, slips: Map<SlipKind, Int>, timed: Int = 0) : this(listOf(keys), slips, timed)
    }

    private fun wordEvent(typed: String, committed: String = typed, corrected: Boolean = false) =
        """{"e":"word","typed":"$typed","committed":"$committed","corrected":$corrected}"""

    private fun event(name: String, vararg fields: Pair<String, String>) =
        "{\"e\":\"$name\"" + fields.joinToString("") { (k, v) -> ",\"$k\":${if (v.startsWith("[")) v else "\"$v\""}" } + "}"

    @Test
    fun `hand repairs, picks and the events around them give the slips they show`() {
        val none = emptyMap<SlipKind, Int>()
        val contraction = listOf("o'", wordEvent("o"), "m_", event("contraction", "typed" to "o'm", "committed" to "i'm"))
        val merge = listOf("пр_", wordEvent("пр"), "ивет_", event("merge", "parts" to """["пр","ивет"]""", "merged" to "привет"))
        // A correction of "hllo", and what the learner's check of the finished text says of one such word.
        val hllo = listOf("hllo_", wordEvent("hllo", "hello", corrected = true))
        val undo = listOf("<", event("undo", "committed" to "hello ", "restored" to "hllo"))
        val reverted = event("learn_revert", "typed" to "hllo", "corrected" to "hello")
        val fixed = event("learn_fix", "typed" to "hllo", "committed" to "hello", "final" to "hlo")
        val pickUp = """{"e":"pick_up","word":"hello","undone":false}"""
        val corrected = listOf("пр_", wordEvent("пр", "по", corrected = true))
        val rows = listOf(
            // A doubled letter deleted, nothing typed again.
            Repair("catt<_", mapOf(SlipKind.DOUBLING to 1)),
            // A letter deleted and typed again; a repair that changes nothing, then the word goes on.
            Repair("cat<t_", none),
            Repair("ca<at_", none),
            // A lost letter typed back in: the whole repaired word, not its first letters.
            Repair("ct<at_", mapOf(SlipKind.OMISSION to 1), timed = 1),
            // A lost letter fixed by a suggestion: its key times are kept for the lost-press table.
            Repair(listOf("hllo", event("pick", "typed" to "hllo", "picked" to "hello")), mapOf(SlipKind.OMISSION to 1), timed = 1),
            Repair("cst<<at_", mapOf(SlipKind.NEIGHBOUR to 1)),
            // An extra letter in the middle, fixed by deleting back to it.
            Repair("caxt<<t_", mapOf(SlipKind.INSERTION to 1)),
            // A repair judged mid-word, as a second one starts; and a word that goes on after its repair.
            Repair("cs<at<t_", mapOf(SlipKind.NEIGHBOUR to 1)),
            Repair("cs<ats_", mapOf(SlipKind.NEIGHBOUR to 1)),
            // The whole word deleted and another typed: not one slip.
            Repair("cat<<<dog_", none),
            // A Delete run cut off by another field or a cursor move is not judged against what follows.
            Repair(listOf("cat<", event("field", "app" to "x"), "x_"), none),
            Repair(listOf("cat<", "[CURSOR_LEFT]", "x_"), none),
            // Shift in the middle of a repair changes nothing.
            Repair(listOf("cst<<", "[SHIFT]", "at_"), mapOf(SlipKind.NEIGHBOUR to 1)),
            // A correction made when the ending after an apostrophe came: one slip of the word before it,
            // unless Delete undoes it right away or the typed word is put back in the finished text.
            Repair(contraction, mapOf(SlipKind.NEIGHBOUR to 1)),
            Repair(contraction + "<" + event("undo", "committed" to "i'm ", "restored" to "o'm"), none),
            Repair(contraction + event("learn_revert", "typed" to "o", "corrected" to "i"), none),
            // An emoji tapped for the code being typed replaces it: a repair in the code is not judged.
            Repair(listOf(":cst<<at", event("emoji_code", "typed" to "cat", "emoji" to "*")), none),
            // Spaces given back before a colon, after the key of the letter that follows it: the word goes on.
            Repair(listOf("so :c", event("colon_unglue", "spaces" to "1"), "st<<at_"), mapOf(SlipKind.NEIGHBOUR to 1)),
            // A word typed in two parts is a space in the word, unless Delete undoes the merge.
            Repair(merge, none, spaceInWord = 1),
            Repair(merge + "<" + event("undo", "committed" to "привет ", "restored" to "пр ивет"), none),
            // The learner's check names each word once: the same correction twice, both put back, one
            // put back, both edited.
            Repair(hllo + hllo + reverted + reverted, none),
            Repair(hllo + hllo + reverted, mapOf(SlipKind.OMISSION to 1), timed = 1),
            Repair(hllo + hllo + fixed + fixed, mapOf(SlipKind.DOUBLING to 2)),
            // An undo the journal still has (not kept): the check names that word, not the next one.
            Repair(hllo + undo + reverted, none),
            Repair(hllo + undo + hllo + reverted, mapOf(SlipKind.OMISSION to 1), timed = 1),
            // An undo kept, or its text picked up and retyped, leaves the journal: the check names the next one.
            Repair(hllo + undo + event("learn_undo", "restored" to "hllo") + hllo + reverted, none),
            Repair(hllo + undo + """{"e":"pick_up","word":"hllo","undone":true}""" + "_" + hllo + reverted, none),
            // The first kept, the second picked up and put back by hand: the check names the second.
            Repair(hllo + hllo + pickUp + "<<<<<hllo_" + wordEvent("hllo") + reverted, mapOf(SlipKind.OMISSION to 1), timed = 1),
            // A check of an earlier message closed its journal, even one that wrote nothing (the word
            // picked up and deleted, the field sent empty); a merge replaced its parts.
            Repair(hllo + undo + event("learn_word", "word" to "x") + hllo + reverted, none),
            Repair(hllo + pickUp + "<<<<<" + event("text", "why" to "sent", "text" to "") + hllo + event("text", "why" to "sent", "text" to "hllo") + reverted, none),
            Repair(corrected + merge.drop(2) + corrected + event("learn_revert", "typed" to "пр", "corrected" to "по"), none, spaceInWord = 1),
        )
        for (r in rows) {
            val log = LogWriter()
            for (step in r.steps) when {
                step.startsWith("{") -> log.event(step)
                step.startsWith("[") -> log.key(step.trim('[', ']'))
                else -> for (k in step) log.key(when (k) { '<' -> "DELETE"; '_' -> "SPACE"; else -> k.toString() })
            }
            val result = slipsOf(log)
            val name = r.steps.joinToString(" ")
            assertEquals(name, r.slips, result.slips)
            assertEquals(name, r.timed, result.lostAt.size)
            assertEquals(name, r.spaceInWord, result.spaceForLetter)
        }
    }

    private fun slipsOf(log: LogWriter) = SlipFit(layouts).fit(listOf(log.lines.mapNotNull(TypistFitter::parseLine)))

    /** A correction of "abc" to "abd", then enough other words that an undo could no longer take it back. */
    private fun settledCorrection(): LogWriter {
        val log = LogWriter()
        listOf("a", "b", "c", "SPACE").forEach { log.key(it) }
        log.word("abc", "abd", corrected = true)
        repeat(SlipFit.SETTLE_EVENTS) { log.key("q"); log.key("SPACE"); log.word("q") }
        return log
    }

    @Test
    fun `a correction put back in the finished text long after is not a slip`() {
        assertEquals(1, slipsOf(settledCorrection()).slips.values.sum())
        val log = settledCorrection()
        log.event("""{"e":"learn_revert","typed":"abc","corrected":"abd"}""")
        val result = slipsOf(log)
        assertEquals(emptyMap<SlipKind, Int>(), result.slips)
        assertEquals(0, result.otherChanges)
    }

    @Test
    fun `a correction edited again in the finished text is one slip, against the final word`() {
        val log = settledCorrection()
        log.event("""{"e":"learn_fix","typed":"abc","committed":"abd","final":"abv","corrected":true}""")
        val result = slipsOf(log)
        assertEquals(mapOf(SlipKind.NEIGHBOUR to 1), result.slips)
        assertEquals(1, result.directions.values.sum())
    }

    /**
     * Writes [parts] as the files of one folder, in order, each opened by the app's `log_start` line
     * naming app version [apps], and reads them back as logs. [cut]: each file but the last grew past
     * the size limit (padded with an event the fit ignores), as the app leaves a file it cuts
     * mid-session; otherwise each is short, as an upload or a new session leaves it.
     */
    private fun logsOf(parts: List<LogWriter.() -> Unit>, cut: Boolean, apps: List<String> = parts.map { "1.0" }): List<List<Map<String, Any?>>> {
        val dir = tmp.newFolder()
        val log = LogWriter()
        parts.forEachIndexed { i, part ->
            log.lines.clear()
            log.event("""{"e":"log_start","maker":"m","model":"p","android":35,"app":"${apps[i]}"}""")
            log.part()
            if (cut && i < parts.lastIndex) log.event("""{"e":"stall","pad":"${"x".repeat(DebugLog.MAX_FILE_BYTES.toInt())}"}""")
            File(dir, "f$i.jsonl").writeText(log.lines.joinToString("\n") + "\n", Charsets.UTF_8)
        }
        return TypistFitter.readLogs(dir)
    }

    private val corrected: LogWriter.() -> Unit = { listOf("a", "b", "c", "SPACE").forEach { key(it) }; word("abc", "abd", corrected = true) }
    private val undone: LogWriter.() -> Unit = { event("""{"e":"undo","committed":"abd ","restored":"abc"}""") }
    private val edited: LogWriter.() -> Unit = { event("""{"e":"learn_fix","typed":"abc","committed":"abd","final":"abv","corrected":true}""") }

    @Test
    fun `a correction undone in the file after a cut at the size limit is not a slip`() {
        val logs = logsOf(listOf(corrected, undone), cut = true)
        assertEquals(1, logs.size)
        assertEquals(emptyMap<SlipKind, Int>(), SlipFit(layouts).fit(logs).slips)
    }

    @Test
    fun `a correction edited in the file after a cut at the size limit is one slip, against the final word`() {
        val logs = logsOf(listOf(corrected, edited), cut = true)
        assertEquals(1, logs.size)
        assertEquals(mapOf(SlipKind.NEIGHBOUR to 1), SlipFit(layouts).fit(logs).slips)
    }

    @Test
    fun `files of separate sessions carry no correction over`() {
        // Short files (an upload, a new process), and a full file followed by another app version.
        val separate = listOf(
            logsOf(listOf(corrected, undone), cut = false),
            logsOf(listOf(corrected, undone), cut = true, apps = listOf("1.0", "1.1")),
        )
        for (logs in separate) {
            assertEquals(2, logs.size)
            assertEquals(1, SlipFit(layouts).fit(logs).slips.values.sum())
        }
        assertEquals(2, SlipFit(layouts).fit(logsOf(listOf(corrected, edited), cut = false)).slips.values.sum())
    }

    @Test
    fun `a word typed in two parts is one space slip, not also a correction of its first part`() {
        val log = LogWriter()
        listOf("h", "e", "l", "SPACE").forEach { log.key(it) }
        log.word("hel", "her", corrected = true)
        listOf("l", "o").forEach { log.key(it) }
        log.event("""{"e":"merge","parts":["hel","lo"],"merged":"hello"}""")
        val result = slipsOf(log)
        assertEquals(emptyMap<SlipKind, Int>(), result.slips)
        assertEquals(1, result.spaceForLetter)
    }

    @Test
    fun `a key of a shipped layout that is not a letter gets its own offsets and passes the privacy guard`() {
        // The Hebrew layout has keys for ־ ׳ ״; enough presses on ׳ reach the per-key level.
        val log = LogWriter()
        val rnd = java.util.Random(11)
        repeat(TypistFitter.MIN_LEVEL + 5) {
            log.key("ש", 0.1 * rnd.nextGaussian(), 0.1 * rnd.nextGaussian())
            log.key("׳", 0.3 + 0.1 * rnd.nextGaussian(), 0.1 * rnd.nextGaussian(), touch = true)
            log.key("SPACE")
        }
        val dir = tmp.newFolder("he", "2026-12-10")
        File(dir, "a.jsonl").writeText(log.lines.joinToString("\n") + "\n", Charsets.UTF_8)
        val model = TypistFitter(layouts).fit(TypistFitter.readLogs(tmp.root.resolve("he")))
        assertEquals(0.3, model.keys.getValue("he:׳").mx, 0.05)
        assertEquals(emptyList<String>(), FitPrivacy.problems(Json.parse(Json.write(model.toJson()))))
    }

    @Test
    fun `the privacy guard catches text in a fit`() {
        assertEquals(1, FitPrivacy.problems(mapOf("touch" to mapOf("n" to 3, "word" to "hello"))).size)
        assertEquals(1, FitPrivacy.problems(mapOf("two words" to 1)).size)
        assertEquals(1, FitPrivacy.problems(mapOf("ru:слово" to 1)).size)
        // One key of that layout only: not two, not a character the layout has no key for.
        assertEquals(1, FitPrivacy.problems(mapOf("he:׳׳" to 1)).size)
        assertEquals(1, FitPrivacy.problems(mapOf("he:!" to 1)).size)
        assertEquals(1, FitPrivacy.problems(mapOf("ru:׳" to 1)).size)
        assertEquals(emptyList<String>(), FitPrivacy.problems(mapOf("ru:ф" to mapOf("p10" to 1.0), "he:׳" to 1, "from" to "2026-12-10")))
    }

    @Test
    fun `the committed fit is statistics only and has real data behind it`() {
        val file = File(TestData.resourceDir, TypistModel.RESOURCE)
        assertEquals(emptyList<String>(), FitPrivacy.problems(Json.parse(file.readText(Charsets.UTF_8))))
        val model = TypistModel.read(file)
        assertTrue((model.source["touchPoints"] as Number).toInt() >= 1000)
        assertTrue(model.keyHeight > 1.0)
        assertTrue(model.global.sx in 0.05..0.5 && model.global.sy in 0.05..0.5)
    }

    @Test
    fun `a key's offsets come back from touches logged on whatever key they landed on`() {
        val rnd = java.util.Random(3)
        // Aimed 0.25 right of the centre, spread 0.2: about one touch in ten lands on the next key.
        val logged = DoubleArray(5000) { val x = 0.25 + 0.2 * rnd.nextGaussian(); x - round(x) }
        val fit = KeyNormal.fit(logged, 1.0)
        assertEquals(0.25, fit.mean, 0.02)
        assertEquals(0.2, fit.sd, 0.02)
        // The plain mean is pulled left by the neighbours' touches near this key's left edge.
        assertTrue(abs(logged.average() - 0.25) > 0.05)
    }

    @Test
    fun `slips are told apart by one edit`() {
        val fit = SlipFit(layouts)
        assertEquals(SlipKind.NEIGHBOUR, fit.classify("cst", "cat")!!.kind)
        assertEquals(SlipKind.OTHER_SUBSTITUTION, fit.classify("cpt", "cat")!!.kind)
        assertEquals(SlipKind.OMISSION, fit.classify("ct", "cat")!!.kind)
        assertEquals(SlipKind.DOUBLING, fit.classify("caat", "cat")!!.kind)
        assertEquals(SlipKind.INSERTION, fit.classify("caxt", "cat")!!.kind)
        assertEquals(SlipKind.TRANSPOSITION, fit.classify("cta", "cat")!!.kind)
        assertNull(fit.classify("cat", "cat"))
        assertNull(fit.classify("dog", "cat"))
    }

    @Test
    fun `json reads back what it writes`() {
        val value = linkedMapOf("a" to listOf(1, 2.5, -0.125), "s" to "q\"\\\n\u0001ф", "n" to null, "b" to true, "m" to emptyMap<String, Any>())
        @Suppress("UNCHECKED_CAST")
        val back = Json.parse(Json.write(value)) as Map<String, Any?>
        assertEquals(listOf(1.0, 2.5, -0.125), back["a"])
        assertEquals("q\"\\\n\u0001ф", back["s"])
        assertEquals(null, back["n"])
        assertEquals(true, back["b"])
        assertEquals(emptyMap<String, Any>(), back["m"])
    }
}
