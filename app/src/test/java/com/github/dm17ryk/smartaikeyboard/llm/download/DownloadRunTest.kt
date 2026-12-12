package com.github.dm17ryk.smartaikeyboard.llm.download

import com.github.dm17ryk.smartaikeyboard.llm.ModelLimits
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpRequest
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpResponse
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadRun.Outcome
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** One transfer (#327) over a fake server: resume, pause, cancel, the Wi-Fi rule and every failure. */
class DownloadRunTest {
    @get:Rule val folder = TemporaryFolder()

    private val content = ByteArray(SIZE) { (it % 251).toByte() }
    private val url = "https://huggingface.co/a/b/resolve/${"c".repeat(40)}/m-Q4_K_M.gguf"
    private val item = DownloadItem(id = "dl-1", name = "M", fileName = "m-Q4_K_M.gguf", url = url, totalBytes = SIZE.toLong())
    private val part get() = File(folder.root, "dl-1.part")

    private val requests = ArrayList<HttpRequest>()
    private var server: (HttpRequest) -> HttpResponse = { whole() }
    private var time = 0L
    private var decisions: () -> NetworkRule.Decision = { NetworkRule.Decision.GO }
    private var free = 100L shl 30

    private val run = DownloadRun(
        client = { r -> requests += r; server(r) },
        clock = { time += STEP_MS; time },
        network = { decisions() },
        freeBytes = { free },
    )

    private class Flags(private val pauseAt: Int = -1, private val cancelAt: Int = -1) : DownloadRun.Control {
        private var pauseChecks = 0
        private var cancelChecks = 0
        override val paused: Boolean get() = ++pauseChecks == pauseAt
        override val cancelled: Boolean get() = ++cancelChecks == cancelAt
    }

    private val updates = ArrayList<Pair<Long, Long>>()
    private val speeds = ArrayList<Long>()

    private fun go(it: DownloadItem = item, control: DownloadRun.Control = Flags()): Outcome =
        run.run(it, part, control) { done, _, bps, _ -> updates += done to bps; speeds += bps }

    private fun whole(etag: String = "\"v1\"", body: ByteArray = content) =
        HttpResponse(200, mapOf("etag" to etag, "content-length" to body.size.toString()), ByteArrayInputStream(body))

    private fun partial(from: Int, etag: String = "\"v1\"", start: Int = from, total: Int = SIZE) = HttpResponse(
        206,
        mapOf("etag" to etag, "content-range" to "bytes $start-${total - 1}/$total"),
        ByteArrayInputStream(content.copyOfRange(from, SIZE)),
    )

    private fun status(code: Int) = HttpResponse(code, emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private fun havePart(bytes: Int) = part.writeBytes(content.copyOf(bytes))

    @Test
    fun `a new download fetches the whole file and reports its validator`() {
        assertEquals(Outcome.Complete(SIZE.toLong(), "\"v1\""), go())
        assertArrayEquals(content, part.readBytes())
        assertFalse(requests.single().headers.containsKey("Range"))
        assertEquals(SIZE.toLong(), updates.last().first)
    }

    @Test
    fun `progress shows the speed while it downloads`() {
        go()
        assertTrue(speeds.toString(), speeds.any { it > 0 })
        assertEquals(0L, speeds.last()) // the last report ends the transfer
    }

    @Test
    fun `a resume asks for the rest of the same file and appends it`() {
        havePart(HALF)
        server = { partial(HALF) }
        assertEquals(Outcome.Complete(SIZE.toLong(), "\"v1\""), go(item.copy(validator = "\"v1\"")))
        assertArrayEquals(content, part.readBytes())
        assertEquals(mapOf("Range" to "bytes=$HALF-", "If-Range" to "\"v1\""), requests.single().headers)
    }

    @Test
    fun `a resume answered from another point means the file changed, and the part is deleted`() {
        havePart(HALF)
        server = { partial(HALF, start = 0) }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go())
        assertFalse(part.exists())
    }

    @Test
    fun `a resume of another size means the file changed`() {
        havePart(HALF)
        server = { partial(HALF, total = SIZE + 10) }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go())
    }

    @Test
    fun `a resume answered with a new version of the whole file means the file changed`() {
        havePart(HALF)
        server = { whole(etag = "\"v2\"") }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go(item.copy(validator = "\"v1\"")))
        assertFalse(part.exists())
    }

    @Test
    fun `a server that does not resume sends the same file again, and it starts over`() {
        havePart(HALF)
        server = { whole() }
        assertEquals(Outcome.Complete(SIZE.toLong(), "\"v1\""), go(item.copy(validator = "\"v1\"")))
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun `starting over from nothing keeps no validator of the old file`() {
        havePart(HALF)
        server = { HttpResponse(200, mapOf("content-length" to SIZE.toString()), ByteArrayInputStream(content)) } // no ETag now
        assertEquals(Outcome.Complete(SIZE.toLong(), null), go(item.copy(validator = "\"old\"")))
    }

    @Test
    fun `a whole file of another size than expected means the file changed`() {
        server = { whole(body = content.copyOf(SIZE - 1)) }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go())
    }

    @Test
    fun `more bytes than expected means the file changed`() {
        server = { HttpResponse(200, emptyMap(), ByteArrayInputStream(content + ByteArray(5))) }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go())
        assertFalse(part.exists())
    }

    @Test
    fun `a part that is already whole is complete without asking the server`() {
        havePart(SIZE)
        assertEquals(Outcome.Complete(SIZE.toLong(), null), go())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `a part longer than the file starts over`() {
        part.writeBytes(content + ByteArray(3))
        assertEquals(Outcome.Complete(SIZE.toLong(), "\"v1\""), go())
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun `range not satisfiable on a part that is not whole means the file changed`() {
        havePart(HALF)
        server = { status(416) }
        assertEquals(Outcome.Failed(Failure.FILE_CHANGED, kept = false), go())
    }

    @Test
    fun `refused, gone and server errors each have their reason`() {
        havePart(HALF)
        server = { status(401) }
        assertEquals(Outcome.Failed(Failure.NEEDS_TOKEN, kept = true), go())
        server = { status(403) }
        assertEquals(Outcome.Failed(Failure.NEEDS_TOKEN, kept = true), go())
        server = { status(503) }
        assertEquals(Outcome.Failed(Failure.SERVER, kept = true), go())
        assertEquals(HALF.toLong(), part.length())
        server = { status(404) }
        assertEquals(Outcome.Failed(Failure.GONE, kept = false), go())
        assertFalse(part.exists())
    }

    @Test
    fun `no connection, or one lost mid-file, keeps what arrived for a resume`() {
        server = { throw IOException("no route") }
        assertEquals(Outcome.Failed(Failure.NETWORK_LOST, kept = true), go())
        server = { HttpResponse(200, emptyMap(), Breaking(content, after = BLOCK)) }
        assertEquals(Outcome.Failed(Failure.NETWORK_LOST, kept = true), go())
        assertEquals(BLOCK.toLong(), part.length())
    }

    @Test
    fun `a body that ends early is a lost connection, not a whole file`() {
        server = { HttpResponse(200, emptyMap(), ByteArrayInputStream(content.copyOf(HALF))) }
        assertEquals(Outcome.Failed(Failure.NETWORK_LOST, kept = true), go())
        assertEquals(HALF.toLong(), part.length())
    }

    @Test
    fun `an empty answer for a file of unknown size is a server error`() {
        server = { HttpResponse(200, emptyMap(), ByteArrayInputStream(ByteArray(0))) }
        assertEquals(Outcome.Failed(Failure.SERVER, kept = false), go(item.copy(totalBytes = -1)))
    }

    @Test
    fun `a file of unknown size takes its size from the answer`() {
        assertEquals(Outcome.Complete(SIZE.toLong(), "\"v1\""), go(item.copy(totalBytes = -1)))
    }

    @Test
    fun `without room for the file and the spare gigabyte nothing is asked`() {
        free = SIZE + ModelLimits.SPARE_BYTES - 1
        assertEquals(Outcome.Failed(Failure.NO_SPACE, kept = true), go())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `a file of unknown size stops before it eats the spare gigabyte, keeping what fits`() {
        free = ModelLimits.SPARE_BYTES + BLOCK + BLOCK / 2
        server = { HttpResponse(200, emptyMap(), ByteArrayInputStream(content)) } // no length given
        assertEquals(Outcome.Failed(Failure.NO_SPACE, kept = true), go(item.copy(totalBytes = -1)))
        assertEquals(BLOCK.toLong(), part.length())
    }

    @Test
    fun `another download filling the phone stops this one before the spare gigabyte goes`() {
        // Room for this file when it starts; then a second download takes all but half a block of it.
        free = SIZE + ModelLimits.SPARE_BYTES
        val body = object : InputStream() {
            private val bytes = ByteArrayInputStream(content)
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                bytes.read(b, off, len).also { if (it > 0) free = ModelLimits.SPARE_BYTES + BLOCK / 2 }
        }
        server = { HttpResponse(200, mapOf("content-length" to SIZE.toString()), body) }
        assertEquals(Outcome.Failed(Failure.NO_SPACE, kept = true), go())
        assertEquals(0L, part.length())
    }

    @Test
    fun `pause stops between blocks and keeps the part`() {
        assertEquals(Outcome.Paused, go(control = Flags(pauseAt = 2)))
        assertEquals(BLOCK.toLong(), part.length())
    }

    @Test
    fun `cancel stops between blocks`() {
        assertEquals(Outcome.Cancelled, go(control = Flags(cancelAt = 3)))
    }

    @Test
    fun `mobile data the user did not allow waits for Wi-Fi before the request`() {
        decisions = { NetworkRule.Decision.WAIT_FOR_WIFI }
        assertEquals(Outcome.Waiting(NetworkRule.Decision.WAIT_FOR_WIFI), go())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `losing Wi-Fi during the file stops it to wait, with the part kept`() {
        var asked = 0
        decisions = { if (asked++ == 0) NetworkRule.Decision.GO else NetworkRule.Decision.WAIT_FOR_WIFI }
        val outcome = go()
        assertEquals(Outcome.Waiting(NetworkRule.Decision.WAIT_FOR_WIFI), outcome)
        assertTrue(part.length() in 1 until SIZE)
    }

    @Test
    fun `content ranges are read`() {
        assertEquals(DownloadRun.ContentRange(5, 9, 10), DownloadRun.ContentRange.parse("bytes 5-9/10"))
        assertEquals(DownloadRun.ContentRange(5, 9, -1), DownloadRun.ContentRange.parse("bytes 5-9/*"))
        assertNull(DownloadRun.ContentRange.parse("bytes */10"))
        assertNull(DownloadRun.ContentRange.parse(null))
    }

    /** A body that breaks (a lost connection) after [after] bytes. */
    private class Breaking(private val bytes: ByteArray, private val after: Int) : InputStream() {
        private var pos = 0
        override fun read(): Int = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= after) throw IOException("connection reset")
            val n = minOf(len, after - pos, bytes.size - pos)
            System.arraycopy(bytes, pos, b, off, n)
            pos += n
            return n
        }
    }

    private companion object {
        const val BLOCK = 256 * 1024
        /** Four blocks. */
        const val SIZE = 4 * BLOCK
        const val HALF = SIZE / 2
        /** Each look at the clock moves it on this much, so speed and network checks happen. */
        const val STEP_MS = 700L
    }
}
