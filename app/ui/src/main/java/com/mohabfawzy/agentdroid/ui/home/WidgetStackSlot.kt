package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.moveToday
import com.mohabfawzy.agentdroid.home.ui.ConsumeHorizontalScroll
import com.mohabfawzy.agentdroid.home.ui.StackDots
import com.mohabfawzy.agentdroid.home.undo.undoRemovedLabel
import de.mm20.launcher2.ui.launcher.sheets.ConfigureWidgetSheet
import de.mm20.launcher2.ui.launcher.sheets.WidgetPickerSheet
import de.mm20.launcher2.ui.launcher.widgets.WidgetItem
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.Widget
import java.util.UUID
import kotlinx.coroutines.launch
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Where a widget stack sits: on Today (full width) or in a Your apps grid. */
enum class StackPlacement { Today, Grid }

/** The widget on show, always the fresh object from [visible] (an in-place update keeps the ID, not the object). */
internal fun currentWidgetOf(visible: List<Widget>, currentId: UUID?): Widget? =
    visible.firstOrNull { it.id == currentId } ?: visible.firstOrNull()

/** The (from, to) indexes into [all] for moving widget [id] by [delta] places among [visible], or null. */
internal fun moveIndexes(all: List<Widget>, visible: List<Widget>, id: UUID, delta: Int): Pair<Int, Int>? {
    val at = visible.indexOfFirst { it.id == id }
    val neighbour = visible.getOrNull(at + delta) ?: return null
    val from = all.indexOfFirst { it.id == id }
    val to = all.indexOfFirst { it.id == neighbour.id }
    return if (from < 0 || to < 0) null else from to to
}

/** Test tag of the stack's pager (or, for a stack of one, of its single widget). */
const val StackPagerTag = "stack_pager"

/** Test tag of the edit-mode "⋯" button. */
const val StackOptionsButtonTag = "stack_options"

/** Test tag of the edit-mode overlay over a stack's widgets. */
const val StackDragOverlayTag = "stack_drag_overlay"

/**
 * The drag gesture of the stack being composed, set by a Your apps grid in edit mode (Task 7).
 * With it, [WidgetStackContent] in edit mode covers its widgets with an overlay that wears it.
 */
internal val LocalStackDragGesture = staticCompositionLocalOf<Modifier?> { null }

/**
 * The widget stack [stackId] (R18): a Glass card holding one upstream widget at a
 * time, swiped sideways, with dots below. All the editing lives in the menu
 * ([StackMenu]); every removal is held by the undo queue and only committed
 * when its window ends (R20).
 */
