package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The Messages API request, byte for byte as the contract pins it. Never sent: `temperature`,
 * `top_p`, `top_k`, `thinking`, `tool_choice`.
 */
object AnthropicRequest {
    const val URL = "https://api.anthropic.com/v1/messages"
    const val VERSION = "2026-10-21"
    const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

    /** True when [model] may be sent `fallbacks`. Unknown models get none. */
    fun usesFallbacks(model: String): Boolean = ModelCatalog.find(model)?.supportsFallbacks == true

    /** `tools` is left out when empty (the connection test); `fallbacks` only for models that take it. */
    fun body(request: ChatRequest, withFallbacks: Boolean): JsonObject = buildJsonObject {
        put("model", request.model)
        put("max_tokens", request.maxTokens)
        put("stream", true)
        put("system", request.system)
        if (request.tools.isNotEmpty()) put("tools", JsonArray(request.tools))
        put("messages", JsonArray(request.messages))
        putJsonObject("output_config") { put("effort", "low") }
        putJsonObject("cache_control") { put("type", "ephemeral") }
        if (withFallbacks && usesFallbacks(request.model)) put("fallbacks", "default")
    }

    /** `content-type` is set by the transport with the body. The key goes in `x-api-key` and nowhere else. */
    fun headers(apiKey: String, withFallbacks: Boolean): Map<String, String> = buildMap {
        put("x-api-key", apiKey)
        put("anthropic-version", VERSION)
        put("accept", "text/event-stream")
        if (withFallbacks) put("anthropic-beta", FALLBACK_BETA)
    }
}
