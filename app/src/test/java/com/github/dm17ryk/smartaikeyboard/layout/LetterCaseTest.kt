package com.github.dm17ryk.smartaikeyboard.layout

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** A page shows Shift only when its letters have a capital form (#272). */
class LetterCaseTest {

    private fun rows(vararg rows: String): List<RowSpec> =
        rows.map { row -> RowSpec(row.split(" ").map { KeySpec(label = it) }) }

    @Test
    fun `latin, cyrillic and greek letters have case`() {
        assertTrue(LetterCase.of(rows("1 2 3", "q w e")))
        assertTrue(LetterCase.of(rows("й ц у")))
        assertTrue(LetterCase.of(rows("α β γ")))
        // ß has no single capital, but it is a small letter: German still needs Shift.
        assertTrue(LetterCase.of(rows("ß")))
    }

    @Test
    fun `hebrew and arabic letters have no case`() {
        assertFalse(LetterCase.of(rows("1 2 3", "ק ר א ט", "ז ס ב ה", "־ ׳ ״")))
        assertFalse(LetterCase.of(rows("ض ص ث ق", "ش س ي ب")))
    }

    @Test
    fun `digits and signs alone have no case`() {
        assertFalse(LetterCase.of(rows("1 2 3", ". , ? !")))
        assertFalse(LetterCase.of(emptyList()))
    }

    @Test
    fun `long presses and function keys do not give a page case`() {
        // Hebrew keys offer Latin-looking signs on a long press; only what a key types counts.
        val hebrew = listOf(RowSpec(listOf(KeySpec(label = "ץ", longPress = "?"), KeySpec(label = "ת", longPress = "abc"))))
        assertFalse(LetterCase.of(hebrew))
        val pad = listOf(RowSpec(listOf(KeySpec(label = "1"), KeySpec(label = "ABC", special = "abc"))))
        assertFalse(LetterCase.of(pad))
    }

    @Test
    fun `the cased attribute wins over the keys`() {
        // Symbol pages carry π and µ, small letters that must not turn into Π and Μ.
        assertFalse(LetterCase.resolve("false", rows("π µ")))
        assertTrue(LetterCase.resolve("true", rows("ק ר")))
        assertTrue(LetterCase.resolve(null, rows("q w")))
        assertFalse(LetterCase.resolve(null, rows("ק ר")))
    }

    // ---- the layout files as shipped ----

    private val factory = DocumentBuilderFactory.newInstance().apply {
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        isExpandEntityReferences = false
    }

    /** Whether the keyboard reads the layout file [name] as cased; the path is relative to app/. */
    private fun casedFile(name: String): Boolean {
        val doc = factory.newDocumentBuilder().parse(File("src/main/res/xml/$name.xml"))
        val rows = doc.getElementsByTagName("row").let { nodes ->
            (0 until nodes.length).map { r ->
                val keys = (nodes.item(r) as Element).getElementsByTagName("key")
                RowSpec((0 until keys.length).map { KeySpec(label = (keys.item(it) as Element).getAttribute("l")) })
            }
        }
        val attribute = doc.documentElement.getAttribute("cased").ifEmpty { null }
        return LetterCase.resolve(attribute, rows)
    }

    @Test
    fun `english and russian letters show Shift, hebrew letters do not`() {
        assertEquals(true, casedFile("layout_en_qwerty"))
        assertEquals(true, casedFile("layout_ru_jcuken"))
        assertEquals(false, casedFile("layout_he_hebrew"))
    }

    @Test
    fun `symbol and digit pages stay without case`() {
        for (name in listOf("digits", "symbols", "pad_number", "pad_phone", "pad_datetime")) {
            assertFalse(name, casedFile(name))
        }
    }
}
