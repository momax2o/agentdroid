package com.mohabfawzy.agentdroid.ui.duet

import com.mohabfawzy.agentdroid.home.duet.DuetWaiting
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import com.mohabfawzy.agentdroid.home.seams.WaitingSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Today's "waiting on you" from Duet: only sessions that need the owner. */
class DuetWaitingSource(
    private val source: DuetSource,
    private val sheet: DuetSheetController,
    private val sourceLabel: String,
    private val fallbackTitle: String,
) : WaitingSource {
    override val snapshot: Flow<WaitingSnapshot> =
        source.state.map { DuetWaiting.snapshot(it, sourceLabel, fallbackTitle) }

    override fun open(itemId: String?) {
        DuetWaiting.sessionIdOf(itemId)?.let(sheet::showSession) ?: sheet.showList()
    }
}
