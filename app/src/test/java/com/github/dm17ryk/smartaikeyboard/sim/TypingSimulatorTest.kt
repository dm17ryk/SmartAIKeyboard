package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.TestData
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Simulated people type the held-out eval sentences (src/test/resources/eval/sentences_*.txt)
 * through the real typing path, once with correction off and once with it on. For every intended
 * word we count:
 * - typo: it came out wrong without correction;
 * - fixed: typo, and correction made it right;
 * - broken: typed right, and correction made it wrong;
 * - missed: typo, and still wrong with correction.
 *
 * The report is printed to stdout and written to app/build/typing-sim.txt; the asserts only guard
 * against regressions. Words lost entirely (a lost press on a one-letter word) count as missed.
 */
class TypingSimulatorTest {

    private class Tally {
        var words = 0; var typos = 0; var fixed = 0; var broken = 0; var missed = 0
        val nanos = ArrayList<Long>()
        val brokenExamples = ArrayList<String>()
        val missedExamples = ArrayList<String>()
        fun pct(n: Int, of: Int) = if (of == 0) 0.0 else 100.0 * n / of
        val typoPct get() = pct(typos, words)
        val fixedPct get() = pct(fixed, typos)
        val brokenPct get() = pct(broken, words - typos)
        val wrongBefore get() = typoPct
        val wrongAfter get() = pct(missed + broken, words)
    }

    /** One corrector per language; learning is off in the simulated sessions, so it stays as loaded. */
    private val correctors = HashMap<String, Corrector>()

    @Test
    fun simulate() {
        val results = LANGS.flatMap { lang -> TypistProfile.ALL.map { p -> Triple(lang, p, run(lang, p)) } }
        val report = buildString {
            appendLine("Typing simulator: $SENTENCES sentences per language, seed $SEED")
            appendLine("wrong> = words wrong without correction, wrong< = with it; ms = space/punctuation press on this JVM")
            appendLine("%-4s %-8s %6s %7s %7s %7s %9s %9s %8s %8s".format(
                "lang", "typist", "words", "typos%", "fixed%", "broke%", "wrong>%", "wrong<%", "ms avg", "ms p99"))
            for ((lang, p, t) in results) {
                t.nanos.sort()
                appendLine("%-4s %-8s %6d %7.1f %7.1f %7.2f %9.1f %9.1f %8.2f %8.2f".format(
                    lang, p.name, t.words, t.typoPct, t.fixedPct, t.brokenPct, t.wrongBefore, t.wrongAfter,
                    t.nanos.average() / 1e6, t.nanos[t.nanos.size * 99 / 100] / 1e6))
            }
            for ((lang, p, t) in results.filter { it.second == TypistProfile.NORMAL }) {
                appendLine("== $lang ${p.name}")
                appendLine("  broken (intended -> result): " + t.brokenExamples.shuffled(Random(1)).take(EXAMPLES))
                appendLine("  missed (intended: typed -> result): " + t.missedExamples.shuffled(Random(1)).take(EXAMPLES))
            }
        }
        print(report)
        // A convenience copy; a failure to write it must not hide the asserts below.
        runCatching {
            val file = File(TestData.resourceDir, "../../../build/typing-sim.txt").normalize()
            file.parentFile?.mkdirs()
            file.writeText(report, Charsets.UTF_8)
        }.onFailure { println("typing-sim.txt not written: $it") }

        for ((lang, p, t) in results) {
            val name = "$lang ${p.name}"
            assertTrue("$name: correction must leave fewer wrong words (${t.wrongAfter} vs ${t.wrongBefore})",
                t.wrongAfter < t.wrongBefore)
            assertTrue("$name: broke ${t.brokenPct}% of correctly typed words", t.brokenPct <= MAX_BROKEN_PCT)
            if (p == TypistProfile.NORMAL) assertTrue("$name: fixed ${t.fixedPct}%", t.fixedPct >= MIN_FIXED_PCT)
        }
    }

