package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.Usage
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnthropicClientTest {
    private val key = "test-key-not-real"

    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun request(model: String = "claude-opus-5-5") = ChatRequest(
        model = model,
        system = "sys",
        tools = listOf(obj("""{"name":"set_alarm"}""")),
        messages = listOf(obj("""{"role":"user","content":"Hi"}""")),
    )

    private fun client(transport: HttpTransport, apiKey: String? = key) = AnthropicClient(transport) { apiKey }

    private fun run(transport: FakeTransport, model: String = "claude-opus-5-5", apiKey: String? = key): List<AiEvent> =
        runBlocking { client(transport, apiKey).stream(request(model)).toList() }

    private fun failure(events: List<AiEvent>): AiEvent.Failed = events.single() as AiEvent.Failed

    private fun errorBody(message: String, type: String = "invalid_request_error") =
        """{"type":"error","error":{"type":"$type","message":"$message"}}"""

    @Test
    fun textOnlyEmitsStartedDeltasCompleted() {
        val transport = FakeTransport().replyFixture("text_only")
        val events = run(transport)

        assertEquals(4, events.size)
        assertEquals(AiEvent.Started("claude-opus-5-5", Usage(1200, 1, 0, 800)), events[0])
        assertEquals(AiEvent.TextDelta("Hello"), events[1])
        assertEquals(AiEvent.TextDelta(" there."), events[2])
        val done = events[3] as AiEvent.Completed
        assertEquals("Hello there.", done.message.text)
        assertEquals("end_turn", done.message.stopReason)
        assertEquals(Usage(1200, 42, 0, 800), done.message.usage)

        // One request, to the HTTPS constant, with the key only in x-api-key.
        val sent = transport.requests.single()
        assertEquals(AnthropicRequest.URL, sent.url)
        assertEquals(key, sent.headers["x-api-key"])
        assertFalse(sent.body.contains(key))
        assertEquals("server-side-fallback-2026-07-01", sent.headers["anthropic-beta"])
        assertTrue(sent.body.contains("\"fallbacks\":\"default\""))
    }

    @Test
    fun noKeyEmitsNoKeyAndNeverCallsTransport() {
        val transport = FakeTransport()
        val events = run(transport, apiKey = null)
        assertEquals(listOf<AiEvent>(AiEvent.Failed(AiError.NoKey, null)), events)
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun midStreamErrorEmitsProviderDownWithUsage() {
        val events = run(FakeTransport().replyFixture("error_midstream"))
        assertEquals(
            listOf(
                AiEvent.Started("claude-opus-5-5", Usage(1200, 1, 0, 800)),
                AiEvent.TextDelta("Hel"),
                AiEvent.Failed(AiError.ProviderDown, Usage(1200, 1, 0, 800)),
            ),
            events,
        )
    }

    @Test
    fun midStreamRateLimitHasNoCountdown() {
        val lines = Fixtures.lines("error_midstream").map { it.replace("overloaded_error", "rate_limit_error") }
        val events = run(FakeTransport().replyLines(lines))
        assertEquals(AiError.RateLimited(null), (events.last() as AiEvent.Failed).error)
    }

    @Test
    fun truncatedStreamIsProviderDown() {
        val events = run(FakeTransport().replyFixture("truncated"))
        assertEquals(AiEvent.Failed(AiError.ProviderDown, Usage(1200, 1, 0, 800)), events.last())
        assertEquals(AiEvent.TextDelta("Hi"), events[1])
    }

    @Test
    fun malformedEventIsProviderDown() {
        val lines = listOf("event: message_start", "data: {not json", "")
        assertEquals(AiError.ProviderDown, failure(run(FakeTransport().replyLines(lines))).error)
    }

    @Test
    fun unknownEventsDoNotFail() {
        val events = run(FakeTransport().replyFixture("unknown"))
        assertTrue(events.none { it is AiEvent.Failed })
        assertEquals("ok", (events.last() as AiEvent.Completed).message.text)
    }

    @Test
    fun status401IsInvalidKey() {
        val events = run(FakeTransport().replyStatus(401, errorBody("invalid x-api-key", "authentication_error")))
        assertEquals(AiEvent.Failed(AiError.InvalidKey, null), events.single())
    }

    @Test
    fun status429ReadsRetryAfter() {
        val events = run(FakeTransport().replyStatus(429, errorBody("slow down", "rate_limit_error"), mapOf("retry-after" to "12")))
        assertEquals(AiEvent.Failed(AiError.RateLimited(12), null), events.single())
    }

    @Test
    fun status529IsProviderDown() {
        val events = run(FakeTransport().replyStatus(529, errorBody("Overloaded", "overloaded_error")))
        assertEquals(AiEvent.Failed(AiError.ProviderDown, null), events.single())
    }

    @Test
    fun status402IsBilling() {
        assertEquals(AiError.Billing, failure(run(FakeTransport().replyStatus(402, errorBody("low", "billing_error")))).error)
    }

    @Test
    fun ioExceptionIsOffline() {
        val events = run(FakeTransport().replyThrow(IOException("no route")))
        assertEquals(AiEvent.Failed(AiError.Offline, null), events.single())
    }

    @Test
    fun socketTimeoutIsProviderDown() {
        val events = run(FakeTransport().replyThrow(SocketTimeoutException("slow")))
        assertEquals(AiEvent.Failed(AiError.ProviderDown, null), events.single())
    }

    @Test
    fun cancellationIsNotAFailure() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val hung = object : HttpTransport {
            override suspend fun <T> postStreaming(
                url: String, headers: Map<String, String>, body: String, block: suspend (StreamResponse) -> T,
            ): T {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        val seen = mutableListOf<AiEvent>()
        val job = launch { client(hung).stream(request()).collect { seen += it } }
        started.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(seen.isEmpty())
    }

    @Test
    fun aCancelThatIsNotTheCollectorsBecomesAFailure() {
        val events = run(FakeTransport().replyThrow(CancellationException("internal timeout")))
        assertEquals(listOf<AiEvent>(AiEvent.Failed(AiError.ProviderDown, null)), events)
    }

    @Test
    fun aBodyOfEndlessBlankLinesStillEnds() {
        val transport = object : HttpTransport {
            override suspend fun <T> postStreaming(
                url: String, headers: Map<String, String>, body: String, block: suspend (StreamResponse) -> T,
            ): T = block(StreamResponse(500, emptyMap()) { "" })
        }
        val events = runBlocking { withTimeout(10_000) { client(transport).stream(request()).toList() } }
        assertEquals(AiEvent.Failed(AiError.ProviderDown, null), events.single())
    }

    @Test
    fun fallbackRejectionResendsWithoutFallbacksOnce() {
        val transport = FakeTransport()
            .replyStatus(400, errorBody("fallbacks is not supported"))
            .replyFixture("text_only")
            .replyFixture("text_only")
        val client = client(transport)

        val first = runBlocking { client.stream(request()).toList() }
        assertTrue(first.last() is AiEvent.Completed)
        assertEquals(2, transport.requests.size)
        assertTrue(transport.requests[0].body.contains("\"fallbacks\""))
        assertTrue(transport.requests[0].headers.containsKey("anthropic-beta"))
        assertFalse(transport.requests[1].body.contains("fallbacks"))
        assertFalse(transport.requests[1].headers.containsKey("anthropic-beta"))

        // The next call, same client: still no fallbacks, and no probing.
        runBlocking { client.stream(request()).toList() }
        assertEquals(3, transport.requests.size)
        assertFalse(transport.requests[2].body.contains("fallbacks"))
    }

    @Test
    fun aBadRequestThatIsNotAboutFallbacksIsNotResent() {
        val transport = FakeTransport().replyStatus(400, errorBody("messages: roles must alternate"))
        val events = run(transport)
        assertEquals(1, transport.requests.size)
        assertEquals(AiError.BadRequest("invalid_request_error"), failure(events).error)
    }

    @Test
    fun haikuNeverSendsFallbacksOrTheBetaHeader() {
        val transport = FakeTransport().replyFixture("text_only")
        run(transport, model = "claude-haiku-5-5")
        assertFalse(transport.requests.single().body.contains("fallbacks"))
        assertFalse(transport.requests.single().headers.containsKey("anthropic-beta"))
    }

    @Test
    fun errorBodyIsReadOnlyUpToTheCap() {
        val lines = List(2_000) { "x".repeat(100) }
        var read = 0
        val transport = object : HttpTransport {
            override suspend fun <T> postStreaming(
                url: String, headers: Map<String, String>, body: String, block: suspend (StreamResponse) -> T,
            ): T = block(StreamResponse(500, emptyMap()) { lines.getOrNull(read++) })
        }
        val events = runBlocking { client(transport).stream(request()).toList() }
        assertEquals(AiEvent.Failed(AiError.ProviderDown, null), events.single())
        assertTrue("read $read lines", read < 1_000) // 64 KB is about 650 of these lines
    }

    // ---- F2 and F7: the key never reaches an error ----

    @Test
    fun anExceptionWithTheKeyInItsMessageYieldsAnErrorWithNoKeyText() {
        val events = run(FakeTransport().replyThrow(IllegalArgumentException("Header value '$key' contains illegal character")))
        val failed = failure(events)
        assertEquals(AiError.ProviderDown, failed.error)
        assertNoKey(failed)
    }

    @Test
    fun errorsNeverContainTheKey() {
        val sk = "sk-ant-api03-REALLOOKING_key-1234"
        val echoing = "request with $key and $sk was rejected"
        val cases = mapOf(
            "400 body" to FakeTransport().replyStatus(400, errorBody(echoing)),
            "403 body" to FakeTransport().replyStatus(403, errorBody(echoing, "permission_error")),
            "404 body" to FakeTransport().replyStatus(404, errorBody(echoing, "not_found_error")),
            "401 body" to FakeTransport().replyStatus(401, errorBody(echoing, "authentication_error")),
            "429 body" to FakeTransport().replyStatus(429, errorBody(echoing, "rate_limit_error"), mapOf("retry-after" to "3")),
            "500 body" to FakeTransport().replyStatus(500, errorBody(echoing, "api_error")),
            "stream error" to FakeTransport().replyLines(
                listOf("event: error", """data: {"type":"error","error":{"type":"api_error","message":"$echoing"}}""", ""),
            ),
            "IllegalArgumentException" to FakeTransport().replyThrow(IllegalArgumentException(echoing)),
            "IOException" to FakeTransport().replyThrow(IOException(echoing)),
            "timeout" to FakeTransport().replyThrow(SocketTimeoutException(echoing)),
            "exception with cause" to FakeTransport().replyThrow(IllegalStateException("outer", IOException(echoing))),
        )
        for ((name, transport) in cases) {
            val events = run(transport)
            assertTrue("$name: expected a Failed, got $events", events.last() is AiEvent.Failed)
            events.forEach { assertNoKey(it, name, sk) }
        }
        // The 400 keeps only the fixed error type, never the echoed text.
        val bad = failure(run(FakeTransport().replyStatus(400, errorBody(echoing)))).error as AiError.BadRequest
        assertEquals("invalid_request_error", bad.detail)
    }

    private fun assertNoKey(event: AiEvent, name: String = "", sk: String = "sk-ant-api03-REALLOOKING_key-1234") {
        val serialized = Json.encodeToString(AiError.serializer(), (event as? AiEvent.Failed)?.error ?: return)
        for (text in listOf(event.toString(), serialized)) {
            assertFalse("$name: key in $text", text.contains(key))
            assertFalse("$name: sk-ant in $text", text.contains(sk) || text.contains("sk-ant"))
        }
    }
}
