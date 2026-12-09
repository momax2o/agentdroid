package com.mohabfawzy.agentdroid.home.artifacts

import androidx.datastore.core.DataStore
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsArtifactSourceTest {
    private class FakeStore : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(AgentdroidData())
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    private val url = "https://claude.ai/public/artifacts/abc"

    private fun newSource(): PrefsArtifactSource {
        var counter = 0
        return PrefsArtifactSource(
            prefs = AgentdroidPrefs(FakeStore()),
            clock = { 1_000L },
            newId = { "id-${++counter}" },
        )
    }

    @Test
    fun pinningTheSameArtifactTwiceKeepsOneTabWithTheNewerTitle() = runBlocking {
        val source = newSource()
        assertEquals(PinResult.Pinned("id-1"), source.pin("A", url))
        assertEquals(PinResult.Updated("id-1"), source.pin("B", "$url/"))
        val list = source.pinned.first()
        assertEquals(1, list.size)
        assertEquals("B", list[0].title)
    }

    @Test
    fun pinRefusesNonHttps() = runBlocking {
        val source = newSource()
        assertEquals(PinResult.Refused, source.pin("A", "http://claude.ai/x"))
        assertTrue(source.pinned.first().isEmpty())
    }

    @Test
    fun unpinRemovesOnlyThatId() = runBlocking {
        val source = newSource()
        source.pin("A", url)
        source.pin("B", "https://claude.ai/public/artifacts/def")
        source.unpin("id-1")
        val list = source.pinned.first()
        assertEquals(listOf("B"), list.map { it.title })
    }

    @Test
    fun pinnedFlowMapsEntriesToSeamPinnedArtifactInPinOrder() = runBlocking {
        val source = newSource()
        source.pin("First", url)
        source.pin("Second", "https://claude.ai/public/artifacts/def")
        assertEquals(
            listOf(
                PinnedArtifact("id-1", "First", url),
                PinnedArtifact("id-2", "Second", "https://claude.ai/public/artifacts/def"),
            ),
            source.pinned.first(),
        )
        assertTrue(source.canPin)
        assertFalse(source.pinned.first().isEmpty())
    }
}
