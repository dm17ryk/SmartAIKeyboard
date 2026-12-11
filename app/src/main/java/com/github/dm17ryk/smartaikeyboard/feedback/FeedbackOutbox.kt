package com.github.dm17ryk.smartaikeyboard.feedback

import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * A feedback message kept on the phone until the relay takes it. [refused] is set when it never will.
 * [messageId] is the id in [json] (FeedbackPayload.fields): every retry sends that same body, so the
 * relay files the message once even when it stored it but its answer never arrived. [firstTry] is
 * when the user tapped Send (ms): the message expires [FeedbackOutbox.EXPIRY_DAYS] after it.
 */
data class QueuedFeedback(
    val id: String,
    val kind: FeedbackKind?,
    val title: String,
    val json: String,
    val refused: String?,
    val messageId: String? = null,
    val firstTry: Long = 0L,
)

/**
 * Feedback that could not be sent yet (#278): no network, the relay down, or a limit reached. Each
 * message is one small file in [dir] (files/feedback_outbox, kept out of backups) holding the exact
 * body the preview showed, so a later try sends exactly that. At most [MAX_QUEUED] wait; a message
 * that does not fit is not queued, and the form keeps it and says so: nothing is lost silently.
 *
 * Waiting messages go at the next start of the app or the keyboard and when the form opens
 * ([flush]); the form lists them, and the user can delete one. A message the relay refuses for good
 * stays, marked, until the user deletes it. Pure java.io, tested on the JVM with a fake sender.
 *
 * A message not sent within [EXPIRY_DAYS] of the user's Send is deleted, never sent again: every
 * retry then reaches the relay well inside the 90 days it remembers message ids, so none is filed
 * twice, and nothing waits on the phone for ever. How many went that way is kept (a count, no text)
 * until the form has said so ([expiredCount], [ackExpired]).
 */
