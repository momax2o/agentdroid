package com.mohabfawzy.agentdroid.ui.home.edit

import android.content.Context
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.Cell
import com.mohabfawzy.agentdroid.home.layout.DragResolver
import com.mohabfawzy.agentdroid.home.layout.DragSource
import com.mohabfawzy.agentdroid.home.layout.DropTarget
import com.mohabfawzy.agentdroid.home.layout.EdgeFlip
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.layout.apply
import com.mohabfawzy.agentdroid.home.undo.undoRemovedLabel
import com.mohabfawzy.agentdroid.ui.home.cellAt
import de.mm20.launcher2.search.Application
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Home's drag state, provided by `HomeComponent`. Null where nothing can be dragged. */
val LocalHomeDrag: ProvidableCompositionLocal<HomeDragState?> = staticCompositionLocalOf { null }

/** The lifted item is drawn this much bigger than it is. */
internal const val LiftScale = 1.1f

/** The item's own place while it is lifted: a faint ghost, so you see where it came from. */
private const val LiftedSourceAlpha = 0.3f

/**
 * Dragging in edit mode (Task 7). One drag at a time: an item lifts after a long press
 * ([rememberDragHandle]), its cached drawing follows the finger in the [DragLayer], and when it
 * is let go the place under the finger becomes a [DropTarget] for [onDrop].
 *
 * Drop targets register their layout here (the grids by page, the dock slots by position, the
 * orb, the remove zone, the pager); all positions are compared in root coordinates, so the
 * edit-mode shrink of the pager is taken into account. A detached registration is ignored.
 *
 * Nothing allocates per frame: the finger is two float states, read only in the drag layer's
 * draw block, and the pager's edges are kept as floats from the lift.
 */
@Stable
class HomeDragState internal constructor(
    private val size: GridSize,
    private val onDrop: (DragSource, DropTarget) -> Unit,
    private val onFlip: (physicalDirection: Int) -> Unit,
) {
    /** What is being dragged, or null. It changes twice per drag: at the lift and at the drop. */
    var source: DragSource? by mutableStateOf(null)
        private set

    val dragging: Boolean get() = source != null

    private var liftedLayer: GraphicsLayer? by mutableStateOf(null)
    private val fingerX = mutableFloatStateOf(0f)
    private val fingerY = mutableFloatStateOf(0f)
    private var grabX = 0f
    private var grabY = 0f
    private var layerX = 0f
    private var layerY = 0f
    private var cellDx = 0
    private var cellDy = 0
    private var pagerLeft = 0f
    private var pagerTop = 0f
    private var pagerRight = 0f
    private var pagerBottom = 0f

    /** −1, 0 or +1: the pager edge the finger is at (see [EdgeFlip]). Changes only on crossing. */
    internal var edgeSide by mutableIntStateOf(0)
        private set

    internal var density = 1f
    internal var layoutDirection = LayoutDirection.Ltr

    // Drop targets.
    internal var dragLayer: LayoutCoordinates? = null
    internal var removeZone: LayoutCoordinates? = null
    internal var pager: LayoutCoordinates? = null
    internal var orb: LayoutCoordinates? = null
    internal val grids = HashMap<Int, LayoutCoordinates>()
    internal val dockSlots = HashMap<Int, LayoutCoordinates>()

    internal fun isLifted(layer: GraphicsLayer): Boolean = liftedLayer === layer

    /**
     * Lifts [source], drawn by [layer], held at [grab] in [coords]' space. [origin] is a grid
     * entry's own cell, so a tall stack keeps the row it was held by. False when another drag
     * is already going.
     */
    internal fun lift(source: DragSource, layer: GraphicsLayer, coords: LayoutCoordinates, grab: Offset, origin: Cell?): Boolean {
        if (this.source != null || !coords.isAttached) return false
        val finger = coords.localToRoot(grab)
        grabX = grab.x
        grabY = grab.y
        val layerAt = dragLayer?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        layerX = layerAt.x
        layerY = layerAt.y
        pager?.takeIf { it.isAttached }?.boundsInRoot()?.let {
            pagerLeft = it.left
            pagerTop = it.top
            pagerRight = it.right
            pagerBottom = it.bottom
        }
        val held = gridCellAt(finger)
        cellDx = if (origin != null && held != null) held.x - origin.x else 0
        cellDy = if (origin != null && held != null) held.y - origin.y else 0
        fingerX.floatValue = finger.x
        fingerY.floatValue = finger.y
        edgeSide = 0
        liftedLayer = layer
        this.source = source
        return true
    }

    /** The finger moved to [position] in [coords]' space. */
    internal fun dragTo(layer: GraphicsLayer, coords: LayoutCoordinates, position: Offset) {
        if (!isLifted(layer) || !coords.isAttached) return
        val finger = coords.localToRoot(position)
        fingerX.floatValue = finger.x
        fingerY.floatValue = finger.y
        val overPager = finger.y >= pagerTop && finger.y <= pagerBottom
        edgeSide = if (!overPager) 0 else {
            EdgeFlip.shouldFlip(finger.x - pagerLeft, pagerRight - pagerLeft, density, EdgeFlip.HOLD_MS)
        }
    }

    /** The finger came up: the drag ends and [onDrop] gets the place under it. */
    internal fun drop(layer: GraphicsLayer) {
        val dragged = source ?: return
        if (!isLifted(layer)) return
        val target = targetAt(Offset(fingerX.floatValue, fingerY.floatValue))
        end()
        onDrop(dragged, target)
    }

    /** Ends the drag of [layer], if it is the one lifted, without a drop: it snaps back. */
    internal fun cancel(layer: GraphicsLayer) {
        if (isLifted(layer)) end()
    }

    /** Called after the finger has held at an edge for [heldMs]: flips if it still is there. */
    internal fun flipIfHeld(heldMs: Long) {
        if (source == null) return
        val direction = EdgeFlip.shouldFlip(fingerX.floatValue - pagerLeft, pagerRight - pagerLeft, density, heldMs)
        if (direction != 0) onFlip(direction)
    }

    private fun end() {
        source = null
        liftedLayer = null
        edgeSide = 0
    }

    /** The drop target under [finger], in root coordinates. */
    internal fun targetAt(finger: Offset): DropTarget {
        if (removeZone.contains(finger)) return DropTarget.Remove
        if (orb.contains(finger)) return DropTarget.Orb
        for ((position, slot) in dockSlots) {
            if (slot.contains(finger)) return DropTarget.DockSlot(position)
        }
        val cell = gridCellAt(finger) ?: return DropTarget.Nowhere
        return DropTarget.Cell(cell.page, cell.x - cellDx, cell.y - cellDy)
    }

    /** The cell under [finger] on the page on show (inside the pager, which clips its neighbours). */
    private fun gridCellAt(finger: Offset): Cell? {
        if (!pager.contains(finger)) return null
        for ((page, grid) in grids) {
            if (!grid.isAttached) continue
            val local = grid.localPositionOf(grid.findRootCoordinates(), finger)
            val (x, y) = cellAt(local, grid.size, size, layoutDirection) ?: continue
            return Cell(page, x, y)
        }
        return null
    }

    private fun LayoutCoordinates?.contains(point: Offset): Boolean =
        this != null && isAttached && boundsInRoot().contains(point)

    /** Draws the lifted item at [LiftScale] with its held point under the finger. */
    internal fun DrawScope.drawLifted() {
        val layer = liftedLayer ?: return
        translate(fingerX.floatValue - layerX - grabX, fingerY.floatValue - layerY - grabY) {
            scale(LiftScale, LiftScale, pivot = Offset(grabX, grabY)) {
                drawLayer(layer)
            }
        }
    }
}

