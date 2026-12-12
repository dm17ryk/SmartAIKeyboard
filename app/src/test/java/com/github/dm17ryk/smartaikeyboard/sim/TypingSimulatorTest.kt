package com.github.dm17ryk.smartaikeyboard.sim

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
 * against regressions, for the guessed typists of #98 and the one fitted to real typing (#250).
 * Words lost entirely (a lost press on a one-letter word) count as missed ([SimTally]).
 */
class TypingSimulatorTest {

    /** The guessed profiles of #98 and the typist fitted to real typing (#250). */
    private val typists = TypistProfile.ALL.map { it.name } + FittedTypist.NAME

    @Test
    fun simulate() {
        val results = LANGS.flatMap { code ->
            val lang = SimLanguage.load(code)
            typists.map { name -> SimRun.run(lang, SEED, SENTENCES, SimTypists.parse(name, lang).single()) }
        }
        val report = buildString {
            appendLine("Typing simulator: $SENTENCES sentences per language, seed $SEED")
            appendLine("wrong> = words wrong without correction, wrong< = with it; ms = space/punctuation press on this JVM")
            appendLine("%-4s %-8s %6s %7s %7s %7s %9s %9s %8s %8s".format(
                "lang", "typist", "words", "typos%", "fixed%", "broke%", "wrong>%", "wrong<%", "ms avg", "ms p99"))
            for (t in results) {
                t.nanos.sort()
                appendLine("%-4s %-8s %6d %7.1f %7.1f %7.2f %9.1f %9.1f %8.2f %8.2f".format(
                    t.lang, t.typist, t.words, t.typoPct, t.fixedPct, t.brokenPct, t.wrongBefore, t.wrongAfter,
                    t.nanos.average() / 1e6, t.nanos[t.nanos.size * 99 / 100] / 1e6))
            }
            for (t in results.filter { it.typist == TypistProfile.NORMAL.name || it.typist == FittedTypist.NAME }) {
                appendLine("== ${t.lang} ${t.typist}")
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

        for (t in results) {
            val name = "${t.lang} ${t.typist}"
            assertTrue("$name: correction must leave fewer wrong words (${t.wrongAfter} vs ${t.wrongBefore})",
                t.wrongAfter < t.wrongBefore)
            assertTrue("$name: broke ${t.brokenPct}% of correctly typed words", t.brokenPct <= MAX_BROKEN_PCT)
            if (t.typist in FIXED_GATED) assertTrue("$name: fixed ${t.fixedPct}%", t.fixedPct >= MIN_FIXED_PCT)
        }
    }

    @Test
    fun `every key centre hits its own key and the space bar sits below the letters`() {
        // The app's languages and the test-only ones (#250).
        for (lang in SimLanguage.all()) {
            val keyboard = SimLanguage.load(lang).keyboard()
            val rows = SimLanguage.load(lang).letterRows
            for (ch in rows.flatten().mapNotNull { it.singleOrNull() }) {
                val (x, y) = keyboard.center(ch)!!
                assertEquals("$lang '$ch'", ch.lowercaseChar(), (keyboard.hit(x, y) as SimKeyboard.Hit.Key).ch)
            }
            val (sx, sy) = keyboard.space
            assertEquals(SimKeyboard.Hit.Space, keyboard.hit(sx, sy))
            // The left end of the last row: Shift, or the first letter on a page without Shift (#297).
            val leftEnd = keyboard.hit(0.2, sy - SimKeyboard.ROW_HEIGHT)
            if (keyboard.shiftKey) assertEquals(lang, SimKeyboard.Hit.Off, leftEnd)
            else assertTrue(lang, leftEnd is SimKeyboard.Hit.Key)
            assertEquals(SimKeyboard.Hit.Off, keyboard.hit(keyboard.delete.first, keyboard.delete.second)) // Delete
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

    private companion object {
        val LANGS = listOf("en", "ru", "he")
        const val SEED = 98
        const val SENTENCES = 150
        const val EXAMPLES = 20
        // Regression guards with a wide margin around the first run (2026-12-09: broke under 1%,
        // normal fixed 59% or more), so tuning moves a few words without failing CI.
        const val MAX_BROKEN_PCT = 2.5
        const val MIN_FIXED_PCT = 50.0
        /** Typists held to [MIN_FIXED_PCT]: the guessed normal one and the fitted one. */
        val FIXED_GATED = setOf(TypistProfile.NORMAL.name, FittedTypist.NAME)
    }
}
