package com.mohabfawzy.agentdroid.ui.home

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import com.mohabfawzy.agentdroid.home.layout.GridSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.home.R as HomeR
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import com.mohabfawzy.agentdroid.ui.ai.ClaudeOrbController
import com.mohabfawzy.agentdroid.ui.ai.selectOrb
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSelection
import com.mohabfawzy.agentdroid.ui.duet.DuetSheetHost
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.edit.HomeSettingsSheet
import com.mohabfawzy.agentdroid.ui.home.edit.LocalHomeDrag
import com.mohabfawzy.agentdroid.ui.home.edit.PagesSheet
import com.mohabfawzy.agentdroid.ui.home.edit.RemovalActions
import com.mohabfawzy.agentdroid.ui.home.edit.WallpaperSheet
import com.mohabfawzy.agentdroid.ui.home.edit.WidgetAddResult
import com.mohabfawzy.agentdroid.ui.home.edit.WidgetAdder
import com.mohabfawzy.agentdroid.ui.home.edit.WidgetsSheet
import com.mohabfawzy.agentdroid.ui.home.edit.rememberHomeDragState
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import androidx.compose.ui.unit.LayoutDirection
import de.mm20.launcher2.globalactions.GlobalActionsService
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.ui.SearchUiSettings
import de.mm20.launcher2.ui.settings.SettingsActivity
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.ui.base.LocalAppWidgetHost
import de.mm20.launcher2.ui.launcher.scaffold.Gesture
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.sheets.LauncherBottomSheetManager
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The new Home as the scaffold's home component: the pager (Agents, Today,
 * Your apps, Artifacts), the bottom chrome with the dock and orb, and Home's
 * own gestures.
 *
 * - F6: no search bar and no scaffold background on Home; IME insets pass
 *   through for the Agents Tell bar.
 * - F7: Home handles its own taps (long press, double tap, the wallpaper tap),
 *   so the scaffold leaves out its tap detector.
 * - Scroll edges come from the settled page; a finger on the dock counts as
 *   "at the bottom", so swipe up from the dock always opens the drawer.
 */
internal class HomeComponent : ScaffoldComponent(), KoinComponent {

    private val globalActions: GlobalActionsService by inject()
    private val permissions: PermissionsManager by inject()
    // Lazy: Koin builds Claude's controller only if Home asks for it, which it does only while AI is on.
    private val claudeOrb: ClaudeOrbController by inject()
    private val appContext: Context by inject()
    private val widgetRepository: WidgetRepository by inject()
    private val prefs: AgentdroidPrefs by inject()
    private val searchUiSettings: SearchUiSettings by inject()

    override val drawBackground: Boolean = false
    override val showSearchBar: Boolean = false
    override val hasIme: Boolean = true
    override val handlesTapGestures: Boolean = true

    internal val todayScroll = ScrollState(0)
    private val todayHits = TodayHitMap()
    private val agentsListState = LazyListState()

    /** The landscape Your apps grids scroll, one position per page (portrait never scrolls them). */
    private val appsScrolls = HashMap<Int, ScrollState>()
    internal fun appsScroll(appsIndex: Int): ScrollState = appsScrolls.getOrPut(appsIndex) { ScrollState(0) }

    internal var settledKind: PageKind? by mutableStateOf(null)
    private var settledAppsIndex by mutableStateOf(0)
    private var dockPointerDown by mutableStateOf(false)
    private var resumed by mutableStateOf(false)

    override val isAtTop: State<Boolean?> = derivedStateOf {
        when (settledKind) {
            PageKind.Today -> todayScroll.isAtTop()
            PageKind.Agents -> agentsListState.isAtTop()
            PageKind.Apps -> appsScroll(settledAppsIndex).isAtTop()
            else -> true
        }
    }

    override val isAtBottom: State<Boolean?> = derivedStateOf {
        dockPointerDown || when (settledKind) {
            PageKind.Today -> todayScroll.isAtBottom()
            PageKind.Agents -> agentsListState.isAtBottom()
            PageKind.Apps -> appsScroll(settledAppsIndex).isAtBottom()
            else -> true
        }
    }

