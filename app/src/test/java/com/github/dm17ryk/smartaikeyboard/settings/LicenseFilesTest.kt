package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The code is Apache-2.0 (LICENSE), and the root NOTICE credits every piece of third-party data the
 * app ships (#154). A new data folder with its own NOTICE must be added to the root NOTICE too.
 */
class LicenseFilesTest {

    /** Tests run from the app module; the paths are tried from there and from the repository root. */
    private fun find(vararg paths: String): File =
        paths.map(::File).firstOrNull { it.exists() } ?: error("${paths.first()} not found from ${File(".").absolutePath}")

    @Test
    fun `the code license is Apache 2_0`() {
        val text = find("../LICENSE", "LICENSE").readText()
        assertTrue(text.contains("Apache License") && text.contains("Version 2.0, January 2004"))
    }

    @Test
    fun `the root notice names every license of the shipped data`() {
        val notice = find("../NOTICE", "NOTICE").readText()
        val assets = find("src/main/assets", "app/src/main/assets")
        val licenses = Regex("""CC BY(-SA)? [0-9.]+( FR)?|Unicode License v3|BSD-3-Clause""")
        val needed = assets.walk().filter { it.isFile && it.name.startsWith("NOTICE") }
            .flatMap { licenses.findAll(it.readText()).map { m -> m.value } }
            .toSet()
        assertTrue("no data notices found under $assets", needed.isNotEmpty())
        for (license in needed) assertTrue("NOTICE does not name $license", notice.contains(license))
    }
}
