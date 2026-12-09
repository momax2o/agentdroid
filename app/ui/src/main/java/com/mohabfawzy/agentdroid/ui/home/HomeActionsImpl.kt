package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the orb (and later the AI) can ask of Home: open the drawer's search,
 * optionally with a query and the keyboard, or scroll to a page.
 *
 * [state] is read on every call: the scaffold recreates its state when its
 * configuration or size changes, and the actions must follow it.
 */
internal class HomeActionsImpl(
    private val scope: CoroutineScope,
    private val state: () -> LauncherScaffoldState,
    private val controller: HomePagerController,
    private val pages: () -> List<HomePage>,
    private val search: (String) -> Unit,
) : HomeActions {

    override fun openSearch(query: String, keyboard: Boolean) {
        scope.launch {
            val state = state()
            state.onSearchBarTap()
            if (query.isNotEmpty()) search(query)
            state.isSearchBarFocused = keyboard
        }
    }

    override fun openPage(kind: PageKind) {
        val index = pages().indexOfFirst { it.ref.kind == kind }
        if (index < 0) return
        scope.launch { controller.pagerState.animateScrollToPage(index) }
    }
}

/**
 * Home's [HomeActions], kept for the life of [controller]. They always act on
 * the latest [state], [pages] and [search], never the ones of the first
 * composition.
 */
@Composable
internal fun rememberHomeActions(
    state: LauncherScaffoldState,
    controller: HomePagerController,
    pages: () -> List<HomePage>,
    search: (String) -> Unit,
): HomeActions {
    val scope = rememberCoroutineScope()
    val currentState by rememberUpdatedState(state)
    val currentPages by rememberUpdatedState(pages)
    val currentSearch by rememberUpdatedState(search)
    return remember(controller) {
        HomeActionsImpl(
            scope = scope,
            state = { currentState },
            controller = controller,
            pages = { currentPages() },
            search = { currentSearch(it) },
        )
    }
}

/**
 * A tap on an artifact in search asks for the Artifacts page. Search is a secondary page of the
 * scaffold, so it is closed first (back to Home); only then does the Home pager turn to Artifacts.
 */
internal suspend fun showRequestedArtifact(
    requested: String?,
    closeSearch: suspend () -> Unit,
    openPage: (PageKind) -> Unit,
) {
    if (requested == null) return
    closeSearch()
    openPage(PageKind.Artifacts)
}
