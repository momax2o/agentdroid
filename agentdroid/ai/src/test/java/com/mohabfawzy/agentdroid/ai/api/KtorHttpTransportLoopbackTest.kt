package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The real [KtorHttpTransport] and [AnthropicClient] against the JDK's HttpServer on loopback.
 * No real network. Every wait has a timeout so a regression fails instead of hanging.
 */
class KtorHttpTransportLoopbackTest {
    private val key = "test-key-not-real"
    private lateinit var server: HttpServer
    private lateinit var transport: KtorHttpTransport
    private val executor = Executors.newCachedThreadPool()

    private class Seen(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private val seen = AtomicReference<Seen?>()

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = executor
        server.start()
        transport = KtorHttpTransport(server.address.port)
    }

    @After
    fun stop() {
        transport.close()
        server.stop(0)
        executor.shutdownNow()
    }

    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun request(model: String = "claude-opus-5-5") = ChatRequest(
        model = model, system = "sys", tools = emptyList(),
        messages = listOf(obj("""{"role":"user","content":"Hi"}""")),
    )

    private fun record(exchange: HttpExchange) {
        val headers = exchange.requestHeaders.entries.associate { (name, values) -> name.lowercase() to values.joinToString(",") }
        seen.set(Seen(exchange.requestMethod, exchange.requestURI.path, headers, exchange.requestBody.readBytes().decodeToString()))
    }

    private fun HttpExchange.startStream() {
        responseHeaders.add("Content-Type", "text/event-stream")
        sendResponseHeaders(200, 0) // 0 = chunked, the body is open-ended
    }

    private fun HttpExchange.write(text: String) {
        responseBody.write(text.toByteArray())
        responseBody.flush()
    }

    private val messageStart = Fixtures.lines("text_only").take(2).joinToString("\n") + "\n\n"
    private val firstDelta = """
        event: content_block_start
        data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}

        event: content_block_delta
        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello"}}

    """.trimIndent() + "\n"

    @Test
    fun sendsTheContractHeadersAndBody() {
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.startStream()
            exchange.write(Fixtures.lines("text_only").joinToString("\n"))
            exchange.close()
        }
        val client = AnthropicClient(transport) { key }

        val events = runBlocking { withTimeout(15_000) { client.stream(request()).toList() } }
        assertEquals("Hello there.", (events.last() as AiEvent.Completed).message.text)

