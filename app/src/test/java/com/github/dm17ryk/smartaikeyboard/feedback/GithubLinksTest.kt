package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class GithubLinksTest {

    @Test
    fun `a space is encoded as percent 20, never as a plus`() {
        assertEquals("a%20b", GithubLinks.encode("a b"))
        assertEquals("1%2B1", GithubLinks.encode("1+1"))
    }

    @Test
    fun `characters that would break the query are encoded`() {
        val encoded = GithubLinks.encode("a&b=c?d#e\nf/g")
        assertFalse(encoded.any { it in "&=?#\n/ " })
        assertEquals("a&b=c?d#e\nf/g", URLDecoder.decode(encoded, "UTF-8"))
    }

    @Test
    fun `non-Latin text is encoded as UTF-8`() {
        assertEquals("%D0%BF%D1%80%D0%B8", GithubLinks.encode("при"))
        assertEquals("%D7%A9", GithubLinks.encode("ש"))
    }

    @Test
    fun `an issue form names its template and fills fields by id`() {
        val url = GithubLinks.issueForm("bug.yml", listOf("build" to "1.0 (build 7)", "device" to "Pixel 9, Android 16"))
        assertEquals(
            "https://github.com/dm17ryk/SmartAIKeyboard/issues/new?template=bug.yml&build=1.0%20%28build%207%29&device=Pixel%209%2C%20Android%2016",
            url,
        )
    }

    @Test
    fun `empty fields are left out`() {
        val url = GithubLinks.issueForm("feature.yml", listOf("build" to "", "device" to "x"))
        assertTrue(url.endsWith("?template=feature.yml&device=x"))
    }
}
