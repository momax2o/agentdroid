package com.mohabfawzy.agentdroid.ui.drawer

import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.keysInUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Add to Home" (R26) against an in-memory layout: a fake of the store, not a DataStore file. */
class AddToHomeTest {
    private class FakeStore(var layout: HomeLayout) {
        var commits = 0
        fun commit(transform: (HomeLayout) -> HomeLayout) {
            commits++
            layout = transform(layout)
        }
    }

    private var ids = 0
    private fun adder(store: FakeStore, pages: Int = 1, known: Boolean = true) = HomeAdder(
        currentLayout = { if (known) store.layout else null },
        appsPages = { pages },
        commit = store::commit,
        newId = { "id${ids++}" },
    )

    private fun full(page: Int = 0): List<GridEntry> = buildList {
        val size = GridSize()
        for (y in 0 until size.rows) for (x in 0 until size.columns) {
            add(GridEntry("f$page-$x-$y", page, x, y, item = HomeItem.App("app://filler$page-$x-$y")))
        }
    }

    @Test
    fun placesTheAppInTheFirstFreeCell() {
        val store = FakeStore(
            HomeLayout(grid = listOf(GridEntry("a", 0, 0, 0, item = HomeItem.App("app://one"))), seeded = true),
        )
        assertTrue(adder(store).add("app://two"))
        val placed = store.layout.grid.single { it.item == HomeItem.App("app://two") }
        assertEquals(listOf(0, 1, 0), listOf(placed.page, placed.x, placed.y))
    }

    @Test
    fun saysFullWhenThereIsNoFreeCell() {
        val store = FakeStore(HomeLayout(grid = full(), seeded = true))
        val before = store.layout
        assertFalse(adder(store, pages = 1).add("app://new"))
        assertEquals(before, store.layout)
        assertEquals("nothing is written when full", 0, store.commits)
    }

    @Test
    fun usesTheNextPageWhenTheFirstIsFull() {
        val store = FakeStore(HomeLayout(grid = full(), seeded = true))
        assertTrue(adder(store, pages = 2).add("app://new"))
        val placed = store.layout.grid.single { it.item == HomeItem.App("app://new") }
        assertEquals(listOf(1, 0, 0), listOf(placed.page, placed.x, placed.y))
    }

    @Test
    fun anAppAlreadyOnHomeIsNotAddedTwice() {
        val store = FakeStore(
            HomeLayout(grid = listOf(GridEntry("a", 0, 0, 0, item = HomeItem.App("app://one"))), seeded = true),
        )
        adder(store).add("app://one")
        assertEquals(1, store.layout.grid.size)
        assertTrue("app://one" in store.layout.keysInUse())
    }

    @Test
    fun theWriteChecksTheRealLayoutWhenTheCachedOneIsUnknown() {
        // Nothing cached yet: the write itself decides, from the layout it is handed.
        val store = FakeStore(HomeLayout(grid = full(), seeded = true))
        val before = store.layout
        assertTrue("optimistic while unknown", adder(store, pages = 1, known = false).add("app://new"))
        assertEquals("but a full layout is never overwritten", before, store.layout)
    }
}
