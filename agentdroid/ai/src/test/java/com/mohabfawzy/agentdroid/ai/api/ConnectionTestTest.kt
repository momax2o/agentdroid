package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AssembledMessage
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.Usage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionTestTest {
    private class FakeProvider(val events: List<AiEvent>) : AiProvider {
        var seen: ChatRequest? = null
        override fun stream(request: ChatRequest): Flow<AiEvent> {
            seen = request
            return flowOf(*events.toTypedArray())
        }
    }

    private fun message(stopReason: String = "end_turn") = AssembledMessage(
        model = "claude-opus-5-5", content = emptyList(), stopReason = stopReason,
        usage = Usage(20, 3, 0, 0), brokenToolInputs = emptySet(),
    )

    /** A clock that returns [times] one after another. */
    private fun clock(vararg times: Long): () -> Long {
        val queue = times.toMutableList()
        return { queue.removeAt(0) }
    }

    @Test
    fun measuresFirstTextAndTotal() = runBlocking {
        val provider = FakeProvider(
            listOf(
                AiEvent.Started("claude-opus-5-5", Usage()),
                AiEvent.TextDelta("Rea"),
                AiEvent.TextDelta("dy"),
                AiEvent.Completed(message()),
            ),
        )
        // start, first text, completion
        val result = provider.testConnection("claude-opus-5-5", clock(1_000, 1_450, 2_300))
        assertEquals(ConnectionTestResult.Ok("claude-opus-5-5", 450, 1_300, Usage(20, 3, 0, 0)), result)
    }

    @Test
    fun sendsOneSmallRequestWithNoTools() = runBlocking {
        val provider = FakeProvider(listOf(AiEvent.Completed(message())))
        provider.testConnection("claude-sonnet-5-5", clock(0, 5))
        val request = provider.seen!!
        assertEquals("claude-sonnet-5-5", request.model)
        assertEquals("Reply with one word.", request.system)
        assertEquals(emptyList<Any>(), request.tools)
        assertEquals(256, request.maxTokens)
        assertEquals(1, request.messages.size)
        assertEquals(JsonPrimitive("user"), request.messages[0]["role"])
        assertEquals(JsonPrimitive("Say ready."), request.messages[0]["content"])
    }

    @Test
    fun aCompletedAnswerCutByMaxTokensIsStillSuccess() = runBlocking {
        val provider = FakeProvider(listOf(AiEvent.Completed(message(stopReason = "max_tokens"))))
        val result = provider.testConnection("claude-opus-5-5", clock(0, 10))
        assertEquals(ConnectionTestResult.Ok("claude-opus-5-5", null, 10, Usage(20, 3, 0, 0)), result)
    }

    @Test
    fun failurePassesThrough() = runBlocking {
        val provider = FakeProvider(listOf(AiEvent.Failed(AiError.InvalidKey, null)))
        assertEquals(ConnectionTestResult.Failed(AiError.InvalidKey), provider.testConnection("claude-opus-5-5", clock(0)))
    }

    @Test
    fun anEmptyStreamIsAFailure() = runBlocking {
        val result = FakeProvider(emptyList()).testConnection("claude-opus-5-5", clock(0))
        assertEquals(ConnectionTestResult.Failed(AiError.ProviderDown), result)
    }
}
