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
import com.mohabfawzy.agentdroid.home.undo.undoRemovedLabel
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceCandidate
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceSheet
import de.mm20.launcher2.search.Application
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch

/** The sheets edit mode's bottom bar opens (Replace is opened from a dock slot instead). */
internal enum class EditSheet { Widgets, Pages, Settings, Wallpaper }

private fun Application.displayLabel(): String = labelOverride ?: label

/**
 * The Replace sheet for dock slot [position], bound to Home: picking an app puts it in the
 * slot, and "Leave this slot empty" is an undoable removal (`RemovalActions.clearDockSlot`).
 * Every choice closes the sheet.
 *
 * A slot whose removal is held (or still committing) looks empty on the dock, so the sheet
 * treats it as empty too: its title is "Choose for this slot" and it offers no "Leave empty".
 * A pick into such a slot replaces the held removal (it is undone first), so the commit
 * can never take the picked app away.
 *
 * With the orb off its middle place is a slot too, so the dock has one more than its size.
 */
@Composable
internal fun HomeReplaceSheet(position: Int, ui: HomeUiState, onDismiss: () -> Unit) {
    val vm = LocalHomeVM.current
    val removal = LocalRemovalActions.current
    val queue = LocalUndoQueue.current
    val hidden = LocalHiddenKeys.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by vm.appChoices.collectAsState()
    val candidates = remember(apps) { apps.map { ReplaceCandidate(it.key, it.displayLabel()) } }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val mostUsed by produceState(emptyList<ReplaceCandidate>(), vm) {
        value = vm.mostUsedApps(4).map { ReplaceCandidate(it.key, it.displayLabel()) }
    }
    val slotKey = "dock:$position"
    val current = if (slotKey in hidden) null else ui.resolved.dock[position]
    val currentLabel = when (current) {
        is ResolvedItem.App -> current.app.displayLabel()
        is ResolvedItem.Folder -> current.folder.label
        else -> null
    }

    ReplaceSheet(
        slot = position,
        slots = ui.dockSize + if (ui.aiEnabled) 0 else 1,
        currentLabel = currentLabel,
        apps = candidates,
        mostUsed = mostUsed,
        onPick = { key ->
            // A held "Leave empty" of this slot is replaced by the pick: write it, then drop
            // the hold (in that order, so the old app never shows in between). Should the hold
            // commit first anyway, its compare-and-set leaves the pick alone.
            val heldId = queue.current.value?.takeIf { slotKey in it.hiddenKeys }?.id
            // Not tied to the sheet's scope: the sheet is gone before the write returns.
            scope.launch(NonCancellable) {
                vm.applyLayout { it.setDock(position, HomeItem.App(key)) }
                heldId?.let(queue::undo)
            }
            onDismiss()
        },
        onLeaveEmpty = {
            val label = context.resources.undoRemovedLabel(currentLabel)
            scope.launch { removal.clearDockSlot(position, label) }
            onDismiss()
        },
        onDismiss = onDismiss,
        icon = { key -> byKey[key]?.let { FolderPreviewIcon(it) } },
    )
}
