package com.mohabfawzy.agentdroid.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * JSON serializer for [AgentdroidData].
 *
 * Every decode failure surfaces as [CorruptionException], so the DataStore's
 * corruption handler runs instead of the app crashing. The exception carries
 * no cause and no file content: decode errors quote the input, and the home
 * layout lists the user's apps.
 */
internal object AgentdroidDataSerializer : Serializer<AgentdroidData> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: AgentdroidData = AgentdroidData()

    override suspend fun readFrom(input: InputStream): AgentdroidData =
        try {
            json.decodeFromString(AgentdroidData.serializer(), input.readBytes().decodeToString())
        } catch (_: SerializationException) {
            throw CorruptionException("Agentdroid home data could not be decoded")
        } catch (_: IllegalArgumentException) {
            throw CorruptionException("Agentdroid home data could not be decoded")
        }

    override suspend fun writeTo(t: AgentdroidData, output: OutputStream) {
        output.write(json.encodeToString(AgentdroidData.serializer(), t).encodeToByteArray())
    }
}
