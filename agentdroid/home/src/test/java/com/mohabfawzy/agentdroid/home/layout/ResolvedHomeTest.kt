package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolvedHomeTest {
    private val size = GridSize()

    @Test
    fun unresolvedKeyKeepsItsCell() {
        val layout = HomeLayout(
            grid = listOf(GridEntry("a", 0, 2, 1, item = HomeItem.App("app://locked:locked.Main"))),
        )
        val resolved = layout.resolve<String> { null }
        assertEquals(0, resolved.grid.size)
        // The resolved home remembers the cell as taken (Your apps draws nothing there).
        assertEquals(layout.grid, resolved.unresolved)
        assertEquals(layout.grid, resolved.occupiedOn(0))
        assertEquals(emptyList<GridEntry>(), resolved.occupiedOn(1))
        // The entry is not deleted: the cell is still taken.
        assertEquals(1, layout.grid.size)
        assertFalse(layout.isFree(0, 2, 1, 1, 1, size))
    }

    @Test
    fun resolvedAppsCarryTheirValue() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App("app://a:a")), DockEntry(1, HomeItem.App("app://b:b"))),
            grid = listOf(GridEntry("g", 0, 0, 0, item = HomeItem.App("app://c:c"))),
        )
        val resolved = layout.resolve { key -> if (key == "app://b:b") null else key.uppercase() }
        assertEquals(setOf(0), resolved.dock.keys)
        assertEquals(ResolvedItem.App("app://a:a", "APP://A:A"), resolved.dock[0])
        assertEquals(
            ResolvedEntry(layout.grid.single(), ResolvedItem.App("app://c:c", "APP://C:C")),
            resolved.grid.single(),
        )
    }

    @Test
    fun folderResolvesToItsResolvableApps() {
        val folder = FolderEntry("f", "F", listOf("app://a:a", "app://gone:g", "app://c:c"))
        val layout = HomeLayout(
            grid = listOf(GridEntry("fe", 0, 0, 0, item = HomeItem.Folder("f"))),
            folders = listOf(folder),
        )
        val resolved = layout.resolve { key -> key.takeIf { !it.contains("gone") } }
        @Suppress("UNCHECKED_CAST")
        val item = resolved.grid.single().item as ResolvedItem.Folder<String>
        assertEquals(folder, item.folder)
        assertEquals(listOf("app://a:a", "app://c:c"), item.apps)
    }

    @Test
    fun emptyFolderHidden() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.Folder("f"))),
            grid = listOf(
                GridEntry("fe", 0, 0, 0, item = HomeItem.Folder("f")),
                GridEntry("s", 0, 0, 1, 4, 1, HomeItem.Stack("st")),
            ),
            folders = listOf(FolderEntry("f", "F", listOf("app://a:a"))),
        )
        val resolved = layout.resolve<String> { null }
        // Hidden from what is drawn...
        assertEquals(listOf("s"), resolved.grid.map { it.entry.id })
        assertTrue(resolved.dock.isEmpty())
        // ...but not deleted.
        assertEquals(1, layout.folders.size)
        assertTrue(layout.grid.any { it.item == HomeItem.Folder("f") })
        assertEquals(ResolvedItem.Stack("st"), resolved.grid.single().item)
    }

    @Test
    fun untouchableCellsAreStacksAndUnresolvedOnly() {
        val layout = HomeLayout(
            grid = listOf(
                GridEntry("app", 0, 0, 0, item = HomeItem.App("app://a:a")),
                GridEntry("gone", 0, 1, 0, item = HomeItem.App("app://gone:gone")),
                GridEntry("stack", 0, 0, 1, spanX = 4, item = HomeItem.Stack("s1")),
                GridEntry("other", 1, 2, 2, item = HomeItem.Stack("s2")),
            ),
        )
        val resolved = layout.resolve<String> { key -> if (key == "app://gone:gone") null else key }
        // A plain app tile consumes the press itself, so the gap around it is empty space.
        assertEquals(listOf("stack", "gone"), resolved.untouchableOn(0).map { it.id })
        assertEquals(listOf("other"), resolved.untouchableOn(1).map { it.id })
    }
}
