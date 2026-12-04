package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.ToolUse
import com.mohabfawzy.agentdroid.ai.model.Usage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageAssemblerTest {
    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun finished(name: String) = Fixtures.assemble(name).first.finish()

    @Test
    fun textOnly() {
        val msg = finished("text_only")
        assertEquals(
            listOf(
                obj("""{"type":"thinking","thinking":"","signature":"sig-a"}"""),
                obj("""{"type":"text","text":"Hello there."}"""),
            ),
            msg.content,
        )
        assertEquals(Usage(1200, 42, 0, 800), msg.usage)
        assertEquals("end_turn", msg.stopReason)
        assertEquals("claude-opus-5-5", msg.model)
        assertEquals("Hello there.", msg.text)
    }

    @Test
    fun toolUse() {
        val msg = finished("tool_use")
        assertEquals(
            listOf(ToolUse("toolu_01", "set_alarm", obj("""{"time":"07:00","label":"Gym"}"""))),
            msg.toolUses,
        )
        assertTrue(msg.brokenToolInputs.isEmpty())
        assertEquals("tool_use", msg.stopReason)
        assertEquals("Setting that up.", msg.text)
        // The assembled block carries the parsed input, not the streamed fragments.
        assertEquals(obj("""{"time":"07:00","label":"Gym"}"""), msg.content[1]["input"])
    }

    @Test
    fun maxTokensMarksBrokenInput() {
        val msg = finished("max_tokens")
        assertEquals(setOf("toolu_02"), msg.brokenToolInputs)
        assertEquals("max_tokens", msg.stopReason)
        assertEquals(obj("""{}"""), msg.content[0]["input"])
        assertEquals(listOf(ToolUse("toolu_02", "set_alarm", null)), msg.toolUses)
    }

    @Test
    fun emptyPartialJsonParsesAsEmptyObject() {
        val assembler = MessageAssembler()
        val events = listOf(
            StreamEvent.MessageStart("m", Usage()),
            StreamEvent.BlockStart(0, obj("""{"type":"tool_use","id":"toolu_03","name":"x","input":{}}""")),
            StreamEvent.BlockDelta(0, obj("""{"type":"input_json_delta","partial_json":""}""")),
            StreamEvent.BlockStop(0),
            StreamEvent.MessageStop,
        )
        events.forEach(assembler::accept)
        val msg = assembler.finish()
        assertTrue(msg.brokenToolInputs.isEmpty())
        assertEquals(listOf(ToolUse("toolu_03", "x", obj("{}"))), msg.toolUses)
    }

    @Test
    fun unknownBlockKeptVerbatim() {
        val msg = finished("unknown")
        assertEquals(obj("""{"type":"mystery_block","foo":1}"""), msg.content[0])
        assertEquals("ok", msg.text)
        assertTrue(Fixtures.events("unknown").contains(StreamEvent.Unknown("future_event")))
    }

    @Test
    fun unknownDeltaIgnored() {
        val assembler = MessageAssembler()
        assembler.accept(StreamEvent.BlockStart(0, obj("""{"type":"text","text":""}""")))
        assertNull(assembler.accept(StreamEvent.BlockDelta(0, obj("""{"type":"citations_delta","citation":{}}"""))))
        assertEquals("a", assembler.accept(StreamEvent.BlockDelta(0, obj("""{"type":"text_delta","text":"a"}"""))))
        assembler.accept(StreamEvent.BlockStop(0))
        assertEquals(listOf(obj("""{"type":"text","text":"a"}""")), assembler.finish().content)
    }

    @Test
    fun errorEventDecodes() {
        val events = Fixtures.events("error_midstream")
        assertEquals(StreamEvent.Error("overloaded_error", "Overloaded"), events.last())
    }

    @Test
    fun malformedJsonDecodesToMalformedError() {
        val decoded = StreamEventDecoder.decode(SseEvent("content_block_delta", "{not json"))
        assertEquals(StreamEvent.Error("malformed_event", null), decoded)
    }

    @Test
    fun decoderMapsEveryKnownEvent() {
        val events = Fixtures.events("text_only")
        assertEquals(StreamEvent.MessageStart("claude-opus-5-5", Usage(1200, 1, 0, 800)), events.first())
        assertTrue(events.contains(StreamEvent.Ping))
        assertTrue(events.contains(StreamEvent.BlockStop(0)))
        assertTrue(events.contains(StreamEvent.MessageDelta("end_turn", 42)))
        assertEquals(StreamEvent.MessageStop, events.last())
    }

    @Test
    fun appendedTextReturnedPerDelta() {
        val (_, deltas) = Fixtures.assemble("text_only")
        assertEquals(listOf("Hello", " there."), deltas)
    }

    @Test
    fun truncatedStreamStillFinishesWithItsPartialText() {
        val msg = finished("truncated")
        assertEquals("Hi", msg.text)
        assertNull(msg.stopReason)
    }

    @Test
    fun refusalStopReasonIsReported() {
        val msg = finished("refusal")
        assertEquals("refusal", msg.stopReason)
        assertEquals("I can", msg.text)
    }

    @Test
    fun contentIsAJsonArrayOfObjects() {
        // Guards the fixtures themselves: every content element round-trips as JSON.
        val msg = finished("fallback_mid")
        val encoded = Json.encodeToString(JsonArray.serializer(), JsonArray(msg.content))
        assertEquals("fallback", Json.parseToJsonElement(encoded).let { (it as JsonArray)[2].jsonObject["type"]!!.jsonPrimitive.content })
    }
}
