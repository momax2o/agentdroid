package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout

sealed interface ResolvedItem<out T> {
    data class App<T>(val key: String, val app: T) : ResolvedItem<T>
    data class Folder<T>(val folder: FolderEntry, val apps: List<T>) : ResolvedItem<T>
    data class Stack(val stackId: String) : ResolvedItem<Nothing>
}

data class ResolvedEntry<T>(val entry: GridEntry, val item: ResolvedItem<T>)

/**
 * What can be drawn: [dock] by position, [grid] in layout order. [unresolved] holds
 * the grid entries that could not be resolved: they draw nothing but keep their cells.
 */
data class ResolvedHome<T>(
    val dock: Map<Int, ResolvedItem<T>>,
    val grid: List<ResolvedEntry<T>>,
    val unresolved: List<GridEntry> = emptyList(),
) {
    /** Every grid entry of [page], drawn or not: the cells that are taken. */
    fun occupiedOn(page: Int): List<GridEntry> =
        (grid.map { it.entry } + unresolved).filter { it.page == page }

    /**
     * The cells of [page] where a long press on empty space must NOT open edit mode even if
     * nothing consumed it: widget stacks (their widgets own the touch) and entries that draw
     * nothing. An app or a folder is not listed: its tile consumes the press where it is
     * clickable, so the gap between an icon and its cell edge counts as empty space.
     */
    fun untouchableOn(page: Int): List<GridEntry> =
        (grid.filter { it.item is ResolvedItem.Stack }.map { it.entry } + unresolved).filter { it.page == page }
}

/**
 * Looks every key up with [lookup]. Keys that do not resolve (a locked Private Space,
 * a paused work profile) are skipped when drawing but stay in the layout, so they keep
 * their cell. A folder shows its resolvable apps; one with none is left out.
 */
fun <T> HomeLayout.resolve(lookup: (String) -> T?): ResolvedHome<T> {
    fun resolveItem(item: HomeItem): ResolvedItem<T>? = when (item) {
        is HomeItem.App -> lookup(item.key)?.let { ResolvedItem.App(item.key, it) }
        is HomeItem.Folder -> folders.firstOrNull { it.id == item.folderId }?.let { folder ->
            val apps = folder.keys.mapNotNull(lookup)
            if (apps.isEmpty()) null else ResolvedItem.Folder(folder, apps)
        }
        is HomeItem.Stack -> ResolvedItem.Stack(item.stackId)
    }

    val resolvedDock = buildMap {
        dock.forEach { e ->
            if (e.item is HomeItem.Stack) return@forEach // never drawn in the dock
            resolveItem(e.item)?.let { put(e.position, it) }
        }
    }
    val resolvedGrid = ArrayList<ResolvedEntry<T>>(grid.size)
    val unresolved = ArrayList<GridEntry>()
    grid.forEach { e ->
        val item = resolveItem(e.item)
        if (item != null) resolvedGrid += ResolvedEntry(e, item) else unresolved += e
    }
    return ResolvedHome(resolvedDock, resolvedGrid, unresolved)
}
