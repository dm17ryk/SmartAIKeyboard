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

    /**
     * What the crash relay (#248) made of the crash with [id], or null when it was never sent
     * there. Kept apart from the ".txt.sent" mark, which is the debug repository's: a crash can go
     * to either, both or neither.
     */
    fun relayMark(id: String): RelayMark? = try {
        RelayMark.parse(File(dir, id + RELAY).readText(Charsets.UTF_8))
    } catch (e: IOException) {
        null
    }

    /**
     * Notes that the relay took (or refused for good) the crash with [id], so it is never sent
     * twice. False when the crash is gone or the note could not be written.
     */
    fun markRelayed(id: String, mark: RelayMark): Boolean = try {
        if (!has(id)) {
            false
        } else {
            val tmp = File(dir, "$id$RELAY.tmp")
            tmp.writeText(mark.serialize(), Charsets.UTF_8)
            val file = File(dir, id + RELAY)
            file.delete()
            tmp.renameTo(file)
        }
    } catch (e: IOException) {
        false
    }

    /** Whether the crash with [id] is still kept, under either of its names (not dismissed or pruned). */
    fun has(id: String): Boolean = File(dir, id + NEW).exists() || File(dir, id + NEW + SENT_MARK).exists()

    /** Deletes the crash with [id], sent or not, and its relay mark; true when a crash file was there. */
    fun delete(id: String): Boolean {
        val unsentGone = File(dir, id + NEW).delete()
        val sentGone = File(dir, id + NEW + SENT_MARK).delete()
        File(dir, id + RELAY).delete()
        return unsentGone || sentGone
    }

    /** Deletes the crash [file] belongs to, under either of its names. */
    fun delete(file: File): Boolean = delete(idOf(file))

    /** A crash's name without the ".txt" or ".txt.sent" ending. */
    fun idOf(file: File): String = file.name.removeSuffix(SENT_MARK).removeSuffix(NEW)

    /**
     * Deletes every kept crash from no later than [upTo] (by default, all of them); a later one stays.
     * With [keepUnsent], those not yet sent to the debug repository stay for it; with [relaySince],
     * those automatic reporting has yet to send stay for it ([awaitsRelay]). Each goes under both
     * its names, so a crash the debug sync renames to ".txt.sent" meanwhile does not stay behind.
     */
    fun deleteAll(keepUnsent: Boolean = false, upTo: Long = Long.MAX_VALUE, relaySince: Long? = null) =
        files().filter { timeOf(it) <= upTo && (!keepUnsent || !it.name.endsWith(NEW)) && !awaitsRelay(it, relaySince) }
            .forEach { delete(it) }

    /**
     * Whether automatic reporting (#248), on since [relaySince] (null: off), still has to send the
     * crash in [file]: one from then on, of a kind the relay takes, that the relay has not marked.
     */
    fun awaitsRelay(file: File, relaySince: Long?): Boolean {
        if (relaySince == null || timeOf(file) < relaySince || relayMark(idOf(file)) != null) return false
        val kind = read(file)?.info?.kind ?: return false
        return RelayPayload.relayKind(kind) != null
    }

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
        // A relay mark whose crash is gone (dismissed while it was being sent) goes too.
        val ids = files().map { idOf(it) }.toSet()
        dir.listFiles().orEmpty().filter { it.name.endsWith(RELAY) && it.name.removeSuffix(RELAY) !in ids }.forEach { it.delete() }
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
        /** The crash relay's mark, beside the crash: `<id>.relay`. */
        private const val RELAY = ".relay"
        private const val STALE_TMP_MS = 60_000L
    }
}

/** What the crash relay made of one crash (#248): [SENT], or [REJECTED] for good. */
data class RelayMark(val outcome: Outcome, val signature: String = "", val issue: Int? = null, val reason: String = "") {
    enum class Outcome { SENT, REJECTED }

    /** `key: value` lines, as the crash files are written. */
    fun serialize(): String = buildString {
        append("outcome: ").append(outcome.name).append('\n')
        if (signature.isNotEmpty()) append("signature: ").append(signature).append('\n')
        if (issue != null) append("issue: ").append(issue).append('\n')
        if (reason.isNotEmpty()) append("reason: ").append(reason.replace(NEWLINES, " ")).append('\n')
    }

    companion object {
        private val NEWLINES = Regex("[\\r\\n]+")

        /** The mark for what the relay answered; null when the crash is to be tried again later. */
        fun of(result: SendResult): RelayMark? = when (result) {
            is SendResult.Sent -> RelayMark(Outcome.SENT, result.signature, result.issue)
            is SendResult.Rejected -> RelayMark(Outcome.REJECTED, reason = result.reason)
            is SendResult.RateLimited, is SendResult.Failed -> null
        }

        /** Reads what [serialize] wrote; null when it is not a mark. */
        fun parse(text: String): RelayMark? {
            val fields = text.lines().mapNotNull { line ->
                val colon = line.indexOf(": ")
                if (colon <= 0) null else line.substring(0, colon) to line.substring(colon + 2)
            }.toMap()
            val outcome = Outcome.entries.firstOrNull { it.name == fields["outcome"] } ?: return null
            return RelayMark(outcome, fields["signature"].orEmpty(), fields["issue"]?.toIntOrNull(), fields["reason"].orEmpty())
        }
    }
}