/**
 * A [HomeDragState] whose drops change Home: [runDrop] against [resolved] and [hidden] as they
 * are when the finger comes up, written with [updateLayout], removals held by [removal].
 * [onFlip] gets the physical edge (−1 left, +1 right) to turn the pager towards.
 */
@Composable
fun rememberHomeDragState(
    resolved: ResolvedHome<Application>,
    hidden: Set<String>,
    updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    removal: RemovalActions,
    onFlip: (physicalDirection: Int) -> Unit = {},
    size: GridSize = GridSize(),
): HomeDragState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentResolved by rememberUpdatedState(resolved)
    val currentHidden by rememberUpdatedState(hidden)
    val currentUpdate by rememberUpdatedState(updateLayout)
    val currentRemoval by rememberUpdatedState(removal)
    val currentFlip by rememberUpdatedState(onFlip)
    return remember(context, scope, size) {
        HomeDragState(
            size = size,
            onDrop = { source, target ->
                scope.launch {
                    runDrop(source, target, currentResolved, currentHidden, currentUpdate, currentRemoval, context, size)
                }
            },
            onFlip = { currentFlip(it) },
        )
    }
}

/**
 * Carries out a drop. The remove zone goes through [removal] (R20: hidden now, written when the
 * Undo hold ends). Anything else is resolved against the layout as it is when the write runs,
 * then applied; a new folder is called "Folder".
 *
 * A cell or slot whose item is held by an undo offer counts as nowhere: the item is only hidden,
 * and dropping onto it would hand the dropped item to that removal.
 */
internal suspend fun runDrop(
    source: DragSource,
    target: DropTarget,
    resolved: ResolvedHome<Application>,
    hidden: Set<String>,
    updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    removal: RemovalActions,
    context: Context,
    size: GridSize = GridSize(),
    newId: () -> String = { UUID.randomUUID().toString() },
) {
    if (target == DropTarget.Remove) return remove(source, resolved, removal, context)
    val held = when (target) {
        is DropTarget.Cell -> resolved.occupiedOn(target.page).any {
            it.id in hidden && target.x in it.x until it.x + it.spanX && target.y in it.y until it.y + it.spanY
        }
        is DropTarget.DockSlot -> "dock:${target.position}" in hidden
        else -> false
    }
    val effective = if (held) DropTarget.Nowhere else target
    val folderLabel = context.getString(HomeR.string.home_folder_default)
    updateLayout { layout ->
        layout.apply(DragResolver.resolve(source, effective, layout, size), size, newId, folderLabel)
    }
}

