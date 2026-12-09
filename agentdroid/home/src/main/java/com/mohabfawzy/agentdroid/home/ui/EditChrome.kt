package com.mohabfawzy.agentdroid.home.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.glass.theme.wallpaperMeta
import com.mohabfawzy.agentdroid.home.R

/** Test tag of the top bar (the title row, or the remove zone while dragging). */
const val EditTopBarTag = "edit_top_bar"

/** Test tag of the Done pill. */
const val EditDoneTag = "edit_done"

/** Test tag of the remove zone. */
const val RemoveZoneTag = "edit_remove_zone"

/** Test tag of the bottom bar; its items are `edit_bottom_bar_item_0` to `_3`. */
const val EditBottomBarTag = "edit_bottom_bar"
const val EditBottomBarItemTag = "edit_bottom_bar_item"

/** The bar is at least this tall, in both states, so the pager below it never jumps. */
private val TopBarHeight = 64.dp

/**
 * The top of edit mode: "EDITING HOME" and the Done pill (white, black text, the
 * mockup's `.done`). While an item is being dragged ([removeZoneActive]) it turns
 * into the full-width [RemoveZone]. Done sits at the top, as in the mockup (F25);
 * Back leaves edit mode too.
 */
@Composable
fun EditTopBar(onDone: () -> Unit, removeZoneActive: Boolean, modifier: Modifier = Modifier) {
    val title = stringResource(R.string.home_edit_title)
    val locale = LocalConfiguration.current.locales[0]
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TopBarHeight)
            .testTag(EditTopBarTag),
        contentAlignment = Alignment.Center,
    ) {
        if (removeZoneActive) {
            RemoveZone(Modifier.fillMaxWidth())
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = remember(title, locale) { title.uppercase(locale) },
                    style = GlassTheme.typography.label,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 12.dp)
                        .semantics { heading() },
                )
                GlassButton(
                    text = stringResource(R.string.home_edit_done),
                    onClick = onDone,
                    modifier = Modifier.testTag(EditDoneTag),
                )
            }
        }
    }
}

/**
 * What the top bar becomes while an item is dragged: a full-width zone in the one
 * red (it is a remove zone, so it may be red) with black text and a minus, so the
 * state is not carried by colour alone. Dropping on it removes the item, with Undo.
 */
@Composable
fun RemoveZone(modifier: Modifier = Modifier) {
    val colors = GlassTheme.colors
    val label = stringResource(R.string.home_edit_remove_zone)
    Row(
        modifier = modifier
            .testTag(RemoveZoneTag)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .background(colors.needsYou)
            .heightIn(min = TopBarHeight)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(GlassIcons.Minus),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(colors.onNeedsYou),
        )
        BasicText(
            text = label,
            style = GlassTheme.typography.button.copy(color = colors.onNeedsYou),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * The mockup's `.edbar`: Wallpaper, Widgets, Pages and Settings in one glass card.
 * Each item is a 48dp target at least, with 8dp between neighbours. At large text
 * the items wrap onto a second row rather than cutting a label.
 *
 * The four lambdas are the seams the sheets plug into.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditBottomBar(
    onWallpaper: () -> Unit,
    onWidgets: () -> Unit,
    onPages: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(EditBottomBarTag),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditBarItem(0, GlassIcons.Image, R.string.home_edit_wallpaper, onWallpaper)
            EditBarItem(1, GlassIcons.Grid, R.string.home_edit_widgets, onWidgets)
            EditBarItem(2, GlassIcons.Folder, R.string.home_edit_pages, onPages)
            EditBarItem(3, GlassIcons.Gear, R.string.home_edit_settings, onSettings)
        }
    }
}

@Composable
private fun EditBarItem(
    index: Int,
    @DrawableRes icon: Int,
    label: Int,
    onClick: () -> Unit,
) {
    val colors = GlassTheme.colors
    val text = stringResource(label)
    Column(
        modifier = Modifier
            .testTag("${EditBottomBarItemTag}_$index")
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(colors.textPrimary),
        )
        BasicText(
            text = text,
            style = GlassTheme.typography.wallpaperMeta,
        )
    }
}
