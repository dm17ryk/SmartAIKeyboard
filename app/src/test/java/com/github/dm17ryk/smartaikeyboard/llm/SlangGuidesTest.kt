package com.github.dm17ryk.smartaikeyboard.llm

import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit
import com.github.dm17ryk.smartaikeyboard.ime.StylePanelLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The richer Odessa speech and Феня prompts (#208), and the English thieves' cant and Polari (#214). */
class SlangGuidesTest {
    private val russianGuided = listOf(Style.ODESSA, Style.FENYA)
    private val englishGuided = listOf(Style.THIEVES_CANT, Style.POLARI)
    private val guided = russianGuided + englishGuided

    private fun user(style: Style, target: String? = null) = StylePrompt.user(style, target, "Я опоздаю на десять минут.")

    @Test
    fun `the guided slangs carry their guide, the other styles none`() {
        assertEquals(SlangGuides.ODESSA, Style.ODESSA.guide)
        assertEquals(SlangGuides.FENYA, Style.FENYA.guide)
        assertEquals(SlangGuides.THIEVES_CANT, Style.THIEVES_CANT.guide)
        assertEquals(SlangGuides.POLARI, Style.POLARI.guide)
        assertTrue(Style.entries.filter { it !in guided }.all { it.guide == null })
    }

    @Test
    fun `the Russian prompts keep the same meaning and allow no Ukrainian forms`() {
        for (style in russianGuided) {
            for (prompt in listOf(user(style), user(style, "Russian"))) {
                assertTrue(style.name, prompt.contains("Keep the same meaning"))
                assertTrue(style.name, prompt.contains("no Ukrainian words or forms"))
                assertTrue(style.name, prompt.contains("Keep the length close to the original"))
                assertTrue(style.name, prompt.contains("No rude or obscene words unless the text has them"))
            }
        }
    }

    @Test
    fun `the English prompts keep the same meaning, in English only`() {
        for (style in englishGuided) {
            for (prompt in listOf(user(style), user(style, "English"))) {
                assertTrue(style.name, prompt.contains("Keep the same meaning"))
                assertTrue(style.name, prompt.contains("Write in English only"))
                assertTrue(style.name, prompt.contains("Keep the length close to the original"))
                assertTrue(style.name, prompt.contains("No rude or obscene words unless the text has them"))
                assertTrue(style.name, prompt.contains("Never mock anyone"))
            }
        }
    }

    @Test
    fun `the guide goes between the task and the text, the user's text last`() {
        val prompt = user(Style.ODESSA)
        assertTrue(prompt.startsWith("Task: ${Style.ODESSA.task(null)}\n${SlangGuides.ODESSA}\n\nText: "))
        assertTrue(prompt.endsWith("\nText: Я опоздаю на десять минут."))
        // A style without a guide is unchanged: the task and the text.
        assertEquals("Task: ${Style.FORMAL.task(null)}\nText: hi", StylePrompt.user(Style.FORMAL, null, "hi"))
    }

    @Test
    fun `the Odessa guide names the features of the speech`() {
        val guide = SlangGuides.ODESSA
        for (feature in listOf("шо", "таки", "или", "за for о", "имею сказать", "две большие разницы", "я вас умоляю",
            "не делайте мне нервы", "чтоб я так жил", "азохен вэй", "ой-вэй", "Вы будете смеяться", "irony",
            "question with a question", "цимес", "шлимазл")) {
            assertTrue(feature, guide.contains(feature))
        }
    }

    @Test
    fun `the Феня guide gives cant words with their plain meaning`() {
        val guide = SlangGuides.FENYA
        for (word in listOf("хата (home)", "кореш (friend)", "малява (note, letter)", "ксива (papers, ID)", "шмон (search)")) {
            assertTrue(word, guide.contains(word))
        }
        assertTrue(guide.contains("reads naturally"))
    }

    @Test
    fun `the thieves' cant and Polari guides give their words with the plain meaning`() {
        for (word in listOf("cove (man)", "ken (house)", "prig (steal)", "beak (magistrate, judge)", "lour (money)",
            "darkmans (night)")) {
            assertTrue(word, SlangGuides.THIEVES_CANT.contains(word))
        }
        for (word in listOf("bona (good, lovely)", "vada (look, see)", "omi (man)", "palone (woman)", "riah (hair)",
            "lattie (house, home)", "nanti (no, none)")) {
            assertTrue(word, SlangGuides.POLARI.contains(word))
        }
        assertTrue(englishGuided.all { it.guide!!.contains("reads naturally") })
    }

    @Test
    fun `the new English slangs are English and say what they are`() {
        assertEquals("en", Style.THIEVES_CANT.base)
        assertEquals("en", Style.POLARI.base)
        assertTrue(Style.THIEVES_CANT.task(null).startsWith("Rewrite this text in old English thieves' cant"))
        assertTrue(Style.POLARI.task("English").startsWith("Translate this text into English, writing it in Polari"))
    }

    @Test
    fun `each guide has two or three short examples`() {
        for (style in guided) {
            val texts = Regex("(?m)^Text: (.*)\\nAnswer: (.*)$").findAll(style.guide!!).toList()
            assertTrue(style.name, texts.size in 2..3)
            assertTrue(style.name, texts.all { it.groupValues[1].length <= MAX_EXAMPLE && it.groupValues[2].length <= MAX_EXAMPLE })
        }
    }

    @Test
    fun `a guide stays small next to the longest text and its answer`() {
        // Gemma's tokenizer needs a token for about every 3 characters of mixed Russian and English text,
        // at worst; the 2048-token context must still leave the longest text room for its answer.
        for (style in guided) {
            val prompt = StylePrompt.prompt(ChatFormat.GEMMA4, style, "Russian", "я".repeat(RewriteEdit.MAX_CHARS))
            val tokens = prompt.length / CHARS_PER_TOKEN
            assertTrue("${style.name}: $tokens", tokens + StylePanelLogic.maxTokens("я".repeat(RewriteEdit.MAX_CHARS)) / 2 <= CONTEXT)
            assertTrue(style.guide!!.length <= MAX_GUIDE)
        }
    }

    @Test
    fun `the Russian slangs without a guide keep their one-line task`() {
        assertNull(Style.PADONKI.guide)
        assertTrue(user(Style.PADONKI).startsWith("Task: Rewrite this text in the 2000s Russian internet slang"))
    }

    private companion object {
        const val MAX_EXAMPLE = 100
        const val MAX_GUIDE = 2000
        const val CHARS_PER_TOKEN = 3
        const val CONTEXT = 2048
    }
}
