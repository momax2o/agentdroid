package com.mohabfawzy.agentdroid.ai.store

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
            val tree = json.parseToJsonElement(input.readBytes().decodeToString())
            json.decodeFromJsonElement(ChatData.serializer(), tree.withKnownStatuses()).stopInterruptedTurns()
        } catch (_: SerializationException) {
            throw CorruptionException("Chat data could not be decoded")
        } catch (_: IllegalArgumentException) {
            throw CorruptionException("Chat data could not be decoded")
        }

    override suspend fun writeTo(t: ChatData, output: OutputStream) {
        output.write(json.encodeToString(ChatData.serializer(), t).encodeToByteArray())
    }

    /**
     * A status written by a newer build must not wipe the history and the usage ledger, so an
     * unknown one reads as `Failed`. Anything not shaped like a chat file is left for the decoder.
     */
    private fun JsonElement.withKnownStatuses(): JsonElement {
        val root = this as? JsonObject ?: return this
        val conversations = root["conversations"] as? JsonArray ?: return this
        val fixed = conversations.map { conversation ->
            val obj = conversation as? JsonObject ?: return@map conversation
            val turns = obj["turns"] as? JsonArray ?: return@map conversation
            JsonObject(obj + ("turns" to JsonArray(turns.map { turn -> turn.withKnownStatus() })))
        }
        return JsonObject(root + ("conversations" to JsonArray(fixed)))
    }

    private fun JsonElement.withKnownStatus(): JsonElement {
        val obj = this as? JsonObject ?: return this
        val status = (obj["status"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return this
        if (TurnStatus.entries.any { it.name == status }) return this
        return JsonObject(obj + ("status" to JsonPrimitive(TurnStatus.Failed.name)))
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
