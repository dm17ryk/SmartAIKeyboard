package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.ime.ArtChoices.Look
import com.github.dm17ryk.smartaikeyboard.ime.ArtChoices.PerApp
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtChoicesTest {

    private val saved = HashMap<String, String>()
    private val choices = ArtChoices(object : ArtChoices.Store {
        override fun get(key: String): String? = saved[key]
        override fun put(key: String, value: String) { saved[key] = value }
    })

    @Test
    fun `a new app gets 30 columns and no code block`() {
        assertEquals(PerApp(30, codeBlock = false), choices.forApp("com.whatsapp"))
        assertEquals(PerApp(30, codeBlock = false), choices.forApp(null))
        assertEquals(PictureArt.DEFAULT_WIDTH, 30)
    }

    @Test
    fun `each app keeps its own width and code block`() {
        choices.rememberForApp("com.whatsapp", PerApp(20, codeBlock = false))
        choices.rememberForApp("com.discord", PerApp(60, codeBlock = true))
        assertEquals(PerApp(20, codeBlock = false), choices.forApp("com.whatsapp"))
        assertEquals(PerApp(60, codeBlock = true), choices.forApp("com.discord"))
        assertEquals(PerApp(), choices.forApp("org.telegram"))
    }

    @Test
    fun `nothing is kept for an unknown app`() {
        choices.rememberForApp(null, PerApp(60, codeBlock = true))
        choices.rememberForApp("", PerApp(60, codeBlock = true))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `a width no longer offered falls back to the default`() {
        saved["width:com.whatsapp"] = "25"
        saved["width:com.slack"] = "wide"
        assertEquals(30, choices.forApp("com.whatsapp").width)
        assertEquals(30, choices.forApp("com.slack").width)
    }

    @Test
    fun `the look is kept once for every app`() {
        assertEquals(Look(PictureArt.Mode.BRAILLE, invert = false, contrast = 1f), choices.look())
        choices.rememberLook(Look(PictureArt.Mode.BLOCKS, invert = true, contrast = 2f))
        assertEquals(Look(PictureArt.Mode.BLOCKS, invert = true, contrast = 2f), choices.look())
    }

    @Test
    fun `unknown saved looks fall back to the defaults`() {
        saved["mode"] = "ROSES"
        saved["contrast"] = "9"
        assertEquals(Look(), choices.look())
    }

    @Test
    fun `only the package name and the choices are stored`() {
        choices.rememberForApp("com.whatsapp", PerApp(40, codeBlock = true))
        assertEquals(mapOf("width:com.whatsapp" to "40", "code:com.whatsapp" to "1"), saved)
    }
}
