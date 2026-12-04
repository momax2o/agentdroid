package com.mohabfawzy.agentdroid.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.resolve
import com.mohabfawzy.agentdroid.home.pages.PageSet
import com.mohabfawzy.agentdroid.home.seams.AgentSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.WaitingSource
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.mohabfawzy.agentdroid.home.R as HomeR

/** One pager page and its name (for the page dots and TalkBack). */
data class HomePage(val ref: PageRef, val label: String)

data class HomeUiState(
    val pages: List<HomePage>,
    val homeIndex: Int,
    val aiEnabled: Boolean,
    val dockSize: Int,
    val resolved: ResolvedHome<Application>,
    val waitingCount: Int,
    val hasPinnedArtifacts: Boolean,
)

/**
 * Home's state: the visible pages, the resolved dock and grid, what is waiting.
 * Plan 3 Task 2b adds first-run seeding and pruning of uninstalled apps; until
 * then an unseeded layout simply shows an empty dock and grid.
 */
class HomeVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val prefs: AgentdroidPrefs by inject()
    private val searchService: SearchService by inject()
    private val agentSource: AgentSource by inject()
    private val waitingSource: WaitingSource by inject()
    private val artifactSource: ArtifactSource by inject()

    private val waitingCount = waitingSource.snapshot.map { it.items.size }.distinctUntilChanged()
    private val hasPinned = artifactSource.pinned.map { it.isNotEmpty() }.distinctUntilChanged()

    /** Null until settings, layout and apps have loaded once. */
    val uiState: StateFlow<HomeUiState?> = combine(
        prefs.settings,
        prefs.layout,
        searchService.getAllApps(),
        waitingCount,
        hasPinned,
    ) { settings, layout, apps, waiting, pinned ->
        val byKey = (apps.standardProfileApps + apps.workProfileApps + apps.privateSpaceApps)
            .associateBy { it.key }
        val visible = PageSet.visible(settings, pinned)
        val appsPages = visible.count { it.kind == PageKind.Apps }
        HomeUiState(
            pages = visible.map { HomePage(it, label(it, appsPages)) },
            homeIndex = PageSet.homeIndex(visible, settings),
            aiEnabled = settings.aiEnabled,
            dockSize = settings.dockSize,
            resolved = layout.resolve { byKey[it] },
            waitingCount = waiting,
            hasPinnedArtifacts = pinned,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun updateLayout(transform: (HomeLayout) -> HomeLayout) {
        viewModelScope.launch { prefs.updateLayout(transform) }
    }

    fun updateSettings(transform: (HomeSettings) -> HomeSettings) {
        viewModelScope.launch { prefs.updateSettings(transform) }
    }

    /** True only while Agents or Today is settled on screen and Home is resumed (spec 8.5). */
    fun setPageVisibility(agentsOrTodayVisible: Boolean) {
        agentSource.setVisible(agentsOrTodayVisible)
    }

    private fun label(page: PageRef, appsPages: Int): String = when (page.kind) {
        PageKind.Agents -> context.getString(HomeR.string.home_page_agents)
        PageKind.Today -> context.getString(HomeR.string.home_page_today)
        PageKind.Artifacts -> context.getString(HomeR.string.home_page_artifacts)
        PageKind.Apps ->
            if (appsPages > 1) context.getString(HomeR.string.home_page_apps_n, page.appsIndex + 1)
            else context.getString(HomeR.string.home_page_apps)
    }
}
