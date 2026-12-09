package com.mohabfawzy.agentdroid.ui.duet

import com.mohabfawzy.agentdroid.duet.DuetMessage
import com.mohabfawzy.agentdroid.duet.DuetSession
import com.mohabfawzy.agentdroid.duet.ReplyResult
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A [DuetSource] that records what the UI asks of it. */
class FakeDuetSource(initial: DuetUiState = DuetUiState.Live(emptyList())) : DuetSource {
    val flow = MutableStateFlow(initial)
    override val state: Flow<DuetUiState> = flow
    val replies = mutableListOf<Pair<String, String>>()
    var result = ReplyResult.Sent
    var refreshes = 0
    /** Runs just before [reply] returns, e.g. to drop the session like the real store does. */
    var beforeResult: (() -> Unit)? = null
    var opened = mutableListOf<String>()

    override suspend fun reply(sessionId: String, text: String): ReplyResult {
        if (result == ReplyResult.Sent) replies += sessionId to text
        beforeResult?.invoke()
        return result
    }

    override fun openInClaude(sessionId: String) {
        opened += sessionId
    }

    override fun openAccessSettings() = Unit
    override fun refreshAccess() {
        refreshes++
    }
}

fun testSession(
    id: String,
    title: String? = "Task $id",
    needsYou: Boolean = true,
    canReply: Boolean = true,
    text: String = "Shall I ship it?",
) = DuetSession(
    id = id,
    title = title,
    messages = listOf(DuetMessage(text, 1_000L, fromOwner = false)),
    lastPostedAtMillis = 1_000L,
    hasNewReply = needsYou,
    needsYou = needsYou,
    canReply = canReply,
    otherActionTitles = emptyList(),
)
