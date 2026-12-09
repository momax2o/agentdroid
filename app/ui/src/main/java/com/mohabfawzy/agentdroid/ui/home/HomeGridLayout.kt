package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedEntry
import de.mm20.launcher2.search.Application
import kotlin.math.roundToInt

/**
 * The Your apps cell grid: [size] equal cells filling the layout (the caller applies
 * the side padding), each entry in the block its `x`, `y`, `spanX` and `spanY` name.
 * [cellContent] is centred in its block and gets exactly that block's size to centre
 * in. Columns run from the start side, so they mirror in right-to-left. Entries
 * that do not fit the grid are not placed.
 *
 * With a [minCellHeight] the rows are never shorter than that: when the height the parent
 * gives is less than `rows * minCellHeight` the layout is taller than the parent (put it in a
 * vertical scroll), and [gridHeight] says by how much. With 0 the rows share the height given.
 *
 * Cell edges are rounded from the same fractions [cellAt] uses, so a point is always
 * in the cell that was drawn there.
 */
@Composable
fun HomeGridLayout(
    size: GridSize,
    entries: List<ResolvedEntry<Application>>,
    modifier: Modifier = Modifier,
    minCellHeight: Dp = 0.dp,
    cellContent: @Composable (ResolvedEntry<Application>) -> Unit,
) {
    Layout(
        content = {
            entries.forEach { resolved ->
                key(resolved.entry.id) {
                    Box(contentAlignment = Alignment.Center) { cellContent(resolved) }
                }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val available = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        val height = gridHeight(available, size.rows, minCellHeight.roundToPx())
        val placeables = measurables.mapIndexed { index, measurable ->
            val e = entries[index].entry
            val fits = e.x >= 0 && e.y >= 0 && e.spanX >= 1 && e.spanY >= 1 &&
                e.x + e.spanX <= size.columns && e.y + e.spanY <= size.rows
            if (!fits) return@mapIndexed null
            val left = edge(e.x, width, size.columns)
            val top = edge(e.y, height, size.rows)
            val blockWidth = edge(e.x + e.spanX, width, size.columns) - left
            val blockHeight = edge(e.y + e.spanY, height, size.rows) - top
            val placeable = measurable.measure(Constraints.fixed(blockWidth, blockHeight))
            Triple(placeable, left, top)
        }
        layout(width, height) {
            placeables.forEach { cell -> cell?.let { (placeable, left, top) -> placeable.placeRelative(left, top) } }
        }
    }
}

/**
 * The grid's height: [available] (the 6 rows share it) unless that leaves a row shorter than
 * [minCell], then `rows * minCell`. The one place that decides, so drawing, [cellAt],
 * [isEmptyAtPage] and the widget adder's cell height all agree.
 */
internal fun gridHeight(available: Int, rows: Int, minCell: Int): Int = maxOf(available, rows * minCell)

private fun edge(index: Int, total: Int, count: Int): Int = (index.toLong() * total / count).toInt()

/**
 * The grid cell (column, row) under [offset], where [offset] is relative to the grid's
 * top start corner in layout coordinates (x grows to the right) and [layoutSize] is the
 * grid's size. Null outside the grid. Column 0 is on the right in right-to-left.
 */
fun cellAt(
    offset: Offset,
    layoutSize: IntSize,
    size: GridSize,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): Pair<Int, Int>? {
    if (layoutSize.width <= 0 || layoutSize.height <= 0) return null
    if (offset.x < 0f || offset.y < 0f) return null
    if (offset.x >= layoutSize.width || offset.y >= layoutSize.height) return null
    val column = (offset.x * size.columns / layoutSize.width).toInt().coerceIn(0, size.columns - 1)
    val row = (offset.y * size.rows / layoutSize.height).toInt().coerceIn(0, size.rows - 1)
    val x = if (layoutDirection == LayoutDirection.Rtl) size.columns - 1 - column else column
    return x to row
}

/**
 * True when no entry of [occupied] covers the cell under [offset]; outside the grid
 * counts as empty. Pass `ResolvedHome.occupiedOn(page)`, so a cell whose app does not
 * resolve (a locked Private Space) still counts as taken.
 */
fun isEmptyAt(
    offset: Offset,
    layoutSize: IntSize,
    size: GridSize,
    occupied: List<GridEntry>,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): Boolean {
    val (x, y) = cellAt(offset, layoutSize, size, layoutDirection) ?: return true
    return occupied.none { x in it.x until it.x + it.spanX && y in it.y until it.y + it.spanY }
}

/**
 * [isEmptyAt] for a touch on a whole Your apps page. [offset] is relative to the page's
 * top-left corner, [pageSize] is the page's size, [insets] are the physical paddings
 * around the grid (system insets plus the 16dp side padding). The offset is made
 * relative to the padded grid first, as [cellAt] requires; a touch in the padding is empty.
 *
 * For the scrolling landscape grid, [minCellHeight] is the row floor [HomeGridLayout] was
 * given (px) and [scrollY] how far the grid is scrolled (px): the touch is then looked up in
 * the taller grid, `scrollY` further down. Both default to 0, the portrait behaviour.
 */
fun isEmptyAtPage(
    offset: Offset,
    pageSize: IntSize,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
    size: GridSize,
    occupied: List<GridEntry>,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    minCellHeight: Int = 0,
    scrollY: Int = 0,
): Boolean {
    val viewportHeight = pageSize.height - top - bottom
    // Below the visible part of the grid is padding (and the chrome), not a cell.
    if (offset.y - top >= viewportHeight) return true
    val grid = IntSize(pageSize.width - left - right, gridHeight(viewportHeight, size.rows, minCellHeight))
    return isEmptyAt(Offset(offset.x - left, offset.y - top + scrollY), grid, size, occupied, layoutDirection)
}
