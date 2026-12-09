package com.mohabfawzy.agentdroid.home.importer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.importer.ImportChange
import com.mohabfawzy.agentdroid.home.importer.ImportPlan
import com.mohabfawzy.agentdroid.home.importer.ImportUiState
import com.mohabfawzy.agentdroid.home.importer.PickedImage
import com.mohabfawzy.agentdroid.home.importer.Place
import com.mohabfawzy.agentdroid.home.importer.Unmatched
import com.mohabfawzy.agentdroid.home.importer.UnmatchedReason
import com.mohabfawzy.agentdroid.home.importer.Unreadable

const val ImportNoKeyTag = "import_no_key"
const val ImportOpenSettingsTag = "import_open_settings"
const val ImportPickTag = "import_pick"
const val ImportConsentTag = "import_consent"
const val ImportSendTag = "import_send"
const val ImportCancelTag = "import_cancel"
const val ImportRemoveTagPrefix = "import_remove_"
const val ImportReportTag = "import_report"
const val ImportConfirmTag = "import_confirm"
const val ImportUndoTag = "import_undo"
const val ImportRetryTag = "import_retry"
const val ImportDoneTag = "import_done"
const val ImportCloseTag = "import_close"

class ImportCallbacks(
    val onPick: () -> Unit = {},
    val onRemove: (Int) -> Unit = {},
    val onSend: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenClaudeSettings: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/**
 * The whole import flow, one step at a time. Each step says plainly what has been sent and what has
 * changed; nothing here sends or writes anything itself, it only reports taps.
 */
@Composable
fun ImportScreen(state: ImportUiState, callbacks: ImportCallbacks, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTheme.colors.wallpaperBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                stringResource(R.string.import_title),
                style = GlassTheme.typography.pageTitle,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            GlassIconButton(
                GlassIcons.Close,
                stringResource(R.string.import_close),
                callbacks.onClose,
                modifier = Modifier.testTag(ImportCloseTag),
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state) {
                ImportUiState.Loading -> Unit
                ImportUiState.NeedsKey -> NeedsKey(callbacks)
                ImportUiState.Intro -> Intro(callbacks)
                is ImportUiState.Consent -> Consent(state.images, callbacks)
                ImportUiState.Reading -> Message(stringResource(R.string.import_reading))
                is ImportUiState.Report -> Report(state.plan, applied = false, callbacks = callbacks)
                is ImportUiState.Applied -> Report(state.plan, applied = true, callbacks = callbacks)
                ImportUiState.Undone -> Undone(callbacks)
                is ImportUiState.Failed -> Failed(state, callbacks)
                ImportUiState.Unreadable -> UnreadableReply(callbacks)
            }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    BasicText(text, style = GlassTheme.typography.body.copy(color = GlassTheme.colors.textPrimary), modifier = modifier)
}

@Composable
private fun Meta(text: String, modifier: Modifier = Modifier) {
    BasicText(text, style = GlassTheme.typography.meta, modifier = modifier)
}

@Composable
private fun NeedsKey(callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth().testTag(ImportNoKeyTag)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(stringResource(R.string.import_no_key), style = GlassTheme.typography.title)
            Meta(stringResource(R.string.import_no_key_why))
            GlassButton(
                stringResource(R.string.import_open_claude_settings),
                onClick = callbacks.onOpenClaudeSettings,
                modifier = Modifier.fillMaxWidth().testTag(ImportOpenSettingsTag),
            )
        }
    }
}

@Composable
private fun Intro(callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Message(stringResource(R.string.import_intro_steps))
            Meta(stringResource(R.string.import_intro_not_sent))
            GlassButton(
                stringResource(R.string.import_pick),
                onClick = callbacks.onPick,
                icon = GlassIcons.Image,
                modifier = Modifier.fillMaxWidth().testTag(ImportPickTag),
            )
        }
    }
}

