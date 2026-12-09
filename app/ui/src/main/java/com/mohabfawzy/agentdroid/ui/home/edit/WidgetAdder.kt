package com.mohabfawzy.agentdroid.ui.home.edit

import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.StackChromeDp
import com.mohabfawzy.agentdroid.home.layout.addGridStack
import com.mohabfawzy.agentdroid.home.layout.addTodayStack
import com.mohabfawzy.agentdroid.home.layout.widgetRows
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import java.util.UUID

/** What became of a widget picked in the Widgets sheet. */
enum class WidgetAddResult { Added, NoRoom }

/**
 * The Widgets sheet's write side (R28): a picked widget becomes a new one-widget stack. The
 * stack ID is a fresh UUID, which is also the widgets' upstream parent ID (R3).
 *
 * The layout is written first and the widget row after it: a stack with no widgets draws
 * nothing, whereas a widget row no stack points at would never be reachable again. When a
 * Your apps page has no room the layout is left as it was, no row is created, and the
 * widget is handed to [release] (an AppWidget gives its ID back to the host).
 *
 * [updateLayout] must finish its write before it returns.
 */
class WidgetAdder(
    private val repository: WidgetRepository,
    private val updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    private val release: (Widget) -> Unit,
    private val size: GridSize = GridSize(),
    private val newId: () -> UUID = { UUID.randomUUID() },
) {
    /** Appends the widget as a new stack at the bottom of Today. */
    suspend fun addToToday(widget: Widget): WidgetAddResult {
        val stack = newId()
        updateLayout { it.addTodayStack(stack.toString()) }
        repository.create(widget, position = 0, parentId = stack)
        return WidgetAddResult.Added
    }

    /**
     * Places the widget as a full-width block on Your apps page [page]. Its height is the
     * widget's own (`AppWidgetConfig.height`, in dp) plus the stack's own chrome, in whole cells of [cellHeightDp];
     * built-in widgets, and an unknown cell height, take 2 rows ([widgetRows]).
     */
    suspend fun addToAppsPage(widget: Widget, page: Int, cellHeightDp: Float): WidgetAddResult {
        val rows = widgetRows((widget as? AppWidget)?.config?.height, cellHeightDp, StackChromeDp)
        val stack = newId()
        var placed = false
        updateLayout { layout ->
            val next = layout.addGridStack(stack.toString(), page, rows, size, newId = newId().toString())
            placed = next != null
            next ?: layout
        }
        if (!placed) {
            release(widget)
            return WidgetAddResult.NoRoom
        }
        repository.create(widget, position = 0, parentId = stack)
        return WidgetAddResult.Added
    }
}
