package com.mohabfawzy.agentdroid.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

/** A stack ID is the widgets' upstream parent ID (R3); anything else is no stack. */
private fun parentOf(stackId: String): UUID? = try {
    UUID.fromString(stackId)
} catch (e: IllegalArgumentException) {
    null
}

/**
 * Deletes widgets for good. Removals never call this directly: they hand it to
 * the undo queue as the commit of an offer (R20), so nothing is deleted, and no
 * AppWidget ID is released, until the undo window has run out.
 *
 * [deleteAppWidgetId] releases an AppWidget's ID with the AppWidgetHost.
 */
class WidgetDeletion(
    private val repository: WidgetRepository,
    private val deleteAppWidgetId: (Int) -> Unit,
) {
    /** Deletes [widget] from the repository, then releases its AppWidget ID. */
    suspend fun deleteWidget(widget: Widget) {
        repository.delete(widget)
        if (widget is AppWidget) deleteAppWidgetId(widget.config.widgetId)
    }

    /** The IDs of the widgets under [stackId], as the undo queue's hidden keys name them. */
    suspend fun widgetIds(stackId: String): List<String> {
        val parent = parentOf(stackId) ?: return emptyList()
        return repository.get(parent).first().map { it.id.toString() }
    }

    /** Deletes every widget that has [stackId] as its parent, the same way. */
    suspend fun deleteStack(stackId: String) {
        val parent = parentOf(stackId) ?: return
        repository.get(parent).first().forEach { deleteWidget(it) }
    }
}

/**
 * The widgets of one stack. Edits read the stored list first, so one made before
 * the first emission can never overwrite a stack with an empty list.
 */
class WidgetStackVM(stackId: String) : ViewModel(), KoinComponent {
    private val repository: WidgetRepository by inject()
    private val parent: UUID? = parentOf(stackId)

    val widgets: StateFlow<List<Widget>> =
        (parent?.let { repository.get(parent = it) } ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The undo commit's helper; [deleteAppWidgetId] comes from `LocalAppWidgetHost`. */
    fun deletion(deleteAppWidgetId: (Int) -> Unit) = WidgetDeletion(repository, deleteAppWidgetId)

    fun add(widget: Widget) = edit { it + widget }

    /** Moves the widget at [from] to [to] (both indexes into the whole list). */
    fun move(from: Int, to: Int) = edit { list ->
        if (from !in list.indices || to !in list.indices || from == to) {
            list
        } else {
            list.toMutableList().apply { add(to, removeAt(from)) }
        }
    }

    fun update(widget: Widget) {
        repository.update(widget)
    }

    private fun edit(transform: (List<Widget>) -> List<Widget>) {
        val parent = parent ?: return
        viewModelScope.launch {
            val current = repository.get(parent = parent).first()
            val next = transform(current)
            if (next != current) repository.set(next, parent)
        }
    }

    companion object {
        fun Factory(stackId: String) = viewModelFactory {
            initializer { WidgetStackVM(stackId) }
        }
    }
}

/**
 * One [ViewModelStore] per widget stack, so a stack's [WidgetStackVM] goes with the stack
 * instead of living in the activity's store until the activity dies (gate M5). This holder is
 * itself activity-scoped, so stack VMs still survive a configuration change; Home calls
 * [retainOnly] with the layout's stack IDs whenever they change. A stack whose removal is
 * held is still in the layout, so Undo brings it back with the same VM.
 */
class WidgetStackStores : ViewModel() {
    private val stores = HashMap<String, ViewModelStore>()

    /** The owner to scope [stackId]'s VM to. It always reaches the stack's current store. */
    fun ownerFor(stackId: String): ViewModelStoreOwner = object : ViewModelStoreOwner {
        override val viewModelStore: ViewModelStore
            get() = stores.getOrPut(stackId) { ViewModelStore() }
    }

    /** Clears the VMs of every stack not in [stackIds]: those stacks are gone from the layout. */
    fun retainOnly(stackIds: Set<String>) {
        val iterator = stores.entries.iterator()
        while (iterator.hasNext()) {
            val (id, store) = iterator.next()
            if (id !in stackIds) {
                iterator.remove()
                store.clear()
            }
        }
    }

    /** How many stacks have a store: for tests. */
    internal val size: Int get() = stores.size

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}
