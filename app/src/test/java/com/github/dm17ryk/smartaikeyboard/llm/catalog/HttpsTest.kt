package com.github.dm17ryk.smartaikeyboard.llm.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.URL

/** The rules every catalogue and download request follows (#327). The token here is a made-up word. */
class HttpsTest {
    private val token = "not-a-real-token"

    @Test
    fun `only https links with a host are used`() {
        assertTrue(Https.isHttps("https://huggingface.co/a/b"))
        assertFalse(Https.isHttps("http://huggingface.co/a/b"))
        assertFalse(Https.isHttps("ftp://example.com/x.gguf"))
        assertFalse(Https.isHttps("file:///sdcard/x.gguf"))
        assertFalse(Https.isHttps("huggingface.co/a"))
        assertFalse(Https.isHttps(""))
    }

    @Test(expected = IOException::class)
    fun `a plain http link is refused before any connection`() {
        HttpsClient().open(HttpRequest("http://huggingface.co/api/models"))
    }

    @Test
    fun `the token goes to huggingface co only, never to the file storage or another host`() {
        assertEquals("Bearer $token", Https.authorization(URL("https://huggingface.co/api/models"), token))
        assertEquals("Bearer $token", Https.authorization(URL("https://HuggingFace.co/x"), " $token "))
        assertNull(Https.authorization(URL("https://cdn-lfs.huggingface.co/x"), token))
        assertNull(Https.authorization(URL("https://cas-bridge.xethub.hf.co/x"), token))
        assertNull(Https.authorization(URL("https://huggingface.co.evil.example/x"), token))
        assertNull(Https.authorization(URL("https://huggingface.co/x"), null))
        assertNull(Https.authorization(URL("https://huggingface.co/x"), "  "))
    }

    @Test
    fun `an answer's headers are read in any case and its length when given`() {
        val r = CatalogFixtures.response(200, ByteArray(3), mapOf("Content-Length" to "3", "ETag" to "\"v1\""))
        assertEquals("\"v1\"", r.header("etag"))
        assertEquals(3L, r.contentLength)
        assertEquals(-1L, CatalogFixtures.response(200).contentLength)
    }
}
