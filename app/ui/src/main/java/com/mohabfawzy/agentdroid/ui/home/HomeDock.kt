package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.mohabfawzy.agentdroid.glass.orb.DotOrb
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.orb.OrbSize
import com.mohabfawzy.agentdroid.glass.surface.IconTile
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.ui.DockBar
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.locals.LocalGridSettings
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tag of the dock container (labelled "Dock", with R6's custom actions). */
internal const val HomeDockTag = "home_dock"

private val MaxDockIcon = 56.dp
private val MaxOrb = 72.dp

/** What the dock can ask for: R6's four tap alternatives and the orb's tap and hold. */
@Immutable
class HomeDockActions(
    val onOpenDrawer: () -> Unit,
    val onNotifications: () -> Unit,
    val onLock: () -> Unit,
    val onEditHome: () -> Unit,
    val onOrbTap: () -> Unit,
    val onOrbHoldStart: () -> Unit,
    val onOrbHoldEnd: (cancelled: Boolean) -> Unit,
)

internal val NoDockActions = HomeDockActions({}, {}, {}, {}, {}, {}, {})

/**
 * The dock: [DockBar]'s Glass frame with the orb in its cell and [slot] in the
 * others. R6's custom accessibility actions (Apps and search, Notifications,
 * Lock screen, Edit home) sit on the orb, the node TalkBack focuses, so each
 * Home gesture has a TalkBack alternative; the container, labelled "Dock",
 * carries them too.
 *
 * [onPointerDownChange] reports a finger on the dock (watched in the Initial
 * pass, nothing consumed): Home then counts as scrolled to the bottom, so a
 * swipe up from the dock always opens the drawer.
 */
@Composable
internal fun HomeDock(
    cells: List<DockCell>,
    orbMode: OrbMode,
    orbDescription: String,
    needsYou: Boolean,
    breathKey: Int,
    actions: HomeDockActions,
    modifier: Modifier = Modifier,
    onPointerDownChange: (Boolean) -> Unit = {},
    slot: @Composable (position: Int) -> Unit,
) {
    val dockLabel = stringResource(HomeR.string.home_dock)
    val drawer = stringResource(HomeR.string.home_open_drawer)
    val notifications = stringResource(HomeR.string.home_action_notifications)
    val lock = stringResource(HomeR.string.home_action_lock)
    val edit = stringResource(HomeR.string.home_action_edit)
    val current by rememberUpdatedState(actions)
    val customActions = remember(drawer, notifications, lock, edit) {
        listOf(
            CustomAccessibilityAction(drawer) { current.onOpenDrawer(); true },
            CustomAccessibilityAction(notifications) { current.onNotifications(); true },
            CustomAccessibilityAction(lock) { current.onLock(); true },
            CustomAccessibilityAction(edit) { current.onEditHome(); true },
        )
    }
    val pointerDown by rememberUpdatedState(onPointerDownChange)

    DockBar(
        cells = cells,
        slot = slot,
        orb = {
            DockOrb(
                mode = orbMode,
                description = orbDescription,
                needsYou = needsYou,
                breathKey = breathKey,
                actions = actions,
                customActions = customActions,
            )
        },
        modifier = modifier
            .testTag(HomeDockTag)
            .semantics {
                contentDescription = dockLabel
                this.customActions = customActions
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pointerDown(true)
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pointerDown(false)
                    }
                }
            },
    )
}

/**
 * The orb in its dock cell: one Button for TalkBack (tap, and long press for
 * hold), the dot pattern as big as the cell allows, up to 72dp.
 */
@Composable
private fun DockOrb(
    mode: OrbMode,
    description: String,
    needsYou: Boolean,
    breathKey: Int,
    actions: HomeDockActions,
    customActions: List<CustomAccessibilityAction>,
) {
    val current by rememberUpdatedState(actions)
    BoxWithConstraints(
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.customActions = customActions
                onClick { current.onOrbTap(); true }
                onLongClick {
                    current.onOrbHoldStart()
                    current.onOrbHoldEnd(false)
                    true
                }
            }
            .pointerInput(Unit) {
                var holding = false
                detectTapGestures(
                    onTap = { current.onOrbTap() },
                    onLongPress = {
                        holding = true
                        current.onOrbHoldStart()
                    },
                    onPress = {
                        val released = tryAwaitRelease()
                        if (holding) {
                            holding = false
                            current.onOrbHoldEnd(!released)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val diameter = min(MaxOrb, maxWidth - 8.dp).coerceAtLeast(40.dp)
        DotOrb(
            contentDescription = description,
            size = OrbSize.Dock,
            diameter = diameter,
            mode = mode,
            needsYou = needsYou,
            breathKey = breathKey,
        )
    }
}

/**
 * One dock slot: the app's icon (no label, F20), a folder tile, or, when the
 * slot is empty, an outlined 48dp tile that opens the Replace sheet in edit
 * mode (Task 6). Icons are min(56dp, cell - 8dp).
 */
@Composable
internal fun DockSlot(
    item: ResolvedItem<Application>?,
    editMode: Boolean,
    onChooseEmpty: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val icon = min(MaxDockIcon, maxWidth - 8.dp).coerceAtLeast(40.dp)
        when (item) {
            is ResolvedItem.App -> AppIcon(item.app, icon)
            is ResolvedItem.Folder -> FolderTile(item, icon)
            is ResolvedItem.Stack, null -> EmptySlot(editMode, onChooseEmpty)
        }
    }
}

@Composable
private fun AppIcon(app: Application, size: Dp) {
    val grid = LocalGridSettings.current
    CompositionLocalProvider(
        LocalGridSettings provides grid.copy(iconSize = size.value.toInt(), showLabels = false),
    ) {
        GridItem(item = app, showLabels = false)
    }
}

/** Temporary folder tile; Task 4's FolderIcon replaces it. */
@Composable
private fun FolderTile(folder: ResolvedItem.Folder<Application>, size: Dp) {
    val description = pluralStringResource(
        HomeR.plurals.home_folder_a11y, folder.apps.size, folder.folder.label, folder.apps.size,
    )
    IconTile(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        size = size,
    ) {
        Text(
            text = folder.folder.label,
            modifier = Modifier.padding(horizontal = 4.dp),
            style = GlassTheme.typography.meta.copy(fontSize = 14.sp),
            color = GlassTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptySlot(editMode: Boolean, onChooseEmpty: () -> Unit) {
    val label = stringResource(HomeR.string.home_replace_title_empty)
    val shape = GlassTheme.shapes.icon
    IconTile(
        modifier = Modifier
            .border(BorderStroke(1.dp, GlassTheme.colors.outlineStrong), shape)
            .then(if (editMode) Modifier.clickable(onClickLabel = label, onClick = onChooseEmpty) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = label },
        size = 48.dp,
        shape = shape,
    ) {}
}
