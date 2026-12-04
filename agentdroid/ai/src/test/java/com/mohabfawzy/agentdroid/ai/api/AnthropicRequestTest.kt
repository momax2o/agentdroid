package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AnthropicRequestTest {
    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun request(model: String, tools: List<JsonObject> = listOf(obj("""{"name":"set_alarm"}"""))) = ChatRequest(
        model = model,
        system = "You are the launcher assistant.",
        tools = tools,
        messages = listOf(obj("""{"role":"user","content":"Hi"}""")),
    )

    @Test
    fun opusBodyMatchesContract() {
        val body = AnthropicRequest.body(request("claude-opus-5-5"), withFallbacks = true)
        assertEquals(
            setOf("model", "max_tokens", "stream", "system", "tools", "messages", "output_config", "cache_control", "fallbacks"),
            body.keys,
        )
        assertEquals(JsonPrimitive("claude-opus-5-5"), body["model"])
        assertEquals(JsonPrimitive(16000), body["max_tokens"])
        assertEquals(JsonPrimitive(true), body["stream"])
        assertEquals(obj("""{"effort":"low"}"""), body["output_config"])
        assertEquals(obj("""{"type":"ephemeral"}"""), body["cache_control"])
        assertEquals(JsonPrimitive("default"), body["fallbacks"])
        assertEquals(JsonArray(listOf(obj("""{"role":"user","content":"Hi"}"""))), body["messages"])
    }

    @Test
    fun haikuBodyHasNoFallbacks() {
        // Haiku stays declined with fallbacks "default"; we never send the field for it.
        val body = AnthropicRequest.body(request("claude-haiku-5-5"), withFallbacks = true)
        assertFalse(body.containsKey("fallbacks"))
        assertFalse(AnthropicRequest.usesFallbacks("claude-haiku-5-5"))
        val headers = AnthropicRequest.headers("test-key-not-real", AnthropicRequest.usesFallbacks("claude-haiku-5-5"))
        assertFalse(headers.containsKey("anthropic-beta"))
    }

    @Test
    fun unknownModelGetsNoFallbacks() {
        assertFalse(AnthropicRequest.body(request("claude-future-9"), withFallbacks = true).containsKey("fallbacks"))
    }

    @Test
    fun withoutFallbacksTheFieldIsAbsent() {
        assertFalse(AnthropicRequest.body(request("claude-opus-5-5"), withFallbacks = false).containsKey("fallbacks"))
    }

    @Test
    fun emptyToolsAreOmittedNotSentAsEmptyArray() {
        val body = AnthropicRequest.body(request("claude-opus-5-5", tools = emptyList()), withFallbacks = false)
        assertNull(body["tools"])
    }

    @Test
    fun neverSendsSamplingThinkingOrToolChoice() {
        for (model in listOf("claude-opus-5-5", "claude-haiku-5-5")) {
            val keys = AnthropicRequest.body(request(model), withFallbacks = true).keys
            for (forbidden in listOf("temperature", "top_p", "top_k", "thinking", "tool_choice")) {
                assertFalse("$forbidden must not be sent", forbidden in keys)
            }
        }
    }

    @Test
    fun headersMatchContract() {
        val with = AnthropicRequest.headers("test-key-not-real", withFallbacks = true)
        assertEquals("test-key-not-real", with["x-api-key"])
        assertEquals("2026-10-21", with["anthropic-version"])
        assertEquals("text/event-stream", with["accept"])
        assertEquals("server-side-fallback-2026-07-01", with["anthropic-beta"])

        val without = AnthropicRequest.headers("test-key-not-real", withFallbacks = false)
        assertFalse(without.containsKey("anthropic-beta"))
        assertEquals("2026-10-21", without["anthropic-version"])
    }

    @Test
    fun theUrlIsHttps() {
        assertEquals("https://api.anthropic.com/v1/messages", AnthropicRequest.URL)
    }
}
