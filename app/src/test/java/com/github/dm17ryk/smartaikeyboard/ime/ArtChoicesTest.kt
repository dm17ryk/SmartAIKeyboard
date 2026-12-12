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
        assertEquals(PerApp(), choices.forApp("org.telegram")) // not a prefix match of "org.telegram."
    }

    @Test
    fun `telegram and its clients start narrower and in a code block, and a chosen width still wins (#232, #300)`() {
        for (app in listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram", "tw.nekomimi.nekogram")) {
            assertEquals(app, PerApp(24, codeBlock = true), choices.forApp(app))
        }
        assertEquals(PerApp(30, codeBlock = false), choices.forApp("org.telegramx.fake")) // not a prefix match of "org.telegram."
        choices.rememberForApp("org.telegram.messenger", PerApp(30, codeBlock = true))
        assertEquals(PerApp(30, codeBlock = true), choices.forApp("org.telegram.messenger"))
        saved["width:org.telegram.messenger.web"] = "300" // wider than the slider goes: back to the app's own default
        assertEquals(24, choices.forApp("org.telegram.messenger.web").width)
    }

    @Test
    fun `the code block can be switched off in telegram, and stays off (#300)`() {
        choices.rememberForApp("org.telegram.messenger", PerApp(24, codeBlock = false))
        assertEquals("0", saved["code:org.telegram.messenger"])
        assertEquals(PerApp(24, codeBlock = false), choices.forApp("org.telegram.messenger"))
        // A width chosen later keeps it off.
        choices.rememberForApp("org.telegram.messenger", PerApp(40, codeBlock = false))
        assertEquals(PerApp(40, codeBlock = false), choices.forApp("org.telegram.messenger"))
        // And on again is kept as on.
        choices.rememberForApp("org.telegram.messenger", PerApp(40, codeBlock = true))
        assertEquals("1", saved["code:org.telegram.messenger"])
    }

    @Test
    fun `a code block kept before #300 stays as it was kept`() {
        saved["code:org.telegram.messenger"] = "0" // switched off, or a width chosen, before the default turned on
        saved["code:com.whatsapp"] = "1"
        assertEquals(false, choices.forApp("org.telegram.messenger").codeBlock)
        assertEquals(true, choices.forApp("com.whatsapp").codeBlock)
    }

    @Test
    fun `a width alone does not pin the code block, so the app keeps its default`() {
        choices.rememberForApp("org.telegram.messenger", PerApp(28, codeBlock = true))
        choices.rememberForApp("com.whatsapp", PerApp(28, codeBlock = false))
        assertEquals(null, saved["code:org.telegram.messenger"])
        assertEquals(null, saved["code:com.whatsapp"])
        assertEquals(PerApp(28, codeBlock = true), choices.forApp("org.telegram.messenger"))
        assertEquals(PerApp(28, codeBlock = false), choices.forApp("com.whatsapp"))
    }

    @Test
    fun `where nothing is remembered the app's defaults are used`() {
        assertEquals(PerApp(24, codeBlock = true), ArtChoices.defaultsFor("org.telegram.messenger"))
        assertEquals(PerApp(30, codeBlock = false), ArtChoices.defaultsFor("com.whatsapp"))
        assertEquals(PerApp(), ArtChoices.defaultsFor(null))
    }

    @Test
    fun `every default width is one the panel offers`() {
        assertTrue(ArtChoices.NARROW_WIDTH in PictureArt.WIDTHS)
        assertTrue(PictureArt.DEFAULT_WIDTH in PictureArt.WIDTHS)
    }

    @Test
    fun `any width on the slider is kept for the app (#236, #300)`() {
        for (width in PictureArt.WIDTHS) {
            choices.rememberForApp("com.whatsapp", PerApp(width, codeBlock = false))
            assertEquals(width, choices.forApp("com.whatsapp").width)
        }
    }

    @Test
    fun `an odd width kept over 40 before #300 goes to the nearest stop`() {
        saved["width:com.whatsapp"] = "45"
        assertEquals(44, choices.forApp("com.whatsapp").width)
        saved["width:com.whatsapp"] = "59"
        assertEquals(60, choices.forApp("com.whatsapp").width)
    }

    @Test
    fun `widths kept from the older fixed list stay (#236)`() {
        for (width in listOf(20, 24, 30, 40, 60)) {
            saved["width:com.whatsapp"] = width.toString()
            assertEquals(width, choices.forApp("com.whatsapp").width)
        }
    }

    @Test
    fun `nothing is kept for an unknown app`() {
        choices.rememberForApp(null, PerApp(60, codeBlock = true))
        choices.rememberForApp("", PerApp(60, codeBlock = true))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `a width outside the slider's range falls back to the default`() {
        saved["width:com.whatsapp"] = (PictureArt.MIN_WIDTH - 1).toString()
        saved["width:com.discord"] = (PictureArt.MAX_WIDTH + 1).toString()
        saved["width:com.slack"] = "wide"
        assertEquals(30, choices.forApp("com.whatsapp").width)
        assertEquals(30, choices.forApp("com.discord").width)
        assertEquals(30, choices.forApp("com.slack").width)
    }

    @Test
    fun `the look is kept once for every app`() {
        assertEquals(Look(PictureArt.Mode.BRAILLE, invert = false, contrast = 1f, taller = false), choices.look())
        choices.rememberLook(Look(PictureArt.Mode.BLOCKS, invert = true, contrast = 2f, taller = true))
        assertEquals(Look(PictureArt.Mode.BLOCKS, invert = true, contrast = 2f, taller = true), choices.look())
    }

    @Test
    fun `the taller keyboard is remembered and can be turned off again (#236)`() {
        choices.rememberLook(Look(taller = true))
        assertTrue(choices.look().taller)
        assertEquals("1", saved["taller"])
        choices.rememberLook(Look(taller = false))
        assertEquals(Look(), choices.look())
    }

    @Test
    fun `every contrast step is kept`() {
        for (contrast in PictureArt.CONTRASTS) {
            choices.rememberLook(Look(contrast = contrast))
            assertEquals(contrast, choices.look().contrast)
        }
    }

    @Test
    fun `unknown saved looks fall back to the defaults`() {
        saved["mode"] = "ROSES"
        saved["contrast"] = "9"
        saved["taller"] = "maybe"
        assertEquals(Look(), choices.look())
    }

    @Test
    fun `only the package name and the choices are stored`() {
        choices.rememberForApp("com.whatsapp", PerApp(40, codeBlock = true))
        assertEquals(mapOf("width:com.whatsapp" to "40", "code:com.whatsapp" to "1"), saved)
    }
}
