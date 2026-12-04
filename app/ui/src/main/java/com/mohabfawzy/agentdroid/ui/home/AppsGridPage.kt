package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedEntry
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.ui.FolderIcon
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import de.mm20.launcher2.ui.locals.LocalGridSettings
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Side padding of a Your apps page. */
private val PageSidePadding = 16.dp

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
 * Taps on an icon launch it (`GridItem`); in edit mode they never do, see [EditTapGuard].
 */
@Composable
fun AppsGridPage(appsIndex: Int, resolved: ResolvedHome<Application>, editMode: Boolean, modifier: Modifier) {
    val cells = remember(editMode) { homeCells(editMode) }
    AppsGridContent(
        page = appsIndex,
        resolved = resolved,
        editMode = editMode,
        cells = cells,
        modifier = modifier,
    )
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
 * - **Edit mode (F18):** [onEditTap] gets a tap on an app. Task 6 adds long-press and drag
 *   at the same place ([EditTapGuard]).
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
    onEditTap: (ResolvedEntry<Application>) -> Unit = {},
    onTakeOut: (folderId: String, key: String) -> Unit = { _, _ -> },
    onRenameFolder: (folderId: String, label: String) -> Unit = { _, _ -> },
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

    CompositionLocalProvider(LocalGridSettings provides gridSettings) {
        Box(modifier) {
            HomeGridLayout(
                size = size,
                entries = entries,
                modifier = Modifier.fillMaxSize().padding(horizontal = PageSidePadding),
            ) { entry ->
                when (val item = entry.item) {
                    is ResolvedItem.App -> EditTapGuard(editMode = editMode, onTap = { editTap(entry) }) {
                        cells.app(item.app)
                    }

                    is ResolvedItem.Folder -> {
                        val previews = remember(item, cells) {
                            item.apps.take(4).map<Application, @Composable () -> Unit> { app ->
                                { cells.folderPreview(app) }
                            }
                        }
                        FolderIcon(
                            label = item.folder.label,
                            appCount = item.apps.size,
                            previews = previews,
                            onClick = { openFolderId = item.folder.id },
                            size = GridFolderTile,
                        )
                    }

                    is ResolvedItem.Stack -> cells.stack(item.stackId, Modifier.fillMaxWidth())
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
                FolderSheetHost(
                    folder = open,
                    editMode = editMode,
                    onRename = { onRenameFolder(open.folder.id, it) },
                    onTakeOut = { onTakeOut(open.folder.id, it) },
                    onDismiss = { openFolderId = null },
                    appCell = cells.app,
                )
            } else if (openFolderId != null) {
                // The folder is gone (its last-but-one app was taken out): forget it.
                LaunchedEffect(openFolderId) { openFolderId = null }
            }
        }
    }
}

/**
 * Edit mode's guard over an app cell. Upstream `GridItem` launches the app on every tap,
 * so in [editMode] a transparent layer sits over the cell and takes the tap ([onTap]);
 * the app underneath never sees it. For TalkBack the cell is one node whose click is [onTap].
 * Outside edit mode the cell is untouched.
 *
 * Task 6 adds long-press and drag to the layer; this is the place.
 */
@Composable
internal fun EditTapGuard(editMode: Boolean, onTap: () -> Unit, content: @Composable () -> Unit) {
    if (!editMode) {
        content()
        return
    }
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier = Modifier.semantics(mergeDescendants = true) {
            onClick { tap(); true }
        },
        contentAlignment = Alignment.Center,
    ) {
        content()
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures(onTap = { tap() }) })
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
