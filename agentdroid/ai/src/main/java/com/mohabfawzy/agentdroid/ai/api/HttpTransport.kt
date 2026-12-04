package com.mohabfawzy.agentdroid.ai.api

/** A response whose body is read line by line. Header names are lowercase; [readLine] returns null at the end. */
class StreamResponse(
    val status: Int,
    val headers: Map<String, String>,
    val readLine: suspend () -> String?,
)

interface HttpTransport {
    /**
     * Sends [body] as JSON and runs [block] while the response is open, so the connection is
     * closed (and a cancelled call aborted) when [block] returns or throws.
     */
    suspend fun <T> postStreaming(
        url: String,
        headers: Map<String, String>,
        body: String,
        block: suspend (StreamResponse) -> T,
    ): T
}

/** Production traffic is HTTPS only. The message is fixed text: it never echoes the URL. */
fun requireHttps(url: String) {
    require(url.startsWith("https://", ignoreCase = true)) { "Only https:// URLs are allowed." }
}
