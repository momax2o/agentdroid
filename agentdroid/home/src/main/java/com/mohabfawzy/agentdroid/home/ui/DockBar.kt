package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.surface.glassSurface
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell

/** Test tag prefix of each dock cell: `"${DockBarCellTag}_<index>"`. */
const val DockBarCellTag = "dock_cell"

private val DockShape = RoundedCornerShape(28.dp)

/**
 * The dock's Glass frame: a 28dp-round glass bar, 10dp in from the screen
 * edges, splitting its width evenly between [cells]. A cell is either an app
 * slot, drawn by [slot] with its dock position, or the orb, drawn by [orb].
 *
 * Margins and padding take 32dp, so a cell is (width - 32dp) / cells.size wide
 * and never less than a 48dp target tall. The frame knows no upstream types:
 * what a slot shows is the caller's business.
 */
@Composable
fun DockBar(
    cells: List<DockCell>,
    slot: @Composable (position: Int) -> Unit,
    orb: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .glassSurface(DockShape, GlassTheme.colors)
            .padding(horizontal = 6.dp, vertical = 8.dp),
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
}
