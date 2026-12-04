package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Task 7's resolver rules, one test each, plus `apply` and [EdgeFlip]. */
class DragResolverTest {
    private val size = GridSize()

    private fun key(id: String) = "app://$id:$id.Main"
    private fun app(id: String, x: Int, y: Int, page: Int = 0) = GridEntry(id, page, x, y, item = HomeItem.App(key(id)))
    private fun folder(id: String, folderId: String, x: Int, y: Int) = GridEntry(id, 0, x, y, item = HomeItem.Folder(folderId))
    private fun stack(id: String, y: Int, spanY: Int) = GridEntry(id, 0, 0, y, 4, spanY, HomeItem.Stack("st-$id"))

    /** IDs "n1", "n2", ... in order. */
    private fun ids(): () -> String {
        var n = 0
        return { "n${++n}" }
    }

    private fun HomeLayout.drop(source: DragSource, target: DropTarget, label: String = "Folder"): Pair<DropResult, HomeLayout> {
        val result = DragResolver.resolve(source, target, this, size)
        return result to apply(result, size, ids(), label)
    }

    private fun GridEntry.cell() = Cell(page, x, y)

    @Test
    fun appOntoFreeCellMoves() {
        val layout = HomeLayout(grid = listOf(app("a", 0, 0), app("b", 1, 0)))
        val (result, applied) = layout.drop(DragSource.Grid("a"), DropTarget.Cell(1, 2, 3))
        assertEquals(DropResult.Move("a", Cell(1, 2, 3)), result)
        assertEquals(Cell(1, 2, 3), applied.grid.first { it.id == "a" }.cell())
        assertEquals(layout.grid[1], applied.grid.first { it.id == "b" })
    }

    @Test
    fun appOntoAppMakesFolder() {
        val layout = HomeLayout(grid = listOf(app("a", 0, 0), app("b", 2, 1)))
        val (result, applied) = layout.drop(DragSource.Grid("a"), DropTarget.Cell(0, 2, 1))
        assertEquals(DropResult.CreateFolder(key("a"), DragSource.Grid("a"), "b"), result)
        // The folder takes the target's cell; the dragged app's own entry goes.
        assertEquals(listOf(GridEntry("b", 0, 2, 1, item = HomeItem.Folder("n1"))), applied.grid)
        assertEquals(listOf(FolderEntry("n1", "Folder", listOf(key("b"), key("a")))), applied.folders)
    }

    @Test
    fun appOntoFolderAdds() {
        val layout = HomeLayout(
            grid = listOf(app("a", 0, 0), folder("fe", "f1", 3, 5)),
            folders = listOf(FolderEntry("f1", "Work", listOf(key("x"), key("y")))),
        )
        val (result, applied) = layout.drop(DragSource.Grid("a"), DropTarget.Cell(0, 3, 5))
        assertEquals(DropResult.AddToFolder(key("a"), DragSource.Grid("a"), "f1"), result)
        assertEquals(listOf(folder("fe", "f1", 3, 5)), applied.grid)
        assertEquals(listOf(key("x"), key("y"), key("a")), applied.folders.single().keys)
    }