@Composable
fun WidgetStackSlot(stackId: String, editMode: Boolean, placement: StackPlacement, modifier: Modifier) {
    // Scoped to the stack, not the activity: the VM is cleared once the stack leaves the layout.
    val stores: WidgetStackStores = viewModel()
    val owner = remember(stores, stackId) { stores.ownerFor(stackId) }
    val vm: WidgetStackVM = viewModel(
        viewModelStoreOwner = owner,
        key = "widget-stack-$stackId",
        factory = WidgetStackVM.Factory(stackId),
    )
    val widgets by vm.widgets.collectAsState()
    val hidden = LocalHiddenKeys.current
    val removal = LocalRemovalActions.current
    val homeVM = LocalHomeVM.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var currentId by remember { mutableStateOf<UUID?>(null) }

    val visible = remember(widgets, hidden) { widgets.filter { it.id.toString() !in hidden } }
    val currentWidget = currentWidgetOf(visible, currentId)
    val removedLabel = context.resources.undoRemovedLabel(currentWidget?.getLabel(context))
    val stackRemovedLabel = context.resources.undoRemovedLabel(
        if (visible.size == 1) currentWidget?.getLabel(context) else stringResource(HomeR.string.home_stack_name),
    )

    // Every removal is one held action in RemovalActions (R20): hidden now, deleted at commit.
    fun removeStack(label: String) {
        scope.launch { removal.removeStack(stackId, label) }
    }

    fun removeWidget(widget: Widget, label: String) {
        // The last widget of a stack takes the stack with it: an empty stack draws nothing.
        if (visible.size < 2) return removeStack(label)
        scope.launch { removal.removeWidget(stackId, widget, label) }
    }

    val minHeight = remember(widgets) {
        (widgets.maxOfOrNull { (it as? AppWidget)?.config?.height ?: 0 } ?: 0).dp
    }
    WidgetStackContent(
        widgets = widgets,
        editMode = editMode,
        modifier = modifier.fillMaxWidth(),
        onOpenMenu = { menuOpen = true },
        minHeight = minHeight,
        onCurrentChange = { currentId = it.id },
    ) { widget ->
        WidgetItem(
            widget = widget,
            editMode = false,
            onWidgetAdd = { added, _ -> vm.add(added) },
            onWidgetUpdate = vm::update,
            onWidgetRemove = { removeWidget(widget, context.resources.undoRemovedLabel(widget.getLabel(context))) },
        )
    }

    if (menuOpen && currentWidget != null) {
        val index = visible.indexOfFirst { it.id == currentWidget.id }
        // Left and right are on screen: the stack's first widget is on the right in RTL.
        val leftDelta = if (rtl) 1 else -1
        fun swapWith(delta: Int) {
            val (from, to) = moveIndexes(widgets, visible, currentWidget.id, delta) ?: return
            vm.move(from, to)
        }
        val today = placement == StackPlacement.Today
        StackMenu(
            options = StackMenuOptions(
                canMoveLeft = index + leftDelta in visible.indices,
                canMoveRight = index - leftDelta in visible.indices,
                showVertical = today,
                canMoveUp = true,
                canMoveDown = true,
            ),
            actions = StackMenuActions(
                onAdd = { pickerOpen = true },
                onMoveLeft = { swapWith(leftDelta) },
                onMoveRight = { swapWith(-leftDelta) },
                onMoveUp = { homeVM.updateLayout { it.moveToday(stackId, -1) } },
                onMoveDown = { homeVM.updateLayout { it.moveToday(stackId, 1) } },
                onSettings = { settingsOpen = true },
                onRemoveWidget = { removeWidget(currentWidget, removedLabel) },
                onRemoveStack = { removeStack(stackRemovedLabel) },
            ),
            onDismiss = { menuOpen = false },
        )
    }
    // The widget's own settings: height, colours, and (for a phone widget) its configure screen.
    if (currentWidget != null) {
        ConfigureWidgetSheet(
            expanded = settingsOpen,
            widget = currentWidget,
            onWidgetUpdated = vm::update,
            onDismiss = { settingsOpen = false },
        )
    }
    WidgetPickerSheet(
        expanded = pickerOpen,
        onWidgetSelected = { vm.add(it); pickerOpen = false },
        onDismiss = { pickerOpen = false },
    )
}

/**
 * The stack's look and gestures, free of Koin and AppWidgetHost: [widgets] minus
 * those in `LocalHiddenKeys`, one Glass card with a pager of [content], and dots.
 * Draws nothing when no widget is left.
 *
 * - **Swipes:** with two or more widgets the stack consumes horizontal scroll and
 *   fling within its bounds, so the Home pager never moves from inside it. A stack
 *   of one has no pager and consumes nothing (F21).
 * - **Height (F22):** the pager is as tall as the tallest member, so the layout
 *   does not jump between widgets. Every member is kept composed to measure it,
 *   and [minHeight] (the tallest AppWidget's configured height) is the start value.
 * - **Dots (F23):** a tap steps to the next widget (the last wraps to the first), a
 *   long-press opens the menu through [onOpenMenu].
 * - **TalkBack:** reads "Widget 2 of 3: Media", with Next widget, Previous widget
 *   and Stack options as custom actions.
 * - In edit mode a 48dp options button sits at the card's top end.
 * - **Dragging (Task 7):** in edit mode with a `LocalStackDragGesture`, an overlay covers the
 *   widgets and wears that gesture: a long press lifts the stack, and the widgets (and the
 *   stack's own pager) take no touches, so none of them can take the drag over. A tap on the
 *   overlay does nothing. The options button and the dots stay outside it.
 *
 * [onCurrentChange] reports the widget on show (null never; the stack is gone then).
 */
