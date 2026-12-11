package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, CrashStore.DIR) }
    private val store by lazy { CrashStore(dir) }

    private fun crash(time: Long) = CrashInfo(CrashKind.JAVA, time, "1.0 (build 1)", "Pixel, Android 16 (API 36)", "app", "E$time", "x.E\n    at a.b(C.kt:1)")

    @Test
    fun `a saved crash is offered, newest first`() {
        store.save(crash(1_000))
        store.save(crash(3_000))
        store.save(crash(2_000))
        assertEquals(listOf(3_000L, 2_000L, 1_000L), store.pending().map { it.info.time })
        assertEquals(crash(3_000), store.pending().first().info)
    }

    @Test
    fun `only the last few crashes are kept`() {
        (1..CrashStore.MAX_KEPT + 4).forEach { store.save(crash(it * 1_000L)) }
        val kept = store.pending().map { it.info.time }
        assertEquals(CrashStore.MAX_KEPT, kept.size)
        assertEquals((CrashStore.MAX_KEPT + 4) * 1_000L, kept.first())
    }

    @Test
    fun `crashes not yet sent come oldest first by time, not by file name`() {
        // "crash-10000-..." sorts before "crash-9000-..." as text; the times decide.
        store.save(crash(10_000))
        store.save(crash(9_000))
        store.save(crash(200))
        assertEquals(listOf(200L, 9_000L, 10_000L), store.unsent().map { CrashReport.parse(it.readText())!!.time })
    }

    @Test
    fun `pruning deletes an old crash the debug sync marked as sent after the listing`() {
        (1..CrashStore.MAX_KEPT).forEach { store.save(crash(it * 1_000L)) }
        // A newer crash is written; its save lists the folder to prune...
        File(dir, "crash-9000-abcd1234.txt").writeText(CrashReport.serialize(crash(9_000)), Charsets.UTF_8)
        val listed = dir.listFiles().orEmpty().toList()
        // ...and the debug sync renames the oldest one before the delete.
        assertTrue(store.markSent(store.unsent().first()))
        store.dropOldest(listed)
        assertEquals(listOf(9_000L, 3_000L, 2_000L), store.pending().map { it.info.time })
        assertEquals(CrashStore.MAX_KEPT, dir.listFiles().orEmpty().size)
    }

    @Test
    fun `a dismissed crash is deleted`() {
        store.save(crash(1_000))
        val saved = store.pending().single()
        assertTrue(store.delete(saved.file))
        assertTrue(store.pending().isEmpty())
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `a crash sent with the debug log stays offered but is not sent again`() {
        val file = assertNotNullFile(store.save(crash(1_000)))
        assertEquals(listOf(file), store.unsent())
        assertTrue(store.markSent(file))
        assertTrue(store.unsent().isEmpty())
        assertEquals(1, store.pending().size)
    }

    @Test
    fun `dismissing a crash the debug sync sent meanwhile still deletes it`() {
        store.save(crash(1_000))
        val shown = store.pending().single() // what the card drew
        assertTrue(store.markSent(store.unsent().single())) // the sync renames the file afterwards
        assertTrue(store.delete(shown.id))
        assertTrue(store.pending().isEmpty())
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `a crash keeps its id when it is marked as sent`() {
        val file = assertNotNullFile(store.save(crash(1_000)))
        val id = store.pending().single().id
        assertEquals(id, store.idOf(file))
        store.markSent(file)
        assertEquals(id, store.pending().single().id)
        assertTrue(store.delete(file)) // the old name still finds the crash
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun `marking a crash as sent twice changes nothing`() {
        val file = assertNotNullFile(store.save(crash(1_000)))
        assertTrue(store.markSent(file))
        assertTrue(store.markSent(file)) // the old name again
        val sentFile = dir.listFiles().orEmpty().single()
        assertTrue(store.markSent(sentFile)) // the new name
        assertEquals(sentFile.name, dir.listFiles().orEmpty().single().name)
        assertTrue(store.unsent().isEmpty())
        assertEquals(1, store.pending().size)
    }

    @Test
    fun `turning offers off keeps only what a tester's log still has to take`() {
        val sent = assertNotNullFile(store.save(crash(1_000)))
        store.markSent(sent)
        store.save(crash(2_000))
        store.deleteAll(keepUnsent = true)
        assertEquals(listOf(2_000L), store.pending().map { it.info.time })
        store.deleteAll()
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun `turning offers off keeps the crashes automatic reporting has yet to send`() {
        // Automatic reporting on since 2_000: the crash at 1_000 is not for it, the one at 3_000 is.
        store.save(crash(1_000))
        val waiting = assertNotNullFile(store.save(crash(3_000)))
        val freeze = assertNotNullFile(store.save(crash(4_000).copy(kind = CrashKind.ANR)))
        assertTrue(store.awaitsRelay(waiting, relaySince = 2_000))
        assertFalse(store.awaitsRelay(freeze, relaySince = 2_000)) // the relay never takes a freeze
        store.deleteAll(relaySince = 2_000)
        assertEquals(listOf(3_000L), store.pending().map { it.info.time })
        // Once the relay took it, nothing keeps it any more.
        store.markRelayed(store.idOf(waiting), RelayMark(RelayMark.Outcome.SENT, "sig", 7))
        assertFalse(store.awaitsRelay(waiting, relaySince = 2_000))
        store.deleteAll(relaySince = 2_000)
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun `with automatic reporting off nothing is kept for it`() {
        val file = assertNotNullFile(store.save(crash(3_000)))
        assertFalse(store.awaitsRelay(file, relaySince = null))
        store.deleteAll(relaySince = null)
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun `turning offers off keeps a crash saved after the switch moved`() {
        store.save(crash(1_000))
        store.save(crash(3_000)) // saved after offers were turned on again, before the off job ran
        store.deleteAll(upTo = 2_000)
        assertEquals(listOf(3_000L), store.pending().map { it.info.time })
    }

    @Test
    fun `a crash the debug sync marks as sent after the folder was listed is still read`() {
        val listed = assertNotNullFile(store.save(crash(1_000))) // the name the listing saw
        assertTrue(store.markSent(listed)) // renamed before the file is opened
        val read = store.read(listed)
        assertEquals(crash(1_000), read?.info)
        assertEquals(store.idOf(listed), read?.id)
        assertEquals(1, dir.listFiles().orEmpty().size) // nothing deleted
    }

    @Test
    fun `a crash dismissed after the folder was listed is skipped`() {
        val listed = assertNotNullFile(store.save(crash(1_000)))
        assertTrue(store.delete(store.idOf(listed)))
        assertNull(store.read(listed))
    }

    @Test
    fun `a damaged file is dropped`() {
        dir.mkdirs()
        File(dir, "crash-5-bad.txt").writeText("not a report")
        store.save(crash(1_000))
        assertEquals(listOf(1_000L), store.pending().map { it.info.time })
        assertEquals(1, dir.listFiles().orEmpty().size)
    }

    @Test
    fun `nothing kept gives an empty list`() {
        assertTrue(store.pending().isEmpty())
        assertTrue(store.unsent().isEmpty())
    }

    private fun assertNotNullFile(file: File?): File {
        assertNotNull(file)
        return file!!
    }
}
