package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * True when the window is wider than it is tall. Home keeps its portrait layout untouched;
 * the landscape adjustments (a compact dock, a scrolling Your apps grid) hang off this.
 */
@Composable
internal fun isLandscape(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > configuration.screenHeightDp
}

/**
 * The shortest a Your apps cell may be in landscape: a 48dp icon, its label and the cell's
 * padding. Below this the grid stops dividing the page's height into 6 rows and scrolls instead.
 */
internal val AppsMinCellHeight: Dp = 88.dp

/** Landscape's compact dock: a cell is at most the dock icon (56dp) plus its padding wide and tall. */
internal val DockCompactCell: Dp = 64.dp

/** The page's cell height floor for the current orientation (0 in portrait: the 6 rows share the height). */
@Composable
internal fun appsMinCellHeight(): Dp = if (isLandscape()) AppsMinCellHeight else 0.dp
