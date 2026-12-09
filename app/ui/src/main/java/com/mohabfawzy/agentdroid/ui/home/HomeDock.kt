package com.mohabfawzy.agentdroid.ui.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.orb.DotOrb
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.orb.OrbSize
import com.mohabfawzy.agentdroid.glass.surface.IconTile
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell
import com.mohabfawzy.agentdroid.home.layout.DragSource
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.ui.DockBar
import com.mohabfawzy.agentdroid.home.ui.OrbBreakout
import com.mohabfawzy.agentdroid.home.ui.FolderIcon
import com.mohabfawzy.agentdroid.ui.home.edit.LocalHomeDrag
import com.mohabfawzy.agentdroid.ui.home.edit.rememberDragHandle
import com.mohabfawzy.agentdroid.ui.home.edit.rememberDropTarget
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.locals.LocalGridSettings
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tag of the dock container (labelled "Dock", with R6's custom actions). */
internal const val HomeDockTag = "home_dock"

private val MaxDockIcon = 56.dp

/**
 * The orb breaks out of the dock: in portrait up to 96dp with a third above the glass; in
 * landscape, where the dock stays compact, up to 64dp and at most 12dp above it.
 */
internal val PortraitOrbBreakout = OrbBreakout(maxDiameter = 96.dp, maxRise = 32.dp)
internal val LandscapeOrbBreakout = OrbBreakout(maxDiameter = 64.dp, maxRise = 12.dp)

private val BadgeColor = Color(0xFFFF3B30)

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
    /** The finger during a hold, in root coordinates (first where it landed). */
    val onOrbHoldMove: (Offset) -> Unit = {},
)

internal val NoDockActions = HomeDockActions({}, {}, {}, {}, {}, {}, {})

/**
 * The dock: [DockBar]'s Glass frame with the orb in its cell and [slot] in the
 * others. R6's custom accessibility actions (Apps and search, Notifications,
 * Lock screen, Edit home) sit on the orb, the node TalkBack focuses, so each
 * Home gesture has a TalkBack alternative; the container, labelled "Dock",
 * carries them too.
 *
 * In [editMode] the orb stays where it is and is not tapped for its job: a tap says it is
 * locked ("The orb stays in the middle"), a hold does nothing, and a small lock marks it.
 * Slots are the caller's ([slot]), which opens the Replace sheet on a tap.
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
    editMode: Boolean = false,
    waitingCount: Int = 0,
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

    // Landscape: a cell is a fifth of the screen wide, and an icon with no label is square
    // (GridItem's aspectRatio), so the dock would grow to a third of the screen. Cap each cell
    // at the icon and its padding; portrait keeps the full cell.
    val compact = isLandscape()

    // On the glass bar and on the orb, not on the whole dock: the transparent strip beside the
    // raised orb must let a swipe through to the pager.
    val pointerTracker = remember {
        Modifier.pointerInput(Unit) {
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
        }
    }

    DockBar(
        cells = cells,
        slot = { position -> CompactCell(compact) { slot(position) } },
        orb = {
            DockOrb(
                mode = orbMode,
                description = orbDescription,
                needsYou = needsYou,
                waitingCount = waitingCount,
                breathKey = breathKey,
                actions = actions,
                customActions = customActions,
                editMode = editMode,
                modifier = pointerTracker,
            )
        },
        modifier = modifier
            .testTag(HomeDockTag)
            .semantics {
                contentDescription = dockLabel
                this.customActions = customActions
            },
        breakout = if (compact) LandscapeOrbBreakout else PortraitOrbBreakout,
        barModifier = pointerTracker,
    )
}

/** [content] as is, or in landscape ([compact]) at most [DockCompactCell] wide, which caps its height too. */
@Composable
private fun CompactCell(compact: Boolean, content: @Composable () -> Unit) {
    if (compact) {
        Box(Modifier.widthIn(max = DockCompactCell), contentAlignment = Alignment.Center) { content() }
    } else {
        content()
    }
}

/**
 * The orb in its dock cell, which [DockBar] sizes to the orb (up to 96dp in portrait, 64dp in
 * landscape) and raises above the glass: one Button for TalkBack (tap, and long press for
 * hold), the whole raised disc taking touches. With a `LocalHomeDrag` it is
 * the Orb drop target, where a dragged item only snaps back (R31: it is not replaceable).
 */
