package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StylePanelLogicTest {
    @Test
    fun `same language comes first, then the keyboard's languages, each language once`() {
        val targets = StylePanelLogic.targets(listOf("Ru", "He", "En"))
        assertEquals(StylePanelLogic.SAME_LANGUAGE, targets[0])
        assertEquals(listOf("Russian", "Hebrew", "English"), targets.subList(1, 4).map { it.language })
        val languages = targets.drop(1).map { it.language }
        assertEquals(languages.distinct(), languages)
        assertEquals(1 + StylePanelLogic.COMMON.size, targets.size)
    }

    @Test
    fun `chips name each language in that language, prompts in English`() {
        val russian = StylePanelLogic.targets(listOf("ru"))[1]
        assertEquals("Русский", russian.label)
        assertEquals("Russian", russian.language)
    }

    @Test
    fun `the answer budget grows with the text and stays within the context`() {
        val short = StylePanelLogic.maxTokens("Hi")
        val long = StylePanelLogic.maxTokens("x".repeat(RewriteEdit.MAX_CHARS))
        assertTrue(short in 64..128)
        assertTrue(long > short)
        assertTrue(long <= 1024)
    }

    @Test
    fun `the engine is named the way people know it`() {
        assertEquals("NPU", StylePanelLogic.engineName("HTP0"))
        assertEquals("GPU", StylePanelLogic.engineName("GPUOpenCL"))
        assertEquals("CPU", StylePanelLogic.engineName("CPU"))
        assertEquals("", StylePanelLogic.engineName(""))
    }
}
