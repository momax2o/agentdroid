package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.mohabfawzy.agentdroid.glass.surface.glassSurface
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell

/** Test tag prefix of each dock cell: `"${DockBarCellTag}_<index>"`. */
const val DockBarCellTag = "dock_cell"

/** Test tag of the glass bar of a dock whose orb breaks out (the bar is lower than the whole dock). */
const val DockBarGlassTag = "dock_bar_glass"

private val DockShape = RoundedCornerShape(28.dp)
private val DockCorner = 28.dp

/** The glass bar's own padding, left and right of its cells. */
private val BarSidePadding = 6.dp
private val BarVerticalPadding = 8.dp

/** Glass left under a notch before the bar's lower edge. */
private val BelowNotch = 6.dp

/**
 * How the orb breaks out of the dock: its diameter is up to [maxDiameter] (less when the slots need
 * the room: each keeps at least [minSlot]), a third of it above the glass's top edge but never more
 * than [maxRise], with a circular notch [gap] wider than the orb cut into the glass. The orb's cell is wider
 * than the orb so the nearest slot icon (4dp inside its own cell) stays [clear] from the notch.
 */
@Immutable
data class OrbBreakout(
    val maxDiameter: Dp,
    val maxRise: Dp,
    val gap: Dp = 6.dp,
    /** Clear glass kept between the notch and a neighbouring slot's icon. */
    val clear: Dp = 8.dp,
    val minSlot: Dp = 48.dp,
    val minDiameter: Dp = 40.dp,
)

/** Everything the layout and the notch both need, in px, from the bar's width alone. */
internal class OrbGeometry(
    val diameter: Float,
    val rise: Float,
    val slotWidth: Float,
    /** From the start edge of the bar to the orb cell's start edge. */
    val orbStart: Float,
    /** The orb cell's width: the orb and the room either side for the notch and its clear glass. */
    val cellWidth: Float,
    val notchRadius: Float,
    /** The glass bar's least height, so the notch never cuts through its lower edge. */
    val minGlassHeight: Float,
) {
    val centerX: Float get() = orbStart + diameter / 2f

    /** From the glass's top edge down; negative would be above it. */
    val centerY: Float get() = diameter / 2f - rise
}

internal fun orbGeometry(
    width: Float,
    density: Density,
    slotCount: Int,
    cellsBefore: Int,
    breakout: OrbBreakout,
): OrbGeometry = with(density) {
    val pad = BarSidePadding.toPx()
    val inner = width - 2f * pad
    // Slot icons sit 4dp inside their cell; the rest of gap + clear goes to the orb's cell.
    val margin = (breakout.gap + breakout.clear - 4.dp).toPx().coerceAtLeast(0f)
    val room = inner - 2f * margin - slotCount * breakout.minSlot.toPx()
    val diameter = min(breakout.maxDiameter.toPx(), room).coerceAtLeast(breakout.minDiameter.toPx())
    val rise = min(breakout.maxRise.toPx(), diameter / 3f)
    val slotWidth = if (slotCount > 0) max(0f, (inner - diameter - 2f * margin) / slotCount) else 0f
    val gap = breakout.gap.toPx()
    OrbGeometry(
        diameter = diameter,
        rise = rise,
        slotWidth = slotWidth,
        orbStart = pad + cellsBefore * slotWidth + margin,
        cellWidth = diameter + 2f * margin,
        notchRadius = diameter / 2f + gap,
        minGlassHeight = diameter - rise + gap + BelowNotch.toPx(),
    )
}

/** The dock's rounded glass bar with a circular notch cut out of it for the orb to sit in. */
private data class NotchedDockShape(
    val slotCount: Int,
    val cellsBefore: Int,
    val breakout: OrbBreakout,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = with(density) { DockCorner.toPx() }
        val bar = Path().apply {
            addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(corner, corner)))
        }
        val g = orbGeometry(size.width, density, slotCount, cellsBefore, breakout)
        val cx = if (layoutDirection == LayoutDirection.Rtl) size.width - g.centerX else g.centerX
        val notch = Path().apply {
            addOval(Rect(Offset(cx, g.centerY), g.notchRadius))
        }
        val result = Path.combine(PathOperation.Difference, bar, notch)
        return Outline.Generic(result)
    }
}

