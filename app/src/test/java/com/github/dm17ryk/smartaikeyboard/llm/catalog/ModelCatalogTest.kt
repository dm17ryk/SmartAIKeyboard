package com.github.dm17ryk.smartaikeyboard.llm.catalog

import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.listBody
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.qwenEntry
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogFixtures.response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

/** The catalogue's copy on the phone (#327): kept a day, refreshed on demand, shown offline. */
@RunWith(RobolectricTestRunner::class)
class ModelCatalogTest {
    @get:Rule val folder = TemporaryFolder()

    private var now = 10 * ModelCatalog.MAX_AGE_MS
    private var online = true
    private var calls = 0
    private var answer: () -> HttpResponse = { response(200, listBody(qwenEntry())) }
    private val client = HttpClient { calls++; answer() }

    private fun catalog(file: File = File(folder.root, "hf_catalog.json")) = ModelCatalog(CatalogCache(file), client, { now }, { online })

    @Test
    fun `the first open fetches and saves the list`() {
        val view = catalog().refresh(force = false)
        assertEquals(1, calls)
        assertEquals(listOf("bartowski/Qwen2.5-1.5B-Instruct-GGUF"), view.models.map { it.repo })
        assertEquals(now, view.fetchedAt)
        assertNull(view.problem)
        assertEquals(view.models, catalog().saved().models)
    }

    @Test
    fun `a list under a day old is not fetched again unless Refresh is tapped`() {
        catalog().refresh(force = false)
        now += ModelCatalog.MAX_AGE_MS - 1
        catalog().refresh(force = false)
        assertEquals(1, calls)
        catalog().refresh(force = true)
        assertEquals(2, calls)
    }

    @Test
    fun `a day-old list, or one from a clock set back, is fetched again`() {
        catalog().refresh(force = false)
        val first = now
        now += ModelCatalog.MAX_AGE_MS
        assertEquals(now, catalog().refresh(force = false).fetchedAt)
        assertEquals(2, calls)
        assertTrue(catalog().stale(now + 1))
        assertFalse(catalog().stale(first + ModelCatalog.MAX_AGE_MS))
        assertTrue(catalog().stale(0))
    }

    @Test
    fun `offline, the saved list is shown and says so, without trying the network`() {
        catalog().refresh(force = false)
        online = false
        now += 2 * ModelCatalog.MAX_AGE_MS
        val view = catalog().refresh(force = true)
        assertEquals(1, calls)
        assertEquals(ModelCatalog.Problem.OFFLINE, view.problem)
        assertEquals(1, view.models.size)
        assertEquals(10 * ModelCatalog.MAX_AGE_MS, view.fetchedAt)
    }

    @Test
    fun `offline with nothing saved, the list is empty and says offline`() {
        online = false
        val view = catalog().refresh(force = false)
        assertTrue(view.empty)
        assertEquals(ModelCatalog.Problem.OFFLINE, view.problem)
    }

    @Test
    fun `when Hugging Face fails or answers badly, the saved list stays`() {
        catalog().refresh(force = false)
        answer = { response(500, "oops") }
        assertEquals(ModelCatalog.Problem.UNREACHABLE, catalog().refresh(force = true).problem)
        answer = { response(200, "[]") }
        val empty = catalog().refresh(force = true)
        assertEquals(ModelCatalog.Problem.UNREACHABLE, empty.problem)
        assertEquals(1, empty.models.size)
        answer = { throw IOException("connection reset") }
        assertEquals(1, catalog().refresh(force = true).models.size)
        assertEquals(1, catalog().saved().models.size)
    }

    @Test
    fun `a connection lost during the fetch reads as offline`() {
        answer = { online = false; throw IOException("gone") }
        assertEquals(ModelCatalog.Problem.OFFLINE, catalog().refresh(force = false).problem)
    }

    @Test
    fun `a broken saved file is ignored and fetched again`() {
        val file = File(folder.root, "hf_catalog.json").apply { writeText("{broken") }
        assertTrue(catalog(file).saved().empty)
        assertEquals(1, catalog(file).refresh(force = false).models.size)
        assertEquals(1, calls)
    }
}
