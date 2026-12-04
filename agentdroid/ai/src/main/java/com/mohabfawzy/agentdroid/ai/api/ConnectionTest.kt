package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.Usage
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface ConnectionTestResult {
    data class Ok(
        val model: String,
        val firstTextMillis: Long?,
        val totalMillis: Long,
        val usage: Usage,
    ) : ConnectionTestResult

    data class Failed(val error: AiError) : ConnectionTestResult
}

/**
 * One tiny request to [model]: no tools, 256 tokens. Any completed 200 is a success, even one
 * that ends on `max_tokens`. [ConnectionTestResult.Ok.model] is the model that was asked.
 */
suspend fun AiProvider.testConnection(
    model: String,
    now: () -> Long = System::currentTimeMillis,
): ConnectionTestResult {
    val request = ChatRequest(
        model = model,
        system = "Reply with one word.",
        tools = emptyList(),
        messages = listOf(
            buildJsonObject {
                put("role", "user")
                put("content", "Say ready.")
            },
        ),
        maxTokens = 256,
    )
    val start = now()
    var firstText: Long? = null
    var result: ConnectionTestResult? = null
    stream(request).collect { event ->
        when (event) {
            is AiEvent.TextDelta -> if (firstText == null) firstText = now() - start
            is AiEvent.Completed -> result = ConnectionTestResult.Ok(model, firstText, now() - start, event.message.usage)
            is AiEvent.Failed -> result = ConnectionTestResult.Failed(event.error)
            is AiEvent.Started -> Unit
        }
    }
    return result ?: ConnectionTestResult.Failed(AiError.ProviderDown)
}
