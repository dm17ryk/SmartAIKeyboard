package com.github.dm17ryk.smartaikeyboard.llm

import com.github.dm17ryk.smartaikeyboard.settings.describeDevices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmPromptTest {

    @Test
    fun `gemma 4 prompt has the system turn, the user turn and opens the model turn`() {
        val prompt = ChatFormat.GEMMA4.prompt(" Be brief. ", "Hi\n")
        assertEquals("<|turn>system\nBe brief.<turn|>\n<|turn>user\nHi<turn|>\n<|turn>model\n", prompt)
    }

    @Test
    fun `gemma 4 prompt has no thinking token, so the model answers without a reasoning pass`() {
        val prompt = StylePrompt.prompt(ChatFormat.GEMMA4, Style.GEN_Z, null, "text")
        assertFalse(prompt.contains("<|think|>"))
    }

    @Test
    fun `clean drops a thinking block and the end-of-turn mark`() {
        assertEquals("answer", ChatFormat.GEMMA4.clean("<|channel>thought\nhmm<channel|>answer<turn|>"))
        assertEquals("", ChatFormat.GEMMA4.clean("<|channel>thought\nstill thinking"))
        assertEquals("plain", ChatFormat.GEMMA4.clean("  plain \n"))
    }

    @Test
    fun `rewrite keeps the language and translate names the target`() {
        assertTrue(Style.FORMAL.task(null).contains("Keep the meaning and the language"))
        val translate = Style.LITERARY.task("Russian")
        assertTrue(translate.startsWith("Translate this text into Russian"))
        assertTrue(translate.contains("literary"))
    }

    @Test
    fun `user message is the task and the trimmed text, as in the bake-off`() {
        assertEquals(
            "Task: ${Style.CASUAL.task(null)}\nText: hello there",
            StylePrompt.user(Style.CASUAL, null, "  hello there \n"),
        )
    }

    @Test
    fun `stats parse the native summary line`() {
        val stats = NativeLlm.Stats.parse("41 20 120 900")!!
        assertEquals(41, stats.promptTokens)
        assertEquals(20, stats.outputTokens)
        assertEquals(120L, stats.promptMs)
        assertEquals(900L, stats.outputMs)
        assertEquals(22.2, stats.outputPerSecond, 0.1)
        assertNull(NativeLlm.Stats.parse("garbage"))
    }

    @Test
    fun `devices are described as NPU, GPU and CPU`() {
        assertEquals(
            "NPU (HTP0), GPU (GPUOpenCL), CPU",
            describeDevices(listOf("CPU\tARM", "GPUOpenCL\tAdreno 840", "HTP0\tHexagon v81")),
        )
        assertEquals("CPU", describeDevices(listOf("CPU\tARM")))
    }

    @Test
    fun `the catalog model is a Q4_0 file the NPU can run, pinned to a revision`() {
        val model = LlmModel.GEMMA4_E4B
        assertTrue(model.fileName.contains("Q4_0"))
        assertTrue(model.url.contains("/resolve/bfc15c382204943c3a8fff0c750b94ae2364d7a3/"))
        assertEquals(64, model.sha256.length)
        assertEquals(model, LlmModel.byId(model.id))
    }
}
