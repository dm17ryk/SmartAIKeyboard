package com.github.dm17ryk.smartaikeyboard.llm

import androidx.annotation.VisibleForTesting
import java.io.IOException
import java.util.concurrent.Executors

/**
 * The check of a finished model download (#327): its SHA-256, a few seconds of reading, off the main
 * thread. Whichever page sees the download finished starts it (Models, Downloads, the AI page); one
 * runs at a time for a model, and a page asking while it runs waits for the same result.
 */
object ModelCheck {
    /** The pages waiting for each model's running check. */
    private val waiting = HashMap<LlmModel, MutableList<(Boolean) -> Unit>>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "model-verify").apply { isDaemon = true } }

    /** Set by tests: runs the check where they choose. */
    @VisibleForTesting
    @Volatile var runForTests: ((Runnable) -> Unit)? = null

    /**
     * Checks [model] with [verify] (true: the file may load), unless a check of it runs already. [done]
     * gets the result on the worker thread. True when this call started the check.
     */
    fun start(model: LlmModel, verify: () -> Boolean, done: (Boolean) -> Unit): Boolean {
        synchronized(waiting) {
            waiting[model]?.let {
                it += done
                return false
            }
            waiting[model] = mutableListOf(done)
        }
        (runForTests ?: worker::execute)(Runnable {
            val ok = try {
                verify()
            } catch (e: IOException) {
                false
            } catch (e: RuntimeException) {
                false
            }
            synchronized(waiting) { waiting.remove(model).orEmpty() }.forEach { it(ok) }
        })
        return true
    }

    /** Whether a check of [model] runs now: a page that polls asks before it starts (or joins) one. */
    fun running(model: LlmModel): Boolean = synchronized(waiting) { model in waiting }

    /**
     * What a page that polls [state] does (Models, Downloads, the AI page): a download that is whole but
     * not yet checked ([ModelStore.State.Checking]) is checked, unless its check runs already; the page
     * sees the end in its next poll, and [done] only when this call started the check.
     */
    fun whenChecking(state: ModelStore.State, model: LlmModel, verify: () -> Boolean, done: (Boolean) -> Unit): Boolean =
        state == ModelStore.State.Checking && !running(model) && start(model, verify, done)

    /** [whenChecking] for the phone's own [store]: a damaged file is deleted by the check. */
    fun whenChecking(store: ModelStore, state: ModelStore.State, model: LlmModel, done: (Boolean) -> Unit): Boolean =
        whenChecking(state, model, { store.verify(model) }, done)
}
