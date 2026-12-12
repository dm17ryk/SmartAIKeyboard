package com.github.dm17ryk.smartaikeyboard.llm

import java.util.concurrent.ConcurrentHashMap

/**
 * The GENERATE requests LlmService has received and not yet ended, and which of them the client cancelled
 * (#186). A request is known by its client (the reply Messenger's binder) and its id, so two clients, or a
 * client of an app process that restarted, never reach each other's requests even when their ids match.
 *
 * A Stop is recorded only for a request still open (queued or running), and the record goes when the
 * request ends: a Stop that crosses the DONE in flight comes after the end, so it is dropped and leaves
 * nothing behind that could end or stop a later request with the same id.
 *
 * [open] and [cancel] run on the service's main thread, [close] in generate()'s finally on the worker.
 * They take this object's lock, so a Stop and the end of its request never interleave: the Stop comes
 * first (recorded, then removed with the request) or the end does (the Stop is dropped). [isCancelled]
 * reads without the lock: the engine's per-piece callback asks it many times a second.
 *
 * It is internal, so nothing outside this module uses it.
 */
internal class OpenRequests {
    private data class Key(val client: Any, val id: Int)

    private val open = HashSet<Key>()
    /** Written only under the lock, read without it. */
    private val cancelled = ConcurrentHashMap.newKeySet<Key>()

    /** [client]'s request [id] is queued: from now a Stop for it is recorded. Call it before posting the work. */
    @Synchronized
    fun open(client: Any, id: Int) {
        open.add(Key(client, id))
    }

    /** Records a Stop for [client]'s request [id]; true when it is still open, false (nothing kept) otherwise. */
    @Synchronized
    fun cancel(client: Any, id: Int): Boolean {
        val key = Key(client, id)
        if (key !in open) return false
        cancelled.add(key)
        return true
    }

    /** True when [client] stopped its open request [id]. */
    fun isCancelled(client: Any, id: Int) = Key(client, id) in cancelled

    /** [client]'s request [id] ended: it and its Stop, if any, are forgotten. */
    @Synchronized
    fun close(client: Any, id: Int) {
        val key = Key(client, id)
        open.remove(key)
        cancelled.remove(key)
    }
}
