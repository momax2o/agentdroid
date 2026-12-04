package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Longest API message kept in an error (the text is then stored with the turn). */
private const val MAX_DETAIL = 200

/**
 * Maps a non-2xx response. The request headers are never an input, so they cannot appear in the
 * result. The API's `error.message` is kept (cut to 200 characters) for 400, 403, 404 and 413
 * only, after [secrets] and anything shaped like an Anthropic key are replaced.
 */
fun mapHttpError(
    status: Int,
    headers: Map<String, String>,
    body: String,
    secrets: List<String> = emptyList(),
): AiError {
    fun detail(): String? = apiErrorMessage(body)?.let { Redaction.scrub(it, secrets).take(MAX_DETAIL) }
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
fun classifyFailure(t: Throwable): AiError = when (t) {
    is SocketTimeoutException, is io.ktor.client.network.sockets.SocketTimeoutException,
    is HttpRequestTimeoutException -> AiError.ProviderDown
    is IOException -> AiError.Offline
    else -> AiError.ProviderDown
}

/** The stream's `error` event type decides the error; its text is never used. */
internal fun mapStreamError(type: String): AiError =
    if (type == "rate_limit_error") AiError.RateLimited(null) else AiError.ProviderDown

/** `error.message` of an API error body, unredacted: use it for checks, [Redaction.scrub] it before keeping it. */
internal fun apiErrorMessage(body: String): String? = try {
    val error = (Json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
    (error?.get("message") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
} catch (_: Exception) {
    null
}

private fun retryAfterSeconds(headers: Map<String, String>): Int? =
    headers.entries.firstOrNull { it.key.equals("retry-after", ignoreCase = true) }
        ?.value?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

/** Removes the key, and anything that looks like an Anthropic key, from text that may be stored. */
internal object Redaction {
    const val MARK = "[redacted]"
    private val anthropicKey = Regex("sk-ant-[A-Za-z0-9_-]+")

    fun scrub(text: String, secrets: List<String> = emptyList()): String {
        var out = text
        for (secret in secrets) if (secret.isNotEmpty()) out = out.replace(secret, MARK)
        return anthropicKey.replace(out, MARK)
    }
}
