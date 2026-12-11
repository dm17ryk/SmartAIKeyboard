package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.engine.LearnedWords
import com.github.dm17ryk.smartaikeyboard.engine.RemovedReason
import com.github.dm17ryk.smartaikeyboard.engine.WordSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UserWordsTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun dictFile(lang: String) = File(tmp.root, "userdict/$lang.txt").apply { parentFile!!.mkdirs() }

    private fun personalFile(lang: String) = File(tmp.root, "personal/$lang.txt").apply { parentFile!!.mkdirs() }

    @Test
    fun `an old word list is read without blanks or repeats, with the personal model's counts`() {
        dictFile("ru").writeText("привет\n\n  мир \nпривет\n", Charsets.UTF_8)
        personalFile("ru").writeText("personal-model v1\nb\t0.0\nw\tпривет\t4.0\nw\tдругое\t9.0\n", Charsets.UTF_8)
        val words = UserWords.load(tmp.root, "ru")
        assertTrue(words.migrated)
        assertEquals(setOf("привет", "мир"), words.list().map { it.word }.toSet())
        assertEquals(WordSource.UNKNOWN, words.get("привет")!!.source)
        assertEquals(4, words.get("привет")!!.count)
        assertEquals(1, words.get("мир")!!.count)
        assertEquals(0, UserWords.load(tmp.root, "he").size)
    }

    @Test
    fun `saved words are read back the same, and no temporary file is left`() {
        val words = LearnedWords().apply {
            add("keeb", WordSource.TYPED, now = 10L, count = 3)
            add("teh", WordSource.EDITED, now = 20L)
            remove("teh", RemovedReason.DELETED, now = 30L)
        }
        UserWords.save(tmp.root, "en", words)
        assertFalse(File(tmp.root, "userdict/en.txt.tmp").exists())
        val back = UserWords.load(tmp.root, "en")
        assertFalse(back.migrated)
        assertEquals(words.toText(), back.toText())
    }

    @Test
    fun `an edit is saved only when something changed`() {
        UserWords.save(tmp.root, "en", LearnedWords().apply { add("keeb", WordSource.TYPED, now = 10L) })
        val before = dictFile("en").readText(Charsets.UTF_8)
        assertFalse(UserWords.edit(tmp.root, "en") { it.bump("nope", 20L) })
        assertEquals(before, dictFile("en").readText(Charsets.UTF_8))
        assertTrue(UserWords.edit(tmp.root, "en") { it.remove("keeb", RemovedReason.DELETED, 30L) })
        val after = UserWords.load(tmp.root, "en")
        assertFalse("keeb" in after)
        assertTrue(after.isRemoved("keeb"))
    }

    @Test
    fun `an old file is written in the new format on the first edit`() {
        dictFile("en").writeText("teh\nkeeb\nteh\nfoo\n", Charsets.UTF_8)
        UserWords.edit(tmp.root, "en") { it.remove("teh", RemovedReason.DELETED, 5L) }
        val text = dictFile("en").readText(Charsets.UTF_8)
        assertTrue(text.startsWith(LearnedWords.HEADER + "\n"))
        val back = UserWords.load(tmp.root, "en")
        assertEquals(setOf("keeb", "foo"), back.list().map { it.word }.toSet())
        assertTrue(back.isRemoved("teh"))
    }

    @Test
    fun `known languages come first, then other saved languages`() {
        dictFile("de").writeText("Hallo\n")
        dictFile("en").writeText("x\n")
        assertEquals(listOf("en", "ru", "he", "de"), UserWords.languages(tmp.root))
    }

    @Test
    fun `forget all empties the learned folders`() {
        dictFile("en").writeText("x\n")
        File(tmp.root, "personal/model").apply { mkdirs() }.resolve("touch.bin").writeText("1")
        File(tmp.root, "debug").apply { mkdirs() }.resolve("keep.txt").writeText("1")
        UserWords.forgetAll(tmp.root)
        assertTrue(File(tmp.root, "userdict").listFiles()!!.isEmpty())
        assertTrue(File(tmp.root, "personal").listFiles()!!.isEmpty())
        assertTrue(File(tmp.root, "debug/keep.txt").exists())
    }

    @Test
    fun `a write queued before forgetting does not bring the words back`() {
        var stamp = 1L
        dictFile("en").writeText("teh\n")
        val queuedAt = stamp // the keyboard queues an append...
        synchronized(UserWords.LOCK) { stamp = 2L; UserWords.forgetAll(tmp.root) } // ...then the user forgets
        val written = UserWords.writeIfUnchanged(queuedAt, { stamp }) { dictFile("en").appendText("teh\n") }
        assertFalse(written)
        assertFalse(File(tmp.root, "userdict/en.txt").exists())
    }

    @Test
    fun `a write with no change in between goes through`() {
        val written = UserWords.writeIfUnchanged(5L, { 5L }) { dictFile("en").appendText("keeb\n") }
        assertTrue(written)
        assertEquals("keeb\n", dictFile("en").readText(Charsets.UTF_8))
    }

    @Test
    fun `unknown autocorrect strength falls back to normal`() {
        assertEquals(AutocorrectStrength.NORMAL, AutocorrectStrength.byName(null))
        assertEquals(AutocorrectStrength.NORMAL, AutocorrectStrength.byName("WILD"))
        assertEquals(AutocorrectStrength.GENTLE, AutocorrectStrength.byName("GENTLE"))
    }
}
