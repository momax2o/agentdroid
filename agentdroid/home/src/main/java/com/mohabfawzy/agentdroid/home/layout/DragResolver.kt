package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout

/** What is being dragged: a Your apps entry, or the item in a dock slot. */
sealed interface DragSource {
    data class Grid(val entryId: String) : DragSource
    data class Dock(val position: Int) : DragSource
}

/** Where it was let go. */
sealed interface DropTarget {
    /** A Your apps cell: page [page], column [x] (from the start side), row [y]. */
    data class Cell(val page: Int, val x: Int, val y: Int) : DropTarget
    data class DockSlot(val position: Int) : DropTarget
    data object Orb : DropTarget
    /** The top bar's remove zone (R32). */
    data object Remove : DropTarget
    data object Nowhere : DropTarget
}

/** What a drop does. [apply] carries out everything except [Remove], which is held with Undo. */
sealed interface DropResult {
    data class Move(val entryId: String, val to: Cell) : DropResult
    data class CreateFolder(val draggedKey: String, val source: DragSource, val targetEntryId: String) : DropResult
    data class AddToFolder(val draggedKey: String, val source: DragSource, val folderId: String) : DropResult
    /** Swaps with whatever the slot holds (see [apply]). */
    data class ToDock(val source: DragSource, val position: Int) : DropResult
    data class FromDock(val position: Int, val to: Cell) : DropResult
    data class Remove(val source: DragSource) : DropResult
    data object SnapBack : DropResult
}

/**
 * Task 7's drop rules (R11: apps, folders and stacks; folders don't nest; R28: no page is
 * ever made, so a cell's page is taken as given):
 *
 * - An app onto a free cell moves there (from the dock: [DropResult.FromDock]).
 * - An app onto an app makes a folder; onto a folder it joins it.
 * - A folder onto an app or a folder goes back: folders don't nest.
 * - A stack moves only if all `columns × spanY` cells from the row it is dropped on are free,
 *   ignoring itself; it never goes to the dock or the orb.
 * - An app or folder onto a dock slot goes there, swapping with what the slot held.
 * - The orb and nowhere send it back; the remove zone removes it.
 */
object DragResolver {
    fun resolve(source: DragSource, target: DropTarget, layout: HomeLayout, size: GridSize): DropResult {
        val dragged = layout.itemAt(source) ?: return DropResult.SnapBack
        return when (target) {
            DropTarget.Remove -> DropResult.Remove(source)
            DropTarget.Orb, DropTarget.Nowhere -> DropResult.SnapBack
            is DropTarget.DockSlot -> when {
                dragged is HomeItem.Stack -> DropResult.SnapBack
                source == DragSource.Dock(target.position) -> DropResult.SnapBack
                else -> DropResult.ToDock(source, target.position)
            }
            is DropTarget.Cell -> ontoCell(source, dragged, target, layout, size)
        }
    }

    private fun ontoCell(
        source: DragSource,
        dragged: HomeItem,
        target: DropTarget.Cell,
        layout: HomeLayout,
        size: GridSize,
    ): DropResult {
        if (target.page < 0) return DropResult.SnapBack
        val ownId = (source as? DragSource.Grid)?.entryId

        if (dragged is HomeItem.Stack) {
            val entry = layout.grid.firstOrNull { it.id == ownId } ?: return DropResult.SnapBack
            val free = layout.isFree(target.page, 0, target.y, size.columns, entry.spanY, size, ignoringId = entry.id)
            return if (free) DropResult.Move(entry.id, Cell(target.page, 0, target.y)) else DropResult.SnapBack
        }

        if (target.x !in 0 until size.columns || target.y !in 0 until size.rows) return DropResult.SnapBack
        val to = Cell(target.page, target.x, target.y)
        val occupant = layout.entryAt(target.page, target.x, target.y)
            ?: return when (source) {
                is DragSource.Grid -> DropResult.Move(source.entryId, to)
                is DragSource.Dock -> DropResult.FromDock(source.position, to)
            }
        if (occupant.id == ownId) return DropResult.SnapBack
        // Folders don't nest, and nothing lands on a stack.
        val draggedKey = (dragged as? HomeItem.App)?.key ?: return DropResult.SnapBack
        return when (val under = occupant.item) {
            is HomeItem.App ->
                if (under.key == draggedKey) DropResult.SnapBack
                else DropResult.CreateFolder(draggedKey, source, occupant.id)
            is HomeItem.Folder -> {
                val folder = layout.folders.firstOrNull { it.id == under.folderId }
                if (folder == null || draggedKey in folder.keys) DropResult.SnapBack
                else DropResult.AddToFolder(draggedKey, source, folder.id)
            }
            is HomeItem.Stack -> DropResult.SnapBack
        }
    }
}

