package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutOpsTest {
    private val size = GridSize()

    private fun app(id: String, key: String, x: Int, y: Int, page: Int = 0) =
        GridEntry(id, page, x, y, item = HomeItem.App(key))

    private fun fullPage(): HomeLayout = HomeLayout(
        grid = (0 until 24).map { i -> app("e$i", "app://k$i:k$i.Main", i % 4, i / 4) },
    )

    // --- AppKeys ---

    @Test
    fun mainProfileKeyHasExactlyOneColonAfterScheme() {
        assertTrue(AppKeys.isMainProfile("app://com.whatsapp:com.whatsapp.Main"))
        assertFalse(AppKeys.isMainProfile("app://com.whatsapp:com.whatsapp.Main:11"))
        assertFalse(AppKeys.isMainProfile("app://com.whatsapp"))
        assertEquals("com.whatsapp", AppKeys.packageName("app://com.whatsapp:com.whatsapp.Main"))
        assertEquals("com.whatsapp", AppKeys.packageName("app://com.whatsapp:com.whatsapp.Main:11"))
        assertNull(AppKeys.packageName("contact://1"))
    }

    // --- placement ---

    @Test
    fun firstFreeIsRowMajor() {
        assertEquals(Cell(0, 0, 0), HomeLayout().firstFree(1, size))

        val twoInTopRow = HomeLayout(grid = listOf(app("a", "app://a:a", 0, 0), app("b", "app://b:b", 1, 0)))
        assertEquals(Cell(0, 2, 0), twoInTopRow.firstFree(1, size))

        // A hole in the top row is taken before the start of the next row.
        val hole = HomeLayout(grid = listOf(app("a", "app://a:a", 0, 0), app("c", "app://c:c", 2, 0)))
        assertEquals(Cell(0, 1, 0), hole.firstFree(1, size))

        // A full top row moves on to the next row, not the next column.
        val fullTopRow = HomeLayout(grid = (0 until 4).map { app("e$it", "app://k$it:k", it, 0) })
        assertEquals(Cell(0, 0, 1), fullTopRow.firstFree(1, size))

        // A full page moves on to the next page.
        assertEquals(Cell(1, 0, 0), fullPage().firstFree(2, size))
    }

    @Test
    fun addAppReturnsNullWhenFull() {
        val full = fullPage()
        assertNull(full.addApp("app://new:new.Main", pages = 1, size = size, newId = "n"))

        val added = full.addApp("app://new:new.Main", pages = 2, size = size, newId = "n")
        assertNotNull(added)
        val entry = added!!.grid.single { it.id == "n" }
        assertEquals(1, entry.page)
        assertEquals(0, entry.x)
        assertEquals(0, entry.y)
        assertEquals(HomeItem.App("app://new:new.Main"), entry.item)
    }

    @Test
    fun entryAtFindsTheSpanningEntry() {
        val stack = GridEntry("s", 0, 0, 1, spanX = 4, spanY = 2, item = HomeItem.Stack("st"))
        val layout = HomeLayout(grid = listOf(stack))
        assertEquals(stack, layout.entryAt(0, 3, 2))
        assertNull(layout.entryAt(0, 3, 3))
        assertNull(layout.entryAt(1, 3, 2))
    }

    @Test
    fun isFreeRejectsOutOfBoundsAndOverlaps() {
        val layout = HomeLayout(grid = listOf(app("a", "app://a:a", 1, 1)))
        assertFalse(layout.isFree(0, 1, 1, 1, 1, size))
        assertTrue(layout.isFree(0, 1, 1, 1, 1, size, ignoringId = "a"))
        assertFalse(layout.isFree(0, 4, 0, 1, 1, size))
        assertFalse(layout.isFree(0, 0, 6, 1, 1, size))
        assertFalse(layout.isFree(0, -1, 0, 1, 1, size))
        assertFalse(layout.isFree(0, 0, 0, 2, 2, size)) // would cover (1,1)
        assertTrue(layout.isFree(1, 1, 1, 1, 1, size)) // other page
    }

    @Test
    fun moveIntoOccupiedCellIsNoOp() {
        val layout = HomeLayout(
            grid = listOf(app("a", "app://a:a", 0, 0), app("b", "app://b:b", 1, 0)),
        )
        assertEquals(layout, layout.move("a", Cell(0, 1, 0), size))
        assertEquals(layout, layout.move("a", Cell(0, 9, 9), size)) // out of bounds
        assertEquals(layout, layout.move("nope", Cell(0, 3, 3), size))
    }

    @Test
    fun moveIntoFreeCellMovesTheEntry() {
        val layout = HomeLayout(grid = listOf(app("a", "app://a:a", 0, 0)))
        val moved = layout.move("a", Cell(1, 3, 5), size)
        val e = moved.grid.single()
        assertEquals(Triple(1, 3, 5), Triple(e.page, e.x, e.y))
        // Moving onto its own old cells (a stack nudged by one row) is allowed.
        val stack = HomeLayout(grid = listOf(GridEntry("s", 0, 0, 0, 4, 2, HomeItem.Stack("st"))))
        assertEquals(1, stack.move("s", Cell(0, 0, 1), size).grid.single().y)
    }

    @Test
    fun stackSpansAllColumns() {
        val layout = HomeLayout().addGridStack("st", page = 0, spanY = 2, size = size, newId = "e")!!
        val entry = layout.grid.single()
        assertEquals(4, entry.spanX)
        assertEquals(2, entry.spanY)
        assertEquals(HomeItem.Stack("st"), entry.item)
        for (x in 0 until 4) for (y in 0 until 2) {
            assertFalse("($x,$y) should be taken", layout.isFree(0, x, y, 1, 1, size))
        }
        assertTrue(layout.isFree(0, 0, 2, 1, 1, size))
    }

    @Test
    fun stackGoesBelowExistingEntriesAndNullWhenNoRoom() {
        val withApp = HomeLayout(grid = listOf(app("a", "app://a:a", 2, 0)))
        val placed = withApp.addGridStack("st", 0, 2, size, "e")!!
        assertEquals(1, placed.grid.single { it.id == "e" }.y)
        assertNull(fullPage().addGridStack("st", 0, 1, size, "e"))
        assertNull(HomeLayout().addGridStack("st", 0, 7, size, "e"))
    }

    // --- folders ---

    private val twoApps = HomeLayout(
        grid = listOf(app("t", "app://t:t", 2, 3), app("d", "app://d:d", 0, 0)),
    )

    @Test
    fun createFolderReplacesTargetCell() {
        val result = twoApps.createFolder(HomeItem.App("app://d:d"), "t", "f1", "Folder")
        assertEquals(1, result.grid.size)
        val e = result.grid.single()
        assertEquals(Triple(0, 2, 3), Triple(e.page, e.x, e.y))
        assertEquals(HomeItem.Folder("f1"), e.item)
        assertNull(result.grid.firstOrNull { it.item == HomeItem.App("app://d:d") })
        val folder = result.folders.single()
        assertEquals("f1", folder.id)
        assertEquals("Folder", folder.label)
        assertEquals(listOf("app://t:t", "app://d:d"), folder.keys)
    }

    @Test
    fun createFolderIgnoresNonAppTargets() {
        val onStack = HomeLayout(
            grid = twoApps.grid + GridEntry("s", 0, 0, 1, 4, 1, HomeItem.Stack("st")),
        )
        assertEquals(onStack, onStack.createFolder(HomeItem.App("app://d:d"), "s", "f1", "Folder"))
        assertEquals(twoApps, twoApps.createFolder(HomeItem.App("app://d:d"), "missing", "f1", "Folder"))
        assertEquals(twoApps, twoApps.createFolder(HomeItem.App("app://t:t"), "t", "f1", "Folder"))
    }

    @Test
    fun addToFolderMovesTheAppIntoIt() {
        val folder = twoApps.createFolder(HomeItem.App("app://d:d"), "t", "f1", "Folder")
        val withThird = folder.copy(grid = folder.grid + app("x", "app://x:x", 0, 0))
        val result = withThird.addToFolder("app://x:x", "f1")
        assertEquals(listOf("app://t:t", "app://d:d", "app://x:x"), result.folders.single().keys)
        assertNull(result.grid.firstOrNull { it.item == HomeItem.App("app://x:x") })
        // Adding twice does not duplicate.
        assertEquals(result.folders, result.addToFolder("app://x:x", "f1").folders)
    }

    @Test
    fun takeOutOfLastButOneDissolvesFolder() {
        val folder = twoApps.createFolder(HomeItem.App("app://d:d"), "t", "f1", "Folder")
        val result = folder.takeOutOfFolder("f1", "app://d:d", pages = 1, size = size, newId = "n")
        assertTrue("the folder record is gone", result.folders.isEmpty())
        assertNull(result.grid.firstOrNull { it.item is HomeItem.Folder })
        // The remaining app sits where the folder was.
        val remaining = result.entryAt(0, 2, 3)
        assertEquals(HomeItem.App("app://t:t"), remaining?.item)
        // The taken-out app lands in the first free cell.
        val out = result.grid.single { it.id == "n" }
        assertEquals(HomeItem.App("app://d:d"), out.item)
        assertEquals(Triple(0, 0, 0), Triple(out.page, out.x, out.y))
    }

    @Test
    fun takeOutOfBiggerFolderKeepsIt() {
        val base = HomeLayout(
            grid = listOf(GridEntry("fe", 0, 1, 1, item = HomeItem.Folder("f1"))),
            folders = listOf(FolderEntry("f1", "F", listOf("app://a:a", "app://b:b", "app://c:c"))),
        )
        val result = base.takeOutOfFolder("f1", "app://b:b", 1, size, "n")
        assertEquals(listOf("app://a:a", "app://c:c"), result.folders.single().keys)
        assertEquals(HomeItem.Folder("f1"), result.entryAt(0, 1, 1)?.item)
        assertEquals(HomeItem.App("app://b:b"), result.grid.single { it.id == "n" }.item)
    }

    @Test
    fun takeOutWithNoRoomChangesNothing() {
        val base = fullPage().let {
            it.copy(
                grid = it.grid.dropLast(1) + GridEntry("fe", 0, 3, 5, item = HomeItem.Folder("f1")),
                folders = listOf(FolderEntry("f1", "F", listOf("app://a:a", "app://b:b", "app://c:c"))),
            )
        }
        assertEquals(base, base.takeOutOfFolder("f1", "app://b:b", 1, size, "n"))
    }

    @Test
    fun renameFolderChangesOnlyTheLabel() {
        val folder = twoApps.createFolder(HomeItem.App("app://d:d"), "t", "f1", "Folder")
        val renamed = folder.renameFolder("f1", "Work")
        assertEquals("Work", renamed.folders.single().label)
        assertEquals(folder.folders.single().keys, renamed.folders.single().keys)
    }

    @Test
    fun removeGridEntryDropsAnEmptiedFolderToo() {
        val folder = twoApps.createFolder(HomeItem.App("app://d:d"), "t", "f1", "Folder")
        val removed = folder.removeGridEntry(folder.grid.single().id)
        assertTrue(removed.grid.isEmpty())
        assertTrue(removed.folders.isEmpty())
        assertEquals(twoApps, twoApps.removeGridEntry("nope"))
    }

    // --- folder records follow their references (grid entries and dock slots) ---

    private val folderRec = FolderEntry("f1", "F", listOf("app://a:a", "app://b:b"))
    private val gridFolder = GridEntry("fe", 0, 1, 1, item = HomeItem.Folder("f1"))

    @Test
    fun movingAFolderFromGridToDockKeepsItsRecord() {
        val start = HomeLayout(grid = listOf(gridFolder), folders = listOf(folderRec))
        val moved = start.setDock(0, HomeItem.Folder("f1")).removeGridEntry("fe")
        assertEquals(listOf(folderRec), moved.folders)
        assertEquals(setOf("app://a:a", "app://b:b"), moved.keysInUse())
    }

    @Test
    fun clearingADockFolderDropsItsRecordAndKeys() {
        val start = HomeLayout(dock = listOf(DockEntry(2, HomeItem.Folder("f1"))), folders = listOf(folderRec))
        val cleared = start.setDock(2, null)
        assertTrue(cleared.folders.isEmpty())
        assertTrue(cleared.keysInUse().isEmpty())
    }

    @Test
    fun replacingADockFolderWithAnAppDropsItsRecord() {
        val start = HomeLayout(dock = listOf(DockEntry(2, HomeItem.Folder("f1"))), folders = listOf(folderRec))
        val replaced = start.setDock(2, HomeItem.App("app://z:z"))
        assertTrue(replaced.folders.isEmpty())
        assertEquals(setOf("app://z:z"), replaced.keysInUse())
    }

    @Test
    fun aFolderReferencedByGridAndDockSurvivesRemovingEither() {
        val both = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.Folder("f1"))),
            grid = listOf(gridFolder),
            folders = listOf(folderRec),
        )
        assertEquals(listOf(folderRec), both.removeGridEntry("fe").folders)
        assertEquals(listOf(folderRec), both.setDock(0, null).folders)
        assertTrue(both.removeGridEntry("fe").setDock(0, null).folders.isEmpty())
    }

    // --- dock ---

    @Test
    fun setDockPlacesReplacesAndClears() {
        val one = HomeLayout().setDock(2, HomeItem.App("app://a:a"))
        assertEquals(listOf(DockEntry(2, HomeItem.App("app://a:a"))), one.dock)
        val replaced = one.setDock(2, HomeItem.Folder("f1"))
        assertEquals(listOf(DockEntry(2, HomeItem.Folder("f1"))), replaced.dock)
        val two = replaced.setDock(0, HomeItem.App("app://b:b"))
        assertEquals(listOf(0, 2), two.dock.map { it.position })
        assertEquals(listOf(2), two.setDock(0, null).dock.map { it.position })
    }

    @Test
    fun setDockRejectsStack() {
        val base = HomeLayout().setDock(0, HomeItem.App("app://a:a"))
        assertEquals(base, base.setDock(0, HomeItem.Stack("s")))
        assertEquals(base, base.setDock(1, HomeItem.Stack("s")))
    }

    // --- today ---

    @Test
    fun moveTodayShiftsAndClamps() {
        val l = HomeLayout(today = listOf("a", "b", "c"))
        assertEquals(listOf("b", "a", "c"), l.moveToday("a", 1).today)
        assertEquals(listOf("a", "c", "b"), l.moveToday("c", -1).today)
        assertEquals(l, l.moveToday("a", -1))
        assertEquals(listOf("b", "c", "a"), l.moveToday("a", 5).today)
        assertEquals(l, l.moveToday("zzz", 1))
        assertEquals(listOf("a", "c"), l.removeTodayStack("b").today)
    }

    // --- pruning ---

    private val gone = "app://gone:gone.Main"
    private val kept = "app://kept:kept.Main"

    @Test
    fun pruneKeepsOtherProfileKeys() {
        val other = "app://gone:gone.Main:10"
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App(other))),
            grid = listOf(app("a", other, 0, 0)),
        )
        assertEquals(layout, layout.prune { true })
    }

    @Test
    fun pruneSkipsWhenAppListEmpty() {
        assertFalse(shouldPrune(0))
        assertTrue(shouldPrune(1))
        assertTrue(shouldPrune(200))
    }

    @Test
    fun pruneRemovesGoneMainKeyEverywhere() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App(gone)), DockEntry(1, HomeItem.App(kept))),
            grid = listOf(
                app("a", gone, 0, 0),
                app("b", kept, 1, 0),
                GridEntry("fe", 0, 2, 0, item = HomeItem.Folder("f1")),
            ),
            folders = listOf(FolderEntry("f1", "F", listOf(gone, kept, "app://third:third.Main"))),
        )
        val pruned = layout.prune { it == gone }
        assertEquals(listOf(kept), pruned.dock.map { (it.item as HomeItem.App).key })
        assertNull(pruned.grid.firstOrNull { it.item == HomeItem.App(gone) })
        assertEquals(listOf(kept, "app://third:third.Main"), pruned.folders.single().keys)
        assertFalse(gone in pruned.keysInUse())
    }

    @Test
    fun pruneDissolvesAFolderLeftWithOneApp() {
        val layout = HomeLayout(
            grid = listOf(GridEntry("fe", 0, 2, 3, item = HomeItem.Folder("f1"))),
            folders = listOf(FolderEntry("f1", "F", listOf(gone, kept))),
        )
        val pruned = layout.prune { it == gone }
        assertTrue(pruned.folders.isEmpty())
        val e = pruned.grid.single()
        assertEquals(HomeItem.App(kept), e.item)
        assertEquals(Triple(0, 2, 3), Triple(e.page, e.x, e.y))
    }

    @Test
    fun pruneRemovesAFolderLeftEmptyAndKeepsUntouchedOneAppFolders() {
        val layout = HomeLayout(
            grid = listOf(
                GridEntry("f1e", 0, 0, 0, item = HomeItem.Folder("f1")),
                GridEntry("f2e", 0, 1, 0, item = HomeItem.Folder("f2")),
            ),
            folders = listOf(
                FolderEntry("f1", "F", listOf(gone)),
                FolderEntry("f2", "G", listOf(kept)),
            ),
        )
        val pruned = layout.prune { it == gone }
        assertEquals(listOf("f2e"), pruned.grid.map { it.id })
        assertEquals(listOf("f2"), pruned.folders.map { it.id })
    }

    @Test
    fun pruneDissolvesADockFolder() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(1, HomeItem.Folder("f1"))),
            folders = listOf(FolderEntry("f1", "F", listOf(gone, kept))),
        )
        val pruned = layout.prune { it == gone }
        assertEquals(listOf(DockEntry(1, HomeItem.App(kept))), pruned.dock)
        assertTrue(pruned.folders.isEmpty())
    }

    // --- queries ---

    @Test
    fun keysInUseAndStackIds() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App("app://d:d"))),
            grid = listOf(
                app("a", "app://a:a", 0, 0),
                GridEntry("s", 0, 0, 1, 4, 1, HomeItem.Stack("gs")),
                GridEntry("fe", 0, 1, 0, item = HomeItem.Folder("f")),
            ),
            folders = listOf(FolderEntry("f", "F", listOf("app://f1:f", "app://f2:f"))),
            today = listOf("ts"),
        )
        assertEquals(setOf("app://d:d", "app://a:a", "app://f1:f", "app://f2:f"), layout.keysInUse())
        assertEquals(setOf("gs", "ts"), layout.stackIds())
    }

    /** Gate M10: what the undo queue hides is not in use, folders included. */
    @Test
    fun withoutHeldDropsHiddenEntriesAndSlots() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App("app://d0")), DockEntry(1, HomeItem.Folder("df"))),
            grid = listOf(
                GridEntry("g1", 0, 0, 0, item = HomeItem.App("app://g1")),
                GridEntry("g2", 0, 1, 0, item = HomeItem.Folder("gf")),
            ),
            folders = listOf(
                FolderEntry("df", "Dock folder", listOf("app://df1", "app://df2")),
                FolderEntry("gf", "Grid folder", listOf("app://gf1", "app://gf2")),
            ),
        )
        assertTrue(layout.withoutHeld(emptySet()) === layout)
        val keys = layout.withoutHeld(setOf("dock:1", "g2")).keysInUse()
        assertEquals(setOf("app://d0", "app://g1"), keys)
    }
}
