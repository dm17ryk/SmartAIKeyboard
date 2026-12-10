package com.github.dm17ryk.smartaikeyboard.feedback

import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * A crash kept on the phone. [id] stays the same when the debug sync marks the file as sent,
 * so the card deletes the crash whichever name its file has by then.
 */
class SavedCrash(val id: String, val file: File, val info: CrashInfo)

/**
 * The last few crashes, one small text file each in app-private storage ([dir] is
 * files/crashes, kept out of backups). A file is deleted once its crash is dismissed.
 * Uses only java.io, so it is tested on the JVM.
 */
class CrashStore(private val dir: File) {

    /** Writes [info]; keeps only the [MAX_KEPT] newest crashes. Returns the file, or null if it could not be written. */
    fun save(info: CrashInfo): File? = try {
        dir.mkdirs()
        val name = "crash-${info.time}-${UUID.randomUUID().toString().take(8)}"
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(CrashReport.serialize(info), Charsets.UTF_8)
        val file = File(dir, "$name$NEW")
        if (!tmp.renameTo(file)) throw IOException("cannot rename $tmp")
        prune()
        file
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    /** Every kept crash, newest first. Files that cannot be read are deleted. */
    fun pending(): List<SavedCrash> =
        files().mapNotNull { read(it) }.distinctBy { it.id }.sortedByDescending { it.info.time }

    /**
     * The crash in [file], a name taken from a listing of the folder. If the debug sync marked it as
     * sent since then, it is read under its new name. A file that is there but cannot be read is
     * deleted. Null for such a file, and for a crash dismissed in the meantime.
     */
    internal fun read(file: File): SavedCrash? {
        val sent = File(dir, idOf(file) + NEW + SENT_MARK)
        val (found, text) = textOf(file)?.let { file to it }
            ?: if (sent != file && !file.exists()) sent to textOf(sent) else file to null
        val info = text?.let { CrashReport.parse(it) }
        if (info == null) found.delete() // damaged; does nothing when the crash is gone
        return info?.let { SavedCrash(idOf(found), found, it) }
    }

    private fun textOf(file: File): String? = try {
        file.readText(Charsets.UTF_8)
    } catch (e: IOException) {
        null
    }

    /** Crashes not yet sent to the debug repository, oldest first. */
    fun unsent(): List<File> = files().filter { it.name.endsWith(NEW) }.sortedWith(compareBy({ timeOf(it) }, { it.name }))

    /** Marks [file] as sent to the debug repository; it stays until it is dismissed. */
    fun markSent(file: File): Boolean {
        val sent = File(dir, idOf(file) + NEW + SENT_MARK)
        if (file == sent || (sent.exists() && !file.exists())) return true // already marked
        return file.renameTo(sent)
    }

    /** Deletes the crash with [id], sent or not; true when a file was there. */
    fun delete(id: String): Boolean {
        val unsentGone = File(dir, id + NEW).delete()
        val sentGone = File(dir, id + NEW + SENT_MARK).delete()
        return unsentGone || sentGone
    }

    /** Deletes the crash [file] belongs to, under either of its names. */
    fun delete(file: File): Boolean = delete(idOf(file))

    /** A crash's name without the ".txt" or ".txt.sent" ending. */
    fun idOf(file: File): String = file.name.removeSuffix(SENT_MARK).removeSuffix(NEW)

    /**
     * Deletes every kept crash from no later than [upTo] (by default, all of them); a later one stays.
     * With [keepUnsent], those not yet sent to the debug repository stay for it. Each goes under both
     * its names, so a crash the debug sync renames to ".txt.sent" meanwhile does not stay behind.
     */
    fun deleteAll(keepUnsent: Boolean = false, upTo: Long = Long.MAX_VALUE) =
        files().filter { timeOf(it) <= upTo && (!keepUnsent || !it.name.endsWith(NEW)) }.forEach { delete(it) }

    private fun files(): List<File> =
        dir.listFiles().orEmpty().filter { it.isFile && (it.name.endsWith(NEW) || it.name.endsWith(NEW + SENT_MARK)) }

    /**
     * Keeps the newest [MAX_KEPT] crash files (names start with the time). A temporary file left by a
     * write that died is removed once it is old enough not to be another process's write in progress.
     */
    private fun prune() {
        val stale = System.currentTimeMillis() - STALE_TMP_MS
        dir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") && it.lastModified() < stale }.forEach { it.delete() }
        dropOldest(files())
    }

    /**
     * Deletes all but the newest [MAX_KEPT] crashes in [listed], a listing of the folder. Each goes
     * under both its names, so a crash the debug sync renamed to ".txt.sent" since the listing goes too.
     */
    internal fun dropOldest(listed: List<File>) =
        listed.distinctBy { idOf(it) }.sortedByDescending { timeOf(it) }.drop(MAX_KEPT).forEach { delete(it) }

    private fun timeOf(file: File): Long = file.name.removePrefix("crash-").substringBefore('-').toLongOrNull() ?: 0L

    companion object {
        /** Folder under filesDir; excluded from backup (backup_rules.xml, data_extraction_rules.xml). */
        const val DIR = "crashes"
        /** Only the last few crashes are kept. */
        const val MAX_KEPT = 3
        private const val NEW = ".txt"
        private const val SENT_MARK = ".sent"
        private const val STALE_TMP_MS = 60_000L
    }
}
