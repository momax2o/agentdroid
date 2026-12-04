package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.layout.setDock
import com.mohabfawzy.agentdroid.home.layout.withEmptyFolderAt
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceCandidate
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceSheet
import de.mm20.launcher2.search.Application
import java.util.UUID
import kotlinx.coroutines.launch
import com.mohabfawzy.agentdroid.home.R as HomeR

/** The sheets edit mode's bottom bar opens (Replace is opened from a dock slot instead). */
internal enum class EditSheet { Widgets, Pages, Settings, Wallpaper }

private fun Application.displayLabel(): String = labelOverride ?: label

/**
 * The Replace sheet for dock slot [position], bound to Home: picking an app puts it in the
 * slot, "A folder" puts an empty folder there, and "Leave this slot empty" is an undoable
 * removal (`RemovalActions.clearDockSlot`). Every choice closes the sheet.
 *
 * With the orb off its middle place is a slot too, so the dock has one more than its size.
 */
@Composable
internal fun HomeReplaceSheet(position: Int, ui: HomeUiState, onDismiss: () -> Unit) {
    val vm = LocalHomeVM.current
    val removal = LocalRemovalActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by vm.appChoices.collectAsState()
    val candidates = remember(apps) { apps.map { ReplaceCandidate(it.key, it.displayLabel()) } }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val mostUsed by produceState(emptyList<ReplaceCandidate>(), vm) {
        value = vm.mostUsedApps(4).map { ReplaceCandidate(it.key, it.displayLabel()) }
    }
    val current = ui.resolved.dock[position]
    val currentLabel = when (current) {
        is ResolvedItem.App -> current.app.displayLabel()
        is ResolvedItem.Folder -> current.folder.label
        else -> null
    }
    val folderLabel = remember { context.getString(HomeR.string.home_folder_default) }

    ReplaceSheet(
        slot = position,
        slots = ui.dockSize + if (ui.aiEnabled) 0 else 1,
        currentLabel = currentLabel,
        apps = candidates,
        mostUsed = mostUsed,
        onPick = { key ->
            vm.updateLayout { it.setDock(position, HomeItem.App(key)) }
            onDismiss()
        },
        onFolder = {
            vm.updateLayout { it.withEmptyFolderAt(position, UUID.randomUUID().toString(), folderLabel) }
            onDismiss()
        },
        onLeaveEmpty = {
            val label = context.getString(HomeR.string.home_undo_removed, currentLabel.orEmpty())
            scope.launch { removal.clearDockSlot(position, label) }
            onDismiss()
        },
        onDismiss = onDismiss,
        icon = { key -> byKey[key]?.let { FolderPreviewIcon(it) } },
    )
}
