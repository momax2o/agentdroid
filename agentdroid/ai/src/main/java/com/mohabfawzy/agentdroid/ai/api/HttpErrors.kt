package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Maps a non-2xx response. The request headers are never an input, so they cannot appear in the
 * result. For 400, 403, 404 and 413 the `detail` is the API's `error.type` (a fixed code such as
 * `invalid_request_error`), never its message text, which can echo the request.
 */
fun mapHttpError(status: Int, headers: Map<String, String>, body: String): AiError {
    fun detail(): String? = apiErrorType(body)
    return when (status) {
        401 -> AiError.InvalidKey
        402 -> AiError.Billing
        403 -> AiError.Permission(detail())
        400, 404, 413 -> AiError.BadRequest(detail())
        // A spend cap sends no retry-after: then there is no countdown to show.
        429 -> AiError.RateLimited(retryAfterSeconds(headers))
        else -> AiError.ProviderDown // 500-599 including 529, and anything unexpected
    }
}

/**
 * Maps anything thrown while talking to the API. Only the type is looked at: never `message`,
 * `cause` or `toString()`, because a header exception can carry the key.
 */
fun classifyFailure(t: Throwable): AiError {
    // Ktor wraps a failed body read in an IOException, so a timeout can sit below the top.
    val chain = generateSequence(t) { it.cause }.take(MAX_CAUSE_DEPTH).toList()
    return when {
        chain.any { it.isTimeout() } -> AiError.ProviderDown
        t is IOException -> AiError.Offline
        else -> AiError.ProviderDown
    }
}

private const val MAX_CAUSE_DEPTH = 8

private fun Throwable.isTimeout(): Boolean =
    this is SocketTimeoutException || this is io.ktor.client.network.sockets.SocketTimeoutException ||
        this is HttpRequestTimeoutException

/** The stream's `error` event type decides the error; its text is never used. */
internal fun mapStreamError(type: String): AiError =
    if (type == "rate_limit_error") AiError.RateLimited(null) else AiError.ProviderDown

/** `error.message` of an API error body. Raw API text: for checks only, never kept. */
internal fun apiErrorMessage(body: String): String? = try {
    val error = (Json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
    (error?.get("message") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
} catch (_: Exception) {
    null
}

private fun retryAfterSeconds(headers: Map<String, String>): Int? =
    headers.entries.firstOrNull { it.key.equals("retry-after", ignoreCase = true) }
        ?.value?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

private val errorTypeShape = Regex("[a-z][a-z0-9_]{0,63}")

/** `error.type` when it is a plain snake_case code (so it cannot hold a key or free text), else null. */
internal fun apiErrorType(body: String): String? = try {
    val error = (Json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
    (error?.get("type") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf(errorTypeShape::matches)
} catch (_: Exception) {
    null
}
