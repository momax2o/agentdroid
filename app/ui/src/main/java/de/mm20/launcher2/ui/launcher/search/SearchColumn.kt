package de.mm20.launcher2.ui.launcher.search

import com.mohabfawzy.agentdroid.ui.ai.LocalAskClaude
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.ui.ai.askClaudeItem
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSelection
import com.mohabfawzy.agentdroid.ui.artifacts.artifactSearchItems
import org.koin.compose.koinInject
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohabfawzy.agentdroid.data.DrawerView
import com.mohabfawzy.agentdroid.home.drawer.AlphabetIndex
import com.mohabfawzy.agentdroid.ui.drawer.DrawerScrubberOverlay
import com.mohabfawzy.agentdroid.ui.drawer.DrawerSections
import com.mohabfawzy.agentdroid.ui.drawer.drawerForNow
import com.mohabfawzy.agentdroid.ui.drawer.drawerProfileTabs
import com.mohabfawzy.agentdroid.ui.drawer.drawerSelectedTab
import com.mohabfawzy.agentdroid.ui.drawer.drawerTabApps
import com.mohabfawzy.agentdroid.ui.drawer.forDrawerView
import com.mohabfawzy.agentdroid.ui.drawer.rememberDrawerView
import com.mohabfawzy.agentdroid.ui.drawer.withTrailingGutter
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.launcher.search.calculator.CalculatorResults
import de.mm20.launcher2.ui.launcher.search.calendar.CalendarResults
import de.mm20.launcher2.ui.launcher.search.contacts.ContactResults
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavorites
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavoritesVM
import de.mm20.launcher2.ui.launcher.search.files.FileResults
import de.mm20.launcher2.ui.launcher.search.filters.SearchFilters
import de.mm20.launcher2.ui.launcher.search.shortcut.ShortcutResults
import de.mm20.launcher2.ui.launcher.search.unitconverter.UnitConverterResults
import de.mm20.launcher2.ui.launcher.sheets.HiddenItemsSheet
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalGridSettings
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.zip

