package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HttpErrorsTest {
    private fun body(message: String) = """{"type":"error","error":{"type":"x","message":"$message"}}"""

    private fun map(status: Int, body: String = "", headers: Map<String, String> = emptyMap()) =
        mapHttpError(status, headers, body)

    @Test fun status401IsInvalidKey() = assertEquals(AiError.InvalidKey, map(401, body("bad key")))

    @Test fun status402IsBilling() = assertEquals(AiError.Billing, map(402, body("credit balance too low")))

    @Test fun status403IsPermissionWithMessage() = assertEquals(AiError.Permission("no access"), map(403, body("no access")))

    @Test fun status400IsBadRequestWithMessage() = assertEquals(AiError.BadRequest("bad shape"), map(400, body("bad shape")))

    @Test fun status404IsBadRequest() = assertEquals(AiError.BadRequest("no model"), map(404, body("no model")))

    @Test fun status413IsBadRequest() = assertEquals(AiError.BadRequest("too big"), map(413, body("too big")))

    @Test fun status429ReadsRetryAfter() =
        assertEquals(AiError.RateLimited(12), map(429, body("slow"), mapOf("retry-after" to "12")))

    @Test fun status429WithoutRetryAfterHasNoCountdown() = assertEquals(AiError.RateLimited(null), map(429, body("spend cap")))

    @Test fun status429WithADateRetryAfterHasNoCountdown() =
        assertEquals(AiError.RateLimited(null), map(429, "", mapOf("retry-after" to "Wed, 21 Oct 2026 07:28:00 GMT")))

    @Test fun serverErrorsAreProviderDown() {
        for (status in listOf(500, 502, 503, 529, 599)) assertEquals("$status", AiError.ProviderDown, map(status, body("x")))
    }

    @Test fun anythingElseIsProviderDown() {
        for (status in listOf(200, 301, 408, 418)) assertEquals("$status", AiError.ProviderDown, map(status))
    }

    @Test fun messageIsCutTo200Characters() {
        val error = map(400, body("a".repeat(500))) as AiError.BadRequest
        assertEquals(200, error.detail!!.length)
    }

    @Test fun unreadableBodyHasNoMessage() {
        assertEquals(AiError.BadRequest(null), map(400, "<html>nope</html>"))
        assertEquals(AiError.Permission(null), map(403, ""))
    }

    @Test fun requestHeadersAreNotAPartOfTheResult() {
        // Even a response whose header map echoes the key cannot put it in the error.
        val error = map(400, body("bad"), mapOf("x-api-key" to "test-key-not-real", "retry-after" to "3"))
        assertFalse(error.toString().contains("test-key-not-real"))
    }

    @Test fun messagesHaveTheKeyAndAnythingKeyShapedRemoved() {
        val error = mapHttpError(
            400, emptyMap(), body("header test-key-not-real was bad, saw sk-ant-api03-AbC_d-123 too"),
            secrets = listOf("test-key-not-real"),
        )
        assertEquals(AiError.BadRequest("header [redacted] was bad, saw [redacted] too"), error)
    }

    @Test fun classifyFailureByType() {
        assertEquals(AiError.ProviderDown, classifyFailure(SocketTimeoutException("x")))
        assertEquals(AiError.ProviderDown, classifyFailure(HttpRequestTimeoutException("https://x", 1L)))
        assertEquals(AiError.Offline, classifyFailure(IOException("x")))
        assertEquals(AiError.Offline, classifyFailure(UnknownHostException("x")))
        assertEquals(AiError.ProviderDown, classifyFailure(IllegalArgumentException("x")))
        assertEquals(AiError.ProviderDown, classifyFailure(IllegalStateException("x")))
    }
}
