package com.mohabfawzy.agentdroid.ui.home

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.home.layout.AppKeys
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.prune
import com.mohabfawzy.agentdroid.home.layout.resolve
import com.mohabfawzy.agentdroid.home.layout.shouldPrune
import com.mohabfawzy.agentdroid.home.layout.stackIds
import com.mohabfawzy.agentdroid.home.pages.PageSet
import com.mohabfawzy.agentdroid.home.seams.AgentSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.WaitingSource
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.searchable.PinnedLevel
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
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

/** How long the app list must stay quiet before Home checks it for uninstalled apps. */
internal const val PruneDebounceMillis = 2_000L

/**
 * Removes uninstalled apps from the layout. Event-driven: it waits for the app
 * list ([standardAppKeys], one set of keys per `getAllApps` emission) to settle
 * for [debounceMillis], then prunes once. Nothing polls; with no emissions it
 * does nothing.
 *
 * Safe by construction: an empty list never prunes ([shouldPrune]), an unseeded
 * layout is left alone, work-profile and Private Space keys are never touched
 * (`prune`), and an app the list still has is never asked about. A key the list
 * lacks is checked with [isGone] (the system's own answer) before it goes, so
 * an app caught mid-update keeps its place.
 */
@OptIn(FlowPreview::class)
internal suspend fun pruneOnAppChanges(
    standardAppKeys: Flow<Set<String>>,
    isGone: (key: String) -> Boolean,
    updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    debounceMillis: Long = PruneDebounceMillis,
) {
    standardAppKeys
        .distinctUntilChanged()
        .debounce(debounceMillis)
        .collect { keys ->
            if (!shouldPrune(keys.size)) return@collect
            updateLayout { layout ->
                if (!layout.seeded) layout else layout.prune { key -> key !in keys && isGone(key) }
            }
        }
}

/**
 * Home's state: the visible pages, the resolved dock and grid, what is waiting.
 * It also seeds the first-run layout and prunes apps that were uninstalled.
 * Hidden apps never resolve, so they never show on Home (F9).
 */
class HomeVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val prefs: AgentdroidPrefs by inject()
    private val searchService: SearchService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val favoritesService: FavoritesService by inject()
    private val widgetRepository: WidgetRepository by inject()
    private val agentSource: AgentSource by inject()
    private val waitingSource: WaitingSource by inject()
    private val artifactSource: ArtifactSource by inject()

    private val waitingCount = waitingSource.snapshot.map { it.items.size }.distinctUntilChanged()
    private val hasPinned = artifactSource.pinned.map { it.isNotEmpty() }.distinctUntilChanged()

    /** One collection of the (cold, database-backed) app list for everything below. */
    private val allApps = searchService.getAllApps().shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    /** Keys the drawer treats as hidden: the same query `SearchVM` uses for an empty search. */
    private val hiddenAppKeys: Flow<Set<String>> = searchableRepository.getKeys(
        maxVisibility = VisibilityLevel.SearchOnly,
        includeTypes = listOf("app"),
    ).map { it.toSet() }.distinctUntilChanged()

    private val visibleApps: Flow<Map<String, Application>> = combine(allApps, hiddenAppKeys) { apps, hidden ->
        (apps.standardProfileApps + apps.workProfileApps + apps.privateSpaceApps)
            .filter { it.key !in hidden }
            .associateBy { it.key }
    }

    /** Every app Home may show (not hidden), A to Z: the Replace sheet's list. */
    val appChoices: StateFlow<List<Application>> = visibleApps
        .map { apps -> apps.values.sortedBy { (it.labelOverride ?: it.label).lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The apps opened most (the favourites the drawer ranks by use), up to [limit]. */
    suspend fun mostUsedApps(limit: Int = 4): List<Application> {
        val visible = visibleApps.first()
        return favoritesService.getFavorites(
            includeTypes = listOf("app"),
            minPinnedLevel = PinnedLevel.FrequentlyUsed,
            limit = 50,
        ).first().filterIsInstance<Application>().filter { it.key in visible }.take(limit)
    }

    /** Null until settings, layout and apps have loaded once. */
    val uiState: StateFlow<HomeUiState?> = combine(
        prefs.settings,
        prefs.layout,
        visibleApps,
        waitingCount,
        hasPinned,
    ) { settings, layout, byKey, waiting, pinned ->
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

    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)

    init {
        viewModelScope.launch { seedFirstRun() }
        viewModelScope.launch {
            pruneOnAppChanges(
                standardAppKeys = allApps.map { apps -> apps.standardProfileApps.mapTo(HashSet()) { it.key } },
                isGone = ::isActivityGone,
                updateLayout = prefs::updateLayout,
            )
        }
    }

    /** Once, when the layout has never been seeded and the app list has loaded. */
    private suspend fun seedFirstRun() {
        if (prefs.layout.first().seeded) return
        val apps = allApps.first { it.standardProfileApps.isNotEmpty() }.standardProfileApps
        HomeSeeder(
            prefs = prefs,
            widgets = widgetRepository,
            defaultApps = { resolveDefaultDockApps(context) },
            favoriteKeys = {
                favoritesService.getFavorites(
                    includeTypes = listOf("app"),
                    minPinnedLevel = PinnedLevel.FrequentlyUsed,
                ).first().map { it.key }
            },
            hiddenKeys = { hiddenAppKeys.first() },
        ).seedIfNeeded(apps.map { SeedApp(it.key, it.label) })
    }

    /** The system's answer for a main-profile key `app://<package>:<class>`: is that activity gone? */
    private fun isActivityGone(key: String): Boolean {
        val pkg = AppKeys.packageName(key) ?: return false
        val className = key.removePrefix("app://$pkg:")
        val launcherApps = launcherApps ?: return false
        return try {
            launcherApps.getActivityList(pkg, Process.myUserHandle())
                .none { it.componentName.className == className }
        } catch (e: Exception) {
            false // when in doubt, keep the icon
        }
    }

    /** The stored layout, read now (not the resolved, possibly older, [uiState]). */
    suspend fun currentLayout(): HomeLayout = prefs.layout.first()

    /** Every stack ID the layout holds (Today's and the Your apps pages'), for scoping stack VMs. */
    val stackIds: StateFlow<Set<String>?> = prefs.layout.map { it.stackIds() }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Writes the layout and returns when it is stored: for undo commits, which delete rows next. */
    suspend fun applyLayout(transform: (HomeLayout) -> HomeLayout) = prefs.updateLayout(transform)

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
