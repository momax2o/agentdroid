package com.mohabfawzy.agentdroid.ai.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.content.TextContent
import io.ktor.http.ContentType
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import java.net.URI

/**
 * Ktor over OkHttp. The client is created on the first call. There is no `Logging` plugin and
 * no redirect following: the key must never be logged and never be sent to another host.
 *
 * [testPort] (the internal constructor, used only from test sources) sends the request to a
 * loopback server on that port, keeping the URL's path. `requireHttps` still runs on the
 * URL the caller passes, which stays the HTTPS constant.
 */
class KtorHttpTransport internal constructor(testPort: Int?) : HttpTransport {

    /** Production: every request goes to the URL it is given, which must be HTTPS. */
    constructor() : this(null)

    // Built here from a port, never taken from a caller, so no URL can steer it to another host.
    private val testBaseUrl: String? = testPort?.let {
        require(it in 1..65_535) { "Bad port." }
        "http://127.0.0.1:$it"
    }

    private val lazyClient = lazy {
        HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = false
            engine { config { configureOkHttp(this) } }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
            }
        }
    }
    private val client: HttpClient get() = lazyClient.value

    override suspend fun <T> postStreaming(
        url: String,
        headers: Map<String, String>,
        body: String,
        block: suspend (StreamResponse) -> T,
    ): T {
        requireHttps(url)
        val target = if (testBaseUrl == null) url else testBaseUrl + URI(url).rawPath
        return client.preparePost(target) {
            headers.forEach { (name, value) -> header(name, value) }
            setBody(TextContent(body, ContentType.Application.Json))
        }.execute { response ->
            val channel = response.bodyAsChannel()
            val responseHeaders = response.headers.entries()
                .associate { (name, values) -> name.lowercase() to values.joinToString(",") }
            block(StreamResponse(response.status.value, responseHeaders) { readLine(channel) })
        }
    }

    // The only line reader that is lenient about a last line with no line break (an error body is
    // one) and bounded. Ktor deprecates it in favour of readLine, which has no limit.
    @Suppress("DEPRECATION")
    private suspend fun readLine(channel: ByteReadChannel): String? = channel.readUTF8Line(MAX_LINE_CHARS)

    /** Releases the connection pool if it was ever created. Used by tests. */
    internal fun close() {
        if (lazyClient.isInitialized()) client.close()
    }

    internal companion object {
        const val MAX_LINE_CHARS = 1 shl 20

        /**
         * OkHttp resends a request on some connection failures. A resent POST can bill the same
         * input twice, so it is off: the owner's Retry is the only resend (besides R4).
         */
        fun configureOkHttp(builder: okhttp3.OkHttpClient.Builder) {
            builder.retryOnConnectionFailure(false)
        }
    }
}