@Composable
fun SearchColumn(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    reverse: Boolean = false,
    userScrollEnabled: Boolean = true,
    onHideKeyboard: () -> Unit = {},
    // Agentdroid: true when this column is the app drawer (R25): with an empty search it shows
    // For now, the A-Z sections and a letter scrubber instead of favorites and the app list.
    drawerLayout: Boolean = false,
) {

    // Agentdroid: the drawer's view (A-Z grid, dense grid, A-Z list) sets its own grid numbers.
    val drawerView = rememberDrawerView()
    val ownerGrid = LocalGridSettings.current
    val drawerGrid = remember(ownerGrid, drawerView) { ownerGrid.forDrawerView(drawerView) }
    val columns = if (drawerLayout) drawerGrid.columnCount else ownerGrid.columnCount
    val showList = ownerGrid.showList
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: SearchVM = viewModel()

    val favoritesVM: SearchFavoritesVM = viewModel()
    val favorites by favoritesVM.favorites.collectAsState(emptyList())

    val hideFavs by viewModel.hideFavorites
    val favoritesEnabled by viewModel.favoritesEnabled.collectAsState(false)
    val allAppsEnabled by viewModel.allAppsEnabled.collectAsState(false)

    val apps = viewModel.appResults
    val workApps = viewModel.workAppResults
    val privateApps = viewModel.privateSpaceAppResults
    val profiles by viewModel.profiles.collectAsState(emptyList())
    val profileStates by viewModel.profileStates.collectAsState(emptyMap())

    val appShortcuts = viewModel.appShortcutResults
    val contacts = viewModel.contactResults
    val files = viewModel.fileResults
    val events = viewModel.calendarResults
    val unitConverter = viewModel.unitConverterResults
    val calculator = viewModel.calculatorResults
    val hiddenResults = viewModel.hiddenResults

    val bestMatch by viewModel.bestMatch

    val query by viewModel.searchQuery
    val askClaude = LocalAskClaude.current
    val pinnedArtifacts by koinInject<ArtifactSource>().pinned.collectAsState(emptyList())
    val artifactSelection = koinInject<ArtifactSelection>()
    val isSearchEmpty by viewModel.isSearchEmpty

    val missingCalendarPermission by viewModel.missingCalendarPermission.collectAsState(false)
    val missingShortcutsPermission by viewModel.missingAppShortcutPermission.collectAsState(false)
    val missingContactsPermission by viewModel.missingContactsPermission.collectAsState(false)
    val missingFilesPermission by viewModel.missingFilesPermission.collectAsState(false)
    val hasProfilesPermission by viewModel.hasProfilesPermission.collectAsState(false)

    val pinnedTags by favoritesVM.pinnedTags.collectAsState(emptyList())
    val selectedTag by favoritesVM.selectedTag.collectAsState(null)
    val compactTags by favoritesVM.compactTags.collectAsState(false)
    val favoritesEditButton by favoritesVM.showEditButton.collectAsState(false)
    val favoritesTagsExpanded by favoritesVM.tagsExpanded.collectAsState(false)

    val expandedCategory: SearchCategory? by viewModel.expandedCategory

    // Agentdroid drawer (R25). The sections are the personal apps grouped by letter; the Work and
    // Private tabs (upstream's AppResults) follow them. The tabs are the visible profiles minus
    // Personal; the stored selection stays an index into the visible profiles, as upstream keeps it.
    val drawerMode = drawerLayout && isSearchEmpty
    val rawForNow by viewModel.forNow.collectAsState()
    val forNow = remember(rawForNow, profiles) { drawerForNow(rawForNow, profiles) }
    val drawerApps by remember { derivedStateOf { AlphabetIndex.sortedForSections(apps.toList()) { it.labelOverride ?: it.label } } }
    val forNowFirstItem = if (forNow.isEmpty()) 0 else 1
    val drawerSections by remember(columns, forNowFirstItem) {
        derivedStateOf {
            AlphabetIndex.build(drawerApps.map { it.labelOverride ?: it.label }, columns, forNowFirstItem)
        }
    }
    val drawerVisibleProfiles = remember(profiles, profileStates) {
        profiles.filter { profileStates[it.type]?.hidden == false }
    }
    val drawerTabs = remember(drawerVisibleProfiles) { drawerProfileTabs(drawerVisibleProfiles) }

    var drawerDetailsKey: String? by remember { mutableStateOf(null) }
    var selectedAppProfileIndex by remember { mutableIntStateOf(-1) }
    var selectedAppIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedContactIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedFileIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedCalendarIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedShortcutIndex: Int by remember(query) { mutableIntStateOf(-1) }

    val showFilters by viewModel.showFilters

    LaunchedEffect(profiles) {
        var previousState: Profile.State? = null
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.profileStates.map { it[Profile.Type.Private] }.collect {

                if (it == previousState) return@collect
                previousState = it

                viewModel.search("")

                if (it?.locked == false && !it.hidden) {
                    val index = profiles.indexOfFirst { p -> p.type == Profile.Type.Private }
                    if (index != -1) {
                        selectedAppProfileIndex = index
                    }
                }
            }
        }
    }

    Box(modifier = modifier) {
    AnimatedContent(
        showFilters,
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
    ) {
        if (it) {
            BackHandler {
                viewModel.showFilters.value = false
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = if (reverse) Alignment.BottomCenter else Alignment.TopCenter,
            ) {
                SearchFilters(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
                            MaterialTheme.shapes.medium
                        )
                        .padding(12.dp),
                    filters = viewModel.filters.value,
                    onFiltersChange = {
                        viewModel.setFilters(it)
                    }
                )
            }
        } else {
            CompositionLocalProvider(
                LocalGridSettings provides if (drawerMode) drawerGrid else ownerGrid,
            ) {
            LazyColumn(
                state = state,
                userScrollEnabled = userScrollEnabled,
                contentPadding = if (drawerMode) paddingValues.withTrailingGutter() else paddingValues,
                reverseLayout = reverse,
            ) {
                if (drawerMode) {
                    DrawerSections(
                        forNow = forNow,
                        apps = drawerApps,
                        sections = drawerSections,
                        columns = columns,
                        view = drawerView,
                        detailsKey = drawerDetailsKey,
                        onDetailsKey = { drawerDetailsKey = it },
                    )
                    if (drawerTabs.isNotEmpty()) {
                        val selectedTab = drawerSelectedTab(drawerTabs, drawerVisibleProfiles, selectedAppProfileIndex)
                        AppResults(
                            apps = drawerTabApps<List<Application>>(selectedTab, workApps, privateApps)
                                ?: emptyList(),
                            highlightedItem = null,
                            profiles = drawerTabs,
                            profileStates = profileStates,
                            selectedProfile = selectedTab,
                            onProfileSelected = {
                                selectedAppProfileIndex = drawerVisibleProfiles.indexOf(it)
                                onHideKeyboard()
                            },
                            onProfileLockChange = { p, l ->
                                viewModel.setProfileLock(p, l)
                            },
                            columns = columns,
                            reverse = false,
                            showProfileLockControls = hasProfilesPermission,
                            showList = drawerView == DrawerView.List,
                            selectedIndex = selectedAppIndex,
                            onSelect = { selectedAppIndex = it },
                            alwaysShowProfileTabs = true,
                        )
                    }
                } else {
                // Agentdroid: the Ask Claude row, nearest the search bar (the first item in both directions).
                askClaudeItem(query, askClaude)
                artifactSearchItems(query, pinnedArtifacts) { artifactSelection.select(it.id) }
                if (!hideFavs && favoritesEnabled) {
                    SearchFavorites(
                        favorites = favorites,
                        selectedTag = selectedTag,
                        pinnedTags = pinnedTags,
                        tagsExpanded = favoritesTagsExpanded,
                        onSelectTag = { favoritesVM.selectTag(it) },
                        reverse = reverse,
                        onExpandTags = {
                            favoritesVM.setTagsExpanded(it)
                        },
                        compactTags = compactTags,
                        editButton = favoritesEditButton
                    )
                } else {
                    // Empty item to maintain scroll position
                    item(key = "favorites") {
                    }
                }

                if (isSearchEmpty && profiles.size > 1 && allAppsEnabled) {
                    val visibleProfiles by derivedStateOf {
                        profiles.filter { profileStates[it.type]?.hidden == false }
                    }
                    val selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex) ?: visibleProfiles.firstOrNull()
                    AppResults(
                        apps = when (selectedProfile?.type) {
                            Profile.Type.Private -> privateApps
                            Profile.Type.Work -> workApps
                            else -> apps
                        },
                        highlightedItem = bestMatch as? Application,
                        profiles = visibleProfiles,
                        profileStates = profileStates,
                        selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex),
                        onProfileSelected = {
                            selectedAppProfileIndex = visibleProfiles.indexOf(it)
                            onHideKeyboard()
                        },
                        onProfileLockChange = { p, l ->
                            viewModel.setProfileLock(p, l)
                        },
                        columns = columns,
                        reverse = reverse,
                        showProfileLockControls = hasProfilesPermission,
                        showList = showList,
                        selectedIndex = selectedAppIndex,
                        onSelect = { selectedAppIndex = it },
                    )
                } else if (!isSearchEmpty || allAppsEnabled) {
                    AppResults(
                        apps = apps,
                        highlightedItem = bestMatch as? Application,
                        columns = columns,
                        reverse = reverse,
                        showList = showList,
                        selectedIndex = selectedAppIndex,
                        onSelect = { selectedAppIndex = it },
                    )
                }
                }

                if (!isSearchEmpty) {

                    ShortcutResults(
                        shortcuts = appShortcuts,
                        missingPermission = missingShortcutsPermission,
                        onPermissionRequest = {
                            viewModel.requestAppShortcutPermission(context as AppCompatActivity)
                        },
                        onPermissionRequestRejected = {
                            viewModel.disableAppShortcutSearch()
                        },
                        reverse = reverse,
                        selectedIndex = selectedShortcutIndex,
                        onSelect = { selectedShortcutIndex = it },
                        highlightedItem = bestMatch as? AppShortcut,
                        truncate = expandedCategory != SearchCategory.Shortcuts,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.Shortcuts)
                        },
                    )

                    UnitConverterResults(
                        converters = unitConverter,
                        reverse = reverse,
                        truncate = expandedCategory != SearchCategory.UnitConverter,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.UnitConverter)
                        }
                    )

                    CalculatorResults(
                        calculator,
                        reverse = reverse
                    )

                    CalendarResults(
                        events = events,
                        missingPermission = missingCalendarPermission,
                        onPermissionRequest = {
                            viewModel.requestCalendarPermission(context as AppCompatActivity)
                        },
                        onPermissionRequestRejected = {
                            viewModel.disableCalendarSearch()
                        },
                        reverse = reverse,
                        selectedIndex = selectedCalendarIndex,
                        onSelect = { selectedCalendarIndex = it },
                        highlightedItem = bestMatch as? CalendarEvent,
                        truncate = expandedCategory != SearchCategory.Calendar,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.Calendar)
                        }
                    )

                    ContactResults(
                        contacts = contacts,
                        missingPermission = missingContactsPermission,
                        onPermissionRequest = {
                            viewModel.requestContactsPermission(context as AppCompatActivity)
                        },
                        onPermissionRequestRejected = {
                            viewModel.disableContactsSearch()
                        },
                        reverse = reverse,
                        selectedIndex = selectedContactIndex,
                        onSelect = { selectedContactIndex = it },
                        highlightedItem = bestMatch as? Contact,
                        truncate = expandedCategory != SearchCategory.Contacts,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.Contacts)
                        },
                    )

                    FileResults(
                        files = files,
                        onPermissionRequest = {
                            viewModel.requestFilesPermission(context as AppCompatActivity)
                        },
                        onPermissionRequestRejected = {
                            viewModel.disableFilesSearch()
                        },
                        reverse = reverse,
                        highlightedItem = bestMatch as? File,
                        missingPermission = missingFilesPermission,
                        selectedIndex = selectedFileIndex,
                        onSelect = {
                            selectedFileIndex = it
                        },
                        truncate = expandedCategory != SearchCategory.Files,
                        onShowAll = {
                            viewModel.expandCategory(SearchCategory.Files)
                        }
                    )
                }
            }
            }
        }

    }

    // The scrubber lies over the list, on the trailing edge. A press or drag jumps to a letter.
    if (drawerMode && !showFilters) {
        DrawerScrubberOverlay(
            state = state,
            sections = drawerSections,
            contentPadding = paddingValues,
        )
    }
    }


    val sheetManager = LocalBottomSheetManager.current
    HiddenItemsSheet(
        expanded = sheetManager.hiddenItemsSheetShown.value,
        items = hiddenResults,
        onDismiss = { sheetManager.dismissHiddenItemsSheet() })
}


fun LazyListScope.SingleResult(
    highlight: Boolean = false,
    content: @Composable (() -> Unit)?
) {
    if (content == null) return
    item {
        val inner = GlassTheme.shapes.inner
        LauncherCard(
            modifier = Modifier
                .padding(
                    horizontal = 8.dp,
                    vertical = 4.dp,
                )
                .then(
                    // The highlight: a W 0.07 fill and a 1dp W 0.08 outline on the inner shape.
                    if (highlight) Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), inner)
                    else Modifier
                ),
            shape = if (highlight) inner else GlassTheme.shapes.card,
            color = if (highlight) Color.White.copy(alpha = 0.07f) else Color.Unspecified,
        ) {
            content()
        }
    }
}

