package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The code is under the PolyForm Noncommercial License 1.0.0 (LICENSE, #312), and the root NOTICE
 * credits every piece of third-party data the app ships (#154). A new data folder with its own
 * NOTICE must be added to the root NOTICE too.
 */
class LicenseFilesTest {

    /** Tests run from the app module; the paths are tried from there and from the repository root. */
    private fun find(vararg paths: String): File =
        paths.map(::File).firstOrNull { it.exists() } ?: error("${paths.first()} not found from ${File(".").absolutePath}")

    @Test
    fun `the code license is PolyForm Noncommercial 1_0_0 with its required notice`() {
        val lines = find("../LICENSE", "LICENSE").readLines()
        assertTrue("no Required Notice line", lines.any { it.startsWith("Required Notice: Copyright dm17ryk ") })
        assertTrue(lines.contains("# PolyForm Noncommercial License 1.0.0"))
        assertTrue(lines.contains("<https://polyformproject.org/licenses/noncommercial/1.0.0>"))
    }

    @Test
    fun `the commercial terms and the contribution rules are next to the license`() {
        assertTrue(find("../COMMERCIAL.md", "COMMERCIAL.md").readText().contains("PolyForm Noncommercial License 1.0.0"))
        assertTrue(find("../CONTRIBUTING.md", "CONTRIBUTING.md").readText().contains("contributor license agreement"))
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
