package com.mohabfawzy.agentdroid.ui.home

import android.widget.Toast
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.layout.renameFolder
import com.mohabfawzy.agentdroid.home.layout.takeOutOfFolder
import com.mohabfawzy.agentdroid.home.ui.FolderSheet
import de.mm20.launcher2.search.Application
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import com.mohabfawzy.agentdroid.home.R as HomeR

/**
 * A folder's sheet. Each app is drawn by [appCell] (`GridItem` on Home, so swipe-home
 * transitions work from folders). In [editMode] a tap on an app never launches it: it
 * offers "Take out of folder" ([onTakeOut]).
 */
@Composable
internal fun FolderSheetHost(
    folder: ResolvedItem.Folder<Application>,
    editMode: Boolean,
    onRename: (String) -> Unit,
    onTakeOut: (key: String) -> Unit,
    onDismiss: () -> Unit,
    appCell: @Composable (Application) -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val items = remember(folder, editMode, appCell, onTakeOut) {
        folder.apps.map<Application, @Composable () -> Unit> { app ->
            { FolderApp(app, editMode, appCell, onTakeOut) }
        }
    }
    FolderSheet(
        label = folder.folder.label,
        editMode = editMode,
        onRename = onRename,
        onDismiss = onDismiss,
        items = items,
        footer = footer,
    )
}

@Composable
private fun FolderApp(
    app: Application,
    editMode: Boolean,
    appCell: @Composable (Application) -> Unit,
    onTakeOut: (key: String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    EditTapGuard(editMode = editMode, label = app.labelOverride ?: app.label, onTap = { menuOpen = true }) {
        appCell(app)
    }
    if (editMode) {
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(HomeR.string.home_take_out)) },
                onClick = {
                    menuOpen = false
                    onTakeOut(app.key)
                },
            )
        }
    }
}

/**
 * [FolderSheetHost] bound to a layout: the one binding of renames and take-outs, used by
 * [HomeFolderSheet] (and so by the grid and the dock). A taken-out app lands in the first
 * free cell of [appPages] pages; when no cell is free the layout is left as it was and
 * [onNoRoom] is called (on the caller's thread, after the write), so it never fails silently.
 *
 * [updateLayout] returns once the write is stored.
 */
@Composable
internal fun BoundFolderSheet(
    folder: ResolvedItem.Folder<Application>,
    editMode: Boolean,
    updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    appPages: () -> Int,
    onDismiss: () -> Unit,
    appCell: @Composable (Application) -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    onNoRoom: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val noRoom by rememberUpdatedState(onNoRoom)
    FolderSheetHost(
        folder = folder,
        editMode = editMode,
        // Not cancelled with the sheet: a rename or a take-out may close it (a folder of one dissolves).
        onRename = { label -> scope.launch(NonCancellable) { updateLayout { it.renameFolder(folder.folder.id, label) } } },
        onTakeOut = { key ->
            val pages = appPages()
            scope.launch(NonCancellable) {
                var full = false
                updateLayout { layout ->
                    val inFolder = layout.folders.any { it.id == folder.folder.id && key in it.keys }
                    val next = layout.takeOut(folder.folder.id, key, pages)
                    // Unchanged although the app is still in the folder: there was no free cell.
                    full = inFolder && next === layout
                    next
                }
                if (full) noRoom()
            }
        },
        onDismiss = onDismiss,
        appCell = appCell,
        footer = footer,
    )
}

/** [BoundFolderSheet] on [LocalHomeVM], apps drawn with upstream's `GridItem`. */
@Composable
internal fun HomeFolderSheet(
    folder: ResolvedItem.Folder<Application>,
    editMode: Boolean,
    onDismiss: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val vm = LocalHomeVM.current
    val context = LocalContext.current
    BoundFolderSheet(
        folder = folder,
        editMode = editMode,
        updateLayout = vm::applyLayout,
        appPages = { vm.uiState.value?.pages?.count { it.ref.kind == PageKind.Apps }?.coerceAtLeast(1) ?: 1 },
        onDismiss = onDismiss,
        appCell = { app -> HomeAppCell(app) },
        footer = footer,
        onNoRoom = { Toast.makeText(context, HomeR.string.home_home_full, Toast.LENGTH_SHORT).show() },
    )
}

internal fun HomeLayout.takeOut(folderId: String, key: String, pages: Int): HomeLayout =
    takeOutOfFolder(folderId, key, pages, GridSize(), UUID.randomUUID().toString())