    @Test
    fun folderOntoAppSnapsBack() {
        val layout = HomeLayout(
            grid = listOf(folder("fe", "f1", 0, 0), app("a", 1, 0), folder("fe2", "f2", 2, 0)),
            folders = listOf(
                FolderEntry("f1", "One", listOf(key("x"), key("y"))),
                FolderEntry("f2", "Two", listOf(key("p"), key("q"))),
            ),
        )
        // Folders don't nest: onto an app or another folder, the folder goes back.
        val (ontoApp, applied) = layout.drop(DragSource.Grid("fe"), DropTarget.Cell(0, 1, 0))
        assertEquals(DropResult.SnapBack, ontoApp)
        assertEquals(layout, applied)
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("fe"), DropTarget.Cell(0, 2, 0), layout, size))
        // Onto a free cell it moves like an app.
        assertEquals(
            DropResult.Move("fe", Cell(0, 3, 3)),
            DragResolver.resolve(DragSource.Grid("fe"), DropTarget.Cell(0, 3, 3), layout, size),
        )
    }

    @Test
    fun stackNeedsFullRows() {
        val layout = HomeLayout(grid = listOf(stack("s", y = 0, spanY = 2), app("a", 1, 4)))
        // Rows 3 and 4: the app at (1, 4) is in the way.
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.Cell(0, 2, 3), layout, size))
        // Rows 4 and 5: still in the way; row 5 and beyond: off the grid.
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.Cell(0, 0, 4), layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.Cell(0, 0, 5), layout, size))
        // Rows 1 and 2 overlap only the stack itself: it moves, always all 4 columns wide.
        val (result, applied) = layout.drop(DragSource.Grid("s"), DropTarget.Cell(0, 3, 1))
        assertEquals(DropResult.Move("s", Cell(0, 0, 1)), result)
        assertEquals(GridEntry("s", 0, 0, 1, 4, 2, HomeItem.Stack("st-s")), applied.grid.first { it.id == "s" })
        // Onto another page with room.
        assertEquals(
            DropResult.Move("s", Cell(1, 0, 4)),
            DragResolver.resolve(DragSource.Grid("s"), DropTarget.Cell(1, 2, 4), layout, size),
        )
    }

    @Test
    fun stackOntoDockSnapsBack() {
        val layout = HomeLayout(grid = listOf(stack("s", y = 0, spanY = 2)), dock = listOf(DockEntry(0, HomeItem.App(key("d")))))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.DockSlot(0), layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.DockSlot(1), layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("s"), DropTarget.Orb, layout, size))
    }

    @Test
    fun dockSwapPutsOldItemInVacatedCell() {
        val layout = HomeLayout(
            grid = listOf(app("a", 2, 3, page = 1)),
            dock = listOf(DockEntry(0, HomeItem.App(key("d"))), DockEntry(1, HomeItem.Folder("f1"))),
            folders = listOf(FolderEntry("f1", "Tools", listOf(key("x"), key("y")))),
        )
        val (result, applied) = layout.drop(DragSource.Grid("a"), DropTarget.DockSlot(0))
        assertEquals(DropResult.ToDock(DragSource.Grid("a"), 0), result)
        assertEquals(DockEntry(0, HomeItem.App(key("a"))), applied.dock.first { it.position == 0 })
        assertEquals(listOf(GridEntry("n1", 1, 2, 3, item = HomeItem.App(key("d")))), applied.grid)

        // A folder slot swapped out keeps its record: the grid now points at it.
        val (_, folderOut) = layout.drop(DragSource.Grid("a"), DropTarget.DockSlot(1))
        assertEquals(HomeItem.Folder("f1"), folderOut.grid.single().item)
        assertEquals(layout.folders, folderOut.folders)

        // Onto an empty slot: the cell is simply vacated.
        val (_, intoEmpty) = layout.drop(DragSource.Grid("a"), DropTarget.DockSlot(2))
        assertEquals(emptyList<GridEntry>(), intoEmpty.grid)
        assertEquals(HomeItem.App(key("a")), intoEmpty.dock.first { it.position == 2 }.item)

        // Dock to dock: the two slots swap, and the folder record survives.
        val (dockSwap, swapped) = layout.drop(DragSource.Dock(1), DropTarget.DockSlot(0))
        assertEquals(DropResult.ToDock(DragSource.Dock(1), 0), dockSwap)
        assertEquals(
            listOf(DockEntry(0, HomeItem.Folder("f1")), DockEntry(1, HomeItem.App(key("d")))),
            swapped.dock,
        )
        assertEquals(layout.folders, swapped.folders)
        // Onto its own slot: nothing to do.
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Dock(1), DropTarget.DockSlot(1), layout, size))
    }

    @Test
    fun ontoOrbSnapsBack() {
        val layout = HomeLayout(grid = listOf(app("a", 0, 0)), dock = listOf(DockEntry(0, HomeItem.App(key("d")))))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("a"), DropTarget.Orb, layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Dock(0), DropTarget.Orb, layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("a"), DropTarget.Nowhere, layout, size))
        // Onto its own cell, or an unknown source: back where it was.
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("a"), DropTarget.Cell(0, 0, 0), layout, size))
        assertEquals(DropResult.SnapBack, DragResolver.resolve(DragSource.Grid("nope"), DropTarget.Cell(0, 1, 1), layout, size))
    }

    @Test
    fun removeZoneRemoves() {
        val layout = HomeLayout(grid = listOf(app("a", 0, 0)), dock = listOf(DockEntry(0, HomeItem.App(key("d")))))
        val (result, applied) = layout.drop(DragSource.Grid("a"), DropTarget.Remove)
        assertEquals(DropResult.Remove(DragSource.Grid("a")), result)
        // `apply` never removes: removal is RemovalActions' job, held with Undo.
        assertSame(layout, applied)
        assertEquals(DropResult.Remove(DragSource.Dock(0)), DragResolver.resolve(DragSource.Dock(0), DropTarget.Remove, layout, size))
    }

    @Test
    fun dockToGridFreesSlot() {
        val layout = HomeLayout(
            grid = listOf(app("b", 3, 3)),
            dock = listOf(DockEntry(0, HomeItem.App(key("c"))), DockEntry(1, HomeItem.App(key("d")))),
        )
        val (result, applied) = layout.drop(DragSource.Dock(1), DropTarget.Cell(0, 1, 1))
        assertEquals(DropResult.FromDock(1, Cell(0, 1, 1)), result)
        assertNull(applied.dock.firstOrNull { it.position == 1 })
        assertEquals(GridEntry("n1", 0, 1, 1, item = HomeItem.App(key("d"))), applied.grid.first { it.id == "n1" })

        // A dock app onto a grid app makes a folder there, and frees the slot too.
        val (folderResult, folded) = layout.drop(DragSource.Dock(1), DropTarget.Cell(0, 3, 3))
        assertEquals(DropResult.CreateFolder(key("d"), DragSource.Dock(1), "b"), folderResult)
        assertEquals(listOf(DockEntry(0, HomeItem.App(key("c")))), folded.dock)
        assertEquals(listOf(key("b"), key("d")), folded.folders.single().keys)
    }

    @Test
    fun applyCreateFolderUsesLabel() {
        val layout = HomeLayout(grid = listOf(app("a", 0, 0), app("b", 1, 0)))
        val (_, applied) = layout.drop(DragSource.Grid("a"), DropTarget.Cell(0, 1, 0), label = "Ordner")
        assertEquals(FolderEntry("n1", "Ordner", listOf(key("b"), key("a"))), applied.folders.single())
    }

    // --- EdgeFlip ---

    private val density = 2f // EDGE_DP of 24 is 48px
    private val width = 720f

    @Test
    fun edgeHeldFlips() {
        assertEquals(-1, EdgeFlip.shouldFlip(xPx = 10f, widthPx = width, density = density, heldMs = EdgeFlip.HOLD_MS))
        assertEquals(1, EdgeFlip.shouldFlip(xPx = 700f, widthPx = width, density = density, heldMs = 900L))
        // Past the pager's edge (the margin around the shrunk pager) still counts.
        assertEquals(-1, EdgeFlip.shouldFlip(xPx = -20f, widthPx = width, density = density, heldMs = 600L))
    }

    @Test
    fun edgeBriefDoesNot() {
        assertEquals(0, EdgeFlip.shouldFlip(xPx = 10f, widthPx = width, density = density, heldMs = EdgeFlip.HOLD_MS - 1))
        assertEquals(0, EdgeFlip.shouldFlip(xPx = 700f, widthPx = width, density = density, heldMs = 0L))
        // Held long, but away from the edges.
        assertEquals(0, EdgeFlip.shouldFlip(xPx = 360f, widthPx = width, density = density, heldMs = 5_000L))
        assertEquals(0, EdgeFlip.shouldFlip(xPx = 49f, widthPx = width, density = density, heldMs = 5_000L))
    }

    @Test
    fun rtlStillUsesPhysicalEdge() {
        // There is no layout direction here: −1 is always the left edge and +1 the right one.
        // The caller turns that into a page; the pager runs right to left in RTL, so the
        // left edge then means the next page.
        assertEquals(-1, EdgeFlip.shouldFlip(xPx = 0f, widthPx = width, density = density, heldMs = 600L))
        assertEquals(1, EdgeFlip.shouldFlip(xPx = width, widthPx = width, density = density, heldMs = 600L))
    }
}
