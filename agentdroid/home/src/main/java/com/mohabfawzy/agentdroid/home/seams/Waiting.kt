package com.mohabfawzy.agentdroid.home.seams

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

enum class WaitingOrigin { Duet, Agent }

data class WaitingItem(
    val id: String,
    val origin: WaitingOrigin,
    val sourceLabel: String,
    val title: String,
    val subtitle: String?,
)

data class WaitingSnapshot(val items: List<WaitingItem>, val staleSinceMillis: Long?)

/** Plan 5 implements this. */
interface WaitingSource {
    val snapshot: Flow<WaitingSnapshot>

    /** Opens one item, or (null) the list of everything waiting. */
    fun open(itemId: String?)
}

/** Nothing is waiting, and the empty answer is never stale. */
object NoWaitingSource : WaitingSource {
    override val snapshot: Flow<WaitingSnapshot> = flowOf(WaitingSnapshot(emptyList(), null))
    override fun open(itemId: String?) = Unit
}
