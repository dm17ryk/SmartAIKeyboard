package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

class PendingLogsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, "pending") }
    private val logs by lazy { PendingLogs(dir) }

    private fun file(name: String, bytes: Long): File {
        dir.mkdirs()
        return File(dir, name).also { RandomAccessFile(it, "rw").use { raf -> raf.setLength(bytes) } }
    }

    @Test
    fun `nothing is dropped while the logs fit`() {
        assertEquals(emptyList<String>(), PendingLogs.toDrop(listOf("a" to 4L, "b" to 6L), budget = 10))
        assertEquals(emptyList<String>(), PendingLogs.toDrop(emptyList(), budget = 10))
    }

    @Test
    fun `the oldest are dropped first, by name, until the rest fit`() {
        val files = listOf("20261211-120000-000.jsonl" to 4L, "20261210-090000-000.jsonl" to 4L, "20261211-130000-000.jsonl.part" to 4L)
        assertEquals(listOf("20261210-090000-000.jsonl"), PendingLogs.toDrop(files, budget = 8))
        assertEquals(listOf("20261210-090000-000.jsonl", "20261211-120000-000.jsonl"), PendingLogs.toDrop(files, budget = 7))
    }

    @Test
    fun `everything goes when even the newest file is over the budget`() {
        assertEquals(listOf("a", "b"), PendingLogs.toDrop(listOf("a" to 4L, "b" to 20L), budget = 10))
        assertEquals(listOf("a"), PendingLogs.toDrop(listOf("a" to 1L), budget = -5))
    }

    @Test
    fun `a new file makes room in the cap by deleting the oldest logs`() {
        val mb = 1024L * 1024
        file("20261209-100000-000.jsonl", 4 * mb)
        file("20261210-100000-000.jsonl", 4 * mb)
        file("20261211-100000-000.jsonl.part", 3 * mb)
        val next = logs.startFile("20261211-120000-000", fileBytes = 256 * 1024)
        assertEquals("20261211-120000-000.jsonl.part", next.name)
        assertEquals(listOf("20261210-100000-000.jsonl", "20261211-100000-000.jsonl.part"), logs.logFiles().map { it.name })
        assertTrue(logs.logFiles().sumOf { it.length() } + 256 * 1024 <= PendingLogs.MAX_BYTES)
    }

    @Test
    fun `finishing turns every file being written into a finished one, oldest first`() {
        file("20261211-120000-000.jsonl.part", 3)
        file("20261210-120000-000.jsonl", 3)
        assertEquals(listOf("20261210-120000-000.jsonl", "20261211-120000-000.jsonl"), logs.finishAll().map { it.name })
        assertFalse(File(dir, "20261211-120000-000.jsonl.part").exists())
    }

    @Test
    fun `turning debug mode off deletes every waiting log, finished or not`() {
        file("20261210-120000-000.jsonl", 3)
        file("20261211-120000-000.jsonl.part", 3)
        assertEquals(2, logs.deleteAll())
        assertEquals(emptyList<File>(), logs.logFiles())
        assertEquals(0, dir.listFiles().orEmpty().size)
    }

    @Test
    fun `deleting with no folder yet does nothing`() {
        assertEquals(0, logs.deleteAll())
        assertEquals(emptyList<File>(), logs.finishAll())
    }
}
