package com.mohabfawzy.agentdroid.ai.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class TurnStatus { Streaming, Done, Stopped, Failed, Refused, CutShort }

@Serializable
data class ChatTurn(
    val id: String,
    val atMillis: Long,
    val userText: String,
    val viaVoice: Boolean,
    val answer: String = "",
    val status: TurnStatus,
    val error: AiError? = null,
    val plan: List<PlanRow> = emptyList(),
    val planPhase: PlanPhase = PlanPhase.None,
)

/** [api] is the exact message history sent to Claude (raw JSON, append-only). */
@Serializable
data class Conversation(
    val id: String,
    val promptVersion: Int,
    val startedAtMillis: Long,
    val lastAtMillis: Long,
    val api: List<JsonObject> = emptyList(),
    val turns: List<ChatTurn> = emptyList(),
    val pendingToolResults: List<JsonObject> = emptyList(),
)

/** [month] is "2026-12". */
@Serializable
data class UsageRow(val month: String, val model: String, val usage: Usage)

/** Conversations are oldest first. */
@Serializable
data class ChatData(
    val schemaVersion: Int = 1,
    val conversations: List<Conversation> = emptyList(),
    val usage: List<UsageRow> = emptyList(),
)

/** What the UI sees. The last conversation is the current one. */
data class ChatState(
    val loaded: Boolean = false,
    val hasKey: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val busy: Boolean = false,
)
