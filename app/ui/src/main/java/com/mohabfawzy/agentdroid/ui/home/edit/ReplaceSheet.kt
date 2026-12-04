package com.mohabfawzy.agentdroid.ui.home.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tags of the Replace sheet. */
const val ReplaceSearchTag = "replace_search"
const val ReplaceFolderTag = "replace_folder"
const val ReplaceLeaveEmptyTag = "replace_leave_empty"
const val ReplaceCandidateTagPrefix = "replace_app_"

/** An app the Replace sheet offers: its key (`app://pkg:class`) and its label. */
data class ReplaceCandidate(val key: String, val label: String)

/**
 * The Replace sheet for one dock slot (R31, after glass-customize.html): what the slot holds
 * now ([currentLabel], null when empty), a search over every app, the four apps opened most,
 * "A folder", and "Leave this slot empty" as the last thing on the sheet.
 *
 * [slot] is the 0-based dock position and [slots] how many the dock has (one more than its
 * size while the orb is off: its middle place is a slot then). [icon] draws the icon of the
 * app with the given key.
 */
@Composable
fun ReplaceSheet(
    slot: Int,
    slots: Int,
    currentLabel: String?,
    apps: List<ReplaceCandidate>,
    mostUsed: List<ReplaceCandidate>,
    onPick: (key: String) -> Unit,
    onFolder: () -> Unit,
    onLeaveEmpty: () -> Unit,
    onDismiss: () -> Unit,
    icon: @Composable (key: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    EditSheetWindow(onDismiss) {
        ReplaceSheetContent(
            slot = slot,
            slots = slots,
            currentLabel = currentLabel,
            query = query,
            onQueryChange = { query = it },
            apps = apps,
            mostUsed = mostUsed,
            onPick = onPick,
            onFolder = onFolder,
            onLeaveEmpty = onLeaveEmpty,
            icon = icon,
        )
    }
}

@Composable
internal fun ReplaceSheetContent(
    slot: Int,
    slots: Int,
    currentLabel: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    apps: List<ReplaceCandidate>,
    mostUsed: List<ReplaceCandidate>,
    onPick: (key: String) -> Unit,
    onFolder: () -> Unit,
    onLeaveEmpty: () -> Unit,
    icon: @Composable (key: String) -> Unit,
) {
    val searching = query.isNotBlank()
    val results = remember(apps, query) {
        if (query.isBlank()) emptyList() else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        SheetTitle(
            if (currentLabel != null) stringResource(HomeR.string.home_replace_title, currentLabel)
            else stringResource(HomeR.string.home_replace_title_empty),
        )
        BasicText(
            text = stringResource(HomeR.string.home_replace_subtitle, slot + 1, slots),
            style = GlassTheme.typography.meta,
            modifier = Modifier.padding(top = 2.dp),
        )
        GlassTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(HomeR.string.home_replace_search),
            leadingIcon = GlassIcons.Search,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().testTag(ReplaceSearchTag),
        )
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false).padding(top = 8.dp),
        ) {
            if (searching) {
                if (results.isEmpty()) {
                    item {
                        BasicText(
                            text = stringResource(HomeR.string.home_replace_no_results),
                            style = GlassTheme.typography.body.copy(color = GlassTheme.colors.textSecondary),
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(results, key = { it.key }) { candidate ->
                    CandidateRow(candidate, onPick, icon)
                }
            } else {
                if (mostUsed.isNotEmpty()) {
                    item {
                        SectionLabel(stringResource(HomeR.string.home_replace_most))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            mostUsed.take(4).forEach { candidate ->
                                MostUsedCell(candidate, onPick, icon, Modifier.weight(1f))
                            }
                            // Keep the cells the width of a quarter when fewer than four.
                            repeat((4 - mostUsed.size).coerceAtLeast(0)) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
                item {
                    SectionLabel(stringResource(HomeR.string.home_replace_or))
                    GlassButton(
                        text = stringResource(HomeR.string.home_replace_folder),
                        onClick = onFolder,
                        style = GlassButtonStyle.Secondary,
                        icon = GlassIcons.Folder,
                        modifier = Modifier.fillMaxWidth().testTag(ReplaceFolderTag),
                    )
                }
            }
        }
        if (currentLabel != null) {
            // R31: the one destructive action, last, with 16dp clear of everything above it.
            GlassButton(
                text = stringResource(HomeR.string.home_replace_leave_empty),
                onClick = onLeaveEmpty,
                style = GlassButtonStyle.Danger,
                modifier = Modifier
                    .padding(top = ActionGap, bottom = 16.dp)
                    .fillMaxWidth()
                    .testTag(ReplaceLeaveEmptyTag),
            )
        } else {
            Box(Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        style = GlassTheme.typography.meta,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
    )
}

@Composable
private fun CandidateRow(
    candidate: ReplaceCandidate,
    onPick: (String) -> Unit,
    icon: @Composable (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button) { onPick(candidate.key) }
            .testTag(ReplaceCandidateTagPrefix + candidate.key),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon(candidate.key) }
        BasicText(text = candidate.label, style = GlassTheme.typography.body, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MostUsedCell(
    candidate: ReplaceCandidate,
    onPick: (String) -> Unit,
    icon: @Composable (String) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 72.dp)
            .clickable(role = Role.Button) { onPick(candidate.key) }
            .padding(vertical = 4.dp)
            .testTag(ReplaceCandidateTagPrefix + candidate.key),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon(candidate.key) }
        BasicText(
            text = candidate.label,
            style = GlassTheme.typography.meta.copy(
                color = GlassTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
