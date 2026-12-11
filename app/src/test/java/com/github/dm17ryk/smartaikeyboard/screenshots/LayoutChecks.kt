package com.github.dm17ryk.smartaikeyboard.screenshots

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.GapFrame

/**
 * Checks of the layout besides the pictures (#261): a view cut off by its parent, a label wider or
 * taller than its view, a key too small to hit, a page whose end cannot be scrolled to. Each returns
 * the problems found, in words; the tests fail on any.
 */
object LayoutChecks {
    /** A key's touch area (the key and its share of the gaps) is at least this tall: 48dp rows at the smallest key height. */
    const val MIN_KEY_HEIGHT_DP = 40

    /**
     * A letter key's touch area is at least this wide. Ten letters share the row, so this holds on a
     * phone held upright (about 40dp) and in one-handed mode (80% of it).
     */
    const val MIN_LETTER_WIDTH_DP = 30

    /** The code's own floor for a fixed-width bottom-row key (DynamicKeyboardView.MIN_BOTTOM_KEY_DP). */
    const val MIN_BOTTOM_KEY_DP = 16

    /** Rounding: a view may stick out of its parent by this many px. */
    private const val SLACK_PX = 1

    /**
     * The keys of a page in [container]: each row inside the container, each key inside its row, each
     * label inside its key, and every key at least the minimum size.
     */
    fun keys(container: LinearLayout, density: Float): List<String> {
        val problems = mutableListOf<String>()
        val rows = (0 until container.childCount).map { container.getChildAt(it) }
        problems += outside(container, rows)
        rows.forEachIndexed { r, row ->
            if (row !is ViewGroup) return@forEachIndexed
            val keys = (0 until row.childCount).map { row.getChildAt(it) }.filter { it.visibility == View.VISIBLE }
            problems += outside(row, keys).map { "row $r: $it" }
            val bottomRow = r == rows.lastIndex && rows.size > 1
            keys.forEach { key ->
                val name = "row $r, ${describe(key)}"
                val minWidth = if (bottomRow) MIN_BOTTOM_KEY_DP else MIN_LETTER_WIDTH_DP
                if (key.height < MIN_KEY_HEIGHT_DP * density - SLACK_PX) {
                    problems += "$name: ${dp(key.height, density)}dp tall, less than $MIN_KEY_HEIGHT_DP"
                }
                if (key.width < minWidth * density - SLACK_PX) {
                    problems += "$name: ${dp(key.width, density)}dp wide, less than $minWidth"
                }
                if (key is GapFrame && key.childCount > 0) problems += outside(key, listOf(key.getChildAt(0))).map { "$name: $it" }
                problems += clipped(key).map { "row $r: $it" }
                problems += texts(key).map { "row $r: $it" }
            }
        }
        return problems
    }

    /** The keyboard (or anything shown at the bottom of a window) fits the window it is in. */
    fun fitsWindow(view: View): List<String> {
        val parent = view.parent as? View ?: return emptyList()
        return if (view.top < -SLACK_PX || view.bottom > parent.height + SLACK_PX) {
            listOf("${describe(view)} is ${view.height}px tall in a window ${parent.height}px tall")
        } else emptyList()
    }

    /**
     * A page of Settings in [scroll]: its views are not cut off and their text fits, the page has room
     * to show something, and its end can be scrolled to.
     */
    fun page(scroll: ScrollView, density: Float): List<String> {
        val problems = mutableListOf<String>()
        if (scroll.height < MIN_PAGE_DP * density) {
            problems += "the page has only ${dp(scroll.height, density)}dp of the window, less than $MIN_PAGE_DP"
        }
        val content = scroll.getChildAt(0) ?: return problems + "the page is empty"
        val maxScroll = (content.height - scroll.height).coerceAtLeast(0)
        scroll.scrollTo(0, Int.MAX_VALUE)
        if (scroll.scrollY < maxScroll - SLACK_PX) {
            problems += "the page scrolls to ${scroll.scrollY}px of ${maxScroll}px: its end cannot be reached"
        }
        scroll.scrollTo(0, 0)
        problems += clipped(content)
        problems += texts(content)
        return problems
    }

    /** Views under [root] that stick out of their parent; what scrolls is left alone. */
    fun clipped(root: View): List<String> {
        if (root !is ViewGroup || root.visibility != View.VISIBLE || scrolls(root)) return emptyList()
        val children = (0 until root.childCount).map { root.getChildAt(it) }.filter { it.visibility == View.VISIBLE }
        return outside(root, children) + children.flatMap { clipped(it) }
    }

    /** Text wider or taller than its view: a label cut off. Text cut short on purpose (an ellipsis) is fine. */
    fun texts(root: View): List<String> = descendants(root)
        .filterIsInstance<TextView>()
        .filter { it.visibility == View.VISIBLE && it.isShown && it.width > 0 && it !is EditText && !it.text.isNullOrEmpty() }
        .mapNotNull { tv ->
            val layout = tv.layout ?: return@mapNotNull null
            val width = tv.width - tv.totalPaddingLeft - tv.totalPaddingRight
            val height = tv.height - tv.totalPaddingTop - tv.totalPaddingBottom
            val ellipsized = (0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 }
            // Without the space a line breaks at: it is not drawn.
            val widest = (0 until layout.lineCount).maxOf { layout.getLineMax(it) }
            when {
                ellipsized -> null
                widest > width + SLACK_PX -> "text cut at the side: ${describe(tv)} needs ${widest.toInt()}px, has $width"
                layout.height > height + SLACK_PX && tv.maxLines >= layout.lineCount ->
                    "text cut at the bottom: ${describe(tv)} needs ${layout.height}px, has $height"
                else -> null
            }
        }
        .toList()

    /** A list or scrolling view: its children may lie beyond its edges, to be scrolled to. */
    private fun scrolls(view: ViewGroup): Boolean =
        view is ScrollView || view is HorizontalScrollView || view is android.widget.AdapterView<*> ||
            view.javaClass.name.contains("RecyclerView") || view.javaClass.name.contains("ViewPager") ||
            view.canScrollVertically(1) || view.canScrollVertically(-1) ||
            view.canScrollHorizontally(1) || view.canScrollHorizontally(-1)

    private fun outside(parent: View, children: List<View>): List<String> = children
        .filter { it.width > 0 && it.height > 0 }
        .filter {
            it.left < -SLACK_PX || it.top < -SLACK_PX ||
                it.right > parent.width + SLACK_PX || it.bottom > parent.height + SLACK_PX
        }
        .map {
            "${describe(it)} at (${it.left},${it.top})-(${it.right},${it.bottom}) is outside " +
                "${describe(parent)} ${parent.width}x${parent.height}"
        }

    /** A view's class, and its text or description when it has one. */
    fun describe(view: View): String {
        val label = (view as? TextView)?.text?.takeIf { it.isNotEmpty() }
            ?: view.contentDescription
            ?: descendants(view).filterIsInstance<TextView>().firstOrNull { !it.text.isNullOrEmpty() }?.text
        return view.javaClass.simpleName + (label?.let { " \"${it.toString().take(40)}\"" } ?: "")
    }

    private fun dp(px: Int, density: Float) = (px / density).toInt()

    /** A page of Settings keeps at least this much of the window, even in a short one. */
    private const val MIN_PAGE_DP = 120
}
