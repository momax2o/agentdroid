package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout

data class Cell(val page: Int, val x: Int, val y: Int)

data class GridSize(val columns: Int = 4, val rows: Int = 6)

/** The entry covering this cell, if any (an entry covers `spanX` by `spanY` cells). */
fun HomeLayout.entryAt(page: Int, x: Int, y: Int): GridEntry? =
    grid.firstOrNull { it.page == page && x in it.x until it.x + it.spanX && y in it.y until it.y + it.spanY }

/** Whether a `spanX` by `spanY` block fits at (x, y) on [page], ignoring the entry [ignoringId]. */
fun HomeLayout.isFree(
    page: Int,
    x: Int,
    y: Int,
    spanX: Int,
    spanY: Int,
    size: GridSize,
    ignoringId: String? = null,
): Boolean {
    if (page < 0 || x < 0 || y < 0 || spanX < 1 || spanY < 1) return false
    if (x + spanX > size.columns || y + spanY > size.rows) return false
    return grid.none { e ->
        e.id != ignoringId && e.page == page &&
            x < e.x + e.spanX && e.x < x + spanX &&
            y < e.y + e.spanY && e.y < y + spanY
    }
}

/** The first free block, row by row on page 0, then page 1, and so on. */
fun HomeLayout.firstFree(pages: Int, size: GridSize, spanX: Int = 1, spanY: Int = 1): Cell? {
    for (page in 0 until pages) {
        for (y in 0..size.rows - spanY) {
            for (x in 0..size.columns - spanX) {
                if (isFree(page, x, y, spanX, spanY, size)) return Cell(page, x, y)
            }
        }
    }
    return null
}

/** Puts an app in the first free cell. Null when every page is full. */
fun HomeLayout.addApp(key: String, pages: Int, size: GridSize, newId: String): HomeLayout? {
    val cell = firstFree(pages, size) ?: return null
    return copy(grid = grid + GridEntry(newId, cell.page, cell.x, cell.y, item = HomeItem.App(key)))
}

/**
 * Puts a widget stack on [page]: all columns wide and [spanY] rows tall, at the
 * first row with room. Null when the page has no such room.
 */
fun HomeLayout.addGridStack(stackId: String, page: Int, spanY: Int, size: GridSize, newId: String): HomeLayout? {
    for (y in 0..size.rows - spanY) {
        if (isFree(page, 0, y, size.columns, spanY, size)) {
            val entry = GridEntry(newId, page, 0, y, size.columns, spanY, HomeItem.Stack(stackId))
            return copy(grid = grid + entry)
        }
    }
    return null
}

/** Moves an entry to [to]. Unchanged when the entry is unknown or the target block is not free. */
fun HomeLayout.move(entryId: String, to: Cell, size: GridSize): HomeLayout {
    val entry = grid.firstOrNull { it.id == entryId } ?: return this
    if (!isFree(to.page, to.x, to.y, entry.spanX, entry.spanY, size, ignoringId = entryId)) return this
    return copy(grid = grid.map { if (it.id == entryId) it.copy(page = to.page, x = to.x, y = to.y) else it })
}

/**
 * Moves an entry to the first free block of [page] that fits its span ("Move to Your apps N").
 * Null when the entry is unknown or the page has no such room; unchanged when it is already there.
 */
fun HomeLayout.moveToPage(entryId: String, page: Int, size: GridSize): HomeLayout? {
    val entry = grid.firstOrNull { it.id == entryId } ?: return null
    if (entry.page == page) return this
    for (y in 0..size.rows - entry.spanY) {
        for (x in 0..size.columns - entry.spanX) {
            if (isFree(page, x, y, entry.spanX, entry.spanY, size)) {
                return copy(grid = grid.map { if (it.id == entryId) it.copy(page = page, x = x, y = y) else it })
            }
        }
    }
    return null
}
