package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** Test tag of the rename field (edit mode only). */
const val FolderRenameTag = "folder_rename"

private const val Columns = 4

/**
 * A folder's contents as a Glass bottom sheet in its own window: the [label]
 * (a [GlassTextField] in [editMode]) above a 4-column grid of [items].
 *
 * A rename is committed on the keyboard's Done and when the sheet closes; a blank
 * or unchanged name is never committed. The sheet scrolls when the items need
 * more than its maximum height (also at 2x font scale).
 *
 * [footer], when given, sits under the items outside the scroll, 16dp clear of them: edit
 * mode's Move and Remove (R32).
 */
@Composable
fun FolderSheet(
    label: String,
    editMode: Boolean,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
    items: List<@Composable () -> Unit>,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var draft by remember(label) { mutableStateOf(label) }
    val rename by rememberUpdatedState(onRename)
    val dismissed by rememberUpdatedState(onDismiss)
    fun commit() {
        val name = draft.trim()
        if (editMode && name.isNotEmpty() && name != label) rename(name)
    }
    val close = { commit(); dismissed() }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // The scrim is a sibling, not the sheet's parent, so it has no semantics
            // of its own and never merges the sheet's nodes (the handle is the Close button).
            val closeNow by rememberUpdatedState(close)
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { closeNow() } })
            GlassSheet(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    // A tap on the sheet itself must not reach the scrim behind it.
                    .pointerInput(Unit) { detectTapGestures { } },
                onDismissRequest = close,
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    if (editMode) {
                        GlassTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = stringResource(com.mohabfawzy.agentdroid.home.R.string.home_folder_name),
                            modifier = Modifier.fillMaxWidth().testTag(FolderRenameTag),
                            imeAction = ImeAction.Done,
                            onImeAction = { commit() },
                        )
                    } else {
                        BasicText(
                            text = label,
                            style = GlassTheme.typography.title,
                            modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    val rows = remember(items) { items.chunked(Columns) }
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        rows.forEach { row ->
                            Row(Modifier.fillMaxWidth()) {
                                repeat(Columns) { column ->
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        row.getOrNull(column)?.invoke()
                                    }
                                }
                            }
                        }
                    }
                    if (footer != null) {
                        Spacer(Modifier.height(16.dp))
                        footer()
                    }
                }
            }
        }
    }
}
