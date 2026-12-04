package com.mohabfawzy.agentdroid.ai.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class EchoRuleTest {
    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
    private fun types(content: List<JsonObject>) = content.map { it["type"]!!.jsonPrimitive.content }

    @Test
    fun fallbackEchoDropsThinkingBeforeBoundary() {
        val content = Fixtures.assemble("fallback_mid").first.finish().content
        assertEquals(listOf("thinking", "text", "fallback", "thinking", "text"), types(content))

        val echoed = EchoRule.forHistory(content)
        assertEquals(listOf("text", "fallback", "thinking", "text"), types(echoed))
        assertEquals("sig-b", echoed[2]["signature"]!!.jsonPrimitive.content)
        assertEquals("Part", echoed[0]["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun noFallbackKeepsEverything() {
        val content = Fixtures.assemble("text_only").first.finish().content
        assertEquals(content, EchoRule.forHistory(content))
    }

    @Test
    fun toolUseBeforeBoundaryDropped() {
        val content = listOf(
            obj("""{"type":"tool_use","id":"toolu_09","name":"x","input":{}}"""),
            obj("""{"type":"text","text":"a"}"""),
            obj("""{"type":"fallback","from":{"model":"a"},"to":{"model":"b"}}"""),
            obj("""{"type":"tool_use","id":"toolu_10","name":"x","input":{}}"""),
        )
        val echoed = EchoRule.forHistory(content)
        assertEquals(listOf("text", "fallback", "tool_use"), types(echoed))
        assertEquals("toolu_10", echoed[2]["id"]!!.jsonPrimitive.content)
    }
}
