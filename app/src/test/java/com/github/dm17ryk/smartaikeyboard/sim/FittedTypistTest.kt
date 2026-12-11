package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.TestData
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fitted typist of #250 on hand-made models, and the languages the simulator types. */
class FittedTypistTest {

    private val en = SimKeyboard(TestData.letterRows("en"))

    /** A model with one offset for every key and no slips at all. */
    private fun model(mx: Double, my: Double, sd: Double, slips: Map<SlipKind, Double> = emptyMap()): TypistModel {
        val none = Rate(0, 0, 0.0, false)
        return TypistModel(
            source = emptyMap(), keyHeight = 1.58,
            global = Offset(100, mx, my, sd, sd, 0.0), rows = emptyMap(), groups = emptyMap(), keys = emptyMap(),
            moves = emptyMap(), residual = Offset(100, 0.0, 0.0, sd, sd, 0.0), overshoot = 0.0,
            hold = emptyMap(), interval = emptyMap(), lost = emptyList(), lostGapRatio = null,
            slips = SlipKind.entries.associateWith { Rate(0, 0, slips[it] ?: 0.0, false) },
            substitutionDirections = emptyMap(),
            letterForSpace = none, spaceForLetter = none, missedSpace = none, gapPresses = none,
        )
    }

    private fun typed(m: TypistModel, sentence: String, seed: Int = 1): String {
        val strokes = TypingSimulator.strokes(sentence, en, FittedTypist(en, m, Random(seed), "en"))
        return strokes.joinToString("") {
            when (it) {
                is Stroke.Letter -> it.text
                Stroke.Space -> " "
                is Stroke.Mark -> it.text
            }
        }.trim()
    }

    @Test
    fun `a typist with no spread and no slips types every letter right`() {
        assertEquals("Hello world again", typed(model(0.2, 0.1, 0.001), "Hello world again"))
    }

    @Test
    fun `presses count every aimed letter and space but not what is typed exactly`() {
        val typist = FittedTypist(en, model(0.0, 0.0, 0.001), Random(1), "en")
        // 4 + 3 + 2 letters and 2 spaces; the digits and the dot are off the layout, the final space is not aimed.
        assertEquals(11, TypingSimulator.type("abcd efg h1i.", en, typist).presses)
    }

    @Test
    fun `slips per press include the slips and presses of spaces between words`() {
        val m = model(0.0, 0.0, 0.001).copy(missedSpace = Rate(1, 1, 1.0, true))
        val lang = SimLanguage.load("en")
        val t = SimRun.run(lang, 1, 3) { kb, rnd -> FittedTypist(kb, m, rnd, "en") }
        val spaces = lang.sentences.take(3).sumOf { s -> s.count { it == ' ' } }
        assertEquals(spaces, t.slips[TypingSimulator.Slip.Kind.MISSED_SPACE])
        assertEquals(lang.sentences.take(3).sumOf { s -> s.count { it == ' ' || en.center(it) != null } }, t.presses)
    }

    @Test
    fun `a swap of two letters is one transposition`() {
        val exact = FittedTypist(en, model(0.0, 0.0, 0.001), Random(1), "en")
        for ((word, swapped) in listOf("all" to "lal", "hello" to "hlelo")) {
            val typist = object : SimTypist by exact {
                override fun order(run: String) = if (run == word) swapped else run
            }
            val slips = TypingSimulator.type(word, en, typist).slips
            assertEquals(word, listOf(TypingSimulator.Slip.Kind.TRANSPOSED), slips.map { it.kind })
        }
        assertEquals(listOf(0, 3), TypingSimulator.swapStarts("abcdef", "bacedf"))
    }

    @Test
    fun `a typist landing a key to the right types the next key`() {
        assertEquals("wert", typed(model(1.0, 0.0, 0.001), "qwer"))
    }

    @Test
    fun `swaps and doubled presses come at the fitted rates`() {
        assertEquals("ab", FittedTypist(en, model(0.0, 0.0, 0.001, mapOf(SlipKind.TRANSPOSITION to 0.0)), Random(1), "en").order("ab"))
        assertEquals("ba", FittedTypist(en, model(0.0, 0.0, 0.001, mapOf(SlipKind.TRANSPOSITION to 1.0)), Random(1), "en").order("ab"))
        val doubling = FittedTypist(en, model(0.0, 0.0, 0.001, mapOf(SlipKind.DOUBLING to 1.0)), Random(1), "en")
        assertEquals(2, doubling.pressKey('g').size)
    }

    @Test
    fun `the same seed types the same touches`() {
        val m = SimTypists.model
        val a = FittedTypist(en, m, Random(5), "en")
        val b = FittedTypist(en, m, Random(5), "en")
        val text = "the quick brown fox jumps over the lazy dog"
        assertEquals(TypingSimulator.type(text, en, a).strokes, TypingSimulator.type(text, en, b).strokes)
    }

    @Test
    fun `a layout the logs do not cover uses the offsets of the key's place on the keyboard`() {
        val m = SimTypists.model
        val slot = en.slot('q')!!
        val place = m.groups[TypistModel.groupName(slot)] ?: m.rows[TypistModel.rowName(slot)] ?: m.global
        assertEquals(place, m.offsetFor(null, 'q', slot))
        assertEquals(m.keys["en:q"] ?: place, m.offsetFor("en", 'q', slot))
    }

    @Test
    fun `every simulator language has sentences to type on its layout`() {
        for (code in SimLanguage.all()) {
            val lang = SimLanguage.load(code)
            val keyboard = lang.keyboard()
            assertTrue("$code: ${lang.sentences.size} sentences", lang.sentences.size >= MIN_SENTENCES)
            val letters = lang.sentences.sumOf { s -> s.count { keyboard.center(it) != null } }
            val all = lang.sentences.sumOf { s -> s.count { it.isLetter() } }
            assertTrue("$code: $letters of $all letters are on the layout", letters >= all * MIN_ON_LAYOUT)
        }
    }

    @Test
    fun `a test-only language builds a corrector that knows its common words`() {
        for (code in SimLanguage.testOnly()) {
            val lang = SimLanguage.load(code)
            val words = lang.sentences.flatMap { TypingSimulator.words(it.lowercase()) }.map { w -> w.trim { !it.isLetter() } }
            val known = words.count { lang.corrector.isKnown(it) }
            assertTrue("$code: $known of ${words.size} words known", known >= words.size * MIN_KNOWN)
        }
    }

    private companion object {
        const val MIN_SENTENCES = 100
        const val MIN_ON_LAYOUT = 0.95
        const val MIN_KNOWN = 0.8
    }
}
