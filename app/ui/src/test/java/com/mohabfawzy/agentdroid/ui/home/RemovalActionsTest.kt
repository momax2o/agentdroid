package com.mohabfawzy.agentdroid.ui.home

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.edit.RemovalActions
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppWidgetConfig
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

/**
 * R20 and R32: every removal is offered on the undo queue, hides what it removes, and
 * deletes widget rows and releases AppWidget IDs only when the hold ends.
 */
class RemovalActionsTest {
    /** An in-memory repository: rows by parent, deletes really remove them. */
    private class FakeRepository(initial: Map<UUID?, List<Widget>>) : WidgetRepository {
        val rows = MutableStateFlow(initial)

        override fun get(parent: UUID?, limit: Int, offset: Int): Flow<List<Widget>> =
            rows.map { it[parent].orEmpty() }

        override fun update(widget: Widget) = Unit
        override fun create(widget: Widget, position: Int, parentId: UUID?) = Unit
        override fun delete(widget: Widget) {
            rows.value = rows.value.mapValues { (_, list) -> list.filterNot { it.id == widget.id } }
        }
        override fun set(widgets: List<Widget>, parentId: UUID?) = Unit
        override fun exists(type: String): Flow<Boolean> = error("unused")
        override fun count(type: String): Flow<Int> = error("unused")
        override suspend fun backup(toDir: File) = Unit
        override suspend fun restore(fromDir: File) = Unit
    }

    private val clock = 1_000L
    private val stackA = UUID.randomUUID()
    private val stackB = UUID.randomUUID()
    private val weather = WeatherWidget(UUID.randomUUID())
    private val music = MusicWidget(UUID.randomUUID())
    private val external = AppWidget(UUID.randomUUID(), AppWidgetConfig(widgetId = 42, height = 120))
    private val lone = WeatherWidget(UUID.randomUUID())

    private val entryA = GridEntry("e-a", page = 0, x = 0, y = 0, spanX = 4, spanY = 2, item = HomeItem.Stack(stackA.toString()))
    private val entryApp = GridEntry("e-app", page = 0, x = 0, y = 3, item = HomeItem.App("app://x:y"))
    private val entryFolder = GridEntry("e-folder", page = 0, x = 1, y = 3, item = HomeItem.Folder("f1"))
    private val entryB = GridEntry("e-b", page = 0, x = 0, y = 4, spanX = 4, spanY = 2, item = HomeItem.Stack(stackB.toString()))

    private val original = HomeLayout(
        dock = listOf(DockEntry(0, HomeItem.App("app://dial:main")), DockEntry(2, HomeItem.App("app://cam:main"))),
        grid = listOf(entryA, entryApp, entryFolder, entryB),
        folders = listOf(FolderEntry("f1", "Folder", listOf("app://a:a", "app://b:b"))),
        today = listOf(stackB.toString()),
        seeded = true,
    )

    private val rows = mapOf<UUID?, List<Widget>>(
        stackA to listOf(weather, external),
        stackB to listOf(music),
        UUID.randomUUID() to listOf(lone),
    )

    private class Harness(
        val repo: FakeRepository,
        initialLayout: HomeLayout,
        now: () -> Long,
    ) {
        var layout = initialLayout
        val released = mutableListOf<Int>()
        val queue = UndoQueue(now)
        val actions = RemovalActions(
            undo = queue,
            timeoutMillis = 5_000,
            updateLayout = { transform -> layout = transform(layout) },
            deletion = WidgetDeletion(repo, { released += it }),
        )
    }

    private fun harness() = Harness(FakeRepository(rows), original) { clock }

    private fun Harness.pending(): UndoQueue.Pending = queue.current.value ?: error("nothing is held")

    @Test
    fun undoRestoresStackWithSameWidgets() = runBlocking {
        val h = harness()
        h.actions.removeGridEntry(entryA, "Widgets removed")
        // Held, not committed: nothing is touched yet.
        assertEquals(original, h.layout)
        assertEquals(rows, h.repo.rows.value)
        val offer = h.pending()
        h.queue.undo(offer.id)
        // Undone, and a late expiry of the same offer is a no-op.
        h.queue.expire(offer.id)
        assertEquals(original, h.layout)
        assertEquals(rows, h.repo.rows.value)
        assertEquals(emptyList<Int>(), h.released)
        assertNull(h.queue.current.value)
    }