/**
 * The dock's Glass frame: a 28dp-round glass bar, 10dp in from the screen
 * edges, splitting its width evenly between [cells]. A cell is either an app
 * slot, drawn by [slot] with its dock position, or the orb, drawn by [orb].
 *
 * Margins and padding take 32dp, so a cell is (width - 32dp) / cells.size wide
 * and never less than a 48dp target tall. The frame knows no upstream types:
 * what a slot shows is the caller's business.
 *
 * With [breakout] (and an orb cell) the orb is bigger than the bar and breaks out of it: its cell is
 * a square the orb's size, placed so a third of it is above the bar's top edge, the bar has a circular
 * notch around it, and the slots share what is left of the width. The whole dock, raised part included,
 * is one layout, so the raised orb takes touches. [barModifier] goes on the glass bar only (not on the
 * transparent strip beside the raised orb), so a finger there still reaches what is behind the dock.
 */
@Composable
fun DockBar(
    cells: List<DockCell>,
    slot: @Composable (position: Int) -> Unit,
    orb: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    breakout: OrbBreakout? = null,
    barModifier: Modifier = Modifier,
) {
    val orbIndex = cells.indexOfFirst { it is DockCell.Orb }
    if (breakout == null || orbIndex < 0) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .glassSurface(DockShape, GlassTheme.colors)
                .then(barModifier)
                .padding(horizontal = BarSidePadding, vertical = BarVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cells.forEachIndexed { index, cell ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${DockBarCellTag}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    when (cell) {
                        is DockCell.Slot -> slot(cell.position)
                        DockCell.Orb -> orb()
                    }
                }
            }
        }
        return
    }

    val slotCount = cells.size - 1
    val shape = remember(slotCount, orbIndex, breakout) { NotchedDockShape(slotCount, orbIndex, breakout) }
    val colors = GlassTheme.colors
    Layout(
        content = {
            // Child 0: the glass bar, sized and placed by the policy.
            Box(Modifier.testTag(DockBarGlassTag).glassSurface(shape, colors).then(barModifier))
            cells.forEachIndexed { index, cell ->
                Box(
                    modifier = Modifier.heightIn(min = 48.dp).testTag("${DockBarCellTag}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    when (cell) {
                        is DockCell.Slot -> slot(cell.position)
                        DockCell.Orb -> orb()
                    }
                }
            }
        },
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val g = orbGeometry(width.toFloat(), this, slotCount, orbIndex, breakout)
        val d = g.diameter.roundToInt()
        val slotWidth = floor(g.slotWidth).toInt()
        val rise = g.rise.roundToInt()
        val pad = BarSidePadding.roundToPx()
        val vertical = BarVerticalPadding.roundToPx()

        val margin = ((g.cellWidth - g.diameter) / 2f).roundToInt()
        val cellPlaceables = cells.mapIndexed { index, cell ->
            val measurable = measurables[index + 1]
            if (cell is DockCell.Orb) {
                measurable.measure(Constraints.fixed(d, d))
            } else {
                measurable.measure(Constraints(minWidth = slotWidth, maxWidth = slotWidth))
            }
        }
        val rowHeight = cellPlaceables.filterIndexed { i, _ -> cells[i] !is DockCell.Orb }
            .maxOfOrNull { it.height } ?: 0
        val glassHeight = max(rowHeight + 2 * vertical, g.minGlassHeight.roundToInt())
        val height = max(rise + glassHeight, d)
        val glass = measurables[0].measure(Constraints.fixed(width, glassHeight))

        layout(width, height) {
            glass.placeRelative(0, rise)
            var x = pad
            cellPlaceables.forEachIndexed { index, placeable ->
                if (cells[index] is DockCell.Orb) {
                    placeable.placeRelative(x + margin, 0)
                } else {
                    placeable.placeRelative(x, rise + (glassHeight - placeable.height) / 2)
                }
                x += if (cells[index] is DockCell.Orb) d + 2 * margin else slotWidth
            }
        }
    }
}