        val sent = seen.get()!!
        assertEquals("POST", sent.method)
        assertEquals("/v1/messages", sent.path)
        assertEquals(key, sent.headers["x-api-key"])
        assertEquals("2026-10-21", sent.headers["anthropic-version"])
        assertTrue(sent.headers["content-type"]!!.startsWith("application/json"))
        assertEquals("text/event-stream", sent.headers["accept"])
        assertEquals("server-side-fallback-2026-07-01", sent.headers["anthropic-beta"])
        assertTrue(sent.body.contains("\"fallbacks\":\"default\""))
        assertFalse(sent.body.contains(key))
    }

    @Test
    fun theBetaHeaderIsAbsentWithoutFallbacks() {
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.startStream()
            exchange.write(Fixtures.lines("text_only").joinToString("\n"))
            exchange.close()
        }
        val client = AnthropicClient(transport) { key }
        runBlocking { withTimeout(15_000) { client.stream(request("claude-haiku-5-5")).toList() } }

        val sent = seen.get()!!
        assertNull(sent.headers["anthropic-beta"])
        assertEquals(key, sent.headers["x-api-key"])
        assertFalse(sent.body.contains("fallbacks"))
    }

    @Test
    fun anErrorStatusIsMappedAndTheEchoedKeyIsRedacted() {
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            val body = """{"type":"error","error":{"type":"invalid_request_error","message":"bad $key"}}""".toByteArray()
            exchange.sendResponseHeaders(400, body.size.toLong())
            exchange.responseBody.write(body)
            exchange.close()
        }
        val events = runBlocking { withTimeout(15_000) { AnthropicClient(transport) { key }.stream(request("claude-haiku-5-5")).toList() } }
        assertEquals(listOf<AiEvent>(AiEvent.Failed(AiError.BadRequest("invalid_request_error"), null)), events)
    }

    @Test
    fun chunksArriveBeforeTheBodyEnds() {
        val release = CountDownLatch(1)
        val bodyEnded = AtomicBoolean(false)
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.startStream()
            exchange.write(messageStart + firstDelta)
            // Hold the rest back until the client has shown it received the first chunk.
            release.await(15, TimeUnit.SECONDS)
            exchange.write(Fixtures.lines("text_only").drop(8).joinToString("\n"))
            bodyEnded.set(true)
            exchange.close()
        }
        val client = AnthropicClient(transport) { key }
        var firstTextBeforeEnd = false
        val events = mutableListOf<AiEvent>()
        runBlocking {
            withTimeout(20_000) {
                client.stream(request()).collect { event ->
                    events += event
                    if (event is AiEvent.TextDelta && !release.await(0, TimeUnit.SECONDS)) {
                        firstTextBeforeEnd = !bodyEnded.get()
                        release.countDown()
                    }
                }
            }
        }
        assertTrue("the first text must arrive while the server is still holding the body open", firstTextBeforeEnd)
        assertEquals(AiEvent.TextDelta("Hello"), events.first { it is AiEvent.TextDelta })
    }

    @Test
    fun cancellingClosesTheSocket() {
        val socketClosed = CountDownLatch(1)
        val finishedNormally = AtomicBoolean(false)
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.startStream()
            exchange.write(messageStart)
            try {
                // A closed socket makes a write fail within a write or two.
                repeat(200) {
                    Thread.sleep(50)
                    exchange.write("event: ping\ndata: {\"type\":\"ping\"}\n\n")
                }
                finishedNormally.set(true)
            } catch (_: IOException) {
                socketClosed.countDown()
            } finally {
                runCatching { exchange.close() }
            }
        }
        val started = CompletableDeferred<Unit>()
        val client = AnthropicClient(transport) { key }
        runBlocking {
            val job = launch {
                client.stream(request()).collect { if (it is AiEvent.Started) started.complete(Unit) }
            }
            withTimeout(15_000) { started.await() }
            job.cancelAndJoin()
        }
        assertTrue("the server should see the connection close", socketClosed.await(15, TimeUnit.SECONDS))
        assertFalse(finishedNormally.get())
    }

    @Test
    fun aKeyThatTheHeaderLayerRejectsNeverShowsUpInTheError() {
        val badKey = "$key\n"
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        val events = runBlocking { withTimeout(15_000) { AnthropicClient(transport) { badKey }.stream(request()).toList() } }
        val failed = events.single() as AiEvent.Failed
        assertFalse(failed.toString().contains(key))
        assertNull("the request must not reach the server with a malformed header", seen.get())
    }

    @Test
    fun noUrlCanSteerTheTestTransportAwayFromLoopback() {
        server.createContext("/v1/messages") { exchange ->
            record(exchange)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        // userinfo tricks that a prefix check on a caller-supplied base URL would let through
        for (url in listOf(
            "https://127.0.0.1:1@evil.example/v1/messages",
            "https://evil.example@api.anthropic.com/v1/messages",
        )) {
            seen.set(null)
            runBlocking { withTimeout(15_000) { transport.postStreaming(url, emptyMap(), "{}") { it.status } } }
            assertEquals("/v1/messages", seen.get()!!.path)
        }
        assertThrows(IllegalArgumentException::class.java) { KtorHttpTransport(0) }
        assertThrows(IllegalArgumentException::class.java) { KtorHttpTransport(70_000) }
    }

    @Test
    fun theRequestIsNotResentWhenTheConnectionDropsAfterItWasRead() {
        val hits = java.util.concurrent.atomic.AtomicInteger()
        server.createContext("/v1/messages") { exchange ->
            hits.incrementAndGet()
            exchange.requestBody.readBytes()
            exchange.close() // no response at all
        }
        val events = runBlocking { withTimeout(15_000) { AnthropicClient(transport) { key }.stream(request()).toList() } }
        assertTrue(events.single() is AiEvent.Failed)
        assertEquals("the request must reach the server once", 1, hits.get())
    }

    @Test
    fun okHttpConnectionRetryIsOff() {
        val builder = okhttp3.OkHttpClient.Builder()
        assertTrue(builder.build().retryOnConnectionFailure)
        KtorHttpTransport.configureOkHttp(builder)
        assertFalse(builder.build().retryOnConnectionFailure)
    }

    @Test
    fun theTransportRefusesPlainHttpUrls() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { transport.postStreaming("http://api.anthropic.com/v1/messages", emptyMap(), "{}") { } }
        }
        assertFalse(error.message.orEmpty().contains("anthropic"))
    }
}
