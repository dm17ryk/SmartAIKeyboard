package com.github.dm17ryk.smartaikeyboard.llm

import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit
import com.github.dm17ryk.smartaikeyboard.ime.StylePanelLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The richer Odessa speech and Феня prompts (#208). */
class SlangGuidesTest {
    private val guided = listOf(Style.ODESSA, Style.FENYA)

    private fun user(style: Style, target: String? = null) = StylePrompt.user(style, target, "Я опоздаю на десять минут.")

    @Test
    fun `Odessa speech and Феня carry their guide, the other styles none`() {
        assertEquals(SlangGuides.ODESSA, Style.ODESSA.guide)
        assertEquals(SlangGuides.FENYA, Style.FENYA.guide)
        assertTrue(Style.entries.filter { it !in guided }.all { it.guide == null })
    }

    @Test
    fun `the prompts keep the same meaning and allow no Ukrainian forms`() {
        for (style in guided) {
            for (prompt in listOf(user(style), user(style, "Russian"))) {
                assertTrue(style.name, prompt.contains("Keep the same meaning"))
                assertTrue(style.name, prompt.contains("no Ukrainian words or forms"))
                assertTrue(style.name, prompt.contains("Keep the length close to the original"))
                assertTrue(style.name, prompt.contains("No rude or obscene words unless the text has them"))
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
    fun `each guide has two or three short examples`() {
        for (guide in listOf(SlangGuides.ODESSA, SlangGuides.FENYA)) {
            val texts = Regex("(?m)^Text: (.*)\\nAnswer: (.*)$").findAll(guide).toList()
            assertTrue(texts.size in 2..3)
            assertTrue(texts.all { it.groupValues[1].length <= MAX_EXAMPLE && it.groupValues[2].length <= MAX_EXAMPLE })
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
