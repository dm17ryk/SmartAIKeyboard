package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.translate.PackList.Note
import com.github.dm17ryk.smartaikeyboard.translate.PackList.Row
import com.github.dm17ryk.smartaikeyboard.translate.PackList.State
import org.junit.Assert.assertEquals
import org.junit.Test

class PackListTest {
    private val english = mapOf(
        "en" to "English", "ru" to "Russian", "he" to "Hebrew", "de" to "German", "es" to "Spanish",
        "ca" to "Catalan", "fr" to "French",
    )
    private val native = mapOf(
        "en" to "English", "ru" to "Русский", "he" to "עברית", "de" to "Deutsch", "es" to "Español",
        "ca" to "Català", "fr" to "Français",
    )
    private val all = english.keys

    private fun rows(downloaded: Set<String> = emptySet(), downloading: Set<String> = emptySet()) =
        PackList.rows(all, downloaded, downloading) { english.getValue(it) }

    @Test
    fun `every language but built-in English, in alphabetical order`() {
        assertEquals(listOf("ca", "fr", "de", "he", "ru", "es"), rows().map { it.code })
        assertEquals(setOf(State.NOT_DOWNLOADED), rows().map { it.state }.toSet())
    }

    @Test
    fun `the downloaded packs come first, then the rest, each in alphabetical order`() {
        val list = rows(downloaded = setOf("ru", "de"))
        assertEquals(listOf("de", "ru", "ca", "fr", "he", "es"), list.map { it.code })
        assertEquals(listOf(State.DOWNLOADED, State.DOWNLOADED), list.take(2).map { it.state })
    }

    @Test
    fun `a pack being downloaded keeps its place among the rest`() {
        val list = rows(downloaded = setOf("ru"), downloading = setOf("he"))
        assertEquals(listOf("ru", "ca", "fr", "de", "he", "es"), list.map { it.code })
        assertEquals(Row("he", State.DOWNLOADING), list[4])
    }

    @Test
    fun `a pack on the phone is downloaded even while another download of it runs`() {
        assertEquals(Row("ru", State.DOWNLOADED), rows(downloaded = setOf("ru"), downloading = setOf("ru")).first())
    }

    @Test
    fun `the search keeps the matching rows in the list's order`() {
        val list = rows(downloaded = setOf("ru"))
        val names = { code: String -> listOf(native.getValue(code), english.getValue(code)) }
        assertEquals(list, PackList.visible(list, "", names))
        assertEquals(listOf("ru"), PackList.visible(list, "рус", names).map { it.code })
        assertEquals(listOf("he"), PackList.visible(list, "hebrew", names).map { it.code })
        assertEquals(listOf("es"), PackList.visible(list, "espanol", names).map { it.code })
        assertEquals(listOf("ca"), PackList.visible(list, "CATALA", names).map { it.code })
        assertEquals(listOf("de"), PackList.visible(list, "de", names).map { it.code })
        assertEquals(emptyList<Row>(), PackList.visible(list, "xyzzy", names))
    }

    @Test
    fun `the search does not move the downloaded packs from the top`() {
        val list = rows(downloaded = setOf("de"))
        val names = { code: String -> listOf(native.getValue(code), english.getValue(code)) }
        // "r" starts Russian but is only inside German; German is on the phone, so it stays first.
        assertEquals(listOf("de", "fr", "he", "ru"), PackList.visible(list, "r", names).map { it.code })
    }

    @Test
    fun `the note says when Wi-Fi only makes a download wait`() {
        assertEquals(Note.ON_PHONE, PackList.note(State.DOWNLOADED, wifiOnly = true, onWifi = false))
        assertEquals(Note.SIZE, PackList.note(State.NOT_DOWNLOADED, wifiOnly = true, onWifi = true))
        assertEquals(Note.SIZE, PackList.note(State.NOT_DOWNLOADED, wifiOnly = false, onWifi = false))
        assertEquals(Note.SIZE_WAITS_FOR_WIFI, PackList.note(State.NOT_DOWNLOADED, wifiOnly = true, onWifi = false))
        assertEquals(Note.DOWNLOADING, PackList.note(State.DOWNLOADING, wifiOnly = true, onWifi = true))
        assertEquals(Note.DOWNLOADING, PackList.note(State.DOWNLOADING, wifiOnly = false, onWifi = false))
        assertEquals(Note.WAITING_FOR_WIFI, PackList.note(State.DOWNLOADING, wifiOnly = true, onWifi = false))
    }
}
