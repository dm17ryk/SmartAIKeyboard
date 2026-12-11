package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element
import java.io.File
import java.util.Calendar
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

class LogShareTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(dir: String, name: String, text: String) =
        File(tmp.root, dir).apply { mkdirs() }.let { File(it, name) }.apply { writeText(text) }

    @Test
    fun `the zip holds the logs, then the crash reports, each in its own folder`() {
        val logs = listOf(file("pending", "20261210-120000-000.jsonl", "a"), file("pending", "20261211-120000-000.jsonl", "b"))
        val crashes = listOf(file("crashes", "crash-1000-abcd1234.txt", "c"), file("crashes", "crash-900-ffff0000.txt.sent", "d"))
        assertEquals(
            listOf(
                "logs/20261210-120000-000.jsonl",
                "logs/20261211-120000-000.jsonl",
                "crashes/crash-1000-abcd1234.txt",
                "crashes/crash-900-ffff0000.txt.sent",
            ),
            LogShare.entries(logs, crashes).map { it.first },
        )
    }

    @Test
    fun `a name listed twice goes in once`() {
        val log = file("pending", "a.jsonl", "a")
        assertEquals(listOf("logs/a.jsonl"), LogShare.entries(listOf(log, log), emptyList()).map { it.first })
        assertEquals(emptyList<String>(), LogShare.entries(emptyList(), emptyList()).map { it.first })
    }

    @Test
    fun `the written zip has every entry with its content`() {
        val entries = LogShare.entries(listOf(file("pending", "a.jsonl", "{\"e\":\"key\"}\n")), listOf(file("crashes", "crash-1-x.txt", "trace")))
        val zip = File(tmp.root, "out.zip")
        assertEquals(listOf("logs/a.jsonl", "crashes/crash-1-x.txt"), LogShare.writeZip(entries, zip))
        ZipFile(zip).use { z ->
            assertEquals(listOf("logs/a.jsonl", "crashes/crash-1-x.txt"), z.entries().toList().map { it.name })
            assertEquals("{\"e\":\"key\"}\n", z.getInputStream(z.getEntry("logs/a.jsonl")).reader().readText())
            assertEquals("trace", z.getInputStream(z.getEntry("crashes/crash-1-x.txt")).reader().readText())
        }
    }

    @Test
    fun `a file deleted since the listing is left out`() {
        val gone = file("pending", "gone.jsonl", "x").apply { delete() }
        val kept = file("pending", "kept.jsonl", "y")
        val zip = File(tmp.root, "out.zip")
        assertEquals(listOf("logs/kept.jsonl"), LogShare.writeZip(LogShare.entries(listOf(gone, kept), emptyList()), zip))
    }

    @Test
    fun `the zip is named after when it was made`() {
        val time = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 11, 15, 30) }.time
        assertEquals("typegrain-logs-20261211-1530.zip", LogShare.zipName(time))
        // Two zips made in the same minute get different paths, so an earlier grant never opens a later zip.
        val root = File("shared_logs")
        val first = LogShare.zipFile(root, time)
        val second = LogShare.zipFile(root, time)
        assertEquals(first.name, second.name)
        assertNotEquals(first.parentFile, second.parentFile)
        assertEquals(root, first.parentFile?.parentFile)
    }

    @Test
    fun `the file provider serves only the shared zip folder in the cache`() {
        val file = listOf("src/main/res/xml/shared_logs_paths.xml", "app/src/main/res/xml/shared_logs_paths.xml")
            .map(::File).first { it.exists() }
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val root = factory.newDocumentBuilder().parse(file).documentElement
        val paths = (0 until root.childNodes.length).map { root.childNodes.item(it) }.filterIsInstance<Element>()
        assertEquals(listOf("cache-path:${LogShare.DIR}/"), paths.map { "${it.tagName}:${it.getAttribute("path")}" })
    }
}
