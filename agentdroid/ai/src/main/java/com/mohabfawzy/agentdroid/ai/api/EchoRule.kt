package com.mohabfawzy.agentdroid.ai.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What to store in history for an assistant message. When the stream switched models
 * part-way (a `fallback` block), the thinking and tool calls that came before that
 * boundary belong to the model that was dropped: they are removed, and everything
 * from the boundary on (the `fallback` block itself included) is echoed as received.
 * A message with no fallback is returned unchanged.
 */
object EchoRule {
    private val DROPPED_BEFORE_BOUNDARY = setOf("thinking", "redacted_thinking", "tool_use")

    fun forHistory(content: List<JsonObject>): List<JsonObject> {
        val boundary = content.indexOfLast { it.type() == "fallback" }
        if (boundary < 0) return content
        return content.filterIndexed { i, block -> i >= boundary || block.type() !in DROPPED_BEFORE_BOUNDARY }
    }

    private fun JsonObject.type(): String? = (get("type") as? JsonPrimitive)?.takeIf { it.isString }?.content
}
