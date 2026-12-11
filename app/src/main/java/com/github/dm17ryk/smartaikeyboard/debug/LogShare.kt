package com.github.dm17ryk.smartaikeyboard.debug

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Share logs (#231): one zip of the debug logs waiting on the phone and the kept crash reports, for
 * the share sheet, so a tester can send them by any app with no token. Sharing deletes nothing:
 * the logs go when they are uploaded or when Debug mode is turned off. The pure parts
 * ([entries], [writeZip], [zipName]) are tested on the JVM.
 */
object LogShare {
    /** Folder under cacheDir for the zip; the only folder the FileProvider serves (res/xml/shared_logs_paths.xml). */
    const val DIR = "shared_logs"

    /** The FileProvider's authority is the package name with this after it (AndroidManifest.xml). */
    const val AUTHORITY_SUFFIX = ".logs"

    /**
     * The zip's entries, in order: each log as `logs/<name>`, then each crash report as
     * `crashes/<name>`. A name already taken is left out, so no entry is written twice.
     */
    fun entries(logs: List<File>, crashes: List<File>): List<Pair<String, File>> =
        (logs.map { "logs/${it.name}" to it } + crashes.map { "crashes/${it.name}" to it }).distinctBy { it.first }

    /** "typegrain-logs-20261211-1530.zip" for a zip made at [time]. */
    fun zipName(time: Date): String = "typegrain-logs-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(time)}.zip"

    /**
     * Where a zip made at [time] goes: a folder of its own, named [id], under [root]. Each share gets its
     * own path, so a read grant given to one app for an earlier zip never opens a later one.
     */
    fun zipFile(root: File, time: Date, id: String = UUID.randomUUID().toString()): File =
        File(File(root, id), zipName(time))

    /** Bumped by every [clear]: a zip made while one ran is deleted, not shared. */
    private val generation = AtomicInteger()

    /**
     * Writes [entries] into the zip [to] and returns the names written. A file deleted since it was
     * listed (an upload finished, or Debug mode was turned off) is left out.
     */
    fun writeZip(entries: List<Pair<String, File>>, to: File): List<String> {
        val written = mutableListOf<String>()
        ZipOutputStream(to.outputStream().buffered()).use { zip ->
            for ((name, file) in entries) {
                val input = try {
                    file.inputStream()
                } catch (e: FileNotFoundException) {
                    continue
                }
                input.use {
                    zip.putNextEntry(ZipEntry(name))
                    it.copyTo(zip)
                    zip.closeEntry()
                }
                written += name
            }
        }
        return written
    }

    /**
     * Makes the zip in the cache, in a new folder of its own (see [zipFile]): the waiting logs (the one
     * being written is finished first, so everything logged so far is in) and the kept crash reports.
     * Older zips are deleted. Null when there is nothing to share, or when [clear] ran meanwhile (Debug
     * mode was turned off): that zip is deleted. Blocks on the log's writer; off the main thread only.
     */
    @Throws(IOException::class)
    fun build(context: Context): File? {
        val started = generation.get()
        DebugLog.ensureInit(context)
        val entries = entries(DebugLog.closeAndList(), CrashCatcher.store(context).pending().map { it.file })
        if (entries.isEmpty()) return null
        val root = File(context.cacheDir, DIR)
        root.deleteRecursively()
        val zip = zipFile(root, Date())
        val folder = zip.parentFile ?: return null
        folder.mkdirs()
        val written = try {
            writeZip(entries, zip)
        } catch (e: IOException) {
            folder.deleteRecursively()
            throw e
        }
        // Checked after writing: a clear that ran meanwhile may have missed this zip.
        if (written.isEmpty() || generation.get() != started) {
            folder.deleteRecursively()
            return null
        }
        return zip
    }

    /** Deletes the shared zips kept in the cache; a zip being made now is deleted when it is done. */
    fun clear(context: Context) {
        generation.incrementAndGet()
        File(context.cacheDir, DIR).deleteRecursively()
    }
}
