package com.mohabfawzy.agentdroid.ai.store

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * JSON serializer for [ChatData].
 *
 * Every decode failure surfaces as [CorruptionException] with no cause and no
 * file content, so the corruption handler runs and the chat text (decode errors
 * quote their input) never reaches a log.
 *
 * DataStore reads the file once per process, so a turn found `Streaming` on read
 * belongs to a process that died; it is loaded as `Stopped`.
 */
internal object ChatDataSerializer : Serializer<ChatData> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: ChatData = ChatData()

    override suspend fun readFrom(input: InputStream): ChatData =
        try {
            json.decodeFromString(ChatData.serializer(), input.readBytes().decodeToString()).stopInterruptedTurns()
        } catch (_: SerializationException) {
            throw CorruptionException("Chat data could not be decoded")
        } catch (_: IllegalArgumentException) {
            throw CorruptionException("Chat data could not be decoded")
        }

    override suspend fun writeTo(t: ChatData, output: OutputStream) {
        output.write(json.encodeToString(ChatData.serializer(), t).encodeToByteArray())
    }

    private fun ChatData.stopInterruptedTurns(): ChatData = copy(
        conversations = conversations.map { conversation ->
            conversation.copy(
                turns = conversation.turns.map { turn ->
                    if (turn.status == TurnStatus.Streaming) turn.copy(status = TurnStatus.Stopped) else turn
                },
            )
        },
    )
}
