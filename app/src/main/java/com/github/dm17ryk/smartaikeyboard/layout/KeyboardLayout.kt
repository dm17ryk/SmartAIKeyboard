package com.github.dm17ryk.smartaikeyboard.layout

import android.content.Context
import org.xmlpull.v1.XmlPullParser

/**
 * One key: its [label] and the alternatives offered on a long press ([longPress]). Alternatives are
 * written either as one character each ("@áàä") or, when one of them is longer (an emoji, "gʹ"),
 * separated by spaces ("5 ⅚ ⅝"). The first one is shown in the corner of the key unless [hint] is false.
 */
data class KeySpec(
    val label: String,
    val longPress: String? = null,
    val hint: Boolean = true,
    /**
     * A function key in place of a character, on pages that place their own function keys (the
     * digit pads, #146): "delete", "space", "enter" or "abc". Null for a key that types [label].
     */
    val special: String? = null,
) {
    /** The long-press alternatives in order (empty when there are none). */
    val options: List<String> get() = parseOptions(longPress)

    /** What the corner of the key shows: the first alternative. */
    val hintText: String? get() = options.firstOrNull()?.takeIf { hint }

    companion object {
        private val WHITESPACE = Regex("""\s+""")

        fun parseOptions(raw: String?): List<String> {
            if (raw.isNullOrEmpty()) return emptyList()
            if (raw.any { it.isWhitespace() }) return raw.split(WHITESPACE).filter { it.isNotEmpty() }
            val out = ArrayList<String>()
            var i = 0
            while (i < raw.length) {
                val next = raw.offsetByCodePoints(i, 1)
                out += raw.substring(i, next)
                i = next
            }
            return out
        }
    }
}

data class RowSpec(val keys: List<KeySpec>)
data class KeyboardSpec(
    val rows: List<RowSpec>,
    val label: String = "",
    val name: String = "",
    /** False for symbol pages: Shift and capital legends leave their keys as written (π stays π). */
    val cased: Boolean = true,
)

object KeyboardLoader {
    fun load(context: Context, xmlResId: Int): KeyboardSpec {
        val rows = mutableListOf<RowSpec>()
        var labelAttr: String? = null
        var nameAttr: String? = null
        var cased = true

        val parser = context.resources.getXml(xmlResId)
        var event = parser.eventType
        var currentRow: MutableList<KeySpec>? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "keyboard" -> {
                            // Читаем атрибуты языка из корневого тега
                            labelAttr = parser.getAttributeValue(null, "label")
                            nameAttr  = parser.getAttributeValue(null, "name")
                            cased = parser.getAttributeValue(null, "cased") != "false"
                        }
                        "row" -> {
                            currentRow = mutableListOf()
                        }
                        "key" -> {
                            val l  = parser.getAttributeValue(null, "l") ?: ""
                            val lp = parser.getAttributeValue(null, "lp")
                            val hint = parser.getAttributeValue(null, "hint") != "false"
                            val special = parser.getAttributeValue(null, "special")
                            currentRow?.add(KeySpec(label = l, longPress = lp, hint = hint, special = special))
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && currentRow != null) {
                        rows.add(RowSpec(keys = currentRow.toList()))
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return KeyboardSpec(rows = rows, label = labelAttr ?: "", name = nameAttr ?: "", cased = cased)
    }
}
