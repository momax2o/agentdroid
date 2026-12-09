package com.mohabfawzy.agentdroid.home.duet

import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.home.seams.WaitingItem
import com.mohabfawzy.agentdroid.home.seams.WaitingOrigin
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot

/** Duet's contribution to "waiting on you": only sessions that need the owner, never stale. */
object DuetWaiting {
    const val ID_PREFIX = "duet:"

    fun snapshot(state: DuetUiState, sourceLabel: String, fallbackTitle: String): WaitingSnapshot = when (state) {
        DuetUiState.AccessOff -> WaitingSnapshot(emptyList(), null)
        is DuetUiState.Live -> WaitingSnapshot(
            items = state.sessions.filter { it.needsYou }.map { session ->
                WaitingItem(
                    id = ID_PREFIX + session.id,
                    origin = WaitingOrigin.Duet,
                    sourceLabel = sourceLabel,
                    title = session.title ?: fallbackTitle,
                    subtitle = session.messages.lastOrNull { !it.fromOwner }?.text,
                )
            },
            // Duet is live (the notification is on screen right now), so it is never stale.
            staleSinceMillis = null,
        )
    }

    fun sessionIdOf(itemId: String?): String? =
        itemId?.takeIf { it.startsWith(ID_PREFIX) }?.removePrefix(ID_PREFIX)
}
