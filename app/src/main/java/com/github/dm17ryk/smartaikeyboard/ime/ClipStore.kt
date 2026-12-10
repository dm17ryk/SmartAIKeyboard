package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.Executors

/**
 * The clipboard history (#22) on the phone: one list for the whole app (the keyboard and the settings
 * screen run in the same process), saved in the app's private files and left out of backups.
 * Read and changed on the main thread; saves go to a background thread. The rules live in [ClipBook].
 */
object ClipStore {
    /** The folder under the app's files; excluded from backup and device transfer. */
    const val DIR = "clipboard"
    private const val FILE = "history"
    private const val TAG = "ClipStore"

    private var book: ClipBook? = null
    private val saver = Executors.newSingleThreadExecutor { r -> Thread(r, "clipboard-save").apply { isDaemon = true } }

    private fun book(context: Context): ClipBook = book ?: ClipBook(
        FileStorage(AtomicFile(File(File(context.applicationContext.filesDir, DIR), FILE))),
        // Never the clipboard text: only that the file could not be read.
        onReadError = { e -> Log.w(TAG, "clipboard history not read; trying again next time", e) },
    ).also { book = it }

    /**
     * Reads the history file on the background thread, then hands it over on the main thread and runs
     * [then] there, so the keyboard's first look at the history does not wait for the disk. A use
     * before that still reads it at once ([ClipBook.items]); the late result is then ignored.
     */
    fun preload(context: Context, then: () -> Unit) {
        val book = book(context)
        val storage = book.storage
        saver.execute {
            val read = try {
                Result.success(storage.read())
            } catch (e: IOException) {
                Result.failure(e)
            }
            main.post {
                book.preloaded(read)
                then()
            }
        }
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun items(context: Context): List<ClipItem> = book(context).items()

    /** See [ClipBook.record]. */
    fun record(context: Context, text: String, at: Long, key: String?, copied: Boolean): Boolean =
        book(context).record(text, at, key, copied)

    /** See [ClipBook.skip]. */
    fun skip(context: Context, key: String) = book(context).skip(key)

    /** Pins, deletes or clears: [change] gets the history and returns the new one. */
    fun update(context: Context, change: (List<ClipItem>) -> List<ClipItem>) = book(context).update(change)

    /** Drops expired copies so they do not stay on the phone after their time. */
    fun prune(context: Context, now: Long, keepMs: Long) = update(context) { ClipHistory.prune(it, now, keepMs) }

    /** See [ClipBook.forget]. */
    fun forget(context: Context) = book(context).forget()

    /** The history file; writes and the delete run in order on one background thread. */
    private class FileStorage(private val file: AtomicFile) : ClipStorage {
        override fun read(): String? = try {
            String(file.readFully(), Charsets.UTF_8)
        } catch (e: FileNotFoundException) {
            null // nothing saved yet
        }

        override fun write(text: String) = saver.execute {
            file.baseFile.parentFile?.mkdirs()
            val out = try {
                file.startWrite()
            } catch (e: IOException) {
                Log.w(TAG, "clipboard history not saved", e)
                return@execute
            }
            try {
                out.write(text.toByteArray(Charsets.UTF_8))
                file.finishWrite(out)
            } catch (e: IOException) {
                file.failWrite(out)
                Log.w(TAG, "clipboard history not saved", e)
            }
        }

        override fun delete() = saver.execute { file.delete() }
    }
}

/** Where [ClipBook] keeps the history. */
interface ClipStorage {
    /** The saved text, or null when nothing is saved; throws [IOException] when it cannot be read. */
    fun read(): String?
    fun write(text: String)
    fun delete()
}

/**
 * The clipboard history and the last copy seen, read from [storage] on first use and written back on
 * each change. Plain Kotlin, so it can be tested without Android.
 */
class ClipBook(val storage: ClipStorage, private val onReadError: (IOException) -> Unit = {}) {
    private var loaded = false
    private var items = emptyList<ClipItem>()
    /**
     * The last copy the keyboard saw on Android 8 and later, recorded or skipped ([ClipHistory.eventKey]:
     * its time and length, never its text), so the same copy is not taken again each time the keyboard
     * opens: a card the user deleted stays deleted, and a copy skipped as private is not recorded later
     * in an ordinary field. Older phones save no key at all ([ClipHistory.action]).
     */
    private var lastSeen: String? = null

    fun items(): List<ClipItem> {
        load()
        return items
    }

    /**
     * Adds [text], copied at [at], unless the copy [key] was seen already: the keyboard sees the same
     * copy each time it opens. [copied] is true when the clipboard just reported a new copy; that is
     * always recorded, even of the same text. A null [key] (phones without clip times) saves nothing
     * about the copy but the card itself. Returns whether the history changed.
     */
    fun record(text: String, at: Long, key: String?, copied: Boolean): Boolean {
        load()
        if (!copied && key != null && key == lastSeen) return false
        lastSeen = key // null drops a key an earlier build saved; those phones never read it

        val next = ClipHistory.add(items, text, at)
        if (next == items) {
            save()
            return false
        }
        items = next
        save()
        return true
    }

    /** Marks the copy [key] as seen without keeping it (a private or too long copy); see [record]. */
    fun skip(key: String) {
        load()
        if (key == lastSeen) return
        lastSeen = key
        save()
    }

    /** Pins, deletes or clears: [change] gets the history and returns the new one. */
    fun update(change: (List<ClipItem>) -> List<ClipItem>) {
        load()
        val next = change(items)
        if (next == items) return
        items = next
        save()
    }

    /** Erases everything, pinned items and the last copy seen too, and deletes the file (the history was turned off). */
    fun forget() {
        items = emptyList()
        lastSeen = null
        loaded = true // nothing is left to read
        storage.delete()
    }

    /**
     * Takes a read made ahead of time on another thread ([ClipStore.preload]). Ignored once the history
     * is loaded: it was then read again here, or changed since. A failed read is reported and the
     * next use tries again.
     */
    fun preloaded(read: Result<String?>) {
        if (loaded) return
        read.fold(onSuccess = { apply(it) }, onFailure = { e -> if (e is IOException) onReadError(e) else throw e })
    }

    /** Reads the saved history once; after a read error it tries again on the next use. */
    private fun load() {
        if (loaded) return
        val saved = try {
            storage.read()
        } catch (e: IOException) {
            onReadError(e)
            return
        }
        apply(saved)
    }

    private fun apply(saved: String?) {
        loaded = true
        if (saved == null) return
        val header = saved.substringBefore('\n')
        if (header.startsWith("@")) lastSeen = header.drop(1).ifEmpty { null }
        items = ClipHistory.decode(saved)
    }

    /**
     * Writes the history back, but only once it was read: writing after a failed read would replace
     * the saved history with only the copies made since. Until then changes stay in memory.
     */
    private fun save() {
        if (!loaded) return
        storage.write("@${lastSeen.orEmpty()}\n" + ClipHistory.encode(items))
    }
}
