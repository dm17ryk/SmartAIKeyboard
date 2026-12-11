package com.github.dm17ryk.smartaikeyboard.feedback

import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * A feedback message kept on the phone until the relay takes it. [refused] is set when it never will.
 * [messageId] is the id in [json] (FeedbackPayload.fields): every retry sends that same body, so the
 * relay files the message once even when it stored it but its answer never arrived.
 */
data class QueuedFeedback(
    val id: String,
    val kind: FeedbackKind?,
    val title: String,
    val json: String,
    val refused: String?,
    val messageId: String? = null,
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
        when (val result = sender.send(json)) {
            FeedbackResult.Sent -> Outcome.Sent
            is FeedbackResult.Rejected -> Outcome.Rejected(result)
            is FeedbackResult.RateLimited, is FeedbackResult.Failed -> when {
                waiting().size >= MAX_QUEUED -> Outcome.NotQueued(result, queueFull = true)
                save(kind, title, messageId, json) -> Outcome.Queued(result)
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

    private fun waiting(): List<QueuedFeedback> = all().filter { it.refused == null }

    private fun all(): List<QueuedFeedback> =
        dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
            .sortedBy { it.name }
            .mapNotNull { read(it) }

    private fun fileOf(id: String) = File(dir, "$id$SUFFIX")

    private fun save(kind: FeedbackKind, title: String, messageId: String, json: String): Boolean = try {
        dir.mkdirs()
        // Zero-padded, in ASCII digits whatever the phone's language: the names sort by time.
        val id = "$PREFIX${String.format(Locale.ROOT, "%015d", clock())}-${UUID.randomUUID().toString().take(8)}"
        write(id, serialize(kind.wire, title, null, json, messageId))
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun markRefused(item: QueuedFeedback, reason: String) {
        try {
            write(item.id, serialize(item.kind?.wire.orEmpty(), item.title, reason.ifBlank { "refused" }, item.json, item.messageId))
        } catch (e: IOException) {
            // Unmarked, it is tried again next time and refused again: still not lost.
        }
    }

    /** Writes [text] as message [id], whole or not at all. */
    private fun write(id: String, text: String): Boolean {
        val tmp = File(dir, "$id.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        val file = fileOf(id)
        if (file.exists() && !file.delete()) return false.also { tmp.delete() }
        return tmp.renameTo(file)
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
        private const val PREFIX = "fb-"
        private const val SUFFIX = ".txt"
        private const val SEPARATOR = "---"
        private val LOCK = Any()
        private val NEWLINES = Regex("[\\r\\n]+")

        /** `key: value` lines (kind, message id, title, refused), a `---` line, then the body. */
        internal fun serialize(kind: String, title: String, refused: String?, json: String, messageId: String? = null): String = buildString {
            append("kind: ").append(kind).append('\n')
            if (messageId != null) append("message: ").append(messageId.replace(NEWLINES, "")).append('\n')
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
            return QueuedFeedback(id, FeedbackKind.byWire(head["kind"]), head["title"].orEmpty(), json, head["refused"], head["message"])
        }
    }
}
