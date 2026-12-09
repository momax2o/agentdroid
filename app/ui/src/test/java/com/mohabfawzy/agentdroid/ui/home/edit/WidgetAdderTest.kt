package com.mohabfawzy.agentdroid.ui.home.edit

import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.GridSize
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppWidgetConfig
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Widgets sheet's writes (R28) and "Move to Your apps N" (R32), without Android. */
class WidgetAdderTest {
    private class FakeWidgets : WidgetRepository {
        data class Created(val widget: Widget, val position: Int, val parentId: UUID?)

        val created = mutableListOf<Created>()
        override fun get(parent: UUID?, limit: Int, offset: Int): Flow<List<Widget>> = MutableStateFlow(emptyList())
        override fun update(widget: Widget) = Unit
        override fun create(widget: Widget, position: Int, parentId: UUID?) {
            created += Created(widget, position, parentId)
        }
        override fun delete(widget: Widget) = Unit
        override fun set(widgets: List<Widget>, parentId: UUID?) = Unit
        override fun exists(type: String): Flow<Boolean> = error("unused")
        override fun count(type: String): Flow<Int> = error("unused")
        override suspend fun backup(toDir: File) = Unit
        override suspend fun restore(fromDir: File) = Unit
    }

    private val repo = FakeWidgets()
    private var layout = HomeLayout()
    private val released = mutableListOf<Widget>()
    private val ids = ArrayDeque(listOf(
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        UUID.fromString("00000000-0000-0000-0000-000000000002"),
    ))

    private val adder = WidgetAdder(
        repository = repo,
        updateLayout = { transform -> layout = transform(layout) },
        release = { released += it },
        newId = { ids.removeFirstOrNull() ?: UUID.randomUUID() },
    )

    private val music = MusicWidget(UUID.randomUUID())
    private fun appWidget(height: Int) = AppWidget(UUID.randomUUID(), AppWidgetConfig(widgetId = 7, height = height))

    private fun block(page: Int, y: Int, rows: Int) =
        GridEntry("fill-$page-$y", page, 0, y, 4, rows, HomeItem.Stack("s-$page-$y"))

    @Test
    fun aWidgetOnTodayBecomesANewStackAppendedAtTheBottom() = runBlocking {
        layout = HomeLayout(today = listOf("existing"))
        assertEquals(WidgetAddResult.Added, adder.addToToday(music))
        val stack = "00000000-0000-0000-0000-000000000001"
        assertEquals(listOf("existing", stack), layout.today)
        val row = repo.created.single()
        assertEquals("the widget's parent is the stack id", UUID.fromString(stack), row.parentId)
        assertEquals(music, row.widget)
    }

    @Test
    fun aWidgetOnAnAppsPageTakesTheRowsItsHeightNeeds() = runBlocking {
        // 250dp plus the stack's chrome (80dp) in 100dp rows is 4 rows: the block is 4 wide and 4 tall.
        assertEquals(WidgetAddResult.Added, adder.addToAppsPage(appWidget(250), page = 1, cellHeightDp = 100f))
        val entry = layout.grid.single()
        assertEquals(listOf(1, 0, 0, 4, 4), listOf(entry.page, entry.x, entry.y, entry.spanX, entry.spanY))
        assertEquals(HomeItem.Stack("00000000-0000-0000-0000-000000000001"), entry.item)
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000001"), repo.created.single().parentId)
    }

    @Test
    fun aBuiltInWidgetTakesTwoRows() = runBlocking {
        adder.addToAppsPage(music, page = 0, cellHeightDp = 100f)
        assertEquals(2, layout.grid.single().spanY)
    }

    @Test
    fun anUnknownCellHeightFallsBackToTwoRows() = runBlocking {
        adder.addToAppsPage(appWidget(900), page = 0, cellHeightDp = 0f)
        assertEquals(2, layout.grid.single().spanY)
    }

    @Test
    fun noRoomLeavesTheLayoutAloneCreatesNothingAndReleasesTheWidget() = runBlocking {
        // Rows 0-4 are taken; a 2-row widget needs two free rows and only row 5 is left.
        layout = HomeLayout(grid = listOf(block(0, 0, 5)))
        val before = layout
        val widget = appWidget(120)
        assertEquals(WidgetAddResult.NoRoom, adder.addToAppsPage(widget, page = 0, cellHeightDp = 60f))
        assertEquals(before, layout)
        assertTrue("no widget row for a stack that does not exist", repo.created.isEmpty())
        assertEquals("the AppWidget id goes back to the host", listOf<Widget>(widget), released)
    }

    @Test
    fun theStackLandsOnTheFirstRowWithRoom() = runBlocking {
        layout = HomeLayout(grid = listOf(block(0, 0, 2)))
        adder.addToAppsPage(music, page = 0, cellHeightDp = 100f)
        assertEquals(2, layout.grid.last().y)
    }

    // --- Move to Your apps N ---

    private fun app(id: String, page: Int, x: Int = 0, y: Int = 0) =
        GridEntry(id, page, x, y, item = HomeItem.App("app://$id:main"))

    @Test
    fun moveToPagePutsTheEntryOnThatPage() = runBlocking {
        var current = HomeLayout(grid = listOf(app("a", 0), app("b", 1)))
        val moved = moveEntryToPage({ current = it(current) }, "a", appsIndex = 1)
        assertTrue(moved)
        val a = current.grid.first { it.id == "a" }
        assertEquals(listOf(1, 1, 0), listOf(a.page, a.x, a.y))
    }

    @Test
    fun moveToAFullPageChangesNothing() = runBlocking {
        val full = (0 until 24).map { app("f$it", 1, it % 4, it / 4) }
        val start = HomeLayout(grid = listOf(app("a", 0)) + full)
        var current = start
        val moved = moveEntryToPage({ current = it(current) }, "a", appsIndex = 1, size = GridSize())
        assertFalse(moved)
        assertEquals(start, current)
    }
}
