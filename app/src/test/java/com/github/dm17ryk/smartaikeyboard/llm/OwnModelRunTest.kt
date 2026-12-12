package com.github.dm17ryk.smartaikeyboard.llm

import com.github.dm17ryk.smartaikeyboard.ime.StylePanelLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/** How a user's model runs (#327): the context it gets, and how the panel names it. */
class OwnModelRunTest {

    @Test
    fun `every model runs with at most the usual context, less when it was trained for less`() {
        assertEquals(LlmService.N_CTX, LlmService.contextFor(0))
        assertEquals(LlmService.N_CTX, LlmService.contextFor(131072))
        assertEquals(1024, LlmService.contextFor(1024))
        assertEquals(LlmService.MIN_CTX, LlmService.contextFor(100))
    }

    @Test
    fun `the panel names where the answer was made and by which model`() {
        assertEquals("On this phone · NPU · Gemma 4 E4B", StylePanelLogic.onPhone("HTP0", "Gemma 4 E4B"))
        assertEquals("On this phone · Qwen2.5 0.5B", StylePanelLogic.onPhone("", "Qwen2.5 0.5B"))
        assertEquals("On this phone · CPU", StylePanelLogic.onPhone("CPU", ""))
    }
}
