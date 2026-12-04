package com.mohabfawzy.agentdroid.ai.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The system prompt and the six tool schemas sent to Claude. Changing the prompt means bumping [PROMPT_VERSION]. */
object ToolCatalog {
    const val PROMPT_VERSION = 1

    /** 24-hour HH:mm. [ToolInputs] checks the same pattern, so the schema and the validator cannot drift. */
    internal const val TIME_PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d\$"
    internal const val MAX_TIMER_SECONDS = 86_400

    val systemPrompt: String = listOf(
        "You are Claude, built into the owner's Android home screen. The owner talks or types to you from the home screen.",
        "Keep answers short and plain: they appear in a small sheet and may be read aloud. No markdown, no emoji, no lists unless asked.",
        "Answer in the language the owner used. Egyptian Arabic is common.",
        "To act on the phone, call the tools. A tool call only proposes a step: the owner sees a plan with a checkbox per step and decides. Never say a step is done; say what the plan will do.",
        "Use people's and apps' names exactly as the owner said them; the phone looks them up. If a request is ambiguous, such as which person or what time, ask one short question instead of guessing.",
        "The owner's local time comes with each message. Alarms use 24-hour HH:mm. Events use the owner's local time.",
        "For messages, write the full text the owner wants sent, in their language and voice.",
        "You can't read the owner's messages, calendar, files or notifications yet. If asked, say so in one line.",
    ).joinToString("\n")

    val tools: List<JsonObject> = listOf(
        tool(
            "open_app", "Open an app on the phone.",
            required = listOf("app_name"),
            "app_name" to string("The app's name as the owner said it"),
        ),
        tool(
            "call_contact", "Call a person from the owner's contacts.",
            required = listOf("contact_name"),
            "contact_name" to string(),
        ),
        tool(
            "send_message", "Prepare a text or WhatsApp message to a contact. The owner presses send.",
            required = listOf("contact_name", "message", "app"),
            "contact_name" to string(),
            "message" to string("The full text to send"),
            "app" to buildJsonObject {
                put("type", "string")
                put("enum", JsonArray(listOf(JsonPrimitive("sms"), JsonPrimitive("whatsapp"))))
            },
        ),
        tool(
            "set_alarm", "Set an alarm on the phone's clock.",
            required = listOf("time"),
            "time" to buildJsonObject {
                put("type", "string")
                put("pattern", TIME_PATTERN)
                put("description", "24-hour HH:mm")
            },
            "label" to string(),
        ),
        tool(
            "start_timer", "Start a countdown timer.",
            required = listOf("duration_seconds"),
            "duration_seconds" to buildJsonObject {
                put("type", "integer")
                put("minimum", 1)
                put("maximum", MAX_TIMER_SECONDS)
            },
            "label" to string(),
        ),
        tool(
            "create_event", "Add a calendar event. The owner saves it.",
            required = listOf("title", "start"),
            "title" to string(),
            "start" to string("Local date and time, yyyy-MM-ddTHH:mm"),
            "end" to string("Local date and time, yyyy-MM-ddTHH:mm"),
            "location" to string(),
        ),
    )

    private fun string(description: String? = null) = buildJsonObject {
        put("type", "string")
        if (description != null) put("description", description)
    }

    private fun tool(
        name: String,
        description: String,
        required: List<String>,
        vararg properties: Pair<String, JsonObject>,
    ) = buildJsonObject {
        put("name", name)
        put("description", description)
        put("input_schema", buildJsonObject {
            put("type", "object")
            put("properties", JsonObject(properties.toMap()))
            put("required", JsonArray(required.map { JsonPrimitive(it) }))
            put("additionalProperties", false)
        })
        put("eager_input_streaming", true)
    }
}
