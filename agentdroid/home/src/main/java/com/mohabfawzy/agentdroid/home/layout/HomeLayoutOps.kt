package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout

// Folders ----------------------------------------------------------------------

/**
 * Drops [dragged] onto the app entry [targetEntryId]: the folder takes the
 * target's cell and the dragged app's own grid entry goes. Folder keys are
 * `[target, dragged]`. Unchanged when the target is missing or not an app, or
 * when both are the same app.
 */
fun HomeLayout.createFolder(dragged: HomeItem.App, targetEntryId: String, folderId: String, label: String): HomeLayout {
    val target = grid.firstOrNull { it.id == targetEntryId } ?: return this
    val targetApp = target.item as? HomeItem.App ?: return this
    if (targetApp.key == dragged.key) return this
    val newGrid = grid
        .filterNot { it.id != targetEntryId && it.item == dragged }
        .map { if (it.id == targetEntryId) it.copy(item = HomeItem.Folder(folderId)) else it }
    return copy(
        grid = newGrid,
        folders = folders + FolderEntry(folderId, label, listOf(targetApp.key, dragged.key)),
    )
}

/** Moves an app into a folder. Its own grid entry (if it has one) goes. */
fun HomeLayout.addToFolder(key: String, folderId: String): HomeLayout {
    val folder = folders.firstOrNull { it.id == folderId } ?: return this
    return copy(
        grid = grid.filterNot { it.item == HomeItem.App(key) },
        folders = folders.map {
            if (it.id == folderId && key !in it.keys) folder.copy(keys = folder.keys + key) else it
        },
    )
}

/**
 * Takes an app out of a folder and puts it in the first free cell. A folder left
 * with one app dissolves into that app at the folder's cell. Unchanged when the
 * app is not in the folder or there is no free cell.
 */
fun HomeLayout.takeOutOfFolder(folderId: String, key: String, pages: Int, size: GridSize, newId: String): HomeLayout {
    val folder = folders.firstOrNull { it.id == folderId } ?: return this
    if (key !in folder.keys) return this
    val without = withFolderKeys(folderId, folder.keys - key)
    val placed = without.addApp(key, pages, size, newId) ?: return this
    return placed
}

fun HomeLayout.renameFolder(folderId: String, label: String): HomeLayout =
    copy(folders = folders.map { if (it.id == folderId) it.copy(label = label) else it })

/**
 * Replaces a folder's keys. With one key left the folder dissolves into a plain
 * app where it was (grid or dock); with none it disappears.
 */
private fun HomeLayout.withFolderKeys(folderId: String, keys: List<String>): HomeLayout {
    if (keys.size >= 2) {
        return copy(folders = folders.map { if (it.id == folderId) it.copy(keys = keys) else it })
    }
    val ref = HomeItem.Folder(folderId)
    val only = keys.singleOrNull()?.let { HomeItem.App(it) }
    return copy(
        folders = folders.filterNot { it.id == folderId },
        grid = grid.mapNotNull { e ->
            when {
                e.item != ref -> e
                only != null -> e.copy(item = only)
                else -> null
            }
        },
        dock = dock.mapNotNull { e ->
            when {
                e.item != ref -> e
                only != null -> e.copy(item = only)
                else -> null
            }
        },
    )
}

// Dock, Today, removal ---------------------------------------------------------

/** Sets or (with null) clears a dock slot. Only apps and folders may live there. */
fun HomeLayout.setDock(position: Int, item: HomeItem?): HomeLayout {
    if (position < 0) return this
    if (item is HomeItem.Stack) return this
    val replaced = (dock.firstOrNull { it.position == position }?.item as? HomeItem.Folder)?.folderId
    val rest = dock.filterNot { it.position == position }
    val next = if (item == null) rest else (rest + DockEntry(position, item)).sortedBy { it.position }
    return copy(dock = next).dropIfUnreferenced(replaced)
}

/** The folder IDs that a grid entry or a dock slot points at. */
private fun HomeLayout.referencedFolderIds(): Set<String> = buildSet {
    grid.forEach { (it.item as? HomeItem.Folder)?.let { f -> add(f.folderId) } }
    dock.forEach { (it.item as? HomeItem.Folder)?.let { f -> add(f.folderId) } }
}

