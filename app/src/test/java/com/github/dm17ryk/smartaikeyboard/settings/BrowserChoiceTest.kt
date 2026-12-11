package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserChoiceTest {

    private val chrome = "com.android.chrome"
    private val firefox = "org.mozilla.firefox"
    private val github = BrowserChoice.GITHUB_APP

    @Test
    fun `the default browser opens the form`() {
        assertEquals(firefox, BrowserChoice.pick(firefox, listOf(chrome, firefox)))
    }

    @Test
    fun `with no default browser, the first browser opens it, not the chooser`() {
        assertEquals(chrome, BrowserChoice.pick("android", listOf(chrome, firefox)))
        assertEquals(chrome, BrowserChoice.pick("com.android.intentresolver", listOf(chrome, firefox)))
        assertEquals(chrome, BrowserChoice.pick(null, listOf(chrome, firefox)))
    }

    @Test
    fun `the GitHub app is never picked, it drops the form`() {
        assertEquals(chrome, BrowserChoice.pick(github, listOf(github, chrome)))
        assertNull(BrowserChoice.pick(github, listOf(github)))
    }

    @Test
    fun `with no browser at all there is no pick`() {
        assertNull(BrowserChoice.pick(null, emptyList()))
        assertNull(BrowserChoice.pick("android", listOf("android")))
        assertNull(BrowserChoice.pick("", emptyList()))
    }

    @Test
    fun `the default is used even when the list could not be read`() {
        assertEquals(firefox, BrowserChoice.pick(firefox, emptyList()))
    }
}
