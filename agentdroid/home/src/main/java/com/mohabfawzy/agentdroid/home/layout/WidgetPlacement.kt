package com.mohabfawzy.agentdroid.home.layout

import kotlin.math.ceil

private const val BuiltInRows = 2
private const val MaxRows = 6

/**
 * How many grid rows a new widget stack takes on a Your apps page: its height in whole
 * cells, 1 to 6. AppWidgets pass their configured height ([heightDp]); built-in widgets
 * (null) take 2 rows, and so does everything when the cell height is not known yet.
 */
fun widgetRows(heightDp: Int?, cellHeightDp: Float): Int {
    if (heightDp == null || cellHeightDp <= 0f) return BuiltInRows
    return ceil(heightDp / cellHeightDp).toInt().coerceIn(1, MaxRows)
}
