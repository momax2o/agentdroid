package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AssembledMessage
import com.mohabfawzy.agentdroid.ai.model.ModelUsage
import com.mohabfawzy.agentdroid.ai.model.Usage
import java.util.SortedMap
import java.util.TreeMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Builds the assistant message from decoded stream events. Each block starts as its
 * `content_block_start` JSON and is then filled in by its deltas; unknown block and
 * delta types are kept or ignored, never fatal. Call [finish] after [StreamEvent.MessageStop]
 * (a stream that ended early still finishes, with whatever arrived).
 */
class MessageAssembler(private val requestedModel: String? = null) {
    private class Block(val start: JsonObject) {
        var text: StringBuilder? = null
        var thinking: StringBuilder? = null
        var signature: StringBuilder? = null
        var partialJson: StringBuilder? = null
        var done: JsonObject? = null
    }

    var model: String? = null
        private set

    private var inputUsage = Usage()
    private var outputTokens = 0L
    private var iterations: List<UsageIteration> = emptyList()
    private var stopReason: String? = null
    private val blocks: SortedMap<Int, Block> = TreeMap()
    private val broken = linkedSetOf<String>()

    /** Returns the text appended by a `text_delta`, else null. */
    fun accept(e: StreamEvent): String? {
        when (e) {
            is StreamEvent.MessageStart -> {
                model = e.model
                inputUsage = e.usage
            }
            is StreamEvent.BlockStart -> blocks[e.index] = Block(e.block)
            is StreamEvent.BlockDelta -> return applyDelta(blocks[e.index] ?: return null, e.delta)
            is StreamEvent.BlockStop -> blocks[e.index]?.let(::seal)
            is StreamEvent.MessageDelta -> {
                e.stopReason?.let { stopReason = it }
                e.outputTokens?.let { outputTokens = it }
                e.iterations?.let { iterations = it }
            }
            StreamEvent.MessageStop, StreamEvent.Ping, is StreamEvent.Error, is StreamEvent.Unknown -> Unit
        }
        return null
    }

    /** What the stream has reported so far; null before `message_start`. Used for failed turns. */
    fun usageSoFar(): Usage? {
        if (model == null) return null
        return perModelUsage().fold(Usage()) { total, entry -> total + entry.usage }
    }

    fun finish(): AssembledMessage {
        blocks.values.forEach(::seal)
        val perModel = if (iterations.isEmpty()) emptyList() else perModelUsage()
        return AssembledMessage(
            model = model.orEmpty(),
            content = blocks.values.map { it.done!! },
            stopReason = stopReason,
            usage = perModelUsage().fold(Usage()) { total, entry -> total + entry.usage },
            brokenToolInputs = broken.toSet(),
            perModelUsage = perModel,
        )
    }

    /**
     * With `usage.iterations`, each attempt is billed to the model that ran it and the entries are
     * summed per model. Without it the top-level usage applies, to the model that answered.
     */
    private fun perModelUsage(): List<ModelUsage> {
        val answering = model.orEmpty()
        if (iterations.isEmpty()) {
            // message_start reports output_tokens: 1 as a placeholder; message_delta carries the real count.
            val output = if (outputTokens > 0) outputTokens else inputUsage.output
            return listOf(ModelUsage(answering, inputUsage.copy(output = output)))
        }
        val sums = linkedMapOf<String, Usage>()
        for ((index, iteration) in iterations.withIndex()) {
            // An entry names its own model (a fallback_message always does). A first entry that does
            // not was the requested model's attempt, which can differ from message_start's model.
            val key = iteration.model ?: if (index == 0) requestedModel ?: answering else answering
            sums[key] = (sums[key] ?: Usage()) + iteration.usage
        }
        return sums.map { (name, usage) -> ModelUsage(name, usage) }
    }

    private fun applyDelta(block: Block, delta: JsonObject): String? {
        when (delta.string("type")) {
            "text_delta" -> return delta.string("text")?.also { block.text = (block.text ?: StringBuilder()).append(it) }
            "thinking_delta" -> delta.string("thinking")?.let { block.thinking = (block.thinking ?: StringBuilder()).append(it) }
            "signature_delta" -> delta.string("signature")?.let { block.signature = (block.signature ?: StringBuilder()).append(it) }
            "input_json_delta" -> delta.string("partial_json")?.let {
                block.partialJson = (block.partialJson ?: StringBuilder()).append(it)
            }
            else -> Unit
        }
        return null
    }

    private fun seal(block: Block) {
        if (block.done != null) return
        val fields = block.start.toMutableMap()
        block.text?.let { fields["text"] = JsonPrimitive(block.start.string("text").orEmpty() + it) }
        block.thinking?.let { fields["thinking"] = JsonPrimitive(block.start.string("thinking").orEmpty() + it) }
        block.signature?.let { fields["signature"] = JsonPrimitive(it.toString()) }
        block.partialJson?.let { partial ->
            val raw = partial.toString().trim()
            // An empty input (a tool with no arguments) is {}; anything that does not parse is broken.
            val parsed = if (raw.isEmpty()) JsonObject(emptyMap()) else parseObject(raw)
            if (parsed == null) {
                block.start.string("id")?.let(broken::add)
                fields["input"] = JsonObject(emptyMap())
            } else {
                fields["input"] = parsed
            }
        }
        block.done = JsonObject(fields)
    }

    private fun parseObject(raw: String): JsonObject? = try {
        Json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}
