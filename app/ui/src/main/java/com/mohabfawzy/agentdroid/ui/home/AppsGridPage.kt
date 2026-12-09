package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.home.layout.Cell
import com.mohabfawzy.agentdroid.home.layout.DragSource
import com.mohabfawzy.agentdroid.ui.home.edit.DragHandle
import com.mohabfawzy.agentdroid.ui.home.edit.ItemEditActions
import com.mohabfawzy.agentdroid.ui.home.edit.LocalHomeDrag
import com.mohabfawzy.agentdroid.ui.home.edit.rememberDragHandle
import com.mohabfawzy.agentdroid.ui.home.edit.rememberDropTarget
import com.mohabfawzy.agentdroid.ui.home.edit.ItemEditSheetHost
import com.mohabfawzy.agentdroid.ui.home.edit.MoveTarget
import com.mohabfawzy.agentdroid.ui.home.edit.moveEntryToPage
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedEntry
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.ui.FolderIcon
import com.mohabfawzy.agentdroid.home.undo.undoRemovedLabel
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import de.mm20.launcher2.ui.locals.LocalGridSettings
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Side padding of a Your apps page. */
internal val AppsPageSidePadding = 16.dp

/** The folder tile matches the 48dp icons upstream's `GridItem` draws. */
private val GridFolderTile = 48.dp

/**
 * What draws the things on the grid. Home's own is [homeCells]; the tests bring stand-ins,
 * so the grid's geometry, edit-mode guard and folders run without Koin and the icon service.
 */
@Stable
internal class AppsGridCells(
    /** One app: an icon with its label. */
    val app: @Composable (Application) -> Unit,
    /** The widget stack [stackId], given the modifier that fills the block's width. */
    val stack: @Composable (stackId: String, modifier: Modifier) -> Unit,
    /** The icon inside a folder's mini grid; it fills the size it is given. */
    val folderPreview: @Composable (Application) -> Unit,
)

/**
 * Your apps page [appsIndex] (R11: apps, folders and widget stacks on a 4 by 6 grid).
 * Taps on an icon launch it (`GridItem`); in edit mode they never do, see [EditTapGuard]:
 * a tap on an app opens its [ItemEditSheet], and a folder's sheet carries the same actions
 * under its contents (R32). Every removal goes through `LocalRemovalActions`.
 */
