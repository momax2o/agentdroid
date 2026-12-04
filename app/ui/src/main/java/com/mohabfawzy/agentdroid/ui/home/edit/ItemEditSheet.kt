package com.mohabfawzy.agentdroid.ui.home.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.moveToPage
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tags of the item actions: `ItemMoveTag + <apps page index>` and [ItemRemoveTag]. */
const val ItemMoveTag = "item_move_"
const val ItemRemoveTag = "item_remove"

/** Another Your apps page an item can move to: its 0-based [appsIndex] and its name. */
data class MoveTarget(val appsIndex: Int, val label: String)

/**
 * R32's actions for an item on a Your apps page, one tap each: "Move to Your apps N" for every
 * other page, then Remove (the only red). The gaps are 16dp, the same as a Danger button's
 * clearance elsewhere, so a slip never lands on Remove. Rename is the folder sheet's own field.
 */
@Composable
internal fun ItemEditActions(
    targets: List<MoveTarget>,
    onMove: (appsIndex: Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ActionGap)) {
        targets.forEach { target ->
            GlassButton(
                text = stringResource(HomeR.string.home_edit_move_to, target.label),
                onClick = { onMove(target.appsIndex) },
                style = GlassButtonStyle.Secondary,
                icon = GlassIcons.Arrow,
                modifier = Modifier.fillMaxWidth().testTag(ItemMoveTag + target.appsIndex),
            )
        }
        GlassButton(
            text = stringResource(HomeR.string.home_edit_remove),
            onClick = onRemove,
            style = GlassButtonStyle.Danger,
            icon = GlassIcons.Minus,
            modifier = Modifier.fillMaxWidth().testTag(ItemRemoveTag),
        )
    }
}

/**
 * The edit-mode sheet for an app on a Your apps page: its [title] and [ItemEditActions].
 * Both actions close it. (A folder shows the same actions under its contents.)
 */
@Composable
fun ItemEditSheet(
    title: String,
    targets: List<MoveTarget>,
    onMove: (appsIndex: Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    EditSheetWindow(onDismiss) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            SheetTitle(title, Modifier.padding(bottom = 16.dp))
            ItemEditActions(
                targets = targets,
                onMove = { onMove(it); onDismiss() },
                onRemove = { onRemove(); onDismiss() },
            )
        }
    }
}

/**
 * "Move to Your apps N": puts entry [entryId] in the first free block of that page and
 * returns true, or leaves the layout as it was and returns false (no room, or no such entry).
 * [updateLayout] must finish its write before it returns.
 */
suspend fun moveEntryToPage(
    updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    entryId: String,
    appsIndex: Int,
    size: GridSize = GridSize(),
): Boolean {
    var moved = false
    updateLayout { layout ->
        val next = layout.moveToPage(entryId, appsIndex, size)
        moved = next != null
        next ?: layout
    }
    return moved
}

/**
 * [ItemEditSheet] for the app titled [title], shown only while Home is in [editMode]: when edit
 * mode ends, however it ends, the sheet goes with it and [onDismiss] forgets the item.
 */
@Composable
fun ItemEditSheetHost(
    editMode: Boolean,
    title: String?,
    targets: List<MoveTarget>,
    onMove: (appsIndex: Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(editMode) { if (!editMode) onDismiss() }
    if (editMode && title != null) ItemEditSheet(title, targets, onMove, onRemove, onDismiss)
}
