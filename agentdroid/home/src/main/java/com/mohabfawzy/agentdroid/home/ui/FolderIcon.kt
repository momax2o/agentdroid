package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.surface.IconTile
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R

/** Icons in the folder's mini grid. */
private const val PreviewCount = 4

/**
 * A folder on the grid or in the dock: an [IconTile] of [size] holding a 2x2 mini
 * grid of the first four [previews] (each fills its slot), and, with [showLabel],
 * the [label] below on one line.
 *
 * TalkBack reads "Folder Work, 3 apps" whatever the label's visible width, so the
 * label may ellipsize. The whole icon is the tap target, at least 48x48dp.
 */
@Composable
fun FolderIcon(
    label: String,
    appCount: Int,
    previews: List<@Composable () -> Unit>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    showLabel: Boolean = true,
) {
    val description = pluralStringResource(R.plurals.home_folder_a11y, appCount, label, appCount)
    Column(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(if (showLabel) Modifier.padding(4.dp) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconTile(size = size) { MiniGrid(previews, size) }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = label,
                style = GlassTheme.typography.meta.copy(
                    color = GlassTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniGrid(previews: List<@Composable () -> Unit>, tile: Dp) {
    val gap = 2.dp
    val inset = tile / 10
    val slot = (tile - inset * 2 - gap) / 2
    Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
        previews.take(PreviewCount).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { preview ->
                    Box(Modifier.size(slot), contentAlignment = Alignment.Center) { preview() }
                }
            }
        }
    }
}
