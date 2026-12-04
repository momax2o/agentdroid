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

/** What can be drawn: [dock] by position, [grid] in layout order. */
data class ResolvedHome<T>(val dock: Map<Int, ResolvedItem<T>>, val grid: List<ResolvedEntry<T>>)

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
    val resolvedGrid = grid.mapNotNull { e -> resolveItem(e.item)?.let { ResolvedEntry(e, it) } }
    return ResolvedHome(resolvedDock, resolvedGrid)
}
