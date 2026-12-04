package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

/**
 * Streams one Messages API request. The key comes from [apiKey] on every call, goes into the
 * `x-api-key` header and nowhere else, and is scrubbed from anything kept in an error. Nothing
 * is logged. API and network problems arrive as [AiEvent.Failed], never as exceptions.
 */
class AnthropicClient(
    private val transport: HttpTransport,
    private val apiKey: suspend () -> String?,
) : AiProvider {

    /** Cleared for good (for this client) once the API rejects `fallbacks`. */
    private val fallbacksAllowed = AtomicBoolean(true)

    private enum class Attempt { Finished, FallbacksRejected }

    override fun stream(request: ChatRequest): Flow<AiEvent> = channelFlow {
        // The stream being assembled, kept outside the attempt so a failure can report the usage so far.
        var assembler: MessageAssembler? = null
        try {
            val key = apiKey()
            if (key == null) {
                send(AiEvent.Failed(AiError.NoKey, null))
                return@channelFlow
            }
            val withFallbacks = fallbacksAllowed.get() && AnthropicRequest.usesFallbacks(request.model)
            if (attempt(request, key, withFallbacks) { assembler = it } == Attempt.FallbacksRejected) {
                // R4: the API refused `fallbacks`. Resend once without them, and stop sending them.
                fallbacksAllowed.set(false)
                attempt(request, key, withFallbacks = false) { assembler = it }
            }
        } catch (e: CancellationException) {
            // Our collector's cancel ends the flow. Any other cancel (a timeout inside the transport
            // or the key lookup) would end it silently, so it becomes a failure.
            currentCoroutineContext().ensureActive()
            send(AiEvent.Failed(AiError.ProviderDown, assembler?.usageSoFar()))
        } catch (t: Throwable) {
            // Only the type is read: a header exception can carry the key in its message.
            send(AiEvent.Failed(classifyFailure(t), assembler?.usageSoFar()))
        }
    }

    private suspend fun ProducerScope<AiEvent>.attempt(
        request: ChatRequest,
        key: String,
        withFallbacks: Boolean,
        onAssembler: (MessageAssembler) -> Unit,
    ): Attempt = transport.postStreaming(
        url = AnthropicRequest.URL,
        headers = AnthropicRequest.headers(key, withFallbacks),
        body = AnthropicRequest.body(request, withFallbacks).toString(),
    ) { response ->
        if (response.status !in 200..299) {
            val body = readCapped(response)
            if (withFallbacks && response.status == 400 && rejectsFallbacks(body)) {
                return@postStreaming Attempt.FallbacksRejected
            }
            send(AiEvent.Failed(mapHttpError(response.status, response.headers, body), null))
            return@postStreaming Attempt.Finished
        }

        val parser = SseParser()
        val assembler = MessageAssembler(request.model).also(onAssembler)
        var started = false
        while (true) {
            val line = response.readLine() ?: break
            val sse = parser.feed(line) ?: continue
            when (val event = StreamEventDecoder.decode(sse)) {
                is StreamEvent.Error -> {
                    // The event's text is raw API output: only its type is used.
                    send(AiEvent.Failed(mapStreamError(event.type), assembler.usageSoFar()))
                    return@postStreaming Attempt.Finished
                }
                StreamEvent.MessageStop -> {
                    send(AiEvent.Completed(assembler.finish()))
                    return@postStreaming Attempt.Finished
                }
                is StreamEvent.MessageStart -> {
                    assembler.accept(event)
                    if (!started) {
                        started = true
                        send(AiEvent.Started(event.model, event.usage))
                    }
                }
                else -> assembler.accept(event)?.let { send(AiEvent.TextDelta(it)) }
            }
        }
        // The body ended before message_stop.
        send(AiEvent.Failed(AiError.ProviderDown, assembler.usageSoFar()))
        Attempt.Finished
    }

    /** Reads at most [MAX_ERROR_BODY] characters of an error body; a read failure leaves what was read. */
    private suspend fun readCapped(response: StreamResponse): String {
        val text = StringBuilder()
        var read = 0
        try {
            // Counts every line, empty ones included, so a body of blank lines still ends.
            while (read < MAX_ERROR_BODY) {
                val line = response.readLine() ?: break
                read += line.length + 1
                if (text.isNotEmpty()) text.append('\n')
                text.append(line)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // The status already says what went wrong.
        }
        return text.take(MAX_ERROR_BODY).toString()
    }

    private fun rejectsFallbacks(body: String): Boolean =
        apiErrorMessage(body)?.contains("fallback", ignoreCase = true) == true

    private companion object {
        const val MAX_ERROR_BODY = 64 * 1024
    }
}
