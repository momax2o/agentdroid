package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The layout operations the edit-mode sheets use. */
class EditOpsTest {
    private val size = GridSize()

    private fun app(id: String, x: Int, y: Int, page: Int = 0) =
        GridEntry(id, page, x, y, item = HomeItem.App("app://$id:$id.Main"))

    // --- widgetRows (the Widgets sheet's span rule) ---

    @Test
    fun widgetRowsRoundTheHeightUpToWholeCells() {
        assertEquals(2, widgetRows(heightDp = 120, cellHeightDp = 100f))
        assertEquals(1, widgetRows(heightDp = 100, cellHeightDp = 100f))
        assertEquals(3, widgetRows(heightDp = 201, cellHeightDp = 100f))
    }

    @Test
    fun widgetRowsAreClampedToOneThroughSix() {
        assertEquals(1, widgetRows(heightDp = 0, cellHeightDp = 100f))
        assertEquals(6, widgetRows(heightDp = 2000, cellHeightDp = 100f))
    }

    @Test
    fun builtInWidgetsAndUnknownCellHeightTakeTwoRows() {
        assertEquals(2, widgetRows(heightDp = null, cellHeightDp = 100f))
        assertEquals(2, widgetRows(heightDp = 400, cellHeightDp = 0f))
    }

    // --- Today ---

    @Test
    fun addTodayStackAppendsAtTheBottom() {
        val layout = HomeLayout(today = listOf("a")).addTodayStack("b")
        assertEquals(listOf("a", "b"), layout.today)
    }

    // --- moveToPage ("Move to Your apps N") ---

    @Test
    fun moveToPagePutsTheEntryInTheFirstFreeCellOfThatPage() {
        val layout = HomeLayout(grid = listOf(app("a", 2, 3), app("b", 0, 0, page = 1)))
        val moved = layout.moveToPage("a", page = 1, size = size)!!
        val entry = moved.grid.first { it.id == "a" }
        assertEquals(Cell(1, 1, 0), Cell(entry.page, entry.x, entry.y))
    }

    @Test
    fun moveToPageKeepsTheSpanOfAWideEntry() {
        val stackEntry = GridEntry("s", 0, 0, 0, 4, 2, HomeItem.Stack("st"))
        val layout = HomeLayout(grid = listOf(stackEntry, app("b", 0, 0, page = 1)))
        val moved = layout.moveToPage("s", page = 1, size = size)!!
        val entry = moved.grid.first { it.id == "s" }
        assertEquals(listOf(1, 0, 1, 4, 2), listOf(entry.page, entry.x, entry.y, entry.spanX, entry.spanY))
    }

    @Test
    fun moveToPageIsNullWithoutRoomOrForAnUnknownEntry() {
        val full = HomeLayout(
            grid = listOf(app("a", 0, 0)) + (0 until 24).map { app("f$it", it % 4, it / 4, page = 1) },
        )
        assertNull(full.moveToPage("a", page = 1, size = size))
        assertNull(HomeLayout().moveToPage("nope", page = 1, size = size))
    }

    // --- withEmptyFolderAt ("A folder" in the Replace sheet) ---

    @Test
    fun withEmptyFolderAtPutsANamedEmptyFolderInTheSlot() {
        val layout = HomeLayout().withEmptyFolderAt(position = 2, folderId = "f1", label = "Folder")
        assertEquals(listOf(DockEntry(2, HomeItem.Folder("f1"))), layout.dock)
        assertEquals(listOf(FolderEntry("f1", "Folder", emptyList())), layout.folders)
    }

    @Test
    fun withEmptyFolderAtDropsTheFolderItReplaced() {
        val before = HomeLayout(
            dock = listOf(DockEntry(2, HomeItem.Folder("old"))),
            folders = listOf(FolderEntry("old", "Old", listOf("app://a:a", "app://b:b"))),
        )
        val layout = before.withEmptyFolderAt(position = 2, folderId = "f1", label = "Folder")
        assertTrue(layout.folders.none { it.id == "old" })
        assertEquals(HomeItem.Folder("f1"), layout.dock.single().item)
    }
}
