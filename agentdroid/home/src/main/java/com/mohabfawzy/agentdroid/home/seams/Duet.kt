package com.mohabfawzy.agentdroid.home.seams

import com.mohabfawzy.agentdroid.duet.DuetSession
import com.mohabfawzy.agentdroid.duet.ReplyResult
import kotlinx.coroutines.flow.Flow

/** What the Duet UI draws: access is off, or the live sessions (possibly none). */
sealed interface DuetUiState {
    data object AccessOff : DuetUiState
    data class Live(val sessions: List<DuetSession>) : DuetUiState
}

/** Plan 5a implements this over the notification tap. Memory only; nothing here is persisted. */
interface DuetSource {
    val state: Flow<DuetUiState>

    /** Sends [text] into the live notification. [ReplyResult.Gone]: it left Duet, nothing was sent. */
    suspend fun reply(sessionId: String, text: String): ReplyResult
    fun openInClaude(sessionId: String)
    fun openAccessSettings()

    /** Re-reads the notification-access setting (Home resume). */
    fun refreshAccess()
}
