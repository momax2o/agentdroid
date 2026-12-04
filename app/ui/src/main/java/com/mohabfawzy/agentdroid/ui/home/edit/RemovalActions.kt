package com.mohabfawzy.agentdroid.ui.home.edit

import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.removeGridEntry as layoutWithoutGridEntry
import com.mohabfawzy.agentdroid.home.layout.removeTodayStack as layoutWithoutTodayStack
import com.mohabfawzy.agentdroid.home.layout.setDock
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.WidgetDeletion
import de.mm20.launcher2.widgets.Widget
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Every removal on Home (R20, R32), as one held action on [undo]: the item is hidden at
 * once (`UndoQueue.Pending.hiddenKeys`), and only when the hold runs out is the layout
 * changed, its widget rows deleted and its AppWidget IDs released ([deletion]). Undo
 * therefore needs no repair: nothing was touched. A second removal commits the first
 * (the queue's rule), so there is never more than one hold.
 *
 * What each removal hides, by the keys the page composables read from `LocalHiddenKeys`:
 * a grid entry its entry ID; a stack the stack ID and each widget ID; a widget its ID;
 * a dock slot `"dock:<position>"`.
 *
 * [updateLayout] must finish the write before it returns, so a commit never deletes the
 * rows of a stack the layout still shows.
 */
class RemovalActions(
    private val undo: UndoQueue,
    private val timeoutMillis: Long,
    private val updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    private val deletion: WidgetDeletion,
) {
    /**
     * An app, folder or stack on a Your apps page. A folder's record goes with its last
     * reference (the layout operation); a stack's widgets are deleted at commit.
     */
    suspend fun removeGridEntry(entry: GridEntry, label: String) {
        val stackId = (entry.item as? HomeItem.Stack)?.stackId
        val hidden = if (stackId == null) setOf(entry.id) else stackKeys(stackId) + entry.id
        offer(label, hidden) {
            updateLayout { it.layoutWithoutGridEntry(entry.id) }
            if (stackId != null) deletion.deleteStack(stackId)
        }
    }

    /** A widget stack on Today. */
    suspend fun removeTodayStack(stackId: String, label: String) {
        offer(label, stackKeys(stackId)) {
            updateLayout { it.layoutWithoutTodayStack(stackId) }
            deletion.deleteStack(stackId)
        }
    }

    /**
     * A widget stack wherever it sits (Today, or one block on a Your apps page): the stack
     * menu knows the stack, not the grid entry that holds it.
     */
    suspend fun removeStack(stackId: String, label: String) {
        offer(label, stackKeys(stackId)) {
            updateLayout { it.withoutStack(stackId) }
            deletion.deleteStack(stackId)
        }
    }

    /**
     * One widget of the stack [stackId]. If it was the stack's last, the stack goes from
     * the layout too: an empty stack draws nothing, and nothing could reach it again.
     */
    suspend fun removeWidget(stackId: String, widget: Widget, label: String) {
        offer(label, setOf(widget.id.toString())) {
            deletion.deleteWidget(widget)
            if (deletion.widgetIds(stackId).isEmpty()) updateLayout { it.withoutStack(stackId) }
        }
    }

    /** Empties dock slot [position] ("Leave this slot empty"). */
    suspend fun clearDockSlot(position: Int, label: String) {
        offer(label, setOf("dock:$position")) {
            updateLayout { it.setDock(position, null) }
        }
    }

    /** The stack's ID and the ID of every widget in it: all of them are hidden while held. */
    private suspend fun stackKeys(stackId: String): Set<String> = deletion.widgetIds(stackId).toSet() + stackId

    /** Non-cancellable: the offer commits the previous hold, and that must finish. */
    private suspend fun offer(label: String, hidden: Set<String>, commit: suspend () -> Unit) {
        withContext(NonCancellable) { undo.offer(label, timeoutMillis, hidden, commit) }
    }
}

private fun HomeLayout.withoutStack(stackId: String): HomeLayout =
    grid.filter { (it.item as? HomeItem.Stack)?.stackId == stackId }
        .fold(layoutWithoutTodayStack(stackId)) { layout, entry -> layout.layoutWithoutGridEntry(entry.id) }
