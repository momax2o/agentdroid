package com.mohabfawzy.agentdroid.ai.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.ai.model.UsageRow
import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * The chat history and the usage ledger, in a file outside every backup location.
 * It stores whatever it is given; it never sees the API key, and redaction of
 * server text is the client's job.
 */
class ChatStore(private val store: DataStore<ChatData>) {
    val data: Flow<ChatData> = store.data

    suspend fun update(transform: (ChatData) -> ChatData) {
        store.updateData { transform(it) }
    }

    /** Adds [usage] to the row for [month] and [model], creating it when there is none. */
    suspend fun addUsage(month: String, model: String, usage: Usage) = update { current ->
        val merged = current.usage.any { it.month == month && it.model == model }
        current.copy(
            usage = if (merged) {
                current.usage.map { if (it.month == month && it.model == model) it.copy(usage = it.usage + usage) else it }
            } else {
                current.usage + UsageRow(month, model, usage)
            },
        )
    }

    /** Drops every conversation and keeps the usage ledger. */
    suspend fun clearConversations() = update { it.copy(conversations = emptyList()) }

    companion object {
        /** Make one instance per process: DataStore throws if a second one opens the same file. */
        fun create(context: Context, scope: CoroutineScope): ChatStore =
            forFile(File(context.noBackupFilesDir, AgentdroidStorage.CHAT_FILE), scope)

        fun forFile(file: File, scope: CoroutineScope): ChatStore =
            ChatStore(
                DataStoreFactory.create(
                    serializer = ChatDataSerializer,
                    corruptionHandler = ReplaceFileCorruptionHandler {
                        // Deleting the bad file first lets DataStore write the empty data to a fresh
                        // file; hosts whose File.renameTo cannot replace a file (Windows tests) need it.
                        file.delete()
                        ChatData()
                    },
                    scope = scope,
                    produceFile = { file },
                ),
            )
    }
}
