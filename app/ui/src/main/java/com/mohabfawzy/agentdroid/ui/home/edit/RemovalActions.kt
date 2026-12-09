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
 * once (`UndoQueue.hiddenKeys`), and only when the hold runs out is the layout
 * changed, its widget rows deleted and its AppWidget IDs released ([deletion]). Undo
 * therefore needs no repair: nothing was touched. A second removal commits the first
 * (the queue's rule), so there is never more than one hold.
 *
 * What each removal hides, by the keys the page composables read from `LocalHiddenKeys`:
 * a grid entry its entry ID; a stack the stack ID, each widget ID and, on a Your apps page,
 * its grid entry's ID (so the block goes, not just its widgets); a widget its ID; a dock
 * slot `"dock:<position>"`. The queue keeps them hidden until the commit has returned.
 *
 * Every removal is offered with [UndoQueue.OnLeave.Commit]: leaving Home (or locking the
 * phone) during the hold commits it rather than bringing the item back.
 *
 * [updateLayout] must finish the write before it returns, so a commit never deletes the
 * rows of a stack the layout still shows. [currentLayout] is the stored layout, read when
 * a removal is offered.
 */
class RemovalActions(
    private val undo: UndoQueue,
    private val timeoutMillis: Long,
    private val updateLayout: suspend ((HomeLayout) -> HomeLayout) -> Unit,
    private val deletion: WidgetDeletion,
    private val currentLayout: suspend () -> HomeLayout,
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
    suspend fun removeStack(stackId: String, label: String) = withContext(NonCancellable) {
        val gridEntryIds = currentLayout().grid
            .filter { (it.item as? HomeItem.Stack)?.stackId == stackId }
            .map { it.id }
        offer(label, stackKeys(stackId) + gridEntryIds) {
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

    /**
     * Empties dock slot [position] ("Leave this slot empty"). The slot is position-based, so
     * the commit is compare-and-set: it empties the slot only if it still holds the item that
     * was removed. Something put there during the hold (a pick in the Replace sheet) stays.
     */
    suspend fun clearDockSlot(position: Int, label: String) = withContext(NonCancellable) {
        val removed = currentLayout().dockItemAt(position)
        offer(label, setOf("dock:$position")) {
            updateLayout { layout ->
                if (removed != null && layout.dockItemAt(position) == removed) layout.setDock(position, null) else layout
            }
        }
    }

    /** The stack's ID and the ID of every widget in it: all of them are hidden while held. */
    private suspend fun stackKeys(stackId: String): Set<String> = deletion.widgetIds(stackId).toSet() + stackId

    /** Non-cancellable: the offer commits the previous hold, and that must finish. */
    private suspend fun offer(label: String, hidden: Set<String>, commit: suspend () -> Unit) {
        withContext(NonCancellable) { undo.offer(label, timeoutMillis, hidden, UndoQueue.OnLeave.Commit, commit = commit) }
    }
}

private fun HomeLayout.withoutStack(stackId: String): HomeLayout =
    grid.filter { (it.item as? HomeItem.Stack)?.stackId == stackId }
        .fold(layoutWithoutTodayStack(stackId)) { layout, entry -> layout.layoutWithoutGridEntry(entry.id) }

private fun HomeLayout.dockItemAt(position: Int): HomeItem? = dock.firstOrNull { it.position == position }?.item
