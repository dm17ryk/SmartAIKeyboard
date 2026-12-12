package com.github.dm17ryk.smartaikeyboard.settings

import android.os.Bundle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A model's page (#327) after Android stopped the process: its model comes back, or Models shows. */
@RunWith(RobolectricTestRunner::class)
class CatalogUiRestoreTest {
    @After
    fun tearDown() = CatalogUi.reset()

    @Test
    fun `the open model is saved with the screen and comes back in a new process`() {
        CatalogUi.openRepo = "Qwen/Qwen2.5-1.5B-Instruct-GGUF"
        val saved = Bundle().also(CatalogUi::save)
        CatalogUi.reset() // the process was stopped: nothing in memory
        assertEquals(SettingsPage.MODEL, CatalogUi.restore(saved, SettingsPage.MODEL))
        assertEquals("Qwen/Qwen2.5-1.5B-Instruct-GGUF", CatalogUi.openRepo)
    }

    @Test
    fun `a model's page whose model is lost opens Models instead`() {
        assertEquals(SettingsPage.MODELS, CatalogUi.restore(Bundle(), SettingsPage.MODEL))
        assertEquals(SettingsPage.MODELS, CatalogUi.restore(null, SettingsPage.MODEL))
        assertNull(CatalogUi.openRepo)
    }

    @Test
    fun `other pages are restored as they were`() {
        assertEquals(SettingsPage.DOWNLOADS, CatalogUi.restore(Bundle(), SettingsPage.DOWNLOADS))
        assertNull(CatalogUi.restore(null, null))
    }

    @Test
    fun `a model opened in this process is kept over the saved one`() {
        val saved = Bundle().apply { CatalogUi.openRepo = "old/one"; CatalogUi.save(this) }
        CatalogUi.openRepo = "new/one"
        CatalogUi.restore(saved, SettingsPage.MODEL)
        assertEquals("new/one", CatalogUi.openRepo)
    }
}
