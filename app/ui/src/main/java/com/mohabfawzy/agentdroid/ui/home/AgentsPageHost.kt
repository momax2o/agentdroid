package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mohabfawzy.agentdroid.home.duet.duetSection
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.ui.duet.DuetSheetController
import androidx.compose.ui.Modifier
import com.mohabfawzy.agentdroid.home.agents.AgentsPage
import com.mohabfawzy.agentdroid.home.seams.AgentSource
import org.koin.compose.koinInject

/**
 * The Agents page: reads the [AgentSource] from Koin and holds Send, Allow and Deny on Home's
 * undo queue. The thread opens as an overlay inside the page. Whether the source is connected is
 * the source's business: `HomeVM` already tells it when Agents or Today is on screen and resumed.
 */
@Composable
fun AgentsPageHost(listState: LazyListState, modifier: Modifier) {
    val duetSource = koinInject<DuetSource>()
    val controller = koinInject<DuetSheetController>()
    val duet by duetSource.state.collectAsState(initial = DuetUiState.Live(emptyList()))
    AgentsPage(
        source = koinInject<AgentSource>(),
        queue = LocalUndoQueue.current,
        undoTimeoutMillis = LocalUndoTimeoutMillis.current,
        listState = listState,
        modifier = modifier,
        leading = { duetSection(duet, controller::showSession, duetSource::openAccessSettings) },
    )
}
