package com.mohabfawzy.agentdroid.ai.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCatalogTest {
    private fun tool(name: String): JsonObject = ToolCatalog.tools.single { it["name"]!!.jsonPrimitive.content == name }
    private fun schema(name: String) = tool(name)["input_schema"]!!.jsonObject
    private fun props(name: String) = schema(name)["properties"]!!.jsonObject
    private fun required(name: String) = schema(name)["required"]!!.jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun sixToolsWithEagerStreaming() {
        val names = ToolCatalog.tools.map { it["name"]!!.jsonPrimitive.content }
        assertEquals(
            listOf("open_app", "call_contact", "send_message", "set_alarm", "start_timer", "create_event"),
            names,
        )
        ToolCatalog.tools.forEach {
            assertTrue(it["eager_input_streaming"]!!.jsonPrimitive.boolean)
            assertTrue(it["description"]!!.jsonPrimitive.content.isNotBlank())
        }
    }

    @Test
    fun schemasDisallowExtraProperties() {
        ToolCatalog.tools.forEach {
            val schema = it["input_schema"]!!.jsonObject
            assertEquals("object", schema["type"]!!.jsonPrimitive.content)
            assertEquals(false, schema["additionalProperties"]!!.jsonPrimitive.boolean)
        }
    }

    @Test
    fun promptVersionIsOne() {
        assertEquals(1, ToolCatalog.PROMPT_VERSION)
    }

    @Test
    fun requiredFieldsMatchTheBrief() {
        assertEquals(listOf("app_name"), required("open_app"))
        assertEquals(listOf("contact_name"), required("call_contact"))
        assertEquals(listOf("contact_name", "message", "app"), required("send_message"))
        assertEquals(listOf("time"), required("set_alarm"))
        assertEquals(listOf("duration_seconds"), required("start_timer"))
        assertEquals(listOf("title", "start"), required("create_event"))
    }

    @Test
    fun everyRequiredFieldHasAProperty() {
        ToolCatalog.tools.forEach {
            val name = it["name"]!!.jsonPrimitive.content
            required(name).forEach { field -> assertTrue("$name.$field", field in props(name)) }
        }
    }

    @Test
    fun alarmTimeHasThePattern() {
        assertEquals("^([01]\\d|2[0-3]):[0-5]\\d$", props("set_alarm")["time"]!!.jsonObject["pattern"]!!.jsonPrimitive.content)
    }

    @Test
    fun timerDurationIsBounded() {
        val d = props("start_timer")["duration_seconds"]!!.jsonObject
        assertEquals("integer", d["type"]!!.jsonPrimitive.content)
        assertEquals(1, d["minimum"]!!.jsonPrimitive.int)
        assertEquals(86400, d["maximum"]!!.jsonPrimitive.int)
    }

    @Test
    fun messageChannelIsAnEnum() {
        val app = props("send_message")["app"]!!.jsonObject
        assertEquals(JsonArray(listOf(JsonPrimitive("sms"), JsonPrimitive("whatsapp"))), app["enum"])
    }

    @Test
    fun systemPromptIsTheBriefsText() {
        val p = ToolCatalog.systemPrompt
        assertTrue(p.startsWith("You are Claude, built into the owner's Android home screen."))
        assertTrue(p.endsWith("If asked, say so in one line."))
        assertEquals(8, p.lines().size)
        assertTrue("Never say a step is done; say what the plan will do." in p)
    }
}
