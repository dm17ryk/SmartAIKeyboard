package com.github.dm17ryk.smartaikeyboard.llm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What a run of the model in use needs (#341): the one resolution the Fix & style panel, AI translation
 * and the On-device AI page's Try it share, so Try it runs exactly what the panel will.
 */
@RunWith(RobolectricTestRunner::class)
class ModelRunTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var registry: ModelRegistry

    @Before
    fun setUp() {
        context.getSharedPreferences(ModelStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        registry = ModelRegistry(context)
    }

    private fun addUser(context: Long = 32_768, size: Int = 16): ModelEntry {
        val sha = "cd".repeat(32)
        val entry = ModelEntry(
            id = ModelEntry.userId(sha), name = "MiniCPM5-15B-A2.5B-job1616654-iter000164", fileName = "${ModelEntry.userId(sha)}.gguf",
            sizeBytes = size.toLong(), quantisation = "Q4_K_M", contextLength = context, architecture = "minicpm",
            source = "https://huggingface.co/openbmb/MiniCPM5-15B-A2.5B-GGUF/resolve/main/MiniCPM5-15B-A2.5B-Q4_K_M.gguf",
            sha256 = sha, format = ChatFormat.CHATML,
        )
        registry.userDir.mkdirs()
        registry.file(entry).writeBytes(ByteArray(size))
        registry.add(entry)
        return entry
    }

    @Test
    fun `with nothing chosen the default runs, from its own file, in its own chat format`() {
        val run = registry.activeRun()
        assertEquals(ModelEntry.DEFAULT, run.entry)
        assertEquals(ModelStore(context).file(LlmModel.GEMMA4_E4B).path, run.path)
        assertEquals(ChatFormat.GEMMA4, run.format)
        assertEquals(0, run.contextTokens)
    }

    @Test
    fun `the chosen model runs from its file in the user folder, with its chat format and context`() {
        val entry = addUser()
        registry.choose(entry.id)
        val run = registry.activeRun()
        assertEquals(entry, run.entry)
        assertEquals(registry.file(entry).path, run.path)
        assertEquals(ChatFormat.CHATML, run.format)
        assertEquals(32_768, run.contextTokens)
    }

    @Test
    fun `a chosen model whose file is incomplete runs the default`() {
        val entry = addUser()
        registry.choose(entry.id)
        registry.file(entry).writeBytes(ByteArray(3))
        assertEquals(ModelEntry.DEFAULT, registry.activeRun().entry)
    }

    @Test
    fun `a context longer than an Int holds is capped, not wrapped`() {
        val entry = addUser(context = 1L shl 40)
        assertEquals(Int.MAX_VALUE, registry.runOf(entry).contextTokens)
    }
}