/** The consent step: what will be sent, to whom, and the only button that sends it. */
@Composable
private fun Consent(images: List<PickedImage>, callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth().testTag(ImportConsentTag)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(
                stringResource(R.string.import_consent_title),
                style = GlassTheme.typography.title,
                modifier = Modifier.semantics { heading() },
            )
            Message(stringResource(R.string.import_consent_body))
            Meta(stringResource(R.string.import_consent_count, images.size))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                images.forEachIndexed { index, image ->
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(GlassTheme.colors.fieldFill),
                    ) {
                        image.thumbnail?.let {
                            Image(
                                it,
                                contentDescription = stringResource(R.string.import_consent_thumb, index + 1),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        GlassIconButton(
                            GlassIcons.Close,
                            stringResource(R.string.import_consent_remove, index + 1),
                            { callbacks.onRemove(image.id) },
                            modifier = Modifier.align(Alignment.TopEnd).testTag(ImportRemoveTagPrefix + image.id),
                        )
                    }
                }
            }
            Meta(stringResource(R.string.import_consent_not_yet))
            GlassButton(
                stringResource(R.string.import_send),
                onClick = callbacks.onSend,
                enabled = images.isNotEmpty(),
                icon = GlassIcons.Up,
                modifier = Modifier.fillMaxWidth().testTag(ImportSendTag),
            )
            GlassButton(
                stringResource(R.string.import_cancel),
                onClick = callbacks.onCancel,
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(ImportCancelTag),
            )
        }
    }
}

@Composable
private fun Failed(state: ImportUiState.Failed, callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Message(stringResource(state.messageRes, *state.args.toTypedArray()))
            Meta(stringResource(R.string.import_report_not_applied))
            if (state.opensClaudeSettings) {
                GlassButton(
                    stringResource(R.string.import_open_claude_settings),
                    onClick = callbacks.onOpenClaudeSettings,
                    modifier = Modifier.fillMaxWidth().testTag(ImportOpenSettingsTag),
                )
            }
            if (state.canRetry) {
                GlassButton(
                    stringResource(R.string.import_retry),
                    onClick = callbacks.onRetry,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth().testTag(ImportRetryTag),
                )
            }
            GlassButton(
                stringResource(R.string.import_back),
                onClick = callbacks.onCancel,
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(ImportCancelTag),
            )
        }
    }
}

@Composable
private fun UnreadableReply(callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Message(stringResource(R.string.import_unreadable))
            GlassButton(
                stringResource(R.string.import_retry),
                onClick = callbacks.onRetry,
                modifier = Modifier.fillMaxWidth().testTag(ImportRetryTag),
            )
            GlassButton(
                stringResource(R.string.import_back),
                onClick = callbacks.onCancel,
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(ImportCancelTag),
            )
        }
    }
}

@Composable
private fun Undone(callbacks: ImportCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Message(stringResource(R.string.import_report_undone))
            GlassButton(
                stringResource(R.string.import_done),
                onClick = callbacks.onClose,
                modifier = Modifier.fillMaxWidth().testTag(ImportDoneTag),
            )
        }
    }
}

/**
 * The report (spec 8.10): the method, what left the phone, then what was imported, matched, changed,
 * not read, not placed and not supported. Sections with nothing in them are left out, and nothing is
 * claimed that was not read. Until [applied], it says that nothing has changed.
 */
@Composable
private fun Report(plan: ImportPlan, applied: Boolean, callbacks: ImportCallbacks) {
    val report = plan.report
    GlassCard(Modifier.fillMaxWidth().testTag(ImportReportTag)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(
                stringResource(R.string.import_report_title),
                style = GlassTheme.typography.title,
                modifier = Modifier.semantics { heading() },
            )
            Message(stringResource(R.string.import_report_method, report.imageCount))
            Meta(stringResource(R.string.import_report_sent, report.imageCount))
            Message(
                stringResource(
                    when {
                        applied -> R.string.import_report_applied
                        plan.hasChanges -> R.string.import_report_not_applied
                        else -> R.string.import_report_nothing
                    },
                ),
            )
        }
    }

    if (plan.hasChanges) {
        Section(R.string.import_section_imported) {
            val imported = report.imported
            if (imported.pages > 0) Line(stringResource(R.string.import_imported_pages, imported.pages))
            Line(stringResource(R.string.import_imported_apps, imported.apps))
            Line(
                when {
                    !report.dockRead -> stringResource(R.string.import_imported_dock_unread)
                    imported.dockItems > 0 -> stringResource(R.string.import_imported_dock, imported.dockItems)
                    else -> stringResource(R.string.import_imported_dock_unmatched)
                },
            )
            if (imported.folders > 0) Line(stringResource(R.string.import_imported_folders, imported.folders))
        }
    }
    if (report.matched.isNotEmpty()) {
        Section(R.string.import_section_matched) {
            report.matched.forEach { m ->
                Line(
                    when {
                        m.approximate -> stringResource(R.string.import_matched_guess, m.read, m.appLabel)
                        m.read != m.appLabel -> stringResource(R.string.import_matched_named, m.read, m.appLabel)
                        else -> m.appLabel
                    },
                )
            }
        }
    }
    if (report.changes.isNotEmpty()) {
        Section(R.string.import_section_changed) { report.changes.forEach { Line(changeText(it)) } }
    }
    // The dock being unread is said once, under Imported.
    val unreadable = report.unreadable.filter { it != Unreadable.Dock }
    if (unreadable.isNotEmpty()) {
        Section(R.string.import_section_unreadable) { unreadable.forEach { Line(unreadableText(it)) } }
    }
    if (report.unmatched.isNotEmpty()) {
        Section(R.string.import_section_unmatched) { report.unmatched.forEach { Line(unmatchedText(it)) } }
    }
    Section(R.string.import_section_unsupported) {
        report.unsupported.forEach { u ->
            val name = u.label ?: "?"
            Line(
                if (u.page != null) stringResource(R.string.import_unsupported_shortcut, name, u.page)
                else stringResource(R.string.import_unsupported_shortcut_dock, name),
            )
        }
        Line(stringResource(R.string.import_unsupported_always))
    }

    when {
        applied -> GlassButton(
            stringResource(R.string.import_undo),
            onClick = callbacks.onUndo,
            style = GlassButtonStyle.Secondary,
            modifier = Modifier.fillMaxWidth().testTag(ImportUndoTag),
        )
        else -> {
            GlassButton(
                stringResource(R.string.import_confirm),
                onClick = callbacks.onConfirm,
                enabled = plan.hasChanges,
                modifier = Modifier.fillMaxWidth().testTag(ImportConfirmTag),
            )
            GlassButton(
                stringResource(R.string.import_cancel),
                onClick = callbacks.onCancel,
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(ImportCancelTag),
            )
        }
    }
}

