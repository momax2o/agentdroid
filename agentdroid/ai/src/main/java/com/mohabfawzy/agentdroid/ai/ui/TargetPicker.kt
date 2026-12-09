package com.mohabfawzy.agentdroid.ai.ui

import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.data.AskTarget
import com.mohabfawzy.agentdroid.glass.orb.DotOrb
import com.mohabfawzy.agentdroid.glass.orb.OrbSize
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** The name of [this] as the owner knows it: "Agentdroid", "Claude", "ChatGPT", "MausBot". */
val AskTarget.labelRes: Int
    @StringRes get() = when (this) {
        AskTarget.Agentdroid -> R.string.ai_target_agentdroid
        AskTarget.ClaudeApp -> R.string.ai_target_claude
        AskTarget.ChatGpt -> R.string.ai_target_chatgpt
        AskTarget.MausBot -> R.string.ai_target_mausbot
    }

/** Who the search "Ask" row names: Agentdroid's own chat is still Claude. */
val AskTarget.askNameRes: Int
    @StringRes get() = if (this == AskTarget.Agentdroid) R.string.ai_target_claude else labelRes

/** One chip of the pick row. [isDefault] is the one a release anywhere else sends to. */
data class PickerChip(val target: AskTarget, val isDefault: Boolean)

/**
 * The row of apps shown while the orb is held. [highlighted] is the index of the chip under the finger,
 * or of the default when the finger is not on a chip. [anchor] is where the finger landed (root coordinates);
 * the row sits above it. Null puts the row at a fixed height above the bottom.
 */
data class TargetPicker(val chips: List<PickerChip>, val highlighted: Int, val anchor: Offset? = null)

fun targetChipTag(target: AskTarget) = "orb-target-${target.name}"

/** Reports each chip's bounds in root coordinates, so the gesture's finger position can be matched to a chip. */
@Composable
fun TargetChipRow(picker: TargetPicker, onBounds: (AskTarget, Rect) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picker.chips.forEachIndexed { index, chip ->
            TargetChipPill(chip, selected = index == picker.highlighted, onBounds = onBounds)
        }
    }
}

@Composable
private fun TargetChipPill(chip: PickerChip, selected: Boolean, onBounds: (AskTarget, Rect) -> Unit) {
    val colors = GlassTheme.colors
    val shape = GlassTheme.shapes.pill
    val label = stringResource(chip.target.labelRes)
    val description = if (chip.isDefault) stringResource(R.string.ai_picker_default_desc, label) else label
    val content = if (selected) colors.onActionFill else colors.textPrimary
    Column(
        modifier = Modifier
            .testTag(targetChipTag(chip.target))
            .onGloballyPositioned { onBounds(chip.target, it.boundsInRoot()) }
            .defaultMinSize(minWidth = 72.dp, minHeight = 56.dp)
            .clip(shape)
            .background(if (selected) colors.actionFill else colors.fieldFill)
            .border(if (chip.isDefault) 2.dp else 1.dp, if (chip.isDefault) colors.outlineStrong else colors.chipOutline, shape)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = description
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TargetIcon(chip.target)
        BasicText(
            label,
            style = GlassTheme.typography.meta.copy(color = content, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The app's launcher icon (24dp); the dot orb for Agentdroid, or for an app whose icon can't be read. */
@Composable
private fun TargetIcon(target: AskTarget) {
    val context = LocalContext.current
    val icon = remember(target) {
        target.packageName?.let { pkg ->
            try {
                context.packageManager.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(24.dp))
    } else {
        DotOrb(contentDescription = null, size = OrbSize.Dock, diameter = 24.dp)
    }
}

private const val ICON_PX = 96
