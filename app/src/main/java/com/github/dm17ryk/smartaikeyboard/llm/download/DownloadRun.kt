package com.github.dm17ryk.smartaikeyboard.llm.download

import com.github.dm17ryk.smartaikeyboard.llm.ModelLimits
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpClient
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpRequest
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpResponse
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * One transfer of a model file into its part file (#327), resumed with an HTTP Range from what the
 * part file holds. It stops when paused, cancelled, the network rule says wait, the connection drops,
 * or the file is whole; it never decides what to do next ([DownloadQueue] does).
 *
 * A resume names the file it continues (If-Range with the first answer's ETag or Last-Modified): a
 * server whose file changed sends the whole new file, which is caught, and the part is deleted.
 */
class DownloadRun(
    private val client: HttpClient,
    private val clock: () -> Long,
    private val network: () -> NetworkRule.Decision,
    private val freeBytes: () -> Long,
) {
    /** Read by the transfer between blocks. */
    interface Control {
        val paused: Boolean
        val cancelled: Boolean
    }

    sealed interface Outcome {
        /** The part file is whole: [totalBytes] long. */
        data class Complete(val totalBytes: Long, val validator: String?) : Outcome
        data object Paused : Outcome
        data object Cancelled : Outcome
        /** The network rule says wait; the part is kept. */
        data class Waiting(val decision: NetworkRule.Decision) : Outcome
        /** Stopped for [failure]; the part was deleted unless [kept]. */
        data class Failed(val failure: Failure, val kept: Boolean) : Outcome
    }

    /** What the transfer learned: bytes done, the total, the speed and the server's validator. */
    fun interface Progress {
        fun update(done: Long, total: Long, bytesPerSecond: Long, validator: String?)
    }

    fun run(item: DownloadItem, part: File, control: Control, progress: Progress): Outcome {
        network().takeIf { it != NetworkRule.Decision.GO }?.let { return Outcome.Waiting(it) }
        var done = if (part.exists()) part.length() else 0L
        if (item.totalBytes in 1 until done) done = restart(part)
        if (item.totalBytes > 0 && done == item.totalBytes) return Outcome.Complete(done, item.validator)
        noRoom(item.totalBytes, done)?.let { return it }

        val headers = buildMap {
            if (done > 0) {
                put("Range", "bytes=$done-")
                item.validator?.let { put("If-Range", it) }
            }
        }
        val response = try {
            client.open(HttpRequest(item.url, headers))
        } catch (e: IOException) {
            return Outcome.Failed(Failure.NETWORK_LOST, kept = true)
        }
        return response.use { answer(item, part, done, it, control, progress) }
    }

    /** What the server's answer [r] means, and the copy when it sends the file. */
    private fun answer(item: DownloadItem, part: File, doneBefore: Long, r: HttpResponse, control: Control, progress: Progress): Outcome {
        val validator = r.header("etag") ?: r.header("last-modified")
        var done = doneBefore
        val total: Long
        when (r.code) {
            HTTP_PARTIAL -> {
                val range = ContentRange.parse(r.header("content-range"))
                if (range == null || range.start != done || (item.totalBytes > 0 && range.total > 0 && range.total != item.totalBytes)) {
                    return changed(part)
                }
                total = if (item.totalBytes > 0) item.totalBytes else range.total
            }
            HTTP_OK -> {
                // A resume got the whole file: the file changed, or the server does not resume.
                if (done > 0 && item.validator != null && validator != null && validator != item.validator) return changed(part)
                done = restart(part)
                val length = r.contentLength
                if (item.totalBytes > 0 && length >= 0 && length != item.totalBytes) return changed(part)
                total = if (item.totalBytes > 0) item.totalBytes else length
            }
            HTTP_RANGE_NOT_SATISFIABLE ->
                return if (item.totalBytes > 0 && done == item.totalBytes) Outcome.Complete(done, item.validator) else changed(part)
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> return Outcome.Failed(Failure.NEEDS_TOKEN, kept = true)
            HTTP_NOT_FOUND, HTTP_GONE -> {
                part.delete()
                return Outcome.Failed(Failure.GONE, kept = false)
            }
            else -> return Outcome.Failed(Failure.SERVER, kept = true)
        }
        noRoom(total, done)?.let { return it }
        // From the start, only this answer's validator names the bytes; the old one named the old file.
        val kept = if (done == 0L) validator else validator ?: item.validator
        return copy(r, part, done, total, kept, control, progress)
    }

    private fun copy(
        r: HttpResponse, part: File, start: Long, total: Long, validator: String?, control: Control, progress: Progress,
    ): Outcome {
        var done = start
        // As part 1's import does: the reserve is kept against the bytes actually written, as the size
        // the server gave may be missing or wrong; and against the free space now ([fits]), which
        // other downloads share.
        val room = freeBytes() - ModelLimits.SPARE_BYTES
        val speed = Speed(clock(), done)
        var lastCheck = clock()
        progress.update(done, total, 0, validator)
        val out = try {
            FileOutputStream(part, start > 0)
        } catch (e: IOException) {
            return Outcome.Failed(Failure.NO_SPACE, kept = true)
        }
        out.use { output ->
            val buf = ByteArray(BLOCK)
            while (true) {
                if (control.cancelled) return Outcome.Cancelled
                if (control.paused) return Outcome.Paused
                val now = clock()
                if (now - lastCheck >= NETWORK_CHECK_MS) {
                    lastCheck = now
                    network().takeIf { it != NetworkRule.Decision.GO }?.let { return Outcome.Waiting(it) }
                }
                val n = try {
                    r.body.read(buf)
                } catch (e: IOException) {
                    return Outcome.Failed(Failure.NETWORK_LOST, kept = true)
                }
                if (n < 0) break
                if (done - start + n > room || !fits(n)) return Outcome.Failed(Failure.NO_SPACE, kept = true)
                try {
                    output.write(buf, 0, n)
                } catch (e: IOException) {
                    return Outcome.Failed(Failure.NO_SPACE, kept = true)
                }
                done += n
                // More than the file's size: stop, and delete the part once it is closed.
                if (total in 1 until done) break
                speed.sample(clock(), done)?.let { progress.update(done, total, it, validator) }
            }
        }
        if (total in 1 until done) return changed(part)
        progress.update(done, total, 0, validator)
        return when {
            total > 0 && done < total -> Outcome.Failed(Failure.NETWORK_LOST, kept = true)
            done <= 0 -> Outcome.Failed(Failure.SERVER, kept = false).also { part.delete() }
            else -> Outcome.Complete(done, validator)
        }
    }

    /**
     * Whether [n] more bytes leave the spare room free now. Asked before every block, as other downloads
     * (two run at once) and other apps fill the same storage while this one writes.
     */
    private fun fits(n: Int): Boolean = freeBytes() - n >= ModelLimits.SPARE_BYTES

    /** A failure when [total] (less what is [done]) would not leave the room that must stay free. */
    private fun noRoom(total: Long, done: Long): Outcome? {
        if (total <= 0) return null
        return if (freeBytes() < total - done + ModelLimits.SPARE_BYTES) Outcome.Failed(Failure.NO_SPACE, kept = true) else null
    }

    private fun changed(part: File): Outcome {
        part.delete()
        return Outcome.Failed(Failure.FILE_CHANGED, kept = false)
    }

    /** Empties [part] for a download from the start. */
    private fun restart(part: File): Long {
        part.delete()
        return 0
    }

    /** The speed over the last second or so: a new figure each [SPEED_WINDOW_MS], else null. */
    private class Speed(private var since: Long, private var doneThen: Long) {
        fun sample(now: Long, done: Long): Long? {
            val elapsed = now - since
            if (elapsed < SPEED_WINDOW_MS) return null
            val perSecond = (done - doneThen) * MS_PER_SECOND / elapsed
            since = now
            doneThen = done
            return perSecond
        }
    }

    /** "bytes 100-199/1000". */
    internal data class ContentRange(val start: Long, val end: Long, val total: Long) {
        companion object {
            private val FORM = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)")

            fun parse(header: String?): ContentRange? {
                val m = header?.trim()?.let(FORM::matchEntire) ?: return null
                return ContentRange(m.groupValues[1].toLong(), m.groupValues[2].toLong(), m.groupValues[3].toLongOrNull() ?: -1)
            }
        }
    }

    companion object {
        private const val BLOCK = 256 * 1024
        /** How often a running download asks the network rule again (Wi-Fi may have gone). */
        const val NETWORK_CHECK_MS = 2_000L
        const val SPEED_WINDOW_MS = 1_000L
        private const val MS_PER_SECOND = 1_000L
        private const val HTTP_OK = 200
        private const val HTTP_PARTIAL = 206
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_GONE = 410
        private const val HTTP_RANGE_NOT_SATISFIABLE = 416
    }
}
