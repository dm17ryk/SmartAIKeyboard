package com.github.dm17ryk.smartaikeyboard.llm.catalog

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The catalogue's copy on the phone (#327): the list call's answer as it came, with when it came.
 * Kept in no_backup: it is a public list, and a restored phone fetches its own.
 */
class CatalogCache(private val file: File) {
    data class Saved(val fetchedAt: Long, val models: List<CatalogModel>)

    /** The saved list, or null when there is none or it cannot be read (it is then fetched again). */
    fun read(): Saved? {
        if (!file.exists()) return null
        return try {
            val o = JSONObject(file.readText())
            Saved(o.getLong(KEY_TIME), HfApi.parseList(o.getString(KEY_BODY)))
        } catch (e: JSONException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    /** Saves [body] (the list call's answer) as fetched at [fetchedAt]; whole or not at all. */
    fun write(fetchedAt: Long, body: String) {
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeText(JSONObject().put(KEY_TIME, fetchedAt).put(KEY_BODY, body).toString())
        if (!part.renameTo(file)) {
            file.delete()
            part.renameTo(file)
        }
    }

    private companion object {
        const val KEY_TIME = "fetchedAt"
        const val KEY_BODY = "body"
    }
}

/**
 * The catalogue as the Models page shows it (#327): the list saved on the phone, fetched again from
 * Hugging Face when it is a day old or the user taps Refresh. Offline, or when Hugging Face does not
 * answer, the saved list stays and [View.problem] says why it is not new.
 */
class ModelCatalog(
    private val cache: CatalogCache,
    private val client: HttpClient,
    private val clock: () -> Long,
    private val online: () -> Boolean,
) {
    enum class Problem {
        /** The phone has no connection. */
        OFFLINE,
        /** Hugging Face did not answer, or answered with something unreadable. */
        UNREACHABLE,
    }

    /** [models] as fetched at [fetchedAt] (0: never), and why it could not be fetched now, if so. */
    data class View(val models: List<CatalogModel>, val fetchedAt: Long, val problem: Problem? = null) {
        val empty: Boolean get() = models.isEmpty()
    }

    /** The saved list, without the network. */
    fun saved(): View = cache.read()?.let { View(it.models, it.fetchedAt) } ?: View(emptyList(), 0)

    /** Whether a list fetched at [fetchedAt] should be fetched again (a day old, or from a clock set back). */
    fun stale(fetchedAt: Long): Boolean {
        val age = clock() - fetchedAt
        return fetchedAt <= 0 || age >= MAX_AGE_MS || age < 0
    }

    /**
     * The list: fetched again when [force]d (the Refresh button) or [stale], else the saved one.
     * Blocks on the network: call off the main thread.
     */
    fun refresh(force: Boolean): View {
        val saved = saved()
        if (!force && !stale(saved.fetchedAt)) return saved
        if (!online()) return saved.copy(problem = Problem.OFFLINE)
        return try {
            val body = HfApi.get(client, HfApi.listUrl)
            val models = HfApi.parseList(body)
            if (models.isEmpty()) return saved.copy(problem = Problem.UNREACHABLE)
            val now = clock()
            cache.write(now, body)
            View(models, now)
        } catch (e: IOException) {
            saved.copy(problem = if (online()) Problem.UNREACHABLE else Problem.OFFLINE)
        }
    }

    companion object {
        /** The list is fetched again at most once a day by itself. */
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}