class FeedbackOutbox(
    private val dir: File,
    private val sender: FeedbackSender,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** What became of one message sent from the form. */
    sealed interface Outcome {
        /** The relay took it. */
        data object Sent : Outcome

        /** Not sent now ([result]: [FeedbackResult.Failed] or [FeedbackResult.RateLimited]); it waits here and goes later. */
        data class Queued(val result: FeedbackResult) : Outcome

        /** The relay will never take it as it is; it was not queued. */
        data class Rejected(val result: FeedbackResult.Rejected) : Outcome

        /** Not sent now ([result]) and not queued either: the queue is full or the phone could not write it. */
        data class NotQueued(val result: FeedbackResult, val queueFull: Boolean) : Outcome
    }

    /**
     * Sends [json] (a message of [kind] titled [title], with [messageId] in it) now; keeps it here,
     * id and all, when a later try may work.
     */
    fun submit(kind: FeedbackKind, title: String, messageId: String, json: String): Outcome = synchronized(LOCK) {
        val firstTry = clock()
        when (val result = sender.send(json)) {
            FeedbackResult.Sent -> Outcome.Sent
            is FeedbackResult.Rejected -> Outcome.Rejected(result)
            is FeedbackResult.RateLimited, is FeedbackResult.Failed -> when {
                waiting().size >= MAX_QUEUED -> Outcome.NotQueued(result, queueFull = true)
                save(kind, title, messageId, json, firstTry) -> Outcome.Queued(result)
                else -> Outcome.NotQueued(result, queueFull = false)
            }
        }
    }

    /**
     * Sends the waiting messages, oldest first. Stops at the first limit or failure: the rest wait for
     * the next try. A message refused for good is marked and stays for the user to see. Returns how
     * many the relay took.
     */
    fun flush(): Int = synchronized(LOCK) {
        var sent = 0
        for (item in waiting()) {
            when (val result = sender.send(item.json)) {
                FeedbackResult.Sent -> {
                    delete(item.id)
                    sent++
                }
                is FeedbackResult.Rejected -> markRefused(item, result.reason)
                is FeedbackResult.RateLimited, is FeedbackResult.Failed -> return sent
            }
        }
        sent
    }

    /** Every kept message, oldest first: those still waiting and those refused for good. */
    fun pending(): List<QueuedFeedback> = synchronized(LOCK) { all() }

    /** Whether any message is still waiting to be sent. */
    fun hasWaiting(): Boolean = synchronized(LOCK) { waiting().isNotEmpty() }

    /** Deletes the kept message [id]; true when it was there. */
    fun delete(id: String): Boolean = synchronized(LOCK) { fileOf(id).delete() }

    /**
     * How many messages expired ([EXPIRY_DAYS]) that the form has not said yet. The count stays until
     * the form has shown it and calls [ackExpired]: a page torn down before it showed the count (the
     * phone turned) leaves it for the next one. Nothing else about the messages is kept.
     */
    fun expiredCount(): Int = synchronized(LOCK) {
        all() // deletes and counts those that expired just now
        readExpired()
    }

    /** The form has shown [n] expired messages: they are no longer counted. */
    fun ackExpired(n: Int) = synchronized(LOCK) {
        writeExpired(readExpired() - n)
    }

    private fun waiting(): List<QueuedFeedback> = all().filter { it.refused == null }

    /**
     * The kept messages, oldest first; those past [EXPIRY_DAYS] are deleted here and counted instead.
     * Temporary files of a write that never finished (the app stopped mid-write) go too: under [LOCK]
     * no write is under way, and they may hold a message's text. A message set aside by
     * [replaceAside] and not replaced comes back.
     */
    private fun all(): List<QueuedFeedback> {
        val now = clock()
        val files = dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith(PREFIX) }
        files.filter { it.name.endsWith(TMP_SUFFIX) }.forEach { it.delete() }
        files.filter { it.name.endsWith(SUFFIX + OLD_SUFFIX) }.forEach { old ->
            val file = File(dir, old.name.removeSuffix(OLD_SUFFIX))
            if (file.exists()) old.delete() else old.renameTo(file)
        }
        val (expired, kept) = dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
            .sortedBy { it.name }
            .mapNotNull { read(it) }
            .partition { now - it.firstTry >= EXPIRY_MS }
        val gone = expired.count { fileOf(it.id).delete() }
        if (gone > 0) writeExpired(readExpired() + gone)
        return kept
    }

    private fun readExpired(): Int = try {
        File(dir, EXPIRED_FILE).takeIf { it.isFile }?.readText(Charsets.UTF_8)?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    } catch (e: IOException) {
        0
    }

    /** Keeps [count] expired messages not said yet; none, no file. */
    private fun writeExpired(count: Int) {
        val file = File(dir, EXPIRED_FILE)
        try {
            if (count > 0) file.writeText(count.toString(), Charsets.UTF_8) else file.delete()
        } catch (e: IOException) {
            // The messages are gone either way; only the notice is lost.
        }
    }

    private fun fileOf(id: String) = File(dir, "$id$SUFFIX")

    private fun save(kind: FeedbackKind, title: String, messageId: String, json: String, firstTry: Long): Boolean = try {
        dir.mkdirs()
        // Zero-padded, in ASCII digits whatever the phone's language: the names sort by time.
        val id = "$PREFIX${String.format(Locale.ROOT, "%015d", clock())}-${UUID.randomUUID().toString().take(8)}"
        write(id, serialize(kind.wire, title, null, json, messageId, firstTry))
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun markRefused(item: QueuedFeedback, reason: String) {
        try {
            write(item.id, serialize(item.kind?.wire.orEmpty(), item.title, reason.ifBlank { "refused" }, item.json, item.messageId, item.firstTry))
        } catch (e: IOException) {
            // Unmarked, it is tried again next time and refused again: still not lost.
        }
    }

    /**
     * Writes [text] as message [id], whole or not at all. A failed write leaves no temporary file and
     * the message as it was: the old file is never deleted before the new one has taken its place.
     */
    private fun write(id: String, text: String): Boolean {
        val tmp = File(dir, "$id$TMP_SUFFIX")
        val file = fileOf(id)
        var done = false
        try {
            tmp.writeText(text, Charsets.UTF_8)
            // On Android a rename replaces the old file in one step; where it cannot, see [replaceAside].
            done = tmp.renameTo(file) || replaceAside(tmp, file)
        } finally {
            if (!done) tmp.delete()
        }
        return done
    }

    /**
     * Replaces [file] by [tmp] where a rename does not replace: the old file steps aside first and
     * comes back when [tmp] cannot take its place. Interrupted half way, [all] puts it back.
     */
    private fun replaceAside(tmp: File, file: File): Boolean {
        if (!file.exists()) return false
        val old = File(dir, file.name + OLD_SUFFIX)
        if (!file.renameTo(old)) return false
        if (tmp.renameTo(file)) {
            old.delete()
            return true
        }
        old.renameTo(file)
        return false
    }

    /** A file that cannot be read stays (it may be another write in progress) and is skipped. */
    private fun read(file: File): QueuedFeedback? {
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            return null
        }
        return parse(file.name.removeSuffix(SUFFIX), text)
    }

    companion object {
        /** Folder under filesDir; excluded from backup (backup_rules.xml, data_extraction_rules.xml). */
        const val DIR = "feedback_outbox"
        /** A small queue: more than this many waiting means something is wrong; the form then says so. */
        const val MAX_QUEUED = 10
        /** A message not sent within this many days of the user's Send is deleted, never sent. */
        const val EXPIRY_DAYS = 30
        const val DAY_MS = 24L * 3600 * 1000
        const val EXPIRY_MS = EXPIRY_DAYS * DAY_MS
        private const val PREFIX = "fb-"
        private const val SUFFIX = ".txt"
        private const val TMP_SUFFIX = ".tmp"
        /** A kept message stepped aside while its new version takes its place ([replaceAside]). */
        private const val OLD_SUFFIX = ".old"
        /** The count of expired messages not reported yet: a number, nothing else. */
        private const val EXPIRED_FILE = "expired.count"
        private const val SEPARATOR = "---"
        private val LOCK = Any()
        private val NEWLINES = Regex("[\\r\\n]+")
        private val NAME_TIME = Regex("^$PREFIX(\\d{15})-")

        /** Whole days [item] has left before it expires at [now]; at least 1 while it is kept. */
        fun daysLeft(item: QueuedFeedback, now: Long): Int =
            ((item.firstTry + EXPIRY_MS - now + DAY_MS - 1) / DAY_MS).toInt().coerceIn(1, EXPIRY_DAYS)

        /** `key: value` lines (kind, message id, first try, title, refused), a `---` line, then the body. */
        internal fun serialize(
            kind: String, title: String, refused: String?, json: String, messageId: String? = null, firstTry: Long? = null,
        ): String = buildString {
            append("kind: ").append(kind).append('\n')
            if (messageId != null) append("message: ").append(messageId.replace(NEWLINES, "")).append('\n')
            if (firstTry != null) append("first: ").append(firstTry).append('\n')
            append("title: ").append(title.replace(NEWLINES, " ")).append('\n')
            if (refused != null) append("refused: ").append(refused.replace(NEWLINES, " ")).append('\n')
            append(SEPARATOR).append('\n')
            append(json)
        }

        /** Reads what [serialize] wrote; null when it is not a kept message. */
        internal fun parse(id: String, text: String): QueuedFeedback? {
            val split = text.indexOf("\n$SEPARATOR\n")
            if (split < 0) return null
            val head = text.substring(0, split).lines().mapNotNull { line ->
                val colon = line.indexOf(": ")
                if (colon <= 0) null else line.substring(0, colon) to line.substring(colon + 2)
            }.toMap()
            val json = text.substring(split + SEPARATOR.length + 2)
            if (!json.startsWith("{")) return null
            // Without a first try written down, the time in the file's name (when it was kept) stands in.
            val firstTry = head["first"]?.toLongOrNull() ?: NAME_TIME.find(id)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            return QueuedFeedback(id, FeedbackKind.byWire(head["kind"]), head["title"].orEmpty(), json, head["refused"], head["message"], firstTry)
        }
    }
}
