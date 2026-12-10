package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * The clipboard history (#22) on the phone: one list for the whole app (the keyboard and the settings
 * screen run in the same process), saved in the app's private files and left out of backups.
 * Read and changed on the main thread; saves go to a background thread.
 */
object ClipStore {
    /** The folder under the app's files; excluded from backup and device transfer. */
    const val DIR = "clipboard"
    private const val FILE = "history"
    private const val TAG = "ClipStore"

    private var loaded = false
    private var items = emptyList<ClipItem>()
    /** When the newest copy the keyboard recorded was made, so a copy removed from the history is not added back. */
    private var lastRecordedAt = 0L
    private val saver = Executors.newSingleThreadExecutor { r -> Thread(r, "clipboard-save").apply { isDaemon = true } }

    fun items(context: Context): List<ClipItem> {
        load(context)
        return items
    }

    /**
     * Adds a copy made at [at], unless it was recorded already (the keyboard sees the same copy each
     * time it opens). Returns whether the history changed.
     */
    fun record(context: Context, text: String, at: Long): Boolean {
        load(context)
        if (at <= lastRecordedAt) return false
        lastRecordedAt = at
        items = ClipHistory.add(items, text, at)
        save(context)
        return true
    }

    /** Pins, deletes or clears: [change] gets the history and returns the new one. */
    fun update(context: Context, change: (List<ClipItem>) -> List<ClipItem>) {
        load(context)
        val next = change(items)
        if (next == items) return
        items = next
        save(context)
    }

    /** Drops expired copies so they do not stay on the phone after their time. */
    fun prune(context: Context, now: Long, keepMs: Long) = update(context) { ClipHistory.prune(it, now, keepMs) }

    /** Everything, pinned items too (the history was turned off). */
    fun forget(context: Context) {
        load(context)
        items = emptyList()
        save(context)
    }

    private fun file(context: Context) = AtomicFile(File(File(context.filesDir, DIR), FILE))

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = try {
            String(file(context).readFully(), Charsets.UTF_8)
        } catch (e: IOException) {
            return // nothing saved yet
        }
        val header = saved.substringBefore('\n')
        if (header.startsWith("@")) lastRecordedAt = header.drop(1).toLongOrNull() ?: 0L
        items = ClipHistory.decode(saved)
    }

    private fun save(context: Context) {
        val text = "@$lastRecordedAt\n" + ClipHistory.encode(items)
        val target = file(context)
        saver.execute {
            target.baseFile.parentFile?.mkdirs()
            val out = try {
                target.startWrite()
            } catch (e: IOException) {
                Log.w(TAG, "clipboard history not saved", e)
                return@execute
            }
            try {
                out.write(text.toByteArray(Charsets.UTF_8))
                target.finishWrite(out)
            } catch (e: IOException) {
                target.failWrite(out)
                Log.w(TAG, "clipboard history not saved", e)
            }
        }
    }
}
