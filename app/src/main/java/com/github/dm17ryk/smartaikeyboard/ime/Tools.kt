package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.R

/**
 * The keyboard's tools (#24, #80): all of them are in the tools panel (the grid button), and up to
 * [Tools.MAX_PINNED] are also pinned to the toolbar. There is no emoji button on the toolbar by default:
 * the keyboard has an emoji key. [ai] tools read the field's text; they are hidden in password and
 * private fields.
 */
enum class Tool(val label: String, val icon: Int, val ai: Boolean = false) {
    /** Fixes and styles on the on-device model (#133), which can also write the result in another language. */
    STYLE("Fix & style", R.drawable.ic_tb_ai, ai = true),
    /** The Translate panel (#149): From and To, Type, Copy and Use. */
    TRANSLATE("Translate", R.drawable.ic_tb_translate, ai = true),
    LANGUAGE("Next language", R.drawable.ic_tb_language),
    EMOJI("Emoji", R.drawable.ic_tb_emoji),
    SETTINGS("Settings", R.drawable.ic_tb_settings),
}

/** Which tools are pinned to the toolbar, as saved in the preferences (pure, so it can be tested). */
object Tools {
    const val MAX_PINNED = 4
    val DEFAULT_PINNED = listOf(Tool.STYLE, Tool.TRANSLATE, Tool.LANGUAGE, Tool.SETTINGS)

    /** The saved pins ("STYLE,SETTINGS"), or the defaults when nothing is saved. Unknown names are dropped. */
    fun parse(saved: String?): List<Tool> {
        if (saved == null) return DEFAULT_PINNED
        return saved.split(',')
            .mapNotNull { name -> Tool.entries.firstOrNull { it.name == name.trim() } }
            .distinct()
            .take(MAX_PINNED)
    }

    fun format(pinned: List<Tool>) = pinned.joinToString(",") { it.name }

    /**
     * Pins [tool] at the end, or unpins it when it is pinned. A full bar stays as it is: the caller tells
     * the user to unpin one first.
     */
    fun toggle(pinned: List<Tool>, tool: Tool): List<Tool> = when {
        tool in pinned -> pinned - tool
        pinned.size >= MAX_PINNED -> pinned
        else -> pinned + tool
    }
}