@Composable
private fun Section(titleRes: Int, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                stringResource(titleRes),
                style = GlassTheme.typography.label,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun Line(text: String) {
    BasicText(text, style = GlassTheme.typography.body.copy(color = GlassTheme.colors.textPrimary))
}

@Composable
private fun changeText(change: ImportChange): String = when (change) {
    is ImportChange.Moved -> stringResource(
        R.string.import_change_moved,
        change.label, change.fromPage, change.fromRow + 1, change.fromCol + 1,
        change.toPage, change.toRow + 1, change.toCol + 1,
    )
    is ImportChange.PositionNotRead -> stringResource(R.string.import_change_position_not_read, change.label, change.page)
    is ImportChange.ExtraPage -> stringResource(R.string.import_change_extra_page, change.afterPage)
    is ImportChange.DockSize -> stringResource(R.string.import_change_dock_size, change.from, change.to)
    is ImportChange.WidgetNotAdded ->
        if (change.label != null) {
            stringResource(R.string.import_change_widget, change.label, change.spanX, change.spanY, change.page)
        } else {
            stringResource(R.string.import_change_widget_unnamed, change.spanX, change.spanY, change.page)
        }
    is ImportChange.KeptStacks -> stringResource(R.string.import_change_kept_stacks, change.count)
}

@Composable
private fun unreadableText(item: Unreadable): String = when (item) {
    is Unreadable.Icon ->
        if (item.row != null && item.col != null) {
            stringResource(R.string.import_unreadable_icon_at, item.page, item.row + 1, item.col + 1)
        } else {
            stringResource(R.string.import_unreadable_icon, item.page)
        }
    is Unreadable.DockIcon -> stringResource(R.string.import_unreadable_dock_icon, item.position)
    is Unreadable.Folder ->
        if (item.page != null) stringResource(R.string.import_unreadable_folder_page, item.name, item.page)
        else stringResource(R.string.import_unreadable_folder, item.name)
    is Unreadable.FolderNotOnAPage -> stringResource(R.string.import_unreadable_folder_orphan, item.name)
    Unreadable.Dock -> stringResource(R.string.import_imported_dock_unread)
}

@Composable
private fun unmatchedText(item: Unmatched): String {
    val what = when (item.reason) {
        UnmatchedReason.NotInstalled -> stringResource(R.string.import_unmatched_not_installed, item.label)
        UnmatchedReason.Ambiguous -> stringResource(R.string.import_unmatched_ambiguous, item.label)
        UnmatchedReason.NoRoom -> stringResource(R.string.import_unmatched_no_room, item.label)
    }
    return stringResource(R.string.import_unmatched_where, what, placeText(item.place))
}

@Composable
private fun placeText(place: Place): String = when {
    place.folder != null -> stringResource(R.string.import_place_folder, place.folder)
    place.dock -> stringResource(R.string.import_place_dock)
    place.page != null -> stringResource(R.string.import_place_page, place.page)
    else -> ""
}
