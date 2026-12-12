package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The name a model is shown by (#341): a model downloaded from Hugging Face is titled by its repository
 * and quantisation, read from the link it came from, so models listed before this keep working; the
 * name in its file stays as a detail.
 */
class ModelEntryNameTest {
    private fun entry(source: String, name: String = "MiniCPM5-15B-A2.5B-job1616654-iter000164", quant: String = "Q4_K_M") = ModelEntry(
        id = "user-1", name = name, fileName = "user-1.gguf", sizeBytes = 1, quantisation = quant, contextLength = 0,
        architecture = "minicpm", source = source, sha256 = "00", format = ChatFormat.CHATML,
    )

    private val miniCpm = "https://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF/resolve/" +
        "3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a3a/MiniCPM5-15B-A2.5B-Q4_K_M.gguf"

    @Test
    fun `a catalogue download is titled by its repository and quantisation`() {
        val e = entry(miniCpm)
        assertEquals("openbmb/MiniCPM5-15B-A2.5B-GGUF", ModelEntry.hfRepo(miniCpm))
        assertEquals("MiniCPM5 15B A2.5B", e.repoName)
        assertEquals("MiniCPM5 15B A2.5B · Q4_K_M", e.displayName)
    }

    @Test
    fun `the name in the file stays as a detail when it is another name`() {
        assertEquals("MiniCPM5-15B-A2.5B-job1616654-iter000164", entry(miniCpm).nameInFile)
        assertNull(entry(miniCpm, name = "MiniCPM5 15B A2.5B").nameInFile)
        assertNull(entry("minicpm.gguf").nameInFile)
    }

    @Test
    fun `a file in a folder of the repository, an escaped name and the main branch are read too`() {
        val url = "https://huggingface.co/bartowski/microsoft_Phi-4-mini-instruct-GGUF/resolve/main/Q4/microsoft_Phi-4-mini-instruct-Q4_K_M.gguf"
        assertEquals("Phi 4 mini instruct · Q4_K_M", entry(url).displayName)
        val escaped = "https://huggingface.co/Qwen/Qwen2.5%2D1.5B-Instruct-GGUF/resolve/main/q.gguf?download=true"
        assertEquals("Qwen2.5 1.5B Instruct · Q4_K_M", entry(escaped).displayName)
    }

    @Test
    fun `an unknown quantisation is left out of the title`() {
        assertEquals("MiniCPM5 15B A2.5B", entry(miniCpm, quant = "unknown").displayName)
        assertEquals("MiniCPM5 15B A2.5B", entry(miniCpm, quant = "").displayName)
    }

    @Test
    fun `a picked file, another site or a link that is not a file download keeps the name in the file`() {
        listOf(
            "minicpm.gguf",
            "https://example.com/openbmb/MiniCPM5-15B-A2.5B-GGUF/resolve/main/x.gguf",
            "http://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF/resolve/main/x.gguf",
            "https://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF/blob/main/x.gguf",
            "https://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF",
            "https://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF/resolve/main/",
            "not a link at all %%",
            "",
        ).forEach { source ->
            assertNull(source, ModelEntry.hfRepo(source))
            assertEquals(source, "MiniCPM5-15B-A2.5B-job1616654-iter000164", entry(source).displayName)
        }
    }

    @Test
    fun `the default keeps its own name`() {
        assertEquals("Gemma 4 E4B", ModelEntry.DEFAULT.displayName)
        assertNull(ModelEntry.DEFAULT.nameInFile)
    }
}
