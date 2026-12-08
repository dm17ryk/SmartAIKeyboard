package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * What the keyboard learns, the debug logs and the debug token must never go into Android backup or
 * device transfer. Both rule files must exclude exactly the folders and prefs file the code uses.
 */
class BackupRulesTest {
    private val privateData = setOf(
        "file:${UserWords.DICT_DIR}",
        "file:${UserWords.PERSONAL_DIR}",
        "file:${DebugLog.DIR}",
        "sharedpref:${DebugPrefs.FILE}.xml",
    )

    @Test
    fun `backup rules for Android 11 and older exclude the private data`() {
        assertEquals(privateData, excludes(parse("backup_rules.xml")))
    }

    @Test
    fun `cloud backup on Android 12 and newer excludes the private data`() {
        assertEquals(privateData, excludes(parse("data_extraction_rules.xml").child("cloud-backup")))
    }

    @Test
    fun `device transfer on Android 12 and newer excludes the private data`() {
        assertEquals(privateData, excludes(parse("data_extraction_rules.xml").child("device-transfer")))
    }

    private fun parse(name: String): Element {
        val file = listOf("src/main/res/xml/$name", "app/src/main/res/xml/$name").map(::File).firstOrNull { it.exists() }
            ?: error("backup rule file $name not found from ${File(".").absolutePath}")
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.child(tag: String): Element = getElementsByTagName(tag).item(0) as Element

    private fun excludes(section: Element): Set<String> {
        val nodes = section.getElementsByTagName("exclude")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .map { "${it.getAttribute("domain")}:${it.getAttribute("path")}" }
            .toSet()
    }
}
