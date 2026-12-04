package com.mohabfawzy.agentdroid.home.seams

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

enum class AgentStatus { Working, NeedsYou, Idle, Failed, Stopped }

data class AgentSummary(
    val id: String,
    val name: String,
    val currentStep: String?,
    val status: AgentStatus,
    val statusSinceMillis: Long,
)

sealed interface AgentsState {
    data object NotPaired : AgentsState
    data class Connected(val pcName: String, val agents: List<AgentSummary>) : AgentsState
    data class Unreachable(
        val pcName: String,
        val lastSeenMillis: Long,
        val lastKnown: List<AgentSummary>,
    ) : AgentsState
}

sealed interface ThreadEntry {
    val id: String
    val atMillis: Long

    data class Message(
        override val id: String,
        override val atMillis: Long,
        val fromAgent: Boolean,
        val text: String,
    ) : ThreadEntry

    data class Step(
        override val id: String,
        override val atMillis: Long,
        val text: String,
    ) : ThreadEntry
}

data class Approval(val id: String, val title: String, val command: String)

data class AgentThread(
    val agent: AgentSummary,
    val entries: List<ThreadEntry>,
    val approval: Approval?,
    val workedForMillis: Long?,
    val stepCount: Int?,
)

/** Plan 5 (MausBot) implements this. */
interface AgentSource {
    val state: Flow<AgentsState>
    val canPair: Boolean

    /** Emits null only when there is no such thread, never for "still loading": just don't emit yet. */
    fun thread(agentId: String): Flow<AgentThread?>

    /** [agentId] null sends to whichever agent the text addresses ("@name ..."). */
    suspend fun send(agentId: String?, text: String): Result<Unit>
    suspend fun stop(agentId: String): Result<Unit>
    suspend fun answerApproval(agentId: String, approvalId: String, allow: Boolean): Result<Unit>

    /** True only while Agents or Today is on screen and resumed. */
    fun setVisible(visible: Boolean)
    fun beginPairing()
}

/** No agents connected: not paired, cannot pair, and every call says so. */
object NoAgentSource : AgentSource {
    override val state: Flow<AgentsState> = flowOf(AgentsState.NotPaired)
    override val canPair: Boolean = false
    override fun thread(agentId: String): Flow<AgentThread?> = flowOf(null)

    override suspend fun send(agentId: String?, text: String): Result<Unit> = unavailable()
    override suspend fun stop(agentId: String): Result<Unit> = unavailable()
    override suspend fun answerApproval(agentId: String, approvalId: String, allow: Boolean): Result<Unit> =
        unavailable()

    override fun setVisible(visible: Boolean) = Unit
    override fun beginPairing() = Unit

    private fun unavailable(): Result<Unit> =
        Result.failure(IllegalStateException("No agent source is connected"))
}
