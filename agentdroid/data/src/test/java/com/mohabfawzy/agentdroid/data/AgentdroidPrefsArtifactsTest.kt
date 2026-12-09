package com.mohabfawzy.agentdroid.data

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentdroidPrefsArtifactsTest {
    private class FakeStore : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(AgentdroidData())
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    @Test
    fun oldFilesWithoutArtifactsReadAsEmpty() = runBlocking {
        val oldJson = """{"schemaVersion":1,"settings":{},"layout":{}}"""
        val decoded = AgentdroidDataSerializer.readFrom(oldJson.byteInputStream())
        assertEquals(emptyList<PinnedArtifactEntry>(), decoded.artifacts)
        assertEquals(1, decoded.schemaVersion)
    }

    @Test
    fun updateArtifactsStoresAndReturnsTheListInOrder() = runBlocking {
        val prefs = AgentdroidPrefs(FakeStore())
        val first = PinnedArtifactEntry("a", "A", "https://claude.ai/a", 1L)
        val second = PinnedArtifactEntry("b", "B", "https://claude.ai/b", 2L)
        prefs.updateArtifacts { it + first }
        prefs.updateArtifacts { it + second }
        assertEquals(listOf(first, second), prefs.artifacts.first())
    }

    @Test
    fun artifactsFlowIsEmptyForFreshData() = runBlocking {
        val prefs = AgentdroidPrefs(FakeStore())
        assertTrue(prefs.artifacts.first().isEmpty())
    }
}