@Composable
private fun DockOrb(
    mode: OrbMode,
    description: String,
    needsYou: Boolean,
    breathKey: Int,
    actions: HomeDockActions,
    customActions: List<CustomAccessibilityAction>,
    editMode: Boolean,
    modifier: Modifier = Modifier,
    waitingCount: Int = 0,
) {
    val current by rememberUpdatedState(actions)
    val editing by rememberUpdatedState(editMode)
    val context = LocalContext.current
    val locked = stringResource(HomeR.string.home_orb_locked)
    val lockedNow by rememberUpdatedState(locked)
    fun showLocked() {
        Toast.makeText(context, lockedNow, Toast.LENGTH_SHORT).show()
    }
    val drag = LocalHomeDrag.current
    // Whether the controller was told a hold started: in edit mode a hold does nothing.
    val holding = remember { object { var value = false } }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (drag != null) Modifier.onPlaced { drag.orb = it } else Modifier)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.customActions = customActions
                if (editMode) stateDescription = locked
                onClick {
                    if (editing) showLocked() else current.onOrbTap()
                    true
                }
                onLongClick {
                    if (!editing) {
                        current.onOrbHoldStart()
                        current.onOrbHoldEnd(false)
                    }
                    true
                }
            }
            .orbGestures(
                onTap = { if (editing) showLocked() else current.onOrbTap() },
                onHoldStart = {
                    if (!editing) {
                        holding.value = true
                        current.onOrbHoldStart()
                    }
                },
                onHoldEnd = { cancelled ->
                    if (holding.value) {
                        holding.value = false
                        current.onOrbHoldEnd(cancelled)
                    }
                },
                onHoldMove = { position -> if (holding.value) current.onOrbHoldMove(position) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = min(maxWidth, maxHeight)
        DotOrb(
            contentDescription = description,
            size = OrbSize.Breakout,
            diameter = diameter,
            mode = mode,
            needsYou = needsYou,
            breathKey = breathKey,
        )
        if (waitingCount > 0 && !editMode) {
            // Decorative: the count is not read out; the orb's own description is.
            NeedsYouBadge(waitingCount, Modifier.align(Alignment.TopEnd))
        }
        if (editMode) {
            // Decorative: the state is in the orb's description and the tap's toast.
            Image(
                painter = painterResource(GlassIcons.Lock),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                colorFilter = ColorFilter.tint(GlassTheme.colors.textSecondary),
            )
        }
    }
}

/** How many things need you, small at the orb's top right: white on the one red, "9+" past nine. */
@Composable
private fun NeedsYouBadge(count: Int, modifier: Modifier = Modifier) {
    BasicText(
        text = if (count > 9) "9+" else count.toString(),
        style = GlassTheme.typography.meta.copy(
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
        ),
        modifier = modifier
            .clearAndSetSemantics { }
            .background(BadgeColor, CircleShape)
            .widthIn(min = 18.dp)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/**
 * One dock slot: the app's icon (no label, F20), a folder tile, or, when the
 * slot is empty, an outlined 48dp tile that opens the Replace sheet in edit
 * mode (and has no tap action outside it). Icons are min(56dp, cell - 8dp).
 *
 * With [onEditTap] set, a tap on any slot in [editMode] (app, folder or empty) calls it and
 * launches nothing, like the grid's [EditTapGuard]; the Replace sheet is the way to change
 * a slot. Without it a folder still opens its sheet and an empty slot calls [onChooseEmpty].
 *
 * With its [position] and a `LocalHomeDrag`, the slot is a drop target, and in edit mode (when
 * guarded) its app or folder is a drag source (Task 7).
 */
@Composable
internal fun DockSlot(
    item: ResolvedItem<Application>?,
    editMode: Boolean,
    onChooseEmpty: () -> Unit,
    modifier: Modifier = Modifier,
    folderPreview: @Composable (Application) -> Unit = { FolderPreviewIcon(it) },
    onEditTap: (() -> Unit)? = null,
    position: Int? = null,
) {
    val drag = LocalHomeDrag.current?.takeIf { position != null }
    val dropTarget = if (drag != null && position != null) rememberDropTarget(drag.dockSlots, position) else Modifier
    BoxWithConstraints(modifier.then(dropTarget), contentAlignment = Alignment.Center) {
        val icon = min(MaxDockIcon, maxWidth - 8.dp).coerceAtLeast(40.dp)
        val guarded = editMode && onEditTap != null
        val tap = onEditTap ?: {}
        val handle = if (guarded && drag != null && position != null && (item is ResolvedItem.App || item is ResolvedItem.Folder)) {
            rememberDragHandle(drag, DragSource.Dock(position), origin = null)
        } else {
            null
        }
        when (item) {
            is ResolvedItem.App -> EditTapGuard(guarded, item.app.labelOverride ?: item.app.label, tap, handle) {
                AppIcon(item.app, icon)
            }
            is ResolvedItem.Folder -> EditTapGuard(guarded, item.folder.label, tap, handle) {
                FolderDockIcon(item, icon, editMode && !guarded, folderPreview)
            }
            is ResolvedItem.Stack, null -> EmptySlot(editMode, onEditTap ?: onChooseEmpty)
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

/** A folder in the dock: [FolderIcon] without a label (F20), opening the folder's sheet on a tap. */
@Composable
private fun FolderDockIcon(
    folder: ResolvedItem.Folder<Application>,
    size: Dp,
    editMode: Boolean,
    preview: @Composable (Application) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val previews = remember(folder, preview) {
        folder.apps.take(4).map<Application, @Composable () -> Unit> { app -> { preview(app) } }
    }
    FolderIcon(
        label = folder.folder.label,
        appCount = folder.apps.size,
        previews = previews,
        onClick = { open = true },
        size = size,
        showLabel = false,
    )
    if (open) HomeFolderSheet(folder = folder, editMode = editMode, onDismiss = { open = false })
}

/**
 * An empty dock slot. In edit mode it reads "Choose for this slot" and a tap opens the
 * Replace sheet. Outside edit mode it does nothing on a tap, so it claims no action: it
 * reads "Empty dock slot" (gate M6). Edit mode, entered by long-press or the menus, is how
 * it is filled.
 */
@Composable
private fun EmptySlot(editMode: Boolean, onChooseEmpty: () -> Unit) {
    val label = stringResource(if (editMode) HomeR.string.home_replace_title_empty else HomeR.string.home_dock_empty_slot)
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
