package com.github.dm17ryk.smartaikeyboard.layout

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Every symbol people expect from a phone keyboard stays reachable on the symbol pages. */
class SymbolPagesTest {

    private val pages = listOf("digits", "symbols", "special_comma", "special_dot")

    private fun parse(name: String) =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$name.xml"))

    /** The attributes of every key of a layout file, as written in the file. */
    private fun rawKeys(name: String): List<Element> {
        val nodes = parse(name).getElementsByTagName("key")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    /** Keys of a layout file, read the way the keyboard reads them. */
    private fun keys(name: String): List<KeySpec> = rawKeys(name).map { e ->
        // The resource compiler turns "\\" into one backslash and "\?" or "\@" into the sign.
        fun attr(a: String) = if (e.hasAttribute(a)) unescape(e.getAttribute(a)) else null
        KeySpec(attr("l") ?: "", attr("lp"), hint = attr("hint") != "false")
    }

    private fun unescape(raw: String) = raw.replace(Regex("""\\(.)"""), "$1")

    private val reachable by lazy {
        pages.flatMap { keys(it) }.flatMap { listOf(it.label) + it.options }.toSet()
    }

    @Test
    fun `every expected symbol is a key or on a long press`() {
        val expected = (
            "1 2 3 4 5 6 7 8 9 0 ¹ ² ³ ⁴ ⁵ ⁶ ⁷ ⁸ ⁹ ⁰ ₁ ₂ ½ ⅓ ¼ ¾ ⅔ ⅛ ⅜ ⅝ ⅞ ∞ ∅ ⁿ " +
                "@ # № $ € £ ¥ ¢ ₽ ₪ ₹ ₩ ₿ _ & § ¶ - – — · + ± ( ) [ ] { } < > / \\ | " +
                "* † ‡ \" “ ” „ « » ' ‘ ’ ‹ › ׳ ״ : ; … ! ¡ ? ¿ % ‰ " +
                "~ ` • √ π ÷ × ∆ ^ ← ↑ → ↓ ° ′ ″ ℃ = ≠ ≈ ≤ ≥ © ® ™ ✓ ♥ ☆ ★ ○ ● □ ■ ♠ ♣ ♦ 《 》"
            ).split(' ')
        val missing = expected.filter { it !in reachable }
        assertTrue("missing: $missing", missing.isEmpty())
    }

    @Test
    fun `symbol pages have no letter case, so Shift keeps π and µ as written`() {
        for (name in listOf("digits", "symbols")) {
            assertEquals(name, "false", parse(name).documentElement.getAttribute("cased"))
        }
    }

    @Test
    fun `the first two rows of each page have ten keys`() {
        for (name in listOf("digits", "symbols")) {
            val rows = parse(name).getElementsByTagName("row")
            for (r in 0 until 2) {
                assertEquals("$name row ${r + 1}", 10, (rows.item(r) as Element).getElementsByTagName("key").length)
            }
        }
    }

    @Test
    fun `a long press starts with the key itself and repeats nothing`() {
        for (key in listOf("digits", "symbols").flatMap { keys(it) }) {
            val opts = key.options
            if (opts.isEmpty()) continue
            assertEquals("${key.label} first option", key.label, opts.first())
            assertEquals("${key.label} repeats an option", opts.size, opts.toSet().size)
        }
    }

    @Test
    fun `no long press starts with an unescaped resource reference sign`() {
        // A lone "@" or "?" label is fine; a longer value starting with either fails the build.
        for (e in pages.flatMap { rawKeys(it) }) {
            val first = e.getAttribute("lp").firstOrNull()
            assertTrue("${e.getAttribute("l")} long press", first != '@' && first != '?')
        }
    }
}
