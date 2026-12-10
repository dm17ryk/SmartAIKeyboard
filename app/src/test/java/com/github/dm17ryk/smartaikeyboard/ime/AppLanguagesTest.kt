package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguagesTest {

    private val keyboard = listOf("en", "ru", "he")
    private val saved = HashMap<String, String>()
    private val memory = AppLanguages(object : AppLanguages.Store {
        override fun get(key: String): String? = saved[key]
        override fun put(key: String, value: String) { saved[key] = value }
    })

    private fun start(mode: StartLanguage, app: String?, fixed: String? = null, languages: List<String> = keyboard) =
        memory.startLanguage(mode, fixed, app, languages)

    @Test
    fun `each app opens in the language last used in it`() {
        memory.remember("com.whatsapp", "he")
        memory.remember("com.slack", "en")
        memory.remember("org.telegram", "ru")
        assertEquals("he", start(StartLanguage.PER_APP, "com.whatsapp"))
        assertEquals("en", start(StartLanguage.PER_APP, "com.slack"))
        assertEquals("ru", start(StartLanguage.PER_APP, "org.telegram"))
    }

    @Test
    fun `a new app opens in the language used last anywhere`() {
        memory.remember("com.whatsapp", "he")
        memory.remember("com.slack", "en")
        assertEquals("en", start(StartLanguage.PER_APP, "com.new.app"))
        assertEquals("en", start(StartLanguage.PER_APP, null))
    }

    @Test
    fun `last used ignores the app`() {
        memory.remember("com.whatsapp", "he")
        memory.remember("com.slack", "ru")
        assertEquals("ru", start(StartLanguage.LAST, "com.whatsapp"))
    }

    @Test
    fun `always one opens in the chosen language`() {
        memory.remember("com.whatsapp", "he")
        assertEquals("ru", start(StartLanguage.FIXED, "com.whatsapp", fixed = "ru"))
        // Not chosen yet: the last used one.
        assertEquals("he", start(StartLanguage.FIXED, "com.whatsapp", fixed = null))
    }

    @Test
    fun `a language no longer on the keyboard falls back to the last used one`() {
        memory.remember("com.whatsapp", "he")
        memory.remember("com.slack", "en")
        assertEquals("en", start(StartLanguage.PER_APP, "com.whatsapp", languages = listOf("en", "ru")))
        assertEquals("en", start(StartLanguage.FIXED, "com.slack", fixed = "fr"))
    }

    @Test
    fun `with nothing usable remembered the keyboard keeps its language`() {
        assertNull(start(StartLanguage.PER_APP, "com.whatsapp"))
        assertNull(start(StartLanguage.LAST, "com.whatsapp"))
        memory.remember("com.whatsapp", "fr")
        assertNull(start(StartLanguage.PER_APP, "com.whatsapp")) // "fr" is not on the keyboard
    }

    @Test
    fun `only the package name and the language are stored`() {
        memory.remember("com.whatsapp", "he")
        memory.remember(null, "ru")
        assertEquals(mapOf("last" to "ru", "app:com.whatsapp" to "he"), saved)
    }

    @Test
    fun `unknown setting values fall back to each app's own language`() {
        assertEquals(StartLanguage.PER_APP, StartLanguage.byName(null))
        assertEquals(StartLanguage.PER_APP, StartLanguage.byName("SOMETHING"))
        assertEquals(StartLanguage.FIXED, StartLanguage.byName("FIXED"))
    }
}