    /**
     * One undo queue per Home. [homeCanCommit] tells it whether Home is in front
     * (RESUMED, keyguard unlocked). What an offer does when it is not is the offer's
     * own choice: Home's layout removals commit anyway, held sends are dropped
     * exactly as if Undo were pressed (5a F3; gate ruling M2).
     */
    private val undoQueue = UndoQueue(
        now = System::currentTimeMillis,
        canCommit = { homeCanCommit(resumed = resumed, keyguardLocked = isKeyguardLocked()) },
    )

    /** What Home hides right now for held (or committing) removals: for the drawer's "On Home". */
    val heldKeys: StateFlow<Set<String>> get() = undoQueue.hiddenKeys

    private val keyguardManager: KeyguardManager? by lazy { appContext.getSystemService(KeyguardManager::class.java) }

    private fun isKeyguardLocked(): Boolean = keyguardManager?.isKeyguardLocked ?: false

    // Set while Home is composed, for the home button and the menu actions,
    // which are called from outside the composition.
    private var pager: HomePagerController? = null
    private var homeIndex = 0
    private var editMode: EditModeController? = null
    private var scaffoldState: LauncherScaffoldState? = null
    private var scope: CoroutineScope? = null

    override suspend fun onHomeButtonOnHome(): Boolean {
        val controller = pager ?: return false
        val state = controller.pagerState
        if (state.currentPage == homeIndex && state.currentPageOffsetFraction == 0f) return false
        controller.goHome(homeIndex)
        return true
    }

    /**
     * R6's tap alternatives for the search bar menu (F8). "Edit home" closes the
     * drawer first; lock and notifications go through [GlobalActionsService],
     * lock only with the accessibility permission (else the scaffold's
     * explanation sheet).
     */
    fun menuActions(bottomSheetManager: LauncherBottomSheetManager): HomeMenuActions = object : HomeMenuActions {
        override fun editHome() {
            val scope = scope ?: return
            scope.launch {
                scaffoldState?.navigateBack()
                editMode?.enter()
            }
        }

        override fun openNotifications() {
            globalActions.openNotificationDrawer()
        }

        override fun lockScreen() {
            if (permissions.checkPermissionOnce(PermissionGroup.Accessibility)) {
                globalActions.lockScreen()
            } else {
                bottomSheetManager.showFailedGestureSheet(Gesture.DoubleTap, GestureAction.ScreenLock)
            }
        }
    }

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm: HomeVM = viewModel()
        val searchVM: SearchVM = viewModel()
        val ui = vm.uiState.collectAsState().value
        if (ui == null) {
            Box(modifier)
            return
        }

        val context = LocalContext.current
        val view = LocalView.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val scope = rememberCoroutineScope()
        val currentState by rememberUpdatedState(state)
        val currentUi by rememberUpdatedState(ui)

        val controller = rememberHomePagerController(ui.homeIndex) { currentUi.pages.size }
        val edit = rememberEditModeController(
            scope = scope,
            lock = { currentState.lock(hideSearchBar = true) },
            unlock = { currentState.unlock() },
        )
        var editBarHeight by remember { mutableStateOf(0.dp) }
        val actions = rememberHomeActions(
            state = state,
            controller = controller,
            pages = { currentUi.pages },
            search = { searchVM.search(it) },
        )
        // A tap on an artifact in search asks for the Artifacts page; the page takes the request from there.
        val artifactSelection = koinInject<ArtifactSelection>()
        val requestedArtifact by artifactSelection.selected.collectAsState()
        LaunchedEffect(requestedArtifact) {
            // Search is a secondary page: close it, back to Home, then turn to the Artifacts page.
            showRequestedArtifact(requestedArtifact, closeSearch = { currentState.navigateBack() }, openPage = actions::openPage)
        }
        SideEffect {
            pager = controller
            homeIndex = ui.homeIndex
            editMode = edit
            scaffoldState = state
            this@HomeComponent.scope = scope
        }