private suspend fun remove(source: DragSource, resolved: ResolvedHome<Application>, removal: RemovalActions, context: Context) {
    fun removed(item: ResolvedItem<Application>): String {
        val label = when (item) {
            is ResolvedItem.App -> item.app.labelOverride ?: item.app.label
            is ResolvedItem.Folder -> item.folder.label
            is ResolvedItem.Stack -> context.getString(HomeR.string.home_stack_name)
        }
        return context.resources.undoRemovedLabel(label)
    }
    when (source) {
        is DragSource.Grid -> {
            val entry = resolved.grid.firstOrNull { it.entry.id == source.entryId } ?: return
            removal.removeGridEntry(entry.entry, removed(entry.item))
        }
        is DragSource.Dock -> {
            val item = resolved.dock[source.position] ?: return
            removal.clearDockSlot(source.position, removed(item))
        }
    }
}

/**
 * What a draggable item wears: [container] on the item itself (its place, its drawing recorded
 * into a layer for the [DragLayer], its fade while lifted) and [gesture] on whatever takes its
 * touch (an edit-mode guard's overlay, or a stack's overlay over its widgets). The gesture may
 * sit anywhere inside the item: it keeps its own coordinates, and the point held is turned into
 * the item's space at the lift.
 */
@Stable
internal class DragHandle(val container: Modifier, val gesture: Modifier)

/**
 * Makes an item draggable: a long press lifts it ([detectDragGesturesAfterLongPress]), with a
 * haptic tick. Call it only in edit mode; leaving the composition (edit mode ends, the page goes)
 * ends its drag. [origin] is a grid entry's cell, null for a dock slot.
 */
@Composable
internal fun rememberDragHandle(state: HomeDragState, source: DragSource, origin: Cell?): DragHandle {
    val layer = rememberGraphicsLayer()
    val haptics = LocalHapticFeedback.current
    val currentSource by rememberUpdatedState(source)
    val currentOrigin by rememberUpdatedState(origin)
    DisposableEffect(state, layer) {
        onDispose { state.cancel(layer) }
    }
    return remember(state, layer, haptics) {
        var coords: LayoutCoordinates? = null
        var touchCoords: LayoutCoordinates? = null
        DragHandle(
            container = Modifier
                .onPlaced { coords = it }
                .graphicsLayer { alpha = if (state.isLifted(layer)) LiftedSourceAlpha else 1f }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            gesture = Modifier
                .onPlaced { touchCoords = it }
                .pointerInput(state, layer) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { grab ->
                            val item = coords?.takeIf { it.isAttached } ?: return@detectDragGesturesAfterLongPress
                            val touch = touchCoords?.takeIf { it.isAttached } ?: return@detectDragGesturesAfterLongPress
                            val held = item.localPositionOf(touch, grab)
                            if (state.lift(currentSource, layer, item, held, currentOrigin)) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDragEnd = { state.drop(layer) },
                        onDragCancel = { state.cancel(layer) },
                        onDrag = { change, _ ->
                            change.consume()
                            touchCoords?.let { state.dragTo(layer, it, change.position) }
                        },
                    )
                },
        )
    }
}

/** Registers this layout under [key] in [targets] (a page's grid, a dock slot) while it is composed. */
@Composable
internal fun <K> rememberDropTarget(targets: MutableMap<K, LayoutCoordinates>, key: K): Modifier {
    DisposableEffect(targets, key) {
        onDispose { if (targets[key]?.isAttached != true) targets.remove(key) }
    }
    return remember(targets, key) { Modifier.onPlaced { targets[key] = it } }
}

/**
 * The lifted item, drawn at [LiftScale] under the finger from the item's cached layer, above
 * everything it is placed over. It takes no touches. Holding the finger at a pager edge for
 * [EdgeFlip.HOLD_MS] flips the page, and again every [EdgeFlip.HOLD_MS] it stays there.
 */
@Composable
fun DragLayer(state: HomeDragState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val direction = LocalLayoutDirection.current
    SideEffect {
        state.density = density
        state.layoutDirection = direction
    }
    val side = state.edgeSide
    LaunchedEffect(state, side) {
        if (side == 0) return@LaunchedEffect
        while (true) {
            delay(EdgeFlip.HOLD_MS)
            state.flipIfHeld(EdgeFlip.HOLD_MS)
        }
    }
    Spacer(
        modifier
            .fillMaxSize()
            .onPlaced { state.dragLayer = it }
            .drawBehind { with(state) { drawLifted() } },
    )
}