@Composable
fun AppsGridPage(
    appsIndex: Int,
    resolved: ResolvedHome<Application>,
    editMode: Boolean,
    modifier: Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val cells = remember(editMode) { homeCells(editMode) }
    val vm = LocalHomeVM.current
    val removal = LocalRemovalActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages by vm.uiState.collectAsState()
    val targets = remember(pages, appsIndex) {
        pages?.pages.orEmpty()
            .filter { it.ref.kind == PageKind.Apps && it.ref.appsIndex != appsIndex }
            .map { MoveTarget(it.ref.appsIndex, it.label) }
    }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }

    fun move(entryId: String, to: Int) {
        scope.launch {
            if (!moveEntryToPage(vm::applyLayout, entryId, to)) {
                Toast.makeText(context, HomeR.string.home_stack_no_room, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun remove(entry: GridEntry, label: String) {
        scope.launch { removal.removeGridEntry(entry, context.resources.undoRemovedLabel(label)) }
    }

    AppsGridContent(
        page = appsIndex,
        resolved = resolved,
        editMode = editMode,
        cells = cells,
        modifier = modifier,
        scroll = scroll,
        folderSheet = { folder, edit, dismiss ->
            val entry = resolved.grid.firstOrNull { (it.item as? ResolvedItem.Folder)?.folder?.id == folder.folder.id }?.entry
            HomeFolderSheet(
                folder = folder,
                editMode = edit,
                onDismiss = dismiss,
                footer = if (edit && entry != null) {
                    {
                        ItemEditActions(
                            targets = targets,
                            onMove = { to -> move(entry.id, to); dismiss() },
                            onRemove = { remove(entry, folder.folder.label); dismiss() },
                        )
                    }
                } else null,
            )
        },
        onEditTap = { editingId = it.entry.id },
    )

    val editing = editingId?.let { id -> resolved.grid.firstOrNull { it.entry.id == id } }
    val editingApp = (editing?.item as? ResolvedItem.App)?.app
    val label = editingApp?.let { it.labelOverride ?: it.label }
    ItemEditSheetHost(
        editMode = editMode,
        title = label.takeIf { editing != null },
        targets = targets,
        onMove = { to -> editing?.let { move(it.entry.id, to) } },
        onRemove = { editing?.let { remove(it.entry, label.orEmpty()) } },
        onDismiss = { editingId = null },
    )
    if (editing == null && editingId != null) {
        // The entry is gone (removed, or its app was uninstalled): forget it.
        LaunchedEffect(editingId) { editingId = null }
    }
}

private fun homeCells(editMode: Boolean) = AppsGridCells(
    app = { app -> HomeAppCell(app) },
    stack = { stackId, modifier -> WidgetStackSlot(stackId, editMode, StackPlacement.Grid, modifier) },
    folderPreview = { app -> FolderPreviewIcon(app) },
)

/**
 * The page without Koin: the entries of [page] on a [size] grid inside 16dp of side padding,
 * a centred hint when the page holds nothing, and the folder sheet.
 *
 * - **Icons (F19):** the icon size is set only through `LocalGridSettings` (4 columns, 48,
 *   labels shown); no tile is drawn behind `GridItem` until Plan 2's F25.
 * - **Edit mode (F18):** [onEditTap] gets a tap on an app ([EditTapGuard]).
 * - **Dragging (Task 7):** with a `LocalHomeDrag`, in edit mode every app, folder and stack is
 *   a drag source (a long press lifts it), and the grid registers as page [page]'s drop target.
 *   A folder then has a guard too, whose tap opens it as its own tap did; it keeps its
 *   semantics. A stack gets the gesture through `LocalStackDragGesture`: an overlay over its
 *   widgets takes the long press, so neither the widgets nor the stack's pager can take it over.
 * - **Landscape:** with [minCellHeight] above 0 (the default there) a row is never shorter than
 *   that, so an icon and its label always fit; the page then scrolls with [scroll] instead of
 *   squeezing 6 rows into the height left above the dock. Portrait is untouched (0).
 * - **Unresolved apps** are not in `resolved.grid`; they draw nothing and their cell stays
 *   taken (see [isEmptyAt] with `resolved.occupiedOn(page)`).
 * - **Stacks** fill the width of their block; entries held by an undo offer are not drawn.
 */
@Composable
internal fun AppsGridContent(
    page: Int,
    resolved: ResolvedHome<Application>,
    editMode: Boolean,
    cells: AppsGridCells,
    modifier: Modifier = Modifier,
    size: GridSize = GridSize(),
    minCellHeight: Dp = appsMinCellHeight(),
    scroll: ScrollState = rememberScrollState(),
    folderSheet: @Composable (ResolvedItem.Folder<Application>, editMode: Boolean, onDismiss: () -> Unit) -> Unit,
    onEditTap: (ResolvedEntry<Application>) -> Unit = {},
) {
    val hidden = LocalHiddenKeys.current
    val entries = remember(resolved, page, hidden) {
        resolved.grid.filter { it.entry.page == page && it.entry.id !in hidden }
    }
    val isBlank = remember(resolved, page, hidden) {
        resolved.occupiedOn(page).none { it.id !in hidden }
    }
    val settings = LocalGridSettings.current
    val gridSettings = remember(settings) { settings.copy(columnCount = 4, iconSize = 48, showLabels = true) }
    var openFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    val editTap by rememberUpdatedState(onEditTap)
    val drag = LocalHomeDrag.current
    val dropTarget = if (drag != null) rememberDropTarget(drag.grids, page) else Modifier

    /** In edit mode with dragging on, [entry]'s drag handle. */
    @Composable
    fun handleFor(entry: ResolvedEntry<Application>): DragHandle? {
        if (!editMode || drag == null) return null
        val e = entry.entry
        return rememberDragHandle(drag, DragSource.Grid(e.id), Cell(e.page, e.x, e.y))
    }

    CompositionLocalProvider(LocalGridSettings provides gridSettings) {
        Box(modifier) {
            HomeGridLayout(
                size = size,
                entries = entries,
                modifier = Modifier
                    .fillMaxSize()
                    // Landscape: the rows keep [minCellHeight] and the grid scrolls (see HomeGridLayout).
                    .then(
                        if (minCellHeight > 0.dp) {
                            Modifier.nestedScroll(remember(scroll) { SwallowOverscroll(scroll) }).verticalScroll(scroll)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = AppsPageSidePadding)
                    .then(dropTarget),
                minCellHeight = minCellHeight,
            ) { entry ->
                when (val item = entry.item) {
                    is ResolvedItem.App -> EditTapGuard(
                        editMode = editMode,
                        label = item.app.labelOverride ?: item.app.label,
                        onTap = { editTap(entry) },
                        drag = handleFor(entry),
                    ) {
                        cells.app(item.app)
                    }

                    is ResolvedItem.Folder -> {
                        val previews = remember(item, cells) {
                            item.apps.take(4).map<Application, @Composable () -> Unit> { app ->
                                { cells.folderPreview(app) }
                            }
                        }
                        val handle = handleFor(entry)
                        EditTapGuard(
                            editMode = handle != null,
                            label = null,
                            onTap = { openFolderId = item.folder.id },
                            drag = handle,
                        ) {
                            FolderIcon(
                                label = item.folder.label,
                                appCount = item.apps.size,
                                previews = previews,
                                onClick = { openFolderId = item.folder.id },
                                size = GridFolderTile,
                            )
                        }
                    }

                    is ResolvedItem.Stack -> {
                        val handle = handleFor(entry)
                        if (handle == null) {
                            cells.stack(item.stackId, Modifier.fillMaxWidth())
                        } else {
                            // The stack lays its own overlay over its widgets, wearing the gesture.
                            Box(Modifier.fillMaxWidth().then(handle.container)) {
                                CompositionLocalProvider(LocalStackDragGesture provides handle.gesture) {
                                    cells.stack(item.stackId, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
            if (isBlank) {
                BasicText(
                    text = stringResource(HomeR.string.home_apps_empty),
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                    style = GlassTheme.typography.meta.copy(
                        color = GlassTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                    ),
                )
            }

            val open = openFolderId?.let { id ->
                entries.firstNotNullOfOrNull { (it.item as? ResolvedItem.Folder)?.takeIf { f -> f.folder.id == id } }
            }
            if (open != null) {
                folderSheet(open, editMode) { openFolderId = null }
            } else if (openFolderId != null) {
                // The folder is gone (its last-but-one app was taken out): forget it.
                LaunchedEffect(openFolderId) { openFolderId = null }
            }
        }
    }
}

/**
 * A drag that began with the grid still scrollable is the grid's alone: what is left over once
 * it reaches its bottom (or top) edge is swallowed instead of reaching Home's swipe-up (search)
 * and swipe-down (shade) gestures, which fire only from a drag that begins at the edge, as on
 * Today. Flings are not touched.
 */
private class SwallowOverscroll(private val scroll: ScrollState) : NestedScrollConnection {
    private var swallow = false
    private var dragging = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && !dragging) {
            dragging = true
            val atEdge = if (available.y < 0f) !scroll.canScrollForward else !scroll.canScrollBackward
            swallow = !atEdge
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && swallow) Offset(0f, available.y) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        dragging = false
        swallow = false
        return Velocity.Zero
    }
}

/**
 * Edit mode's guard over an app cell. Upstream `GridItem` launches the app on every tap
 * (and its `combinedClickable` is a node of its own), so in [editMode] a transparent layer
 * takes the touch ([onTap]) and the cell's own semantics are replaced: TalkBack sees one
 * node, read as [label], whose only click is [onTap]. Outside edit mode the cell is untouched.
 *
 * With a null [label] the cell keeps its own semantics (a folder, whose own click does what
 * [onTap] does). With [drag] the cell is a drag source: a long press on the layer lifts it
 * (Task 7). The drag gesture comes after the tap's, so it sees each event first and a lift
 * swallows the release: a lifted item is never also tapped.
 */
@Composable
internal fun EditTapGuard(
    editMode: Boolean,
    label: String?,
    onTap: () -> Unit,
    drag: DragHandle? = null,
    content: @Composable () -> Unit,
) {
    if (!editMode) {
        content()
        return
    }
    val tap by rememberUpdatedState(onTap)
    val semantics = if (label == null) Modifier else Modifier.clearAndSetSemantics {
        contentDescription = label
        onClick { tap(); true }
    }
    Box(
        modifier = (drag?.container ?: Modifier).then(semantics),
        contentAlignment = Alignment.Center,
    ) {
        content()
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { tap() }) }
                .then(drag?.gesture ?: Modifier),
        )
    }
}

/** An app on Home: upstream's `GridItem`, which registers its bounds for swipe-home. */
@Composable
internal fun HomeAppCell(app: Application) {
    GridItem(item = app, showLabels = true)
}

/** A folder's mini-grid icon: the app's launcher icon at the size the slot gives it. */
@Composable
internal fun FolderPreviewIcon(app: Application) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val iconSize = maxWidth
        val viewModel: SearchableItemVM = listItemViewModel(key = "folder-preview-${app.key}")
        val pixels = iconSize.toPixels().toInt()
        LaunchedEffect(app, pixels) { viewModel.init(app, pixels) }
        val icon by viewModel.icon.collectAsStateWithLifecycle()
        val grid = LocalGridSettings.current
        CompositionLocalProvider(LocalGridSettings provides grid.copy(iconSize = iconSize.value.toInt())) {
            ShapedLauncherIcon(size = iconSize, icon = { icon })
        }
    }
}
