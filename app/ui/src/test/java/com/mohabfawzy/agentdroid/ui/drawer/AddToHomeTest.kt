package com.mohabfawzy.agentdroid.ui.drawer

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.keysInUse
import androidx.datastore.core.DataStore
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
    private fun adder(store: FakeStore, pages: Int = 1, known: Boolean = true, held: Set<String> = emptySet()) = HomeAdder(
        currentLayout = { if (known) store.layout else null },
        knownPages = { if (known) pages else null },
        commit = { build -> store.commit { build(it, pages) } },
        newId = { "id${ids++}" },
        held = { held },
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

    // The production object: HomeAddController over a prefs object on an in-memory store.

    private class MemoryStore(initial: AgentdroidData) : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            state.value = transform(state.value)
            return state.value
        }
        val current get() = state.value
    }

    private fun twoAppsPages() = HomeSettings(
        pages = listOf(
            PageRef(PageKind.Today),
            PageRef(PageKind.Apps, 0),
            PageRef(PageKind.Apps, 1),
        ),
    )

    @Test
    fun controllerPlacesOnPageTwoWhenPageOneIsFull() {
        val store = MemoryStore(AgentdroidData(settings = twoAppsPages(), layout = HomeLayout(grid = full(), seeded = true)))
        val controller = HomeAddController(AgentdroidPrefs(store), CoroutineScope(Dispatchers.Unconfined))
        assertTrue("page 2 has room, so not full", controller.adder.add("app://new"))
        val placed = store.current.layout.grid.single { it.item == HomeItem.App("app://new") }
        assertEquals(listOf(1, 0, 0), listOf(placed.page, placed.x, placed.y))
        assertTrue("app://new" in controller.keysOnHome.value)
    }

    @Test
    fun controllerSaysFullWhenEveryPageIsFull() {
        val layout = HomeLayout(grid = full(0) + full(1), seeded = true)
        val store = MemoryStore(AgentdroidData(settings = twoAppsPages(), layout = layout))
        val controller = HomeAddController(AgentdroidPrefs(store), CoroutineScope(Dispatchers.Unconfined))
        assertFalse(controller.adder.add("app://new"))
        assertEquals(layout, store.current.layout)
    }

    // --- Gate M10: an app whose removal is held is not "On Home" ---

    @Test
    fun anAppHeldForRemovalIsNotOnHome() {
        val layout = HomeLayout(
            dock = listOf(DockEntry(0, HomeItem.App("app://dock"))),
            grid = listOf(GridEntry("a", 0, 0, 0, item = HomeItem.App("app://one"))),
            seeded = true,
        )
        val store = MemoryStore(AgentdroidData(layout = layout))
        val held = MutableStateFlow<Set<String>>(emptySet())
        val controller = HomeAddController(AgentdroidPrefs(store), CoroutineScope(Dispatchers.Unconfined), held)
        assertEquals(setOf("app://dock", "app://one"), controller.keysOnHome.value)
        held.value = setOf("a", "dock:0")
        assertEquals(emptySet<String>(), controller.keysOnHome.value)
        held.value = emptySet()
        assertEquals("Undo puts it back on Home", setOf("app://dock", "app://one"), controller.keysOnHome.value)
    }

    @Test
    fun addingAnAppHeldForRemovalPlacesItAgain() {
        val store = FakeStore(
            HomeLayout(grid = listOf(GridEntry("a", 0, 0, 0, item = HomeItem.App("app://one"))), seeded = true),
        )
        assertTrue(adder(store, held = setOf("a")).add("app://one"))
        val placed = store.layout.grid.filter { it.item == HomeItem.App("app://one") }
        assertEquals("a second place, next to the held one", 2, placed.size)
        // The held cell still counts as taken: the new one is the next free cell.
        assertEquals(listOf(0, 1, 0), placed.single { it.id != "a" }.let { listOf(it.page, it.x, it.y) })
    }
}
