package com.mohabfawzy.agentdroid.ai.api

/** Replays queued responses in order and records each request. Never touches a network. */
internal class FakeTransport : HttpTransport {
    class Recorded(val url: String, val headers: Map<String, String>, val body: String)

    private sealed interface Reply {
        class Lines(val status: Int, val headers: Map<String, String>, val lines: List<String>) : Reply
        class Throw(val error: Throwable) : Reply
    }

    val requests = mutableListOf<Recorded>()
    private val replies = ArrayDeque<Reply>()

    fun replyFixture(name: String) = apply { replies += Reply.Lines(200, emptyMap(), Fixtures.lines(name)) }

    fun replyLines(lines: List<String>) = apply { replies += Reply.Lines(200, emptyMap(), lines) }

    fun replyStatus(status: Int, body: String, headers: Map<String, String> = emptyMap()) =
        apply { replies += Reply.Lines(status, headers, body.split("\n")) }

    fun replyThrow(error: Throwable) = apply { replies += Reply.Throw(error) }

    override suspend fun <T> postStreaming(
        url: String,
        headers: Map<String, String>,
        body: String,
        block: suspend (StreamResponse) -> T,
    ): T {
        requests += Recorded(url, headers, body)
        return when (val reply = replies.removeFirstOrNull() ?: error("no reply queued")) {
            is Reply.Throw -> throw reply.error
            is Reply.Lines -> {
                val iterator = reply.lines.iterator()
                block(StreamResponse(reply.status, reply.headers) { if (iterator.hasNext()) iterator.next() else null })
            }
        }
    }
}
