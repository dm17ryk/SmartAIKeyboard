package com.github.dm17ryk.smartaikeyboard.llm.catalog

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.llm.download.Connectivity
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * The catalogue and the model pages for the Settings screen (#327), fetched off the main thread and
 * kept for the process, so a page rebuilt (a rotation) shows them at once. Pages read [view],
 * [details] and [version] as they poll; nothing here calls back into a page.
 */
object CatalogStore {
    /** What a model's page has: its details, or that they are on the way, or why they are not. */
    sealed interface Details {
        data object Loading : Details
        data class Ready(val details: ModelDetails) : Details
        data class Failed(val offline: Boolean) : Details
    }

    @Volatile var view: ModelCatalog.View? = null
        private set
    @Volatile var loading = false
        private set
    /** Grows each time [view] or [details] changes. */
    @Volatile var version = 0
        private set

    private val pages = ConcurrentHashMap<String, Details>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "model-catalog").apply { isDaemon = true } }

    /** Set by tests: a fake network. */
    @VisibleForTesting
    @Volatile var clientForTests: HttpClient? = null

    /** Set by tests: runs the work at once, on the calling thread. */
    @VisibleForTesting
    @Volatile var runForTests: ((Runnable) -> Unit)? = null

    /** Set by tests: the clock that dates the list. */
    @VisibleForTesting
    @Volatile var clockForTests: (() -> Long)? = null

    fun client(context: Context): HttpClient = clientForTests ?: HttpsClient(HfToken(context.applicationContext)::read)

    fun clock(): Long = clockForTests?.invoke() ?: System.currentTimeMillis()

    /** Where the list is kept. */
    fun cacheFile(context: Context) = File(context.noBackupFilesDir, CACHE_FILE)

    fun catalog(context: Context): ModelCatalog {
        val app = context.applicationContext
        return ModelCatalog(CatalogCache(cacheFile(app)), client(app), ::clock) { Connectivity.online(app) }
    }

    /** Loads the list: the saved one, fetched again when a day old or [force]d. Nothing when already loading. */
    fun load(context: Context, force: Boolean = false) {
        if (loading) return
        loading = true
        version++
        val app = context.applicationContext
        run {
            val result = catalog(app).refresh(force)
            DebugLog.event("catalog_refresh", "models" to result.models.size, "problem" to result.problem?.name, "forced" to force)
            view = result
            loading = false
            version++
        }
    }

    /** A model's page, loading it when it is not here yet (or failed before and [retry] is asked). */
    fun details(context: Context, repo: String, retry: Boolean = false): Details {
        val known = pages[repo]
        if (known != null && !(retry && known is Details.Failed)) return known
        pages[repo] = Details.Loading
        version++
        val app = context.applicationContext
        run {
            pages[repo] = try {
                Details.Ready(HfApi.details(client(app), repo))
            } catch (e: IOException) {
                Details.Failed(offline = !Connectivity.online(app))
            }
            version++
        }
        return pages[repo] ?: Details.Loading
    }

    /** Forgets everything loaded (tests). */
    @VisibleForTesting
    fun reset() {
        view = null
        loading = false
        pages.clear()
        version++
    }

    private fun run(work: () -> Unit) {
        val task = Runnable(work)
        runForTests?.invoke(task) ?: worker.execute(task)
    }

    private const val CACHE_FILE = "hf_catalog.json"
}
