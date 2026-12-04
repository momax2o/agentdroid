package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.Usage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

sealed interface StreamEvent {
    data class MessageStart(val model: String, val usage: Usage) : StreamEvent
    data class BlockStart(val index: Int, val block: JsonObject) : StreamEvent
    data class BlockDelta(val index: Int, val delta: JsonObject) : StreamEvent
    data class BlockStop(val index: Int) : StreamEvent
    data class MessageDelta(val stopReason: String?, val outputTokens: Long?) : StreamEvent
    data object MessageStop : StreamEvent
    data object Ping : StreamEvent
    data class Error(val type: String, val message: String?) : StreamEvent

    /** An event type this build does not know: skipped, never fatal. */
    data class Unknown(val type: String) : StreamEvent
}

object StreamEventDecoder {
    const val MALFORMED = "malformed_event"

    /** Never throws. Bad JSON or a known event missing its fields gives `Error("malformed_event", null)`. */
    fun decode(e: SseEvent): StreamEvent {
        val root = try {
            Json.parseToJsonElement(e.data) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return malformed()

        val type = root.string("type") ?: e.event ?: return malformed()
        return decodeKnown(type, root) ?: if (type in KNOWN) malformed() else StreamEvent.Unknown(type)
    }

    private val KNOWN = setOf(
        "message_start", "content_block_start", "content_block_delta", "content_block_stop",
        "message_delta", "message_stop", "ping", "error",
    )

    private fun malformed() = StreamEvent.Error(MALFORMED, null)

    private fun decodeKnown(type: String, root: JsonObject): StreamEvent? = when (type) {
        "message_start" -> {
            val message = root.obj("message")
            val model = message?.string("model")
            if (message == null || model == null) null
            else StreamEvent.MessageStart(model, usageOf(message.obj("usage")))
        }
        "content_block_start" -> {
            val index = root.int("index")
            val block = root.obj("content_block")
            if (index == null || block == null) null else StreamEvent.BlockStart(index, block)
        }
        "content_block_delta" -> {
            val index = root.int("index")
            val delta = root.obj("delta")
            if (index == null || delta == null) null else StreamEvent.BlockDelta(index, delta)
        }
        "content_block_stop" -> root.int("index")?.let { StreamEvent.BlockStop(it) }
        "message_delta" -> StreamEvent.MessageDelta(
            stopReason = root.obj("delta")?.string("stop_reason"),
            outputTokens = root.obj("usage")?.long("output_tokens"),
        )
        "message_stop" -> StreamEvent.MessageStop
        "ping" -> StreamEvent.Ping
        "error" -> {
            val error = root.obj("error")
            StreamEvent.Error(error?.string("type") ?: "error", error?.string("message"))
        }
        else -> null
    }

    private fun usageOf(usage: JsonObject?): Usage = Usage(
        input = usage?.long("input_tokens") ?: 0,
        output = usage?.long("output_tokens") ?: 0,
        cacheWrite = usage?.long("cache_creation_input_tokens") ?: 0,
        cacheRead = usage?.long("cache_read_input_tokens") ?: 0,
    )

    private fun JsonElement?.primitive(): JsonPrimitive? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }
    private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
    private fun JsonObject.string(key: String): String? = get(key).primitive()?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.int(key: String): Int? = get(key).primitive()?.intOrNull
    private fun JsonObject.long(key: String): Long? = get(key).primitive()?.longOrNull
}
