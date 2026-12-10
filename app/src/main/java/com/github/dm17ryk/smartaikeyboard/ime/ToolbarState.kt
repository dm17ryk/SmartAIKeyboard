package com.github.dm17ryk.smartaikeyboard.ime

/** One thing on the bar above the keys (#160), in the order [ToolbarState.items] gives. */
sealed interface BarItem {
    /** The grid button: shows the tool row, or the tools panel when the tools are not grouped. */
    data object Grid : BarItem
    /** Closes the tool row. */
    data object Close : BarItem
    /** A tool pinned to the bar. */
    data class Pin(val tool: Tool) : BarItem
    /** Opens the tools panel in place of the keys. */
    data object More : BarItem
    /** The last copied text, filling the free middle. */
    data object Clip : BarItem
    /** The emoji for the word just typed. */
    data object Emoji : BarItem
    /** The suggestion strip, filling the free width. */
    data object Suggestions : BarItem
    /** Empty space that pushes what follows to the right edge. */
    data object Fill : BarItem
    /** Hides the keyboard. */
    data object Hide : BarItem
}

/**
 * What the bar above the keys shows (#160). With the tools grouped (the default) the bar has no tool
 * icons until the grid is tapped; the grid then turns the bar into the tool row until it is closed or a
 * tool is used. While a word is typed the suggestions fill the row and the grid stays at its right end.
 * With the tools not grouped the pinned tools are always on the bar and the suggestions take the whole
 * row while typing. Pure, so it can be tested.
 */
data class ToolbarState(
    /** The "Group the tools" setting. */
    val grouped: Boolean = true,
    /** The tool row is shown (only while [grouped]). */
    val expanded: Boolean = false,
    /** A word is being typed and suggestions are wanted. */
    val typing: Boolean = false,
) {
    /** The grid opens the tools panel itself when the tools are not grouped. */
    val gridOpensPanel: Boolean get() = !grouped

    /** The grid was tapped: shows the tool row when the tools are grouped. */
    fun tapGrid(): ToolbarState = if (grouped) copy(expanded = true) else this

    /** Back to the collapsed bar: X, a tool used, the keyboard hidden, or a new field. */
    fun collapse(): ToolbarState = copy(expanded = false)

    fun withTyping(typing: Boolean): ToolbarState = copy(typing = typing)

    /** A changed setting starts from the collapsed bar. */
    fun withGrouped(grouped: Boolean): ToolbarState =
        if (grouped == this.grouped) this else copy(grouped = grouped, expanded = false)

    /**
     * The bar's items from left to right. [pinned] are the tools pinned to the bar, in their order;
     * the AI tools ([Tool.ai]: styles, Translate) are left out when not [aiVisible] (password and private fields).
     */
    fun items(pinned: List<Tool>, aiVisible: Boolean): List<BarItem> {
        val pins = pinned.filter { !it.ai || aiVisible }.map { BarItem.Pin(it) }
        return when {
            !grouped && typing -> listOf(BarItem.Suggestions)
            !grouped -> listOf(BarItem.Grid) + pins + listOf(BarItem.Clip, BarItem.Emoji, BarItem.Hide)
            expanded -> listOf(BarItem.Close) + pins + listOf(BarItem.More, BarItem.Fill, BarItem.Hide)
            typing -> listOf(BarItem.Suggestions, BarItem.Grid)
            else -> listOf(BarItem.Clip, BarItem.Emoji, BarItem.Grid, BarItem.Hide)
        }
    }
}