@Composable
fun WidgetStackContent(
    widgets: List<Widget>,
    editMode: Boolean,
    modifier: Modifier = Modifier,
    onOpenMenu: () -> Unit = {},
    minHeight: Dp = 0.dp,
    onCurrentChange: (Widget) -> Unit = {},
    content: @Composable (Widget) -> Unit,
) {
    val hidden = LocalHiddenKeys.current
    val visible = remember(widgets, hidden) { widgets.filter { it.id.toString() !in hidden } }
    if (visible.isEmpty()) return

    val visibleNow by rememberUpdatedState(visible)
    val pager = rememberPagerState { visibleNow.size }
    val count = visible.size
    val stacked = count >= 2
    val at = pager.currentPage.coerceIn(0, count - 1)
    val currentWidget = visible[at]
    val onCurrent by rememberUpdatedState(onCurrentChange)
    LaunchedEffect(currentWidget.id) { onCurrent(currentWidget) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduceMotion = GlassTheme.reduceMotion
    val openMenu by rememberUpdatedState(onOpenMenu)
    fun goTo(page: Int) {
        scope.launch {
            if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page)
        }
    }

    val label = remember(currentWidget.id) { currentWidget.getLabel(context) }
    val position = stringResource(HomeR.string.home_stack_position, at + 1, count, label)
    val nextLabel = stringResource(HomeR.string.home_stack_next)
    val previousLabel = stringResource(HomeR.string.home_stack_previous)
    val optionsLabel = stringResource(HomeR.string.home_stack_options)
    val actions = remember(at, count, nextLabel, previousLabel, optionsLabel) {
        buildList {
            if (at < count - 1) add(CustomAccessibilityAction(nextLabel) { goTo(at + 1); true })
            if (at > 0) add(CustomAccessibilityAction(previousLabel) { goTo(at - 1); true })
            add(CustomAccessibilityAction(optionsLabel) { openMenu(); true })
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val cardPadding = GlassTheme.spacing.cardPadding
    val tallest = remember(visible) { mutableIntStateOf(if (minHeight > 0.dp) with(density) { (minHeight + cardPadding * 2).roundToPx() } else 0) }

    Column(
        modifier = modifier
            .then(if (stacked) Modifier.nestedScroll(ConsumeHorizontalScroll) else Modifier)
            .semantics {
                if (stacked) contentDescription = position
                customActions = actions
            },
    ) {
        // No card padding: the pager spans the whole card, so a swipe that starts
        // near the edge is still inside the stack. Each page pads itself.
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            if (editMode) {
                Row(Modifier.fillMaxWidth().padding(horizontal = cardPadding), horizontalArrangement = Arrangement.End) {
                    GlassIconButton(
                        icon = GlassIcons.More,
                        contentDescription = optionsLabel,
                        onClick = onOpenMenu,
                        modifier = Modifier.testTag(StackOptionsButtonTag),
                    )
                }
            }
            val dragGesture = LocalStackDragGesture.current?.takeIf { editMode }
            // The widgets, and in edit mode while dragging is on, the overlay over them.
            Box {
                if (stacked) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier
                            .testTag(StackPagerTag)
                            .fillMaxWidth()
                            .layout { measurable, constraints ->
                                val height = tallest.intValue.coerceIn(constraints.minHeight, constraints.maxHeight)
                                val placeable = measurable.measure(constraints.copy(minHeight = height))
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            },
                        beyondViewportPageCount = count - 1,
                        key = { visibleNow[it].id },
                    ) { page ->
                        Box(
                            Modifier
                                .onSizeChanged { size ->
                                    if (size.height > tallest.intValue) tallest.intValue = size.height
                                }
                                .padding(cardPadding),
                        ) { content(visibleNow[page]) }
                    }
                } else {
                    Box(Modifier.testTag(StackPagerTag).padding(cardPadding)) { content(currentWidget) }
                }
                if (dragGesture != null) {
                    Box(Modifier.matchParentSize().testTag(StackDragOverlayTag).then(dragGesture))
                }
            }
        }
        var dragged by remember { mutableFloatStateOf(0f) }
        val dragThreshold = with(density) { 24.dp.toPx() }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        StackDots(
            modifier = if (!stacked) Modifier else Modifier.draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { dragged += it },
                onDragStarted = { dragged = 0f },
                onDragStopped = {
                    // The strip belongs to the stack: a swipe on it steps the widget, never the Home page.
                    val forward = if (rtl) dragged > dragThreshold else dragged < -dragThreshold
                    val backward = if (rtl) dragged < -dragThreshold else dragged > dragThreshold
                    if (forward && at < count - 1) goTo(at + 1) else if (backward && at > 0) goTo(at - 1)
                },
            ),
            count = count,
            current = at,
            onStep = { goTo((at + 1) % count) },
            onLongPress = onOpenMenu,
        )
    }
}
