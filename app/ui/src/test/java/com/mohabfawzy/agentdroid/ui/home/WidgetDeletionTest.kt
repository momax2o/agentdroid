package com.mohabfawzy.agentdroid.ui.home

import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppWidgetConfig
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.UUID

/** R20: deleting a widget deletes it, then (for an AppWidget) releases its ID. */
class WidgetDeletionTest {
    private class FakeRepository(initial: Map<UUID?, List<Widget>>) : WidgetRepository {
        val byParent = MutableStateFlow(initial)
        val deleted = mutableListOf<Widget>()
        val calls = mutableListOf<String>()

        override fun get(parent: UUID?, limit: Int, offset: Int): Flow<List<Widget>> =
            byParent.map { it[parent].orEmpty() }

        override fun update(widget: Widget) = Unit
        override fun create(widget: Widget, position: Int, parentId: UUID?) = Unit
        override fun delete(widget: Widget) {
            deleted += widget
            calls += "delete ${widget.id}"
        }
        override fun set(widgets: List<Widget>, parentId: UUID?) = Unit
        override fun exists(type: String): Flow<Boolean> = error("unused")
        override fun count(type: String): Flow<Int> = error("unused")
        override suspend fun backup(toDir: File) = Unit
        override suspend fun restore(fromDir: File) = Unit
    }

    private val stack = UUID.randomUUID()
    private val weather = WeatherWidget(UUID.randomUUID())
    private val music = MusicWidget(UUID.randomUUID())
    private val external = AppWidget(UUID.randomUUID(), AppWidgetConfig(widgetId = 42, height = 120))

    @Test
    fun deleteWidgetReleasesAppWidgetIdAfterDeleting() = runTest {
        val repo = FakeRepository(emptyMap<UUID?, List<Widget>>())
        val released = mutableListOf<Int>()
        WidgetDeletion(repo, { repo.calls += "release $it"; released += it }).deleteWidget(external)
        assertEquals(listOf("delete ${external.id}", "release 42"), repo.calls)
        assertEquals(listOf(42), released)
    }

    @Test
    fun deleteWidgetKeepsIdsOfBuiltInWidgets() = runTest {
        val repo = FakeRepository(emptyMap<UUID?, List<Widget>>())
        val released = mutableListOf<Int>()
        WidgetDeletion(repo, { released += it }).deleteWidget(weather)
        assertEquals(listOf<Widget>(weather), repo.deleted)
        assertEquals(emptyList<Int>(), released)
    }

    @Test
    fun deleteStackDeletesEveryWidgetUnderTheParent() = runTest {
        val other = UUID.randomUUID()
        val repo = FakeRepository(mapOf(stack to listOf(weather, external, music), other to listOf(WeatherWidget(UUID.randomUUID()))))
        val released = mutableListOf<Int>()
        WidgetDeletion(repo, { released += it }).deleteStack(stack.toString())
        assertEquals(listOf<Widget>(weather, external, music), repo.deleted)
        assertEquals(listOf(42), released)
    }

    @Test
    fun deleteStackWithBadIdDeletesNothing() = runTest {
        val repo = FakeRepository(mapOf(null to listOf(weather)))
        WidgetDeletion(repo, { }).deleteStack("not-a-uuid")
        assertEquals(emptyList<Widget>(), repo.deleted)
    }

    /** After an in-place update (same id, new widgetId) the removal commit releases the new ID. */
    @Test
    fun removalOfUpdatedWidgetReleasesNewId() = runTest {
        val updated = external.copy(config = external.config.copy(widgetId = 77))
        val fresh = currentWidgetOf(listOf(weather, updated), external.id)!!
        val repo = FakeRepository(emptyMap<UUID?, List<Widget>>())
        val released = mutableListOf<Int>()
        WidgetDeletion(repo, { released += it }).deleteWidget(fresh)
        assertEquals(listOf(77), released)
    }
}