        var breathKey by remember { mutableIntStateOf(0) }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        resumed = true
                        breathKey++
                    }
                    Lifecycle.Event.ON_PAUSE -> resumed = false
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                resumed = false
            }
        }
        LaunchedEffect(controller) {
            snapshotFlow { controller.pagerState.settledPage }.collect { page ->
                settledKind = currentUi.pages.getOrNull(page)?.ref?.kind
                settledAppsIndex = currentUi.pages.getOrNull(page)?.ref?.appsIndex ?: 0
                if (page == currentUi.homeIndex) breathKey++
            }
        }
        LaunchedEffect(vm) {
            snapshotFlow { resumed && (settledKind == PageKind.Agents || settledKind == PageKind.Today) }
                .distinctUntilChanged()
                .collect { vm.setPageVisibility(it) }
        }

        val wallpaperManager = remember(context) { WallpaperManager.getInstance(context) }
        val wallpaperTap: (Offset) -> Unit = { offset ->
            wallpaperManager.sendWallpaperCommand(
                view.windowToken,
                WallpaperManager.COMMAND_TAP,
                offset.x.toInt(),
                offset.y.toInt(),
                0,
                null,
            )
        }

        // Held and still committing alike: a removed item never flashes back before its write lands.
        val hiddenKeys by undoQueue.hiddenKeys.collectAsState()
        val undoTimeout = remember(context) { homeUndoTimeoutMillis(context) }
        val appWidgetHost = LocalAppWidgetHost.current
        val removal = remember(vm, appWidgetHost, undoTimeout) {
            RemovalActions(
                undo = undoQueue,
                timeoutMillis = undoTimeout,
                updateLayout = vm::applyLayout,
                deletion = WidgetDeletion(widgetRepository, appWidgetHost::deleteAppWidgetId),
                currentLayout = vm::currentLayout,
            )
        }
        // A stack's VM goes with the stack, once its removal has committed (gate M5).
        val stackIds by vm.stackIds.collectAsState()
        val stackStores: WidgetStackStores = viewModel()
        LaunchedEffect(stackIds) { stackIds?.let(stackStores::retainOnly) }

        // Drag and drop in edit mode (Task 7). Holding at a pager edge turns towards that edge,
        // only onto a Your apps page (R28: dragging never makes a page). The edge is physical;
        // a right-to-left pager runs the other way.
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val reduceMotion = GlassTheme.reduceMotion
        val drag = rememberHomeDragState(
            resolved = ui.resolved,
            hidden = hiddenKeys,
            updateLayout = vm::applyLayout,
            removal = removal,
            onFlip = { physical ->
                val pagerState = controller.pagerState
                val target = pagerState.currentPage + if (rtl) -physical else physical
                if (currentUi.pages.getOrNull(target)?.ref?.kind == PageKind.Apps) {
                    scope.launch {
                        if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
                    }
                }
            },
        )

        // Edit mode's sheets. They close with edit mode, and survive recreation while it lasts.
        var sheet by rememberSaveable { mutableStateOf<EditSheet?>(null) }
        var replaceSlot by rememberSaveable { mutableStateOf<Int?>(null) }
        // One Your apps grid row, in dp, measured outside edit mode (edit mode shrinks the page).
        var gridCellHeightDp by remember { mutableFloatStateOf(0f) }
        val widgetAdder = remember(vm, appWidgetHost) {
            WidgetAdder(
                repository = widgetRepository,
                updateLayout = vm::applyLayout,
                release = { widget -> if (widget is AppWidget) appWidgetHost.deleteAppWidgetId(widget.config.widgetId) },
            )
        }
        LaunchedEffect(edit.active) {
            if (!edit.active) {
                sheet = null
                replaceSlot = null
            }
        }
        val orb = remember(ui.aiEnabled) { selectOrb(ui.aiEnabled) { claudeOrb } }
        val orbMode by orb.mode.collectAsState()
        val orbDescription = stringResource(orb.contentDescription)

        val dockActions = remember(actions, edit, orb) {
            HomeDockActions(
                onOpenDrawer = { scope.launch { currentState.onSearchBarTap() } },
                onNotifications = { globalActions.openNotificationDrawer() },
                onLock = { scope.launch { currentState.onDoubleTap() } },
                onEditHome = { edit.enter() },
                onOrbTap = { orb.onTap(actions) },
                onOrbHoldStart = { orb.onHoldStart(actions) },
                onOrbHoldEnd = { cancelled -> orb.onHoldEnd(cancelled) },
                onOrbHoldMove = { position -> orb.onHoldMove(position) },
            )
        }

        CompositionLocalProvider(
            LocalHomeVM provides vm,
            LocalEditMode provides edit,
            LocalUndoQueue provides undoQueue,
            LocalRemovalActions provides removal,
            LocalHiddenKeys provides hiddenKeys,
            LocalUndoTimeoutMillis provides undoTimeout,
            LocalHomeDrag provides drag,
        ) {
            HomeShell(
                pages = ui.pages,
                controller = controller,
                insets = insets,
                onOpenDrawer = dockActions.onOpenDrawer,
                modifier = modifier,
                editing = edit.active,
                pagerHost = { pager, hostInsets, clearance ->
                    EditModeHost(
                        edit,
                        drag = drag,
                        onWallpaper = { sheet = EditSheet.Wallpaper },
                        onWidgets = { sheet = EditSheet.Widgets },
                        onPages = { sheet = EditSheet.Pages },
                        onSettings = { sheet = EditSheet.Settings },
                        insets = hostInsets,
                        bottomClearance = clearance,
                        onBottomBarHeight = { editBarHeight = it },
                    ) { pager() }
                },
                pageContent = { page, padding ->
                    val density = LocalDensity.current
                    val direction = LocalLayoutDirection.current
                    var pageSize by remember { mutableStateOf(IntSize.Zero) }
                    val isApps = page.ref.kind == PageKind.Apps
                    val occupied = remember(ui.resolved, page.ref) {
                        if (isApps) ui.resolved.untouchableOn(page.ref.appsIndex) else emptyList()
                    }
                    val isToday = page.ref.kind == PageKind.Today
                    val minCell = appsMinCellHeight()
                    val pageScroll = appsScroll(page.ref.appsIndex)
                    val isEmptyAt: (Offset) -> Boolean = { offset ->
                        if (isToday) todayHits.isEmptyAt(offset) else if (!isApps) true else with(density) {
                            isEmptyAtPage(
                                offset = offset,
                                pageSize = pageSize,
                                left = padding.calculateLeftPadding(direction).roundToPx() + AppsPageSidePadding.roundToPx(),
                                top = padding.calculateTopPadding().roundToPx(),
                                right = padding.calculateRightPadding(direction).roundToPx() + AppsPageSidePadding.roundToPx(),
                                bottom = padding.calculateBottomPadding().roundToPx(),
                                size = GridSize(),
                                occupied = occupied,
                                layoutDirection = direction,
                                minCellHeight = minCell.roundToPx(),
                                scrollY = pageScroll.value,
                            )
                        }
                    }
                    if (isApps && !edit.active && pageSize.height > 0) {
                        SideEffect {
                            val viewportHeight = pageSize.height -
                                with(density) { padding.calculateTopPadding().roundToPx() + padding.calculateBottomPadding().roundToPx() }
                            // The same height HomeGridLayout lays out with (taller than the page in landscape).
                            val rows = GridSize().rows
                            gridCellHeightDp = with(density) {
                                gridHeight(viewportHeight, rows, minCell.roundToPx()).toDp().value
                            } / rows
                        }
                    }
                    val pageModifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { pageSize = it }
                        .then(if (isToday) Modifier.onPlaced { todayHits.page = it } else Modifier)
                        .homeEmptySpaceGestures(
                            isEmptyAt = isEmptyAt,
                            onLongPress = edit::enter,
                            onDoubleTap = { scope.launch { currentState.onDoubleTap() } },
                            onTap = wallpaperTap,
                        )
                        .padding(padding)
                    when (page.ref.kind) {
                        PageKind.Today -> CompositionLocalProvider(LocalTodayHits provides todayHits) {
                            TodayPage(todayScroll, edit.active, pageModifier)
                        }
                        PageKind.Apps -> AppsGridPage(page.ref.appsIndex, ui.resolved, edit.active, pageModifier, pageScroll)
                        PageKind.Agents -> AgentsPageHost(agentsListState, pageModifier)
                        PageKind.Artifacts -> ArtifactsPageHost(
                            pageVisible = resumed && settledKind == PageKind.Artifacts,
                            modifier = pageModifier,
                        )
                    }
                },
                dock = {
                    HomeDock(
                        cells = DockLayout.arrange(ui.dockSize, ui.aiEnabled),
                        orbMode = orbMode,
                        orbDescription = orbDescription,
                        needsYou = ui.waitingCount > 0,
                        waitingCount = ui.waitingCount,
                        breathKey = breathKey,
                        actions = dockActions,
                        onPointerDownChange = { dockPointerDown = it },
                        editMode = edit.active,
                        slot = { position ->
                            DockSlot(
                                // A slot emptied by a held removal shows empty until Undo or the commit.
                                item = if ("dock:$position" in hiddenKeys) null else ui.resolved.dock[position],
                                editMode = edit.active,
                                // In edit mode every slot opens the Replace sheet.
                                onChooseEmpty = { replaceSlot = position },
                                onEditTap = { replaceSlot = position },
                                position = position,
                            )
                        },
                    )
                },
                // The Duet sheet: above the chrome, below the Undo toast and Plan 4's overlay.
                sheetHosts = {
                    DuetSheetHost(
                        setScaffoldLocked = { locked ->
                            scope.launch { if (locked) currentState.lock(hideSearchBar = true) else currentState.unlock() }
                        },
                        editMode = edit.active,
                    )
                },
                // The Undo toast sits above the pager, the chrome and (Task 6) the sheet hosts;
                // Plan 4's AI overlay goes above it.
                undoHost = { clearance ->
                    UndoHost(undoClearance(edit.active, editBarHeight, clearance))
                },
                // Must stay the topmost child of the root: Plan 5a adds its own overlay below this one.
                aiOverlay = { orb.Overlay(Modifier.fillMaxSize()) },
            )

            if (edit.active) {
                val closeSheet = { sheet = null }
                WidgetsSheet(
                    expanded = sheet == EditSheet.Widgets,
                    onPicked = { widget ->
                        sheet = null
                        scope.launch {
                            val page = currentUi.pages.getOrNull(controller.pagerState.settledPage)?.ref
                            // On a Your apps page the widget goes there; anywhere else, to Today.
                            val result = if (page?.kind == PageKind.Apps) {
                                widgetAdder.addToAppsPage(widget, page.appsIndex, gridCellHeightDp)
                            } else {
                                widgetAdder.addToToday(widget)
                            }
                            if (result == WidgetAddResult.NoRoom) {
                                Toast.makeText(context, HomeR.string.home_stack_no_room, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDismiss = closeSheet,
                )
                when (sheet) {
                    EditSheet.Pages -> PagesSheet(prefs, closeSheet)
                    EditSheet.Wallpaper -> WallpaperSheet(closeSheet)
                    EditSheet.Settings -> {
                        val openKeyboard by searchUiSettings.openKeyboard.collectAsState(initial = false)
                        HomeSettingsSheet(
                            prefs = prefs,
                            openKeyboard = openKeyboard,
                            onOpenKeyboardChange = { searchUiSettings.setOpenKeyboard(it) },
                            onAllSettings = {
                                sheet = null
                                context.startActivity(Intent(context, SettingsActivity::class.java))
                            },
                            onDismiss = closeSheet,
                        )
                    }
                    else -> Unit
                }
                replaceSlot?.let { slot ->
                    HomeReplaceSheet(position = slot, ui = ui, onDismiss = { replaceSlot = null })
                }
            }
        }
    }
}

/**
 * Scroll edges of a Home page. A page that cannot scroll counts as at both
 * edges: an unattached [ScrollState] reports [Int.MAX_VALUE] as its maxValue,
 * an attached one with nothing to scroll reports 0.
 */
private val ScrollState.canScroll: Boolean
    get() = maxValue != Int.MAX_VALUE && maxValue != 0

internal fun ScrollState.isAtTop(): Boolean = !canScroll || value <= 0

internal fun ScrollState.isAtBottom(): Boolean = !canScroll || value >= maxValue

/** An unattached or short list can scroll neither way, so it is at both edges. */
internal fun LazyListState.isAtTop(): Boolean = !canScrollBackward

internal fun LazyListState.isAtBottom(): Boolean = !canScrollForward

/** A held action may commit only while Home is resumed and the phone is unlocked. */
internal fun homeCanCommit(resumed: Boolean, keyguardLocked: Boolean): Boolean = resumed && !keyguardLocked
