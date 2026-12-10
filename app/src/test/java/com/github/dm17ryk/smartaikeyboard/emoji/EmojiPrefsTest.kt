package com.github.dm17ryk.smartaikeyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiPrefsTest {

    @Test
    fun `a used emoji moves to the front without duplicates`() {
        val list = listOf("😀", "👋", "🔥")
        assertEquals(listOf("🔥", "😀", "👋"), EmojiPrefs.pushRecent(list, "🔥", 10))
        assertEquals(listOf("🎉", "😀", "👋", "🔥"), EmojiPrefs.pushRecent(list, "🎉", 10))
    }

    @Test
    fun `recents are capped`() {
        val list = (1..5).map { "e$it" }
        assertEquals(listOf("new", "e1", "e2"), EmojiPrefs.pushRecent(list, "new", 3))
    }

    @Test
    fun `recents survive a save and load, including flags and keycaps`() {
        val list = listOf("🇮🇱", "#️⃣", "👨‍👩‍👧")
        assertEquals(list, EmojiPrefs.decodeRecent(list.joinToString(" ")))
        assertEquals(emptyList<String>(), EmojiPrefs.decodeRecent(null))
    }

    @Test
    fun `chosen skin tones survive a save and load`() {
        val tones = mapOf("👋" to "👋🏽", "👍" to "👍🏿")
        assertEquals(tones, EmojiPrefs.decodeTones(EmojiPrefs.encodeTones(tones)))
        assertEquals(emptyMap<String, String>(), EmojiPrefs.decodeTones("garbage"))
    }
}
