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
    private fun body(message: String, type: String = "invalid_request_error") =
        """{"type":"error","error":{"type":"$type","message":"$message"}}"""

    private fun map(status: Int, body: String = "", headers: Map<String, String> = emptyMap()) =
        mapHttpError(status, headers, body)

    @Test fun status401IsInvalidKey() = assertEquals(AiError.InvalidKey, map(401, body("bad key")))

    @Test fun status402IsBilling() = assertEquals(AiError.Billing, map(402, body("credit balance too low")))

    @Test fun status403IsPermissionWithMessage() = assertEquals(AiError.Permission("permission_error"), map(403, body("no access", "permission_error")))

    @Test fun status400IsBadRequestWithMessage() = assertEquals(AiError.BadRequest("invalid_request_error"), map(400, body("bad shape")))

    @Test fun status404IsBadRequest() = assertEquals(AiError.BadRequest("not_found_error"), map(404, body("no model", "not_found_error")))

    @Test fun status413IsBadRequest() = assertEquals(AiError.BadRequest("request_too_large"), map(413, body("too big", "request_too_large")))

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

    @Test fun detailIsTheErrorTypeNeverTheMessage() {
        val error = map(400, body("echoed test-key-not-real and sk-ant-api03-XyZ")) as AiError.BadRequest
        assertEquals("invalid_request_error", error.detail)
    }

    @Test fun aTypeThatIsNotAPlainCodeIsDropped() {
        assertEquals(AiError.BadRequest(null), map(400, body("m", "has spaces and test-key-not-real")))
        assertEquals(AiError.BadRequest(null), map(400, body("m", "sk-ant-api03-AbC")))
        assertEquals(AiError.BadRequest(null), map(400, body("m", "A".repeat(10))))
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

    @Test fun classifyFailureByType() {
        assertEquals(AiError.ProviderDown, classifyFailure(SocketTimeoutException("x")))
        assertEquals(AiError.ProviderDown, classifyFailure(HttpRequestTimeoutException("https://x", 1L)))
        assertEquals(AiError.Offline, classifyFailure(IOException("x")))
        assertEquals(AiError.Offline, classifyFailure(UnknownHostException("x")))
        // Ktor wraps a failed body read in an IOException: the timeout below it still decides.
        assertEquals(AiError.ProviderDown, classifyFailure(IOException("closed", SocketTimeoutException("read"))))
        assertEquals(AiError.ProviderDown, classifyFailure(IOException("a", IOException("b", HttpRequestTimeoutException("https://x", 1L)))))
        assertEquals(AiError.Offline, classifyFailure(IOException("closed", IOException("reset"))))
        assertEquals(AiError.ProviderDown, classifyFailure(IllegalArgumentException("x")))
        assertEquals(AiError.ProviderDown, classifyFailure(IllegalStateException("x")))
    }
}
