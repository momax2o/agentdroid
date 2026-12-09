package com.mohabfawzy.agentdroid.data

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportUndoTest {
    private class FakeStore : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(AgentdroidData())
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    private val oldLayout = HomeLayout(
        dock = listOf(DockEntry(0, HomeItem.App("app://old:Main"))),
        grid = listOf(GridEntry("g1", 0, 0, 0, item = HomeItem.App("app://old2:Main"))),
        seeded = true,
    )
    private val oldSettings = HomeSettings(dockSize = 4)
    private val newLayout = HomeLayout(
        dock = listOf(DockEntry(0, HomeItem.App("app://new:Main"))),
        grid = emptyList(),
        seeded = true,
    )
    private val newSettings = HomeSettings(dockSize = 5)

    private fun prefs(): AgentdroidPrefs {
        val prefs = AgentdroidPrefs(FakeStore())
        runBlocking {
            prefs.updateLayout { oldLayout }
            prefs.updateSettings { oldSettings }
        }
        return prefs
    }

    @Test
    fun nothingToUndoBeforeAnImport() = runBlocking {
        assertNull(prefs().importUndo.first())
        assertFalse(prefs().undoImport())
    }

    @Test
    fun applyWritesTheNewHomeAndKeepsTheOldOneForUndo() = runBlocking {
        val prefs = prefs()
        prefs.applyImport(newSettings, newLayout)

        assertEquals(newLayout, prefs.layout.first())
        assertEquals(newSettings, prefs.settings.first())
        val undo = prefs.importUndo.first()
        assertEquals(oldLayout, undo?.layout)
        assertEquals(oldSettings, undo?.settings)
    }

    @Test
    fun undoRestoresTheOldLayoutAndSettingsExactlyThenClears() = runBlocking {
        val prefs = prefs()
        prefs.applyImport(newSettings, newLayout)

        assertTrue(prefs.undoImport())

        assertEquals(oldLayout, prefs.layout.first())
        assertEquals(oldSettings, prefs.settings.first())
        assertNull(prefs.importUndo.first())
        assertFalse("a second undo does nothing", prefs.undoImport())
        assertEquals(oldLayout, prefs.layout.first())
    }

    @Test
    fun undoDoesNotTouchTheAiSettings() = runBlocking {
        val prefs = prefs()
        prefs.applyImport(newSettings, newLayout)
        prefs.updateAi { it.copy(model = "claude-haiku-5-5") }

        prefs.undoImport()

        assertEquals("claude-haiku-5-5", prefs.ai.first().model)
    }
}
