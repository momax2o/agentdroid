package com.mohabfawzy.agentdroid.ai.model

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class Usage(
    val input: Long = 0,
    val output: Long = 0,
    val cacheWrite: Long = 0,
    val cacheRead: Long = 0,
) {
    operator fun plus(o: Usage): Usage =
        Usage(input + o.input, output + o.output, cacheWrite + o.cacheWrite, cacheRead + o.cacheRead)
}

/** Tokens spent on one model within a turn (a fallback turn has more than one). */
data class ModelUsage(val model: String, val usage: Usage)

data class ChatRequest(
    val model: String,
    val system: String,
    val tools: List<JsonObject>,
    val messages: List<JsonObject>,
    val maxTokens: Int = 16_000,
)

/** [input] is null when the tool's JSON did not parse. */
data class ToolUse(val id: String, val name: String, val input: JsonObject?)

data class AssembledMessage(
    val model: String,
    val content: List<JsonObject>,
    val stopReason: String?,
    val usage: Usage,
    val brokenToolInputs: Set<String>,
    /** Per-model usage from `usage.iterations`; empty when the stream carried none. */
    val perModelUsage: List<ModelUsage> = emptyList(),
) {
    /** Usage per model that did the work. Price each by its own model, never by the requested one. */
    val usageByModel: List<ModelUsage>
        get() = perModelUsage.ifEmpty { listOf(ModelUsage(model, usage)) }

    /** Text blocks joined, in order. */
    val text: String
        get() = content.filter { it.type == "text" }.joinToString("") { it.string("text").orEmpty() }

    val toolUses: List<ToolUse>
        get() = content.filter { it.type == "tool_use" }.mapNotNull { block ->
            val id = block.string("id") ?: return@mapNotNull null
            val name = block.string("name") ?: return@mapNotNull null
            ToolUse(id, name, if (id in brokenToolInputs) null else block["input"] as? JsonObject)
        }

    private val JsonObject.type: String? get() = string("type")

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}

sealed interface AiEvent {
    data class Started(val model: String, val usage: Usage) : AiEvent
    data class TextDelta(val text: String) : AiEvent
    data class Completed(val message: AssembledMessage) : AiEvent
    data class Failed(val error: AiError, val usage: Usage?) : AiEvent
}

/** Never throws for API or network errors: they arrive as [AiEvent.Failed]. */
interface AiProvider {
    fun stream(request: ChatRequest): Flow<AiEvent>
}
