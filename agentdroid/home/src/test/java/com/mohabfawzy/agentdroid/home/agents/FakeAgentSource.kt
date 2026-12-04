package com.mohabfawzy.agentdroid.home.agents

import com.mohabfawzy.agentdroid.home.seams.AgentSource
import com.mohabfawzy.agentdroid.home.seams.AgentSummary
import com.mohabfawzy.agentdroid.home.seams.AgentThread
import com.mohabfawzy.agentdroid.home.seams.AgentsState
import com.mohabfawzy.agentdroid.home.seams.AgentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test-only [AgentSource]: it records every call, and its answers are settable. No fake data ships. */
open class FakeAgentSource(
    initial: AgentsState = AgentsState.NotPaired,
    override val canPair: Boolean = false,
) : AgentSource {
    val stateFlow = MutableStateFlow(initial)
    val threads = HashMap<String, MutableStateFlow<AgentThread?>>()

    val sends = mutableListOf<Pair<String?, String>>()
    val stops = mutableListOf<String>()
    val answers = mutableListOf<Triple<String, String, Boolean>>()
    var pairings = 0

    var sendResult: Result<Unit> = Result.success(Unit)
    var stopResult: Result<Unit> = Result.success(Unit)
    var answerResult: Result<Unit> = Result.success(Unit)

    override val state: Flow<AgentsState> get() = stateFlow

    override fun thread(agentId: String): Flow<AgentThread?> =
        threads.getOrPut(agentId) { MutableStateFlow(null) }

    fun setThread(thread: AgentThread) {
        threads.getOrPut(thread.agent.id) { MutableStateFlow(null) }.value = thread
    }

    override suspend fun send(agentId: String?, text: String): Result<Unit> {
        sends += agentId to text
        return sendResult
    }

    override suspend fun stop(agentId: String): Result<Unit> {
        stops += agentId
        return stopResult
    }

    override suspend fun answerApproval(agentId: String, approvalId: String, allow: Boolean): Result<Unit> {
        answers += Triple(agentId, approvalId, allow)
        return answerResult
    }

    override fun setVisible(visible: Boolean) = Unit

    override fun beginPairing() {
        pairings++
    }
}

/** One agent per status, with the names the tests look for. */
object TestAgents {
    const val Now = 1_800_000_000_000L
    const val Minute = 60_000L

    val working = AgentSummary("w", "Dev", "Checkout bug", AgentStatus.Working, Now - 6 * Minute)
    val needsYou = AgentSummary("n", "Researcher", "Asks: include paid sources?", AgentStatus.NeedsYou, Now - 2 * Minute)
    val idle = AgentSummary("i", "Writer", "3 drafts ready", AgentStatus.Idle, Now - 64 * Minute)
    val failed = AgentSummary("f", "Ops", "Deploy script", AgentStatus.Failed, Now - 3 * 24 * 60 * Minute)
    val stopped = AgentSummary("s", "Archivist", null, AgentStatus.Stopped, Now - 30 * Minute)

    val all = listOf(working, needsYou, idle, failed, stopped)
}
