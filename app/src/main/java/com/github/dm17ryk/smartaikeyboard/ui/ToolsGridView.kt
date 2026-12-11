package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.view.ViewGroup

/**
 * The tiles of the tools panel, laid out by [ToolsGrid] (#267): as many columns as the width holds,
 * rows that share [fitHeight], and in a right-to-left language the first tile at the right. Each
 * column gets an equal share of the width; a short last row starts at the start side and leaves the
 * rest empty, so every tile keeps the same size.
 */
class ToolsGridView(context: Context) : ViewGroup(context) {

    /**
     * The height the rows have without scrolling: the panel above its bottom bar. Set by the panel
     * before this view is measured; 0 until then, which gives every row its smallest height.
     */
    var fitHeight = 0

    /** The layout of the last measure. */
    var grid = ToolsGrid(columns = 1, rows = 0, tileHeight = 0)
        private set

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val innerWidth = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val innerHeight = (fitHeight - paddingTop - paddingBottom).coerceAtLeast(0)
        val count = childCount
        // In sp: a larger font makes the labels wider, so fewer tiles go across and words stay whole.
        val minTileWidth = (ToolsGrid.MIN_TILE_WIDTH_SP * resources.displayMetrics.density * resources.configuration.fontScale).toInt()
        val columns = ToolsGrid.columns(count, innerWidth, minTileWidth)
        // The height a tile's content needs at this width: a label on two lines or in a large font
        // makes the rows taller than the usual smallest height.
        val narrowest = MeasureSpec.makeMeasureSpec(innerWidth / columns, MeasureSpec.EXACTLY)
        val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var content = 0
        for (i in 0 until count) {
            val tile = getChildAt(i)
            tile.measure(narrowest, unbounded)
            content = maxOf(content, tile.measuredHeight)
        }
        grid = ToolsGrid.of(
            count = count,
            width = innerWidth,
            height = innerHeight,
            minTileWidth = minTileWidth,
            minTileHeight = maxOf(dp(ToolsGrid.MIN_TILE_HEIGHT_DP), content),
            maxTileHeight = dp(ToolsGrid.MAX_TILE_HEIGHT_DP),
        )
        val tall = MeasureSpec.makeMeasureSpec(grid.tileHeight, MeasureSpec.EXACTLY)
        for (i in 0 until count) {
            val column = i % columns
            val cellWidth = edge(innerWidth, column + 1, columns) - edge(innerWidth, column, columns)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY), tall)
        }
        setMeasuredDimension(width, grid.height + paddingTop + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val innerWidth = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val columns = grid.columns
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (i in 0 until childCount) {
            val column = i % columns
            // Right to left, the first tile of a row is at the right, as the rows read.
            val place = if (rtl) columns - 1 - column else column
            val left = paddingLeft + edge(innerWidth, place, columns)
            val top = paddingTop + (i / columns) * grid.tileHeight
            getChildAt(i).layout(left, top, paddingLeft + edge(innerWidth, place + 1, columns), top + grid.tileHeight)
        }
    }

    /** Where column [index] of [columns] starts across [innerWidth]: equal shares, the rounding spread over them. */
    private fun edge(innerWidth: Int, index: Int, columns: Int) = innerWidth * index / columns

    private fun dp(v: Int) = (resources.displayMetrics.density * v).toInt()
}
