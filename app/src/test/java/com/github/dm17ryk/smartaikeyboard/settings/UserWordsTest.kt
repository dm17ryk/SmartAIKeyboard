package com.github.dm17ryk.smartaikeyboard.settings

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

    @Test
    fun `saved words are read without blanks or repeats`() {
        dictFile("ru").writeText("привет\n\n  мир \nпривет\n", Charsets.UTF_8)
        assertEquals(listOf("привет", "мир"), UserWords.read(tmp.root, "ru"))
        assertEquals(emptyList<String>(), UserWords.read(tmp.root, "he"))
    }

    @Test
    fun `removing a word rewrites the file without every copy of it`() {
        dictFile("en").writeText("teh\nkeeb\nteh\nfoo\n", Charsets.UTF_8)
        UserWords.remove(tmp.root, "en", "teh")
        assertEquals("keeb\nfoo\n", dictFile("en").readText(Charsets.UTF_8))
        assertFalse(File(tmp.root, "userdict/en.txt.tmp").exists())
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
