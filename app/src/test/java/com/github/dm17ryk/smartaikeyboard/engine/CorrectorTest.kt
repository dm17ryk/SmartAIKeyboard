package com.github.dm17ryk.smartaikeyboard.engine

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectorTest {

    private val en = TestData.corrector("en")
    private val ru = TestData.corrector("ru")
    private val he = TestData.corrector("he")

    // ------------------------------------------------------------ geometry

    @Test
    fun `neighbour keys are closer than distant keys`() {
        val g = TestData.geometry("en")
        assertEquals(1.0, g.distance('q', 'w')!!, 0.01)
        assertTrue(g.distance('q', 'p')!! > 8)
        assertTrue(g.spaceDistance('b')!! < g.spaceDistance('q')!!)
    }

    // ------------------------------------------------------------ single-word corrections

    @Test
    fun `neighbour-key typos are auto-corrected`() {
        assertEquals("hello", en.correct("hrllo").autoCorrection)
        assertEquals("привет", ru.correct("привкт").autoCorrection)
    }

    @Test
    fun `missing, doubled and swapped letters are auto-corrected`() {
        assertEquals("the", en.correct("teh").autoCorrection)
        assertEquals("пожалуйста", ru.correct("пожлуйста").autoCorrection)
        assertEquals("спасибо", ru.correct("спассибо").autoCorrection)
    }

    @Test
    fun `known words are never auto-corrected`() {
        for (w in listOf("the", "form", "мама", "ты", "то", "שלום")) {
            val c = listOf(en, ru, he).first { it.isKnown(w) }
            assertNull("$w must stay", c.correct(w).autoCorrection)
        }
    }

    @Test
    fun `common misspellings in the dictionary are corrected (#205)`() {
        assertEquals("в общем", ru.correct("вобщем").autoCorrection)
        assertEquals("здесь", ru.correct("сдесь").autoCorrection)
        assertEquals("a lot", en.correct("alot").autoCorrection)
    }

    @Test
    fun `capitalisation of the typed word is kept`() {
        assertEquals("Hello", en.correct("Hrllo").autoCorrection)
        assertEquals("ПРИВЕТ", ru.correct("ПРИВКТ").autoCorrection)
    }

    @Test
    fun `hebrew final letter forms and neighbour keys`() {
        assertEquals("שלום", he.correct("שלומ").autoCorrection)
        assertEquals("תודה", he.correct("תודנ").autoCorrection)
    }

    // ------------------------------------------------------------ close calls (#193, #194)

    @Test
    fun `е and ё spellings of one word do not block a correction`() {
        // "вме" for "все": "все" and "всё" score within autoMargin of each other, but either one
        // fixes the typo; the runner-up that counts is the next really different word.
        for (previous in listOf("здесь", "нет")) {
            val r = ru.correct("вме", previous)
            val (top, second) = r.suggestions
            assertEquals("$previous вме: ${r.suggestions}", "все", top.text)
            assertEquals("$previous вме: ${r.suggestions}", "всё", second.text)
            assertTrue("$previous вме must be a close call", top.score - second.score < Corrector.Config().autoMargin)
            assertEquals("$previous вме: ${r.suggestions}", "все", r.autoCorrection)
        }
    }

    @Test
    fun `two different words that tie are not auto-corrected`() {
        // "ночь" and "ночи" (each a word one letter longer, its last letter never registered) are
        // within autoMargin of each other: guessing between two words is left to the user.
        val noch = ru.correct("ноч")
        assertEquals(noch.suggestions.toString(), setOf("ночь", "ночи"), noch.suggestions.take(2).map { it.text }.toSet())
        assertNull(noch.suggestions.toString(), noch.autoCorrection)
        assertEquals(Corrector.Kept.MARGIN, noch.kept)
    }

    @Test
    fun `a word with a lost last letter does not block the word itself`() {
        // "нлрм" after "все" (#206): "норм" (one near key) and "норме" (the same key, and a last
        // letter that never registered) were within autoMargin, so the clear typo stayed. The
        // reading with no lost press wins, whichever of the two scores higher.
        val r = ru.correct("нлрм", "все")
        val norm = r.suggestions.first { it.text == "норм" }
        val norme = r.suggestions.first { it.text == "норме" }
        assertTrue("норм ${norm.score}, норме ${norme.score}", norme.score > norm.score)
        assertTrue("норм ${norm.score}, норме ${norme.score}", norme.score - norm.score < Corrector.Config().autoMargin)
        assertEquals(r.suggestions.toString(), "норм", r.autoCorrection)
        assertNull(r.kept)
        // "far" and "farm" for "fsr" the same way (before #206 a tie left to the user).
        val fsr = en.correct("fsr", "a")
        assertEquals(fsr.suggestions.toString(), listOf("far", "farm"), fsr.suggestions.take(2).map { it.text })
        assertEquals(fsr.suggestions.toString(), "far", fsr.autoCorrection)
    }

    @Test
    fun `a word that needs a slip more does not block a one-slip fix`() {
        // "Каома" at the start of a message (#247), "о" hit near "р" as on the phone (Карма -17.38,
        // Карманы -15.26, Кармане -17.57, typed -21.95) and "м" a little towards "т". "Карта"
        // needs that slip and one more, but is far more common: it scored within autoMargin of
        // "Карма", and the typo stayed. Completions longer by two letters never take part.
        val touches = listOf(null, null, Touch(-0.71f, 0f), Touch(0.2f, 0f), null)
        val r = TestData.corrector("ru", Corrector.Config(maxResults = 8)).correct("Каома", BigramModel.START, touches)
        fun score(w: String) = r.suggestions.first { it.text == w }.score
        assertEquals(-17.38, score("Карма"), 0.02)
        assertEquals(-15.26, score("Карманы"), 0.02)
        assertEquals(-21.95, r.typedScore, 0.02)
        assertTrue(r.suggestions.toString(), abs(score("Карта") - score("Карма")) < Corrector.Config().autoMargin)
        assertEquals(r.suggestions.toString(), "Карма", r.autoCorrection)
        assertNull(r.kept)
        // Without touches "Карма" leads "Карта" by more than autoMargin.
        assertEquals("Карма", ru.correct("Каома", BigramModel.START).autoCorrection)
    }

    @Test
    fun `the result names the rule that kept the typed word`() {
        // Read in the debug log's word event (#206).
        assertEquals(Corrector.Kept.COST, ru.correct("сеьодня").kept)
        assertEquals(Corrector.Kept.OTHER_SCRIPT, en.correct("regex", "про").kept)
        assertEquals(Corrector.Kept.KNOWN, ru.correct("мама").kept)
        assertEquals(Corrector.Kept.TYPED, en.correct("xq").kept)
        assertEquals(Corrector.Kept.NO_CANDIDATE, en.correct("zxqv").kept)
        assertNull(en.correct("hrllo").kept)
        assertEquals(listOf("none", "cost", "otherScript", "typed", "short", "margin", "known"),
            Corrector.Kept.entries.map { it.tag })
    }

    @Test
    fun `a long word with three slips is corrected when its lead is clear`() {
        // "Пользоапль" at the start of a sentence (#194): "в" and "е" left out and "п" for "т". The
        // correction costs more than autoMaxCost, but in a 10-letter word, with a lead of several
        // points over every other reading.
        val r = ru.correct("Пользоапль", BigramModel.START)
        val top = r.suggestions.first()
        assertEquals(r.suggestions.toString(), "Пользователь", top.text)
        assertTrue("cost ${top.cost} must be over autoMaxCost", top.cost > Corrector.Config().autoMaxCost)
        assertEquals(r.suggestions.toString(), "Пользователь", r.autoCorrection)
    }

    @Test
    fun `a short word over the cost cap is not corrected even with a clear lead`() {
        // "сеьодня": "сегодня" is the only candidate and leads keeping the input by far more than
        // longWordLead, but up to autoMaxCostLetters letters the cost cap does not grow: it is
        // only offered.
        val config = Corrector.Config()
        val r = ru.correct("сеьодня")
        val top = r.suggestions.single()
        assertEquals("сеьодня".length, config.autoMaxCostLetters)
        assertTrue("cost ${top.cost} must be over autoMaxCost", top.cost > config.autoMaxCost)
        assertTrue("lead ${top.score - r.typedScore}", top.score - r.typedScore > config.longWordLead)
        assertNull(r.suggestions.toString(), r.autoCorrection)
    }

    @Test
    fun `a long word over the cost cap needs a clear lead`() {
        // The same slips with a lead under longWordLead: offered, not put in.
        val strict = TestData.corrector("ru", Corrector.Config(longWordLead = 100.0))
        val r = strict.correct("Пользоапль", BigramModel.START)
        assertEquals(r.suggestions.toString(), "Пользователь", r.suggestions.first().text)
        assertNull(r.suggestions.toString(), r.autoCorrection)
    }

    // ------------------------------------------------------------ a word in another script (#195)

    @Test
    fun `a latin term after a russian word is kept`() {
        // "gpt" became "got" in the middle of a Russian sentence; it is a dictionary word now, and
        // "got" stays on the strip.
        assertTrue(en.isKnown("gpt"))
        val r = en.correct("gpt", "про")
        assertNull(r.suggestions.toString(), r.autoCorrection)
        assertTrue(r.suggestions.toString(), "got" in r.suggestions.map { it.text })
    }

    @Test
    fun `after another script only a clear correction replaces the word`() {
        // "regex" is not in the dictionary and "reflex" leads by less than otherScriptLead: after a
        // Russian word it is offered, not put in.
        val config = Corrector.Config()
        val term = en.correct("regex", "про")
        assertEquals(term.suggestions.toString(), "reflex", term.suggestions.first().text)
        assertNull(term.suggestions.toString(), term.autoCorrection)
        // A typo with a lead under otherScriptLead too ("mesage"): offered, not put in.
        val unclear = en.correct("mesage", "про")
        assertEquals(unclear.suggestions.toString(), "message", unclear.suggestions.first().text)
        assertTrue(unclear.suggestions.first().score - unclear.typedScore < config.otherScriptLead)
        assertNull(unclear.suggestions.toString(), unclear.autoCorrection)
        // A clear English typo is still fixed after a Russian word.
        assertEquals("because", en.correct("becuase", "про").autoCorrection)
        assertEquals("hello", en.correct("hrllo", "про").autoCorrection)
    }

    @Test
    fun `english text with no script switch is corrected as before`() {
        assertEquals("message", en.correct("mesage").autoCorrection)
        assertEquals("message", en.correct("mesage", "the").autoCorrection)
        assertEquals("reflex", en.correct("regex").autoCorrection)
        assertEquals("because", en.correct("becuase", "said").autoCorrection)
    }

    @Test
    fun `a russian word after an english term is corrected as usual`() {
        // "вышел gpt 3 ...": the Russian word after the term is an ordinary word of the text.
        assertEquals("привет", ru.correct("привкт", "gpt").autoCorrection)
        assertEquals("пожалуйста", ru.correct("пожлуйста", "api").autoCorrection)
    }

    @Test
    fun `only a latin word after another script counts as a script switch`() {
        assertTrue(Corrector.isLatinAfterOtherScript("про", "gpt"))
        assertTrue(Corrector.isLatinAfterOtherScript("שלום", "hi"))
        assertTrue(Corrector.isLatinAfterOtherScript("Привет", "API"))
        assertEquals(false, Corrector.isLatinAfterOtherScript("gpt", "про"))
        assertEquals(false, Corrector.isLatinAfterOtherScript("hi", "שלום"))
        assertEquals(false, Corrector.isLatinAfterOtherScript("the", "gpt"))
        assertEquals(false, Corrector.isLatinAfterOtherScript(BigramModel.START, "gpt"))
        assertEquals(false, Corrector.isLatinAfterOtherScript(BigramModel.START, "привет"))
        assertEquals(false, Corrector.isLatinAfterOtherScript(null, "gpt"))
        assertEquals(false, Corrector.isLatinAfterOtherScript("про", "123"))
        assertEquals(false, Corrector.isLatinAfterOtherScript("123", "gpt"))
    }

    @Test
    fun `suggestions include completions of a word in progress`() {
        val texts = ru.correct("спаси").suggestions.map { it.text }
        assertTrue(texts.toString(), "спасибо" in texts)
    }

    // ------------------------------------------------------------ forms the dictionary lacks (#284)

    @Test
    fun `the typed ending picks the form of the word the dictionary lacks (#284)`() {
        // The dictionary has "хризантемы" but not "хризантема": a typo ending in "а" (е -> н) is
        // the form in "а", and that form typed right stays.
        assertTrue(ru.isKnown("хризантемы"))
        assertEquals(false, ru.isKnown("хризантема"))
        assertEquals("хризантема", ru.correct("хризантнма").autoCorrection)
        assertEquals("хризантема", ru.correct("хризантнма", "белая").autoCorrection)
        assertNull(ru.correct("хризантема").autoCorrection)
        assertNull(ru.correct("хризантема", "одна").autoCorrection)
    }

    @Test
    fun `the typed ending picks the form in english and hebrew too (#284)`() {
        // "ruminate" is listed, "ruminated" is not: a slip in its ending (e -> w) is the past tense,
        // not the base form, and the past tense typed right stays.
        assertTrue(en.isKnown("ruminate"))
        assertEquals(false, en.isKnown("ruminated"))
        assertEquals("ruminated", en.correct("ruminatwd").autoCorrection)
        assertEquals("innovated", en.correct("innovatwd").autoCorrection)
        assertNull(en.correct("ruminated").autoCorrection)
        // Only the plural "נוירונים" is listed: the singular typed right stays.
        assertEquals(false, he.isKnown("נוירון"))
        assertTrue(he.isKnown("נוירונים"))
        assertNull(he.correct("נוירון").autoCorrection)
    }

    @Test
    fun `an ending the dictionary's words do not take makes no form (#284)`() {
        // No word changes "ы" for "в" or "s" for "d" after these letters: still typos of the word.
        assertEquals("хризантемы", ru.correct("хризантемв").autoCorrection)
        assertEquals("flowers", en.correct("flowerd").autoCorrection)
    }

    @Test
    fun `endings are joined with the letter written as at the end of a word`() {
        assertEquals("מלך", Inflections.join("מלכ", ""))
        assertEquals("מלכים", Inflections.join("מלך", "ים"))
        assertEquals("хризантема", Inflections.join("хризантем", "а"))
    }

    // ------------------------------------------------------------ space errors

    @Test
    fun `glued words are split`() {
        assertEquals("привет как", ru.correct("приветкак").autoCorrection)
        assertEquals("hello world", en.correct("helloworld").autoCorrection)
    }

    @Test
    fun `accidental space inside a word is merged`() {
        assertEquals("привет", ru.tryMerge("пр", "ивет"))
        assertEquals("hello", en.tryMerge("hel", "lo"))
    }

    @Test
    fun `space hit instead of a bottom-row letter is merged`() {
        assertEquals("спасибо", ru.tryMerge("спаси", "о"))
    }

    @Test
    fun `two real words are not merged`() {
        assertNull(ru.tryMerge("и", "так"))
        assertNull(en.tryMerge("i", "am"))
        assertNull(ru.tryMerge("как", "дела"))
    }

    @Test
    fun `a word is not glued to fragments that make a word of their own (#109)`() {
        // "No o e": the space hit instead of "n" broke "one", not "noone".
        assertNull(en.tryMerge(listOf("No", "o", "e")))
        assertEquals("one", en.tryMerge(listOf("o", "e"), "No"))
        // "не т о": "не то" with an extra space in "то", not "нечто".
        assertNull(ru.tryMerge(listOf("не", "т", "о")))
        assertEquals("то", ru.tryMerge(listOf("т", "о"), "не"))
    }

    @Test
    fun `fragments of one word are still merged across three tokens (#109)`() {
        assertEquals("привет", ru.tryMerge(listOf("при", "в", "ет")))
        assertEquals("hello", en.tryMerge(listOf("he", "l", "lo")))
    }

    // ------------------------------------------------------------ personal words

    @Test
    fun `user words stop being corrected`() {
        val c = TestData.corrector("ru")
        val typed = "шломик"
        c.addUserWord(typed)
        assertTrue(c.isKnown(typed))
        assertNull(c.correct(typed).autoCorrection)
    }

    @Test
    fun `a dictionary word the user kept is not real-word corrected again`() {
        val c = TestData.corrector("en")
        assertEquals("graduates", c.correct("graduated", "university").autoCorrection)
        c.addUserWord("graduated")
        assertNull(c.correct("graduated", "university").autoCorrection)
    }

    @Test
    fun `the letter model uses the longest history`() {
        // After "abc" only "d" was seen; a 3-letter history must tell "abcd" from "abcz".
        val model = CharModel.train(listOf("abcd", "xbcz"))
        assertTrue(model.logProb("abcd") > model.logProb("abcz") + 1.0)
    }

    @Test
    fun `learned words carry over to a rebuilt corrector`() {
        val first = TestData.corrector("en")
        first.addUserWord("graduated") // a dictionary word kept as typed
        first.addUserWord("Zorbly")    // an unknown word
        assertEquals(listOf("graduated", "zorbly"), first.learnedWords())

        val rebuilt = TestData.corrector("en")
        first.learnedWords().forEach(rebuilt::addUserWord)
        assertNull(rebuilt.correct("graduated", "university").autoCorrection)
        assertTrue(rebuilt.isKnown("zorbly"))
    }
}
