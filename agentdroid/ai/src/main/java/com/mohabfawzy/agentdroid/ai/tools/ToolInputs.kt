package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.ToolUse
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

sealed interface ParsedTool {
    data class OpenApp(val appName: String) : ParsedTool
    data class Call(val contactName: String) : ParsedTool
    data class Message(val contactName: String, val text: String, val channel: MessageChannel) : ParsedTool
    data class Alarm(val hour: Int, val minute: Int, val label: String?) : ParsedTool
    data class Timer(val seconds: Int, val label: String?) : ParsedTool
    data class Event(val title: String, val start: LocalDateTime, val end: LocalDateTime?, val location: String?) : ParsedTool

    /** Broken JSON, an unknown tool, or input that does not fit the tool's schema. Never runnable. */
    data class Invalid(val toolName: String) : ParsedTool
}

/**
 * Checks a tool call against its schema. Eager input streaming means Claude's arguments can be
 * incomplete or malformed, so this is the only gate between a model and a plan row.
 * Fields the schema does not list are ignored: rows are drawn from the known fields only.
 */
object ToolInputs {
    /** Longest text accepted in any field; longer is Invalid, so a row can always be shown and sent. */
    internal const val MAX_TEXT = 4000

    private val timeRegex = Regex(ToolCatalog.TIME_PATTERN)

    fun parse(use: ToolUse): ParsedTool {
        val input = use.input ?: return invalid(use)
        return parseObject(use.name, input) ?: invalid(use)
    }

    private fun invalid(use: ToolUse) = ParsedTool.Invalid(use.name)

    private fun parseObject(name: String, input: JsonObject): ParsedTool? = when (name) {
        "open_app" -> required(input, "app_name")?.let { ParsedTool.OpenApp(it) }

        "call_contact" -> required(input, "contact_name")?.let { ParsedTool.Call(it) }

        "send_message" -> {
            val contact = required(input, "contact_name")
            val text = required(input, "message")
            val channel = when (required(input, "app")) {
                "sms" -> MessageChannel.Sms
                "whatsapp" -> MessageChannel.WhatsApp
                else -> null
            }
            if (contact != null && text != null && channel != null) ParsedTool.Message(contact, text, channel) else null
        }

        "set_alarm" -> {
            val time = required(input, "time")
            val label = optional(input, "label")
            if (time != null && label != null && timeRegex.matches(time)) {
                ParsedTool.Alarm(time.substring(0, 2).toInt(), time.substring(3, 5).toInt(), label.value)
            } else null
        }

        "start_timer" -> {
            val seconds = integer(input, "duration_seconds")
            val label = optional(input, "label")
            if (seconds != null && label != null && seconds in 1..ToolCatalog.MAX_TIMER_SECONDS) {
                ParsedTool.Timer(seconds, label.value)
            } else null
        }

        "create_event" -> {
            val title = required(input, "title")
            val start = required(input, "start")?.let(::dateTime)
            val endText = optional(input, "end")
            val end = endText?.value?.let(::dateTime)
            val location = optional(input, "location")
            val endOk = endText != null && (endText.value == null || (end != null && start != null && end.isAfter(start)))
            if (title != null && start != null && endOk && location != null) {
                ParsedTool.Event(title, start, end, location.value)
            } else null
        }

        else -> null
    }

    /** A required, non-blank string. Null when missing, blank or not a string. */
    private fun required(input: JsonObject, key: String): String? {
        val p = input[key] as? JsonPrimitive ?: return null
        if (p is JsonNull || !p.isString) return null
        return p.content.takeIf { it.isNotBlank() && it.length <= MAX_TEXT }
    }

    /** Wraps an optional string so "absent or blank" (value null) differs from "wrong type" (null result). */
    private class Opt(val value: String?)

    private fun optional(input: JsonObject, key: String): Opt? {
        val e = input[key] ?: return Opt(null)
        if (e is JsonNull) return Opt(null)
        val p = e as? JsonPrimitive ?: return null
        if (!p.isString) return null
        if (p.content.length > MAX_TEXT) return null
        return Opt(p.content.takeIf { it.isNotBlank() })
    }

    private fun integer(input: JsonObject, key: String): Int? {
        val p = input[key] as? JsonPrimitive ?: return null
        if (p is JsonNull || p.isString) return null
        return p.intOrNull
    }

    private fun dateTime(text: String): LocalDateTime? = try {
        LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    } catch (_: DateTimeParseException) {
        null
    }
}
