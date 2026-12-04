package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.ToolUse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ToolInputsTest {
    private fun use(name: String, json: String?): ToolUse =
        ToolUse("toolu_1", name, json?.let { Json.parseToJsonElement(it) as JsonObject })

    private fun parse(name: String, json: String?) = ToolInputs.parse(use(name, json))

    @Test
    fun openApp() {
        assertEquals(ParsedTool.OpenApp("Chrome"), parse("open_app", """{"app_name":"Chrome"}"""))
    }

    @Test
    fun call() {
        assertEquals(ParsedTool.Call("Sara"), parse("call_contact", """{"contact_name":"Sara"}"""))
    }

    @Test
    fun messageSmsAndWhatsApp() {
        assertEquals(
            ParsedTool.Message("Sara", "On my way", MessageChannel.Sms),
            parse("send_message", """{"contact_name":"Sara","message":"On my way","app":"sms"}"""),
        )
        assertEquals(
            ParsedTool.Message("Sara", "تمام", MessageChannel.WhatsApp),
            parse("send_message", """{"contact_name":"Sara","message":"تمام","app":"whatsapp"}"""),
        )
    }

    @Test
    fun messageWithUnknownChannelIsInvalid() {
        assertEquals(
            ParsedTool.Invalid("send_message"),
            parse("send_message", """{"contact_name":"Sara","message":"hi","app":"telegram"}"""),
        )
    }

    @Test
    fun alarm() {
        assertEquals(ParsedTool.Alarm(7, 0, null), parse("set_alarm", """{"time":"07:00"}"""))
        assertEquals(ParsedTool.Alarm(23, 59, "Gym"), parse("set_alarm", """{"time":"23:59","label":"Gym"}"""))
    }

    @Test
    fun timer() {
        assertEquals(ParsedTool.Timer(600, null), parse("start_timer", """{"duration_seconds":600}"""))
        assertEquals(ParsedTool.Timer(86400, "Pasta"), parse("start_timer", """{"duration_seconds":86400,"label":"Pasta"}"""))
    }

    @Test
    fun event() {
        assertEquals(
            ParsedTool.Event("Dentist", LocalDateTime.of(2026, 12, 5, 10, 0), LocalDateTime.of(2026, 12, 5, 11, 30), "Clinic"),
            parse("create_event", """{"title":"Dentist","start":"2026-12-05T10:00","end":"2026-12-05T11:30","location":"Clinic"}"""),
        )
        assertEquals(
            ParsedTool.Event("Dentist", LocalDateTime.of(2026, 12, 5, 10, 0), null, null),
            parse("create_event", """{"title":"Dentist","start":"2026-12-05T10:00"}"""),
        )
    }

    @Test
    fun nullInputIsInvalid() {
        assertEquals(ParsedTool.Invalid("open_app"), parse("open_app", null))
    }

    @Test
    fun emptyObjectIsInvalidWhenFieldsAreRequired() {
        assertEquals(ParsedTool.Invalid("open_app"), parse("open_app", "{}"))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", "{}"))
    }

    @Test
    fun blankAndWrongTypedFieldsAreInvalid() {
        assertEquals(ParsedTool.Invalid("open_app"), parse("open_app", """{"app_name":"  "}"""))
        assertEquals(ParsedTool.Invalid("open_app"), parse("open_app", """{"app_name":5}"""))
        assertEquals(ParsedTool.Invalid("call_contact"), parse("call_contact", """{"contact_name":null}"""))
        assertEquals(ParsedTool.Invalid("start_timer"), parse("start_timer", """{"duration_seconds":"60"}"""))
        assertEquals(ParsedTool.Invalid("start_timer"), parse("start_timer", """{"duration_seconds":1.5}"""))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"07:00","label":3}"""))
    }

    @Test
    fun badTimeIsInvalid() {
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"7:00"}"""))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"24:00"}"""))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"07:60"}"""))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"07:00:00"}"""))
    }

    @Test
    fun zeroTimerIsInvalid() {
        assertEquals(ParsedTool.Invalid("start_timer"), parse("start_timer", """{"duration_seconds":0}"""))
        assertEquals(ParsedTool.Invalid("start_timer"), parse("start_timer", """{"duration_seconds":-5}"""))
        assertEquals(ParsedTool.Invalid("start_timer"), parse("start_timer", """{"duration_seconds":86401}"""))
    }

    @Test
    fun badDateIsInvalid() {
        assertEquals(ParsedTool.Invalid("create_event"), parse("create_event", """{"title":"x","start":"tomorrow 10am"}"""))
        assertEquals(
            ParsedTool.Invalid("create_event"),
            parse("create_event", """{"title":"x","start":"2026-12-05T10:00","end":"soon"}"""),
        )
    }

    @Test
    fun endBeforeStartIsInvalid() {
        assertEquals(
            ParsedTool.Invalid("create_event"),
            parse("create_event", """{"title":"x","start":"2026-12-05T10:00","end":"2026-12-05T09:00"}"""),
        )
        assertEquals(
            ParsedTool.Invalid("create_event"),
            parse("create_event", """{"title":"x","start":"2026-12-05T10:00","end":"2026-12-05T10:00"}"""),
        )
    }

    @Test
    fun unknownToolIsInvalid() {
        assertEquals(ParsedTool.Invalid("delete_everything"), parse("delete_everything", """{"a":1}"""))
    }

    @Test
    fun overlongTextIsInvalid() {
        val big = "a".repeat(4001)
        val ok = "a".repeat(4000)
        assertEquals(ParsedTool.Invalid("call_contact"), parse("call_contact", """{"contact_name":"$big"}"""))
        assertEquals(ParsedTool.Call(ok), parse("call_contact", """{"contact_name":"$ok"}"""))
        assertEquals(ParsedTool.Invalid("send_message"), parse("send_message", """{"contact_name":"S","message":"$big","app":"sms"}"""))
        assertEquals(ParsedTool.Invalid("create_event"), parse("create_event", """{"title":"$big","start":"2026-12-05T10:00"}"""))
        assertEquals(ParsedTool.Invalid("set_alarm"), parse("set_alarm", """{"time":"07:00","label":"$big"}"""))
    }

    @Test
    fun blankOptionalFieldsBecomeNull() {
        assertEquals(ParsedTool.Alarm(6, 30, null), parse("set_alarm", """{"time":"06:30","label":" "}"""))
    }
}
