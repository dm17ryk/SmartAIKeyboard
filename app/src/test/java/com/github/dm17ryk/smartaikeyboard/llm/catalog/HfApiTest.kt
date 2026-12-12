package com.github.dm17ryk.smartaikeyboard.llm.catalog

import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.listBody
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.qwenEntry
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/** Reading Hugging Face's answers (#327), from JSON written here: no network. */
@RunWith(RobolectricTestRunner::class)
class HfApiTest {
    private val sha = "a".repeat(40)
    private val fileSha = "b".repeat(64)

    @Test
    fun `a GGUF chat model is read with its numbers, quantisations, maker and license`() {
        val model = HfApi.parseList(listBody(qwenEntry())).single()
        assertEquals("bartowski/Qwen2.5-1.5B-Instruct-GGUF", model.repo)
        assertEquals("Qwen2.5 1.5B Instruct", model.name)
        assertEquals(5000L, model.downloads)
        assertEquals(42L, model.likes)
        assertEquals(1_543_714_304L, model.parameters)
        assertEquals("qwen2", model.architecture)
        assertEquals(32768L, model.contextLength)
        assertTrue(model.hasChatTemplate)
        assertEquals(listOf("Q4_K_M", "Q8_0"), model.quants)
        assertEquals("Qwen", model.maker)
        assertEquals("Qwen", model.makerLabel)
        assertEquals("apache-2.0", model.license)
        assertFalse(model.gated)
        assertEquals(ModelKind.TEXT, model.kind)
        assertEquals(Source.COMMUNITY, model.source) // bartowski's files of Qwen's model
    }

    @Test
    fun `the creation date is read as UTC`() {
        assertEquals(1_726_741_230_000L, HfApi.time("2024-09-19T10:20:30.000Z"))
        assertEquals(0L, HfApi.time("yesterday"))
    }

    @Test
    fun `models without a GGUF model file or a name are left out`() {
        val noModelFile = """{"id":"x/only-projector","siblings":[{"rfilename":"mmproj-f16.gguf"}]}"""
        val split = """{"id":"x/split","siblings":[{"rfilename":"big-00001-of-00003.gguf"}]}"""
        val noName = """{"id":"lonely","siblings":[{"rfilename":"a-Q4_0.gguf"}]}"""
        assertEquals(listOf("bartowski/Qwen2.5-1.5B-Instruct-GGUF"), HfApi.parseList(listBody(noModelFile, split, noName, qwenEntry())).map { it.repo })
    }

    @Test
    fun `a broken answer is an error, so the saved list stays`() {
        try {
            HfApi.parseList("<html>busy</html>")
            throw AssertionError("expected an IOException")
        } catch (e: IOException) {
            // expected
        }
    }

    @Test
    fun `vision, tools, thinking and code are found in tags, files, template and name`() {
        val vision = """{"id":"g/gemma-vision-GGUF","tags":["image-text-to-text"],"gguf":{"chat_template":"x"},
            "siblings":[{"rfilename":"m-Q4_K_M.gguf"},{"rfilename":"mmproj-m.gguf"}]}"""
        val coder = """{"id":"q/Qwen2.5-Coder-7B-GGUF","tags":["tool-use"],"gguf":{"chat_template":"{% if enable_thinking %}<think>{% endif %}"},
            "siblings":[{"rfilename":"c-Q4_K_M.gguf"}]}"""
        val base = """{"id":"m/codename-base-GGUF","siblings":[{"rfilename":"b-Q8_0.gguf"}]}"""
        val (v, c, b) = HfApi.parseList(listBody(vision, coder, base))
        assertEquals(ModelKind.VISION, v.kind)
        assertEquals(listOf("vision"), v.tags)
        assertEquals(ModelKind.CODE, c.kind)
        assertEquals(listOf("tools", "thinking"), c.tags)
        assertEquals(ModelKind.TEXT, b.kind) // "codename" is not "code"
        assertFalse(b.hasChatTemplate)
    }

    @Test
    fun `gated is read from false, auto and manual`() {
        fun gated(value: String) = HfApi.parseList(listBody("""{"id":"a/b","gated":$value,"siblings":[{"rfilename":"x-Q4_0.gguf"}]}""")).single().gated
        assertFalse(gated("false"))
        assertTrue(gated("\"auto\""))
        assertTrue(gated("\"manual\""))
    }

    @Test
    fun `the maker comes from the base model, a list of them, or the repository`() {
        val list = """{"id":"someone/m-GGUF","cardData":{"base_model":["meta-llama/Llama-3.2-1B-Instruct"]},"siblings":[{"rfilename":"x-Q4_0.gguf"}]}"""
        val none = """{"id":"someone/n-GGUF","tags":["license:mit"],"siblings":[{"rfilename":"x-Q4_0.gguf"}]}"""
        val (a, b) = HfApi.parseList(listBody(list, none))
        assertEquals("meta-llama", a.maker)
        assertEquals("Llama (Meta)", a.makerLabel)
        assertEquals("someone", b.maker)
        assertEquals("mit", b.license)
    }

    @Test
    fun `a model's page gives its revision and each model file's size and hash`() {
        val body = """{"sha":"$sha","cardData":{"license":"apache-2.0"},"siblings":[
            {"rfilename":"README.md","size":10},
            {"rfilename":"Qwen-Q4_K_M.gguf","size":1,"lfs":{"size":986048768,"sha256":"$fileSha"}},
            {"rfilename":"sub/Qwen-Q8_0.gguf","size":1650000000},
            {"rfilename":"mmproj-Qwen.gguf","size":5}]}"""
        val details = HfApi.parseDetails("bartowski/Qwen-GGUF", body)!!
        assertEquals(sha, details.revision)
        assertEquals("apache-2.0", details.license)
        assertEquals(listOf(
            ModelFile("Qwen-Q4_K_M.gguf", 986_048_768L, "Q4_K_M", fileSha),
            ModelFile("sub/Qwen-Q8_0.gguf", 1_650_000_000L, "Q8_0", null),
        ), details.files)
        assertEquals("https://huggingface.co/bartowski/Qwen-GGUF/resolve/$sha/sub/Qwen-Q8_0.gguf", details.url(details.files[1]))
    }

    @Test
    fun `a model's page without a proper revision is not used`() {
        assertNull(HfApi.parseDetails("a/b", """{"sha":"main","siblings":[]}"""))
        assertNull(HfApi.parseDetails("a/b", "not json"))
    }

    @Test
    fun `file links encode each part of the path`() {
        assertEquals("https://huggingface.co/a/b/resolve/$sha/my%20file.gguf", HfApi.fileUrl("a/b", sha, "my file.gguf"))
    }

    @Test
    fun `the list call asks for public GGUF text models and sends nothing personal`() {
        val url = HfApi.listUrl
        assertTrue(url.startsWith("https://huggingface.co/api/models?filter=gguf&pipeline_tag=text-generation"))
        assertTrue(url.contains("limit=${HfApi.LIST_LIMIT}"))
        var asked: HttpRequest? = null
        HfApi.list { request -> asked = request; response(200, listBody(qwenEntry())) }
        assertEquals(url, asked!!.url)
        assertEquals(mapOf("Accept" to "application/json"), asked!!.headers)
    }

    @Test(expected = IOException::class)
    fun `an answer other than 200 is an error`() {
        HfApi.details({ response(503, "busy") }, "a/b")
    }
}
