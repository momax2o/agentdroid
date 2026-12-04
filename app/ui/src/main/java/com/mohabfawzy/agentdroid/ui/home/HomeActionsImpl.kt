package com.mohabfawzy.agentdroid.ui.home

import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.search.SearchVM
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the orb (and later the AI) can ask of Home: open the drawer's search,
 * optionally with a query and the keyboard, or scroll to a page.
 */
internal class HomeActionsImpl(
    private val scope: CoroutineScope,
    private val state: LauncherScaffoldState,
    private val searchVM: SearchVM,
    private val controller: HomePagerController,
    private val pages: () -> List<HomePage>,
) : HomeActions {

    override fun openSearch(query: String, keyboard: Boolean) {
        scope.launch {
            state.onSearchBarTap()
            if (query.isNotEmpty()) searchVM.search(query)
            state.isSearchBarFocused = keyboard
        }
    }

    override fun openPage(kind: PageKind) {
        val index = pages().indexOfFirst { it.ref.kind == kind }
        if (index < 0) return
        scope.launch { controller.pagerState.animateScrollToPage(index) }
    }
}