    @Test
    fun `every key centre hits its own key and the space bar sits below the letters`() {
        for (lang in LANGS) {
            val keyboard = SimKeyboard(TestData.letterRows(lang))
            for (ch in TestData.letterRows(lang).flatten().mapNotNull { it.singleOrNull() }) {
                val (x, y) = keyboard.center(ch)!!
                assertEquals("$lang '$ch'", ch.lowercaseChar(), (keyboard.hit(x, y) as SimKeyboard.Hit.Key).ch)
            }
            val (sx, sy) = keyboard.space
            assertEquals(SimKeyboard.Hit.Space, keyboard.hit(sx, sy))
            assertEquals(SimKeyboard.Hit.Off, keyboard.hit(0.2, sy - SimKeyboard.ROW_HEIGHT)) // Shift
            assertEquals(SimKeyboard.Hit.Off, keyboard.hit(0.2, sy)) // beside the space bar
        }
    }

    @Test
    fun `words line up across merges, splits and drops`() {
        val ref = listOf("a", "big", "red", "dog")
        assertEquals(listOf("a", "big", "red", "dog"), TypingSimulator.align(ref, listOf("a", "big", "red", "dog")))
        assertEquals(listOf("a", "bgi", "red", "dog"), TypingSimulator.align(ref, listOf("a", "bgi", "red", "dog")))
        assertEquals(listOf("a", null, "red", "dog"), TypingSimulator.align(ref, listOf("a", "red", "dog")))
        // Extra words stay with the word before them, so the result is not counted as right.
        assertEquals(listOf("a", "big re d", "red", "dog"), TypingSimulator.align(ref, listOf("a", "big", "re", "d", "red", "dog")))
        assertEquals(listOf("be a"), TypingSimulator.align(listOf("be"), listOf("be", "a")))
        assertEquals(listOf("so be"), TypingSimulator.align(listOf("be"), listOf("so", "be")))
        assertEquals(listOf("so a", "big"), TypingSimulator.align(listOf("a", "big"), listOf("so", "a", "big")))
    }

    private fun run(lang: String, profile: TypistProfile): Tally {
        val corrector = correctors.getOrPut(lang) { TestData.corrector(lang) }
        val keyboard = SimKeyboard(TestData.letterRows(lang))
        val typist = Typist(keyboard, profile, Random(SEED))
        val sentences = File(TestData.resourceDir, "eval/sentences_$lang.txt").readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }.take(SENTENCES)
        val t = Tally()
        for (sentence in sentences) {
            val strokes = TypingSimulator.strokes(sentence, keyboard, typist)
            val raw = TypingSimulator.replay(strokes, corrector, correct = false)
            val fixed = TypingSimulator.replay(strokes, corrector, correct = true)
            t.nanos += fixed.finishNanos
            val intended = TypingSimulator.words(sentence)
            val before = TypingSimulator.align(intended, TypingSimulator.words(raw.text))
            val after = TypingSimulator.align(intended, TypingSimulator.words(fixed.text))
            intended.forEachIndexed { i, word ->
                val typedRight = before[i] == word
                val endedRight = after[i] == word
                t.words++
                if (!typedRight) t.typos++
                when {
                    !typedRight && endedRight -> t.fixed++
                    typedRight && !endedRight -> { t.broken++; t.brokenExamples += "$word -> ${after[i]}" }
                    !typedRight -> { t.missed++; t.missedExamples += "$word: ${before[i]} -> ${after[i]}" }
                }
            }
        }
        return t
    }

    private companion object {
        val LANGS = listOf("en", "ru", "he")
        const val SEED = 98
        const val SENTENCES = 150
        const val EXAMPLES = 20
        // Regression guards with a wide margin around the first run (2026-12-09: broke under 1%,
        // normal fixed 59% or more), so tuning moves a few words without failing CI.
        const val MAX_BROKEN_PCT = 2.5
        const val MIN_FIXED_PCT = 50.0
    }
}
