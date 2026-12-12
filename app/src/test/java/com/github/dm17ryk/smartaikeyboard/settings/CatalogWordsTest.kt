package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFilters
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogModel
import com.github.dm17ryk.smartaikeyboard.llm.catalog.FilterDimension
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelCatalog
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelKind
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem.State
import com.github.dm17ryk.smartaikeyboard.llm.download.Failure
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the Models, model and Downloads pages say (#327): the list's state, a model's line, a download's state. */
class CatalogWordsTest {
    private val minute = 60_000L
    private val now = 1_000 * 24 * 60 * minute
    private val model = CatalogModel(
        repo = "lmstudio-community/Qwen2.5-1.5B-Instruct-GGUF", downloads = 1_234_567, likes = 340, createdAt = 0,
        parameters = 1_543_714_304, architecture = "qwen2", contextLength = 32_768, hasChatTemplate = true,
        quants = listOf("Q4_K_M", "Q8_0"), maker = "Qwen", license = "apache-2.0", gated = true, kind = ModelKind.TEXT,
        tags = listOf("tools"),
    )

    @Test
    fun `ages read naturally, with singulars`() {
        assertEquals("just now", ageText(now, now - 30_000))
        assertEquals("1 minute ago", ageText(now, now - minute))
        assertEquals("5 minutes ago", ageText(now, now - 5 * minute))
        assertEquals("2 hours ago", ageText(now, now - 121 * minute))
        assertEquals("1 day ago", ageText(now, now - 24 * 60 * minute))
        assertEquals("just now", ageText(now, now + minute))
    }

    @Test
    fun `the list says whether it is new, loading, offline or unreachable`() {
        val fresh = ModelCatalog.View(listOf(model), now - 2 * 60 * minute)
        assertEquals("Loading the list from Hugging Face…", catalogStatus(null, loading = true, now = now))
        assertEquals("Public GGUF text models from Hugging Face, updated 2 hours ago.", catalogStatus(fresh, loading = false, now = now))
        assertEquals("Updating the list from Hugging Face…", catalogStatus(fresh, loading = true, now = now))
        assertEquals("Offline: this is the list saved 2 hours ago.", catalogStatus(fresh.copy(problem = ModelCatalog.Problem.OFFLINE), false, now))
        assertEquals("Offline. Connect to the internet to see the models on Hugging Face.",
            catalogStatus(ModelCatalog.View(emptyList(), 0, ModelCatalog.Problem.OFFLINE), false, now))
        assertEquals("Hugging Face did not answer: this is the list saved 2 hours ago. Tap ⟳ to try again.",
            catalogStatus(fresh.copy(problem = ModelCatalog.Problem.UNREACHABLE), false, now))
    }

    @Test
    fun `a model's lines give its maker, size, counts and marks`() {
        assertEquals("Qwen · 1.5B parameters · qwen2 · 32K context", catalogDescription(model))
        assertEquals("about 944 MB · Q4_K_M · 1.2M downloads · 340 likes", catalogFacts(model, "Q4_K_M"))
        assertEquals("LM Studio · tools · needs a Hugging Face token", catalogMarks(model))
        assertEquals("360M", parametersLabel(360_000_000))
        assertEquals("2B", parametersLabel(2_000_000_000))
        assertEquals("", parametersLabel(0))
        assertEquals("980", countLabel(980))
        assertEquals("34K", countLabel(34_500))
        assertEquals("3M", countLabel(3_000_000))
    }

    @Test
    fun `each filter button opens its chips, All first, and a chip sets or toggles its filter`() {
        val none = CatalogFilters()
        assertEquals(listOf("All types", "Text", "Vision", "Code"), choices(FilterDimension.TYPE, none, listOf(model)).map { it.label })
        assertEquals(listOf("All", "LM Studio", "Official", "Verified", "Community"), choices(FilterDimension.SOURCE, none, listOf(model)).map { it.label })
        assertEquals(listOf("All sizes", "< 1B", "1-3B", "3-8B", "8B+"), choices(FilterDimension.SIZE, none, listOf(model)).map { it.label })
        assertEquals(listOf("All", "Q4_K_M", "Q8_0"), choices(FilterDimension.QUANT, none, listOf(model)).map { it.label })
        val orgs = choices(FilterDimension.ORG, none, listOf(model))
        assertEquals(listOf("All", "Qwen"), orgs.map { it.label })
        assertEquals(listOf(true, false), orgs.map { it.chosen })
        val qwen = orgs[1].apply(none)
        assertEquals(setOf("Qwen"), qwen.orgs)
        assertEquals(listOf(false, true), choices(FilterDimension.ORG, qwen, listOf(model)).map { it.chosen })
        assertEquals(none, choices(FilterDimension.ORG, qwen, listOf(model))[1].apply(qwen))
        val vision = choices(FilterDimension.TYPE, none, listOf(model))[2].apply(qwen)
        assertEquals(CatalogFilters(orgs = setOf("Qwen"), type = ModelKind.VISION), vision)
        assertEquals(qwen, choices(FilterDimension.TYPE, vision, listOf(model))[0].apply(vision))
    }

    @Test
    fun `each download state has its words and its buttons`() {
        val item = DownloadItem("a", "A", "a.gguf", "https://example.com/a.gguf", 10)
        assertEquals(listOf(PAUSE, CANCEL), downloadActions(item.copy(state = State.RUNNING)))
        assertEquals(listOf(PAUSE, CANCEL), downloadActions(item.copy(state = State.WAITING_WIFI)))
        assertEquals(listOf(RESUME, CANCEL), downloadActions(item.copy(state = State.PAUSED)))
        assertEquals(listOf(RETRY, CANCEL), downloadActions(item.copy(state = State.FAILED)))
        assertEquals(emptyList<String>(), downloadActions(item.copy(state = State.CHECKING)))
        assertEquals("Waiting for Wi-Fi. Allow mobile data below to download now.", downloadStateText(item.copy(state = State.WAITING_WIFI)))
        assertEquals(Failure.NO_SPACE.message, downloadStateText(item.copy(state = State.FAILED, failure = Failure.NO_SPACE)))
        assertEquals("No template.", downloadStateText(item.copy(state = State.FAILED, failure = Failure.REFUSED, message = "No template.")))
        assertEquals("Added as Qwen", downloadStateText(item.copy(state = State.DONE, message = "Qwen")))
    }
}
