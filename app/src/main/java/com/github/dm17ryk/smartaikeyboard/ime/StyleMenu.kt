package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.StyleGroup

/**
 * The style menu of the Fix & style panel (#207) and how a style and the answer language go together.
 * The menu is grouped: Basic, Tone, For fun, then the slangs under their languages. Every slang is always
 * in it: picking one sets the answer language to the slang's own ([targetAfterStyle]), and picking another
 * answer language afterwards falls back to the default style ([styleAfterTarget]).
 */
object StyleMenu {
    /** One line of the style menu. */
    sealed interface Row {
        /** A group's title: Basic, Tone, For fun, Slangs. */
        data class Heading(val group: StyleGroup) : Row
        /** A language's name over its slangs: its code ("ru"). */
        data class Language(val code: String) : Row
        /** A style to pick. */
        data class Item(val style: Style) : Row
        /** "Your own" (#328): the user writes what to do with the text. */
        data object Own : Row
    }

    /**
     * "Your own" first (#328), then every style under its group heading, in the table's order; the slangs
     * also under their language.
     */
    fun rows(): List<Row> {
        val rows = arrayListOf<Row>(Row.Own)
        for (group in StyleGroup.entries) {
            val styles = Style.entries.filter { it.group == group }
            if (styles.isEmpty()) continue
            rows += Row.Heading(group)
            if (group != StyleGroup.SLANG) {
                styles.forEach { rows += Row.Item(it) }
                continue
            }
            for ((code, slangs) in styles.groupBy { it.base }) {
                code?.let { rows += Row.Language(it) }
                slangs.forEach { rows += Row.Item(it) }
            }
        }
        return rows
    }

    /** The answer language (a code; null for Same language) after picking [style]: a slang's own, else as it was. */
    fun targetAfterStyle(style: Style, targetCode: String?): String? = style.base ?: targetCode

    /** The style after the answer language became [targetCode]: a slang that does not write it gives way to the default. */
    fun styleAfterTarget(style: Style, targetCode: String?): Style =
        if (style.base != null && style.base != targetCode) Style.DEFAULT else style
}
