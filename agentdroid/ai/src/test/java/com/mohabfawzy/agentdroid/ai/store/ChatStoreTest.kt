package com.mohabfawzy.agentdroid.ai.store

import androidx.datastore.core.DataStore
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.ChatTurn
import com.mohabfawzy.agentdroid.ai.model.Conversation
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.ai.model.UsageRow
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** File-backed tests write at most once per file (Windows DataStore limit); the rest use a fake. */
class ChatStoreTest {
    private lateinit var dir: File
    private val jobs = mutableListOf<Job>()
    private val encoder = Json { encodeDefaults = true }

    private class FakeStore : DataStore<ChatData> {
        private val state = MutableStateFlow(ChatData())
        override val data: Flow<ChatData> = state
        override suspend fun updateData(transform: suspend (t: ChatData) -> ChatData): ChatData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    @Before
    fun setUp() {
        dir = File.createTempFile("agentdroid-chat", "").also {
            it.delete()
            it.mkdirs()
        }
    }

    @After
    fun tearDown() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        dir.deleteRecursively()
    }

    private fun scope(): CoroutineScope {
        val job = SupervisorJob()
        jobs += job
        return CoroutineScope(Dispatchers.IO + job)
    }

    private fun turn(id: String, status: TurnStatus) =
        ChatTurn(id = id, atMillis = 1L, userText = "hi", viaVoice = false, status = status)

    private fun conversation(id: String, vararg turns: ChatTurn) =
        Conversation(id = id, promptVersion = 1, startedAtMillis = 1L, lastAtMillis = 2L, turns = turns.toList())

    @Test
    fun startsEmpty() = runBlocking {
        assertEquals(ChatData(), ChatStore(FakeStore()).data.first())
    }

    @Test
    fun addUsageMergesSameMonthAndModel() = runBlocking {
        val store = ChatStore(FakeStore())
        store.addUsage("2026-12", "model-a", Usage(input = 10, output = 5))
        store.addUsage("2026-12", "model-a", Usage(input = 1, output = 2, cacheRead = 3, cacheWrite = 4))
        assertEquals(
            listOf(UsageRow("2026-12", "model-a", Usage(input = 11, output = 7, cacheWrite = 4, cacheRead = 3))),
            store.data.first().usage,
        )
    }

    @Test
    fun addUsageSeparatesModels() = runBlocking {
        val store = ChatStore(FakeStore())
        store.addUsage("2026-12", "model-a", Usage(input = 1))
        store.addUsage("2026-12", "model-b", Usage(input = 2))
        store.addUsage("2027-01", "model-a", Usage(input = 3))
        assertEquals(
            listOf(
                UsageRow("2026-12", "model-a", Usage(input = 1)),
                UsageRow("2026-12", "model-b", Usage(input = 2)),
                UsageRow("2027-01", "model-a", Usage(input = 3)),
            ),
            store.data.first().usage,
        )
    }

    @Test
    fun updateAppliesTransform() = runBlocking {
        val store = ChatStore(FakeStore())
        store.update { it.copy(conversations = it.conversations + conversation("c1")) }
        assertEquals(listOf("c1"), store.data.first().conversations.map { it.id })
    }

    @Test
    fun clearKeepsUsage() = runBlocking {
        val store = ChatStore(FakeStore())
        store.update { it.copy(conversations = listOf(conversation("c1", turn("t1", TurnStatus.Done)))) }
        store.addUsage("2026-12", "model-a", Usage(input = 9))
        store.clearConversations()
        val data = store.data.first()
        assertTrue(data.conversations.isEmpty())
        assertEquals(listOf(UsageRow("2026-12", "model-a", Usage(input = 9))), data.usage)
    }

    @Test
    fun streamingTurnBecomesStoppedOnLoad() = runBlocking {
        val file = File(dir, "streaming.json")
        val seeded = ChatData(
            conversations = listOf(
                conversation("c1", turn("t1", TurnStatus.Done), turn("t2", TurnStatus.Streaming)),
            ),
        )
        file.writeText(encoder.encodeToString(ChatData.serializer(), seeded))
        val loaded = ChatStore.forFile(file, scope()).data.first()
        assertEquals(
            listOf(TurnStatus.Done, TurnStatus.Stopped),
            loaded.conversations.single().turns.map { it.status },
        )
    }

    @Test
    fun corruptFileResetsToEmpty() = runBlocking {
        val file = File(dir, "corrupt.json")
        file.writeText("{ this is not json \"user text that must not surface\"")
        assertEquals(ChatData(), ChatStore.forFile(file, scope()).data.first())
    }

    @Test
    fun unknownTurnStatusKeepsTheRestOfTheData() = runBlocking {
        val file = File(dir, "newer.json")
        val seeded = ChatData(
            conversations = listOf(conversation("c1", turn("t1", TurnStatus.Done), turn("t2", TurnStatus.Done))),
            usage = listOf(UsageRow("2026-12", "model-a", Usage(input = 9))),
        )
        file.writeText(
            encoder.encodeToString(ChatData.serializer(), seeded)
                .replaceFirst("\"status\":\"Done\"", "\"status\":\"FromTheFuture\""),
        )
        val loaded = ChatStore.forFile(file, scope()).data.first()
        assertEquals(listOf(TurnStatus.Failed, TurnStatus.Done), loaded.conversations.single().turns.map { it.status })
        assertEquals(seeded.usage, loaded.usage)
    }

    @Test
    fun unknownKeysAreIgnored() = runBlocking {
        val file = File(dir, "future.json")
        file.writeText("""{"schemaVersion":1,"somethingNew":true,"conversations":[],"usage":[]}""")
        assertEquals(ChatData(), ChatStore.forFile(file, scope()).data.first())
    }
}