private fun HomeLayout.itemAt(source: DragSource): HomeItem? = when (source) {
    is DragSource.Grid -> grid.firstOrNull { it.id == source.entryId }?.item
    is DragSource.Dock -> dock.firstOrNull { it.position == source.position }?.item
}

/** The layout without the dragged item's own place: its grid entry, or its dock slot. */
private fun HomeLayout.withoutSource(source: DragSource): HomeLayout = when (source) {
    is DragSource.Grid -> copy(grid = grid.filterNot { it.id == source.entryId })
    is DragSource.Dock -> copy(dock = dock.filterNot { it.position == source.position })
}

/**
 * Carries out [result]: everything except [DropResult.Remove] (removals are held with Undo by
 * `RemovalActions`) and [DropResult.SnapBack], which leave the layout as it is. [newId] names
 * any new grid entry or folder; a new folder is called [folderLabel]. A result that no longer
 * fits the layout (its source or target has gone) changes nothing.
 */
fun HomeLayout.apply(result: DropResult, size: GridSize, newId: () -> String, folderLabel: String): HomeLayout =
    when (result) {
        is DropResult.Move -> move(result.entryId, result.to, size)
        is DropResult.CreateFolder -> {
            val target = grid.firstOrNull { it.id == result.targetEntryId }
            if (target?.item !is HomeItem.App || itemAt(result.source) != HomeItem.App(result.draggedKey)) this
            else withoutSource(result.source).createFolder(HomeItem.App(result.draggedKey), target.id, newId(), folderLabel)
        }
        is DropResult.AddToFolder ->
            if (itemAt(result.source) != HomeItem.App(result.draggedKey) || folders.none { it.id == result.folderId }) this
            else withoutSource(result.source).addToFolder(result.draggedKey, result.folderId)
        is DropResult.ToDock -> toDock(result.source, result.position, newId)
        is DropResult.FromDock -> {
            val item = dock.firstOrNull { it.position == result.position }?.item
            val to = result.to
            if (item == null || !isFree(to.page, to.x, to.y, 1, 1, size)) this
            else copy(
                dock = dock.filterNot { it.position == result.position },
                grid = grid + GridEntry(newId(), to.page, to.x, to.y, item = item),
            )
        }
        is DropResult.Remove, DropResult.SnapBack -> this
    }

/**
 * Puts the dragged app or folder in dock slot [position]. What the slot held goes where the
 * dragged item came from: the other dock slot, or (from the grid) a new entry in the vacated
 * cell. Built by hand rather than with `setDock`, so a folder record is never dropped while
 * it changes places.
 */
private fun HomeLayout.toDock(source: DragSource, position: Int, newId: () -> String): HomeLayout {
    val moving = itemAt(source) ?: return this
    if (moving is HomeItem.Stack || position < 0) return this
    val old = dock.firstOrNull { it.position == position }?.item
    return when (source) {
        is DragSource.Dock -> {
            if (source.position == position) return this
            val others = dock.filterNot { it.position == position || it.position == source.position }
            val swapped = listOfNotNull(DockEntry(position, moving), old?.let { DockEntry(source.position, it) })
            copy(dock = (others + swapped).sortedBy { it.position })
        }
        is DragSource.Grid -> {
            val entry = grid.first { it.id == source.entryId }
            val vacated = old?.let { GridEntry(newId(), entry.page, entry.x, entry.y, item = it) }
            copy(
                grid = grid.filterNot { it.id == entry.id } + listOfNotNull(vacated),
                dock = (dock.filterNot { it.position == position } + DockEntry(position, moving)).sortedBy { it.position },
            )
        }
    }
}

/**
 * Turning the page while dragging: holding within [EDGE_DP] of the pager's left or right edge
 * for [HOLD_MS] flips it. The edges are physical (−1 left, +1 right) whatever the layout
 * direction; the caller turns that into a page, since a right-to-left pager runs the other way.
 */
object EdgeFlip {
    const val EDGE_DP = 24
    const val HOLD_MS = 500L

    /**
     * −1 to flip towards the left edge, +1 towards the right one, else 0. [xPx] is the finger's
     * distance from the pager's left edge (negative or past [widthPx] outside it), [heldMs] how
     * long it has stayed at that edge.
     */
    fun shouldFlip(xPx: Float, widthPx: Float, density: Float, heldMs: Long): Int {
        if (heldMs < HOLD_MS || widthPx <= 0f) return 0
        val edge = EDGE_DP * density
        return when {
            xPx < edge -> -1
            xPx > widthPx - edge -> 1
            else -> 0
        }
    }
}