    @Test
    fun expiryDeletesRowsAndReleasesIds() = runBlocking {
        val h = harness()
        h.actions.removeGridEntry(entryA, "Widgets removed")
        h.queue.expire(h.pending().id)
        assertEquals(original.copy(grid = original.grid - entryA), h.layout)
        assertEquals(emptyList<Widget>(), h.repo.rows.value[stackA])
        // Other stacks and the unrelated widget are untouched.
        assertEquals(listOf<Widget>(music), h.repo.rows.value[stackB])
        assertEquals(1, h.repo.rows.value.values.flatten().count { it.id == lone.id })
        assertEquals(listOf(42), h.released)
    }

    @Test
    fun secondRemovalCommitsTheFirst() = runBlocking {
        val h = harness()
        h.actions.removeGridEntry(entryA, "Widgets removed")
        val first = h.pending()
        h.actions.removeGridEntry(entryApp, "App removed")
        val second = h.pending()
        assertTrue("a new offer", second.id != first.id)
        // The first is committed: its entry and rows are gone and its ID released once.
        assertTrue(entryA !in h.layout.grid)
        assertEquals(emptyList<Widget>(), h.repo.rows.value[stackA])
        assertEquals(listOf(42), h.released)
        // The second is still held.
        assertTrue(entryApp in h.layout.grid)
        h.queue.undo(second.id)
        assertTrue(entryApp in h.layout.grid)
        assertEquals(listOf(42), h.released)
    }

    @Test
    fun hiddenKeysCoverPendingItem() = runBlocking {
        val widgetIds = setOf(weather.id.toString(), external.id.toString())

        harness().run {
            actions.removeGridEntry(entryApp, "App removed")
            assertEquals(setOf("e-app"), pending().hiddenKeys)
        }
        harness().run {
            actions.removeGridEntry(entryFolder, "Folder removed")
            assertEquals(setOf("e-folder"), pending().hiddenKeys)
        }
        harness().run {
            actions.removeGridEntry(entryA, "Widgets removed")
            val keys = pending().hiddenKeys
            assertTrue("the entry", "e-a" in keys)
            assertTrue("the stack", stackA.toString() in keys)
            assertTrue("every widget of the stack", keys.containsAll(widgetIds))
            assertTrue("nothing of another stack", music.id.toString() !in keys)
        }
        harness().run {
            actions.removeTodayStack(stackB.toString(), "Music removed")
            val keys = pending().hiddenKeys
            assertEquals(setOf(stackB.toString(), music.id.toString()), keys)
        }
        harness().run {
            actions.removeWidget(stackA.toString(), external, "Widget removed")
            assertEquals(setOf(external.id.toString()), pending().hiddenKeys)
        }
        harness().run {
            actions.clearDockSlot(2, "Slot emptied")
            assertEquals(setOf("dock:2"), pending().hiddenKeys)
        }
    }

    @Test
    fun removeTodayStackCommitsLayoutAndRows() = runBlocking {
        val h = harness()
        h.actions.removeTodayStack(stackB.toString(), "Music removed")
        assertEquals(original, h.layout)
        h.queue.expire(h.pending().id)
        assertEquals(emptyList<String>(), h.layout.today)
        assertEquals(emptyList<Widget>(), h.repo.rows.value[stackB])
        assertEquals(emptyList<Int>(), h.released)
    }

    @Test
    fun removeWidgetDeletesOnlyThatWidgetAndReleasesItsId() = runBlocking {
        val h = harness()
        h.actions.removeWidget(stackA.toString(), external, "Widget removed")
        assertEquals(listOf<Widget>(weather, external), h.repo.rows.value[stackA])
        h.queue.expire(h.pending().id)
        assertEquals(listOf<Widget>(weather), h.repo.rows.value[stackA])
        assertEquals(listOf(42), h.released)
        // The stack still has a widget, so its place in the layout stays.
        assertTrue(entryA in h.layout.grid)
    }

    @Test
    fun removingTheLastWidgetTakesTheStackOutOfTheLayout() = runBlocking {
        val h = harness()
        h.actions.removeWidget(stackB.toString(), music, "Music removed")
        h.queue.expire(h.pending().id)
        assertEquals(emptyList<Widget>(), h.repo.rows.value[stackB])
        assertEquals(emptyList<String>(), h.layout.today)
        assertTrue(entryB !in h.layout.grid)
    }

    @Test
    fun clearDockSlotEmptiesTheSlotOnCommit() = runBlocking {
        val h = harness()
        h.actions.clearDockSlot(2, "Slot emptied")
        assertEquals(original, h.layout)
        h.queue.expire(h.pending().id)
        assertEquals(listOf(0), h.layout.dock.map { it.position })
    }
}
