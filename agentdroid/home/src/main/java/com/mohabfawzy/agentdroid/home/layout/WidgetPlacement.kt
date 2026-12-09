package com.mohabfawzy.agentdroid.home.layout

import kotlin.math.ceil

private const val BuiltInRows = 2
private const val MaxRows = 6

/**
 * The height a widget stack adds around its widget: the card's 16dp padding above and below
 * (32dp) and the 48dp dots row a second widget brings. Counted always, so a stack that later
 * gets a second widget does not outgrow its block.
 */
const val StackChromeDp = 80f

/**
 * How many grid rows a new widget stack takes on a Your apps page: its height in whole
 * cells, 1 to 6. AppWidgets pass their configured height ([heightDp]); built-in widgets
 * (null) take 2 rows, and so does everything when the cell height is not known yet.
 * [chromeDp] is what the stack adds around the widget ([StackChromeDp]).
 */
fun widgetRows(heightDp: Int?, cellHeightDp: Float, chromeDp: Float = 0f): Int {
    if (heightDp == null || cellHeightDp <= 0f) return BuiltInRows
    return ceil((heightDp + chromeDp) / cellHeightDp).toInt().coerceIn(1, MaxRows)
}