/** A folder record lives while any grid entry or dock slot references it. */
private fun HomeLayout.dropIfUnreferenced(folderId: String?): HomeLayout =
    if (folderId == null || folderId in referencedFolderIds()) this
    else copy(folders = folders.filterNot { it.id == folderId })

/** Appends a widget stack at the bottom of Today. */
fun HomeLayout.addTodayStack(stackId: String): HomeLayout = copy(today = today + stackId)

/** Moves a Today stack up (negative) or down (positive), stopping at the ends. */
fun HomeLayout.moveToday(stackId: String, delta: Int): HomeLayout {
    val from = today.indexOf(stackId)
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, today.lastIndex)
    if (to == from) return this
    val list = today.toMutableList()
    list.removeAt(from)
    list.add(to, stackId)
    return copy(today = list)
}

/**
 * Removes a grid entry. A folder's record goes with its last reference: it stays
 * while a dock slot (or another grid entry) still points at it.
 */
fun HomeLayout.removeGridEntry(id: String): HomeLayout {
    val entry = grid.firstOrNull { it.id == id } ?: return this
    val folderId = (entry.item as? HomeItem.Folder)?.folderId
    return copy(grid = grid.filterNot { it.id == id }).dropIfUnreferenced(folderId)
}

fun HomeLayout.removeTodayStack(stackId: String): HomeLayout = copy(today = today - stackId)

// Pruning ----------------------------------------------------------------------

/**
 * Removes every main-profile app that [isGone] from the dock, the grid and the
 * folders. A folder left with one app dissolves into a plain app at its cell; one
 * left with none is removed. Other-profile keys are never touched: a locked Private
 * Space or a paused work profile must not lose its icons.
 *
 * This is pure. The caller must check [shouldPrune] first, so an app list that has
 * not loaded yet never wipes the layout.
 */
fun HomeLayout.prune(isGone: (key: String) -> Boolean): HomeLayout {
    fun doomed(key: String) = AppKeys.isMainProfile(key) && isGone(key)

    var result = copy(
        dock = dock.filterNot { (it.item as? HomeItem.App)?.key?.let(::doomed) == true },
        grid = grid.filterNot { (it.item as? HomeItem.App)?.key?.let(::doomed) == true },
    )
    for (folder in folders) {
        val kept = folder.keys.filterNot(::doomed)
        if (kept.size != folder.keys.size) result = result.withFolderKeys(folder.id, kept)
    }
    return result
}

/** Pruning is only safe once the app list has loaded with something in it. */
fun shouldPrune(loadedAppCount: Int): Boolean = loadedAppCount > 0

// Queries ----------------------------------------------------------------------

/** Every app key placed anywhere: the dock, the grid and the folders something points at. */
fun HomeLayout.keysInUse(): Set<String> = buildSet {
    dock.forEach { (it.item as? HomeItem.App)?.let { app -> add(app.key) } }
    grid.forEach { (it.item as? HomeItem.App)?.let { app -> add(app.key) } }
    val referenced = referencedFolderIds()
    folders.filter { it.id in referenced }.forEach { addAll(it.keys) }
}

/**
 * The layout as Home draws it while removals are held: without the grid entries whose IDs
 * are in [hidden] and the dock slots named `"dock:<position>"` there (the undo queue's
 * hidden keys). Folders only those entries pointed at drop out of [keysInUse] with them.
 */
fun HomeLayout.withoutHeld(hidden: Set<String>): HomeLayout =
    if (hidden.isEmpty()) this
    else copy(
        dock = dock.filterNot { "dock:${it.position}" in hidden },
        grid = grid.filterNot { it.id in hidden },
    )

/** Every stack ID: those on Today and those on Your apps pages. */
fun HomeLayout.stackIds(): Set<String> = buildSet {
    addAll(today)
    grid.forEach { (it.item as? HomeItem.Stack)?.let { stack -> add(stack.stackId) } }
}
