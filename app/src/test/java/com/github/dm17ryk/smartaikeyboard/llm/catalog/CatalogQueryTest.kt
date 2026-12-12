package com.github.dm17ryk.smartaikeyboard.llm.catalog

import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.BILLION
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search, the filters, their combinations and the sort of the catalogue (#327). */
class CatalogQueryTest {
    private val qwen = model("Qwen/Qwen2.5-1.5B-Instruct-GGUF", downloads = 900, likes = 5, createdAt = 3, parameters = 1_500_000_000)
    private val llama = model("lmstudio-community/Llama-3.2-3B-Instruct-GGUF", downloads = 500, likes = 50, createdAt = 9,
        parameters = 3_200_000_000, maker = "meta-llama", quants = listOf("Q4_K_M", "Q6_K"))
    private val gemma = model("unsloth/gemma-4-E4B-it-GGUF", downloads = 700, likes = 30, createdAt = 5, parameters = 7_500_000_000,
        maker = "google", quants = listOf("Q4_0"), kind = ModelKind.VISION)
    private val coder = model("bartowski/Qwen2.5-Coder-0.5B-GGUF", downloads = 100, likes = 1, createdAt = 1, parameters = 500_000_000,
        maker = "Qwen", kind = ModelKind.CODE)
    private val big = model("someone/Big-70B-GGUF", downloads = 50, likes = 99, createdAt = 2, parameters = 70 * BILLION, quants = listOf("Q8_0"))
    private val unknown = model("someone/Mystery-GGUF", downloads = 10, likes = 0, createdAt = 0, parameters = 0)
    private val all = listOf(qwen, llama, gemma, coder, big, unknown)

    private fun repos(filters: CatalogFilters = CatalogFilters(), query: String = "", sort: SortBy = SortBy.DOWNLOADS) =
        CatalogQuery.apply(all, query, filters, sort).map { it.repo }

    @Test
    fun `each sort orders the list, with unknown sizes last and the repository breaking ties`() {
        assertEquals(listOf(qwen, gemma, llama, coder, big, unknown).map { it.repo }, repos(sort = SortBy.DOWNLOADS))
        assertEquals(listOf(big, llama, gemma, qwen, coder, unknown).map { it.repo }, repos(sort = SortBy.LIKES))
        assertEquals(listOf(llama, gemma, qwen, big, coder, unknown).map { it.repo }, repos(sort = SortBy.NEWEST))
        assertEquals(listOf(coder, qwen, llama, gemma, big, unknown).map { it.repo }, repos(sort = SortBy.SIZE))
        assertEquals(listOf(big, gemma, llama, unknown, qwen, coder).map { it.repo }, repos(sort = SortBy.NAME))
        val twin = model("a/same", downloads = 5)
        val twin2 = model("b/same", downloads = 5)
        assertEquals(listOf(twin, twin2), CatalogQuery.apply(listOf(twin2, twin), "", CatalogFilters(), SortBy.DOWNLOADS))
    }

    @Test
    fun `search matches the name, the repository and the maker, in any case`() {
        assertEquals(listOf(qwen.repo, coder.repo), repos(query = "  QWEN "))
        assertEquals(listOf(llama.repo), repos(query = "meta"))
        assertEquals(listOf(llama.repo), repos(query = "lmstudio"))
        assertEquals(emptyList<String>(), repos(query = "nothing like it"))
    }

    @Test
    fun `each filter narrows the list`() {
        assertEquals(listOf(qwen.repo, coder.repo), repos(CatalogFilters(orgs = setOf("qwen"))))
        assertEquals(listOf(gemma.repo), repos(CatalogFilters(type = ModelKind.VISION)))
        assertEquals(listOf(coder.repo), repos(CatalogFilters(type = ModelKind.CODE)))
        assertEquals(listOf(llama.repo), repos(CatalogFilters(source = Source.LM_STUDIO)))
        assertEquals(listOf(gemma.repo), repos(CatalogFilters(source = Source.VERIFIED)))
        // "someone" made Big and Mystery and put them up themselves: their own files are official too.
        assertEquals(listOf(qwen.repo, big.repo, unknown.repo), repos(CatalogFilters(source = Source.OFFICIAL)))
        assertEquals(listOf(coder.repo), repos(CatalogFilters(source = Source.COMMUNITY)))
        assertEquals(listOf(coder.repo), repos(CatalogFilters(size = SizeBand.TINY)))
        assertEquals(listOf(qwen.repo), repos(CatalogFilters(size = SizeBand.SMALL)))
        assertEquals(listOf(gemma.repo, llama.repo), repos(CatalogFilters(size = SizeBand.MEDIUM)))
        assertEquals(listOf(big.repo), repos(CatalogFilters(size = SizeBand.LARGE)))
        assertEquals(listOf(llama.repo), repos(CatalogFilters(quant = "Q6_K")))
    }

    @Test
    fun `filters combine with each other and with the search`() {
        val qwenText = CatalogFilters(orgs = setOf("Qwen"), type = ModelKind.TEXT)
        assertEquals(listOf(qwen.repo), repos(qwenText))
        val twoOrgs = CatalogFilters(orgs = setOf("Qwen", "google"))
        assertEquals(listOf(qwen.repo, gemma.repo, coder.repo), repos(twoOrgs))
        assertEquals(listOf(gemma.repo), repos(twoOrgs.copy(quant = "Q4_0")))
        assertEquals(listOf(coder.repo), repos(twoOrgs, query = "coder"))
        assertEquals(emptyList<String>(), repos(twoOrgs.copy(size = SizeBand.LARGE)))
    }

    @Test
    fun `a filter is active until it is cleared, and an org toggles`() {
        assertFalse(CatalogFilters().active)
        val one = CatalogFilters().toggleOrg("Qwen")
        assertTrue(one.active)
        assertTrue(one.isSet(FilterDimension.ORG))
        assertFalse(one.isSet(FilterDimension.QUANT))
        assertFalse(one.toggleOrg("Qwen").active)
        assertTrue(CatalogFilters(size = SizeBand.SMALL).isSet(FilterDimension.SIZE))
    }

    @Test
    fun `the org list comes from the catalogue, most models first, with friendly names`() {
        val options = CatalogQuery.orgOptions(all)
        assertEquals(OrgOption("Qwen", "Qwen"), options.first())
        assertEquals(setOf("Qwen", "Google", "Llama (Meta)", "someone"), options.map { it.label }.toSet())
        val many = (1..20).map { model("maker$it/m-GGUF") }
        assertEquals(CatalogQuery.MAX_ORGS, CatalogQuery.orgOptions(many).size)
    }

    @Test
    fun `the quant list has only the quantisations the catalogue has, in a fixed order`() {
        assertEquals(listOf("Q4_K_M", "Q4_0", "Q6_K", "Q8_0"), CatalogQuery.quantOptions(all))
    }

    @Test
    fun `the source tells LM Studio, the maker, tested repositories and the rest apart`() {
        assertEquals(Source.LM_STUDIO, Source.of("lmstudio-community", "meta-llama", "lmstudio-community/x"))
        assertEquals(Source.OFFICIAL, Source.of("Qwen", "Qwen", "Qwen/x"))
        assertEquals(Source.OFFICIAL, Source.of("google", "someone", "google/x"))
        assertEquals(Source.VERIFIED, Source.of("unsloth", "google", "unsloth/gemma-4-E4B-it-GGUF"))
        assertEquals(Source.COMMUNITY, Source.of("bartowski", "Qwen", "bartowski/x"))
    }

    @Test
    fun `size bands hold their range and never a model of unknown size`() {
        assertTrue(SizeBand.TINY.holds(999_999_999))
        assertTrue(SizeBand.SMALL.holds(BILLION))
        assertFalse(SizeBand.SMALL.holds(3 * BILLION))
        assertTrue(SizeBand.LARGE.holds(8 * BILLION))
        SizeBand.entries.forEach { assertFalse(it.holds(0)) }
    }
}
