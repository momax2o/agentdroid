package com.mohabfawzy.agentdroid.ui.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.addApp
import com.mohabfawzy.agentdroid.home.layout.keysInUse
import com.mohabfawzy.agentdroid.home.layout.withoutHeld
import com.mohabfawzy.agentdroid.home.pages.PageSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

/** Puts an app on Home (R26). */
fun interface AddToHome {
    /** Places the app in the first free cell of the Your apps pages. False when they are full. */
    fun add(key: String): Boolean
}

/**
 * Non-null in the drawer in launcher mode: "Add to Home" replaces the favorites
 * star in an app's menu. Null everywhere else, which keeps upstream's star.
 */
val LocalAddToHome: ProvidableCompositionLocal<AddToHome?> = staticCompositionLocalOf { null }

/** The apps already on Home, to tell "Add to Home" from "On Home". */
val LocalKeysOnHome: ProvidableCompositionLocal<Set<String>> = compositionLocalOf { emptySet() }

/** What the app menu offers in the star's place. */
enum class AppHomeMenuEntry {
    /** Upstream's favorites star (pin or unpin). */
    FavoritesStar,

    /** "Add to Home". */
    AddToHome,

    /** "On Home": the app is already placed. Informational. */
    OnHome,

    /** No favorites action. */
    None,
}

/**
 * Which entry the app menu shows. [addToHome] is true in the drawer, where "Add to
 * Home" replaces the star whether favorites are on or off.
 */
fun appHomeMenuEntry(addToHome: Boolean, favoritesEnabled: Boolean, onHome: Boolean): AppHomeMenuEntry = when {
    addToHome && onHome -> AppHomeMenuEntry.OnHome
    addToHome -> AppHomeMenuEntry.AddToHome
    favoritesEnabled -> AppHomeMenuEntry.FavoritesStar
    else -> AppHomeMenuEntry.None
}

/**
 * [AddToHome] over a layout store. The write itself ([commit]) re-checks the
 * layout and the page count it is handed, so stale cached values can only make
 * the answer wrong, never overwrite or double-place an app.
 *
 * An app whose only place on Home is held for removal counts as not on Home: adding it
 * places it again (its held cell still counts as taken), so the removal's commit does not
 * take it away.
 *
 * @param currentLayout the last known layout, or null before the first load.
 * @param knownPages the last known Your apps page count, or null before the first load.
 * @param commit reads the stored page count and applies `build(storedLayout, pages)` to
 *   the stored layout. Both come from the store when the write runs, not from a cache.
 * @param held Home's undo queue's hidden keys right now (`UndoQueue.hiddenKeys`).
 */
class HomeAdder(
    private val currentLayout: () -> HomeLayout?,
    private val knownPages: () -> Int?,
    private val commit: (build: (HomeLayout, Int) -> HomeLayout) -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val held: () -> Set<String> = { emptySet() },
) : AddToHome {
    override fun add(key: String): Boolean {
        val known = currentLayout()
        val knownPageCount = knownPages()
        val hidden = held()
        if (known != null && knownPageCount != null) {
            if (key in known.withoutHeld(hidden).keysInUse()) return true
            if (known.addApp(key, knownPageCount, GridSize(), newId = "check") == null) return false
        }
        commit { layout, pages ->
            if (key in layout.withoutHeld(hidden).keysInUse()) layout
            else layout.addApp(key, pages, GridSize(), newId()) ?: layout
        }
        return true
    }
}

/**
 * Home's layout and page count, kept current (eagerly, so [adder] never reads an
 * uncollected flow's initial value), and the [AddToHome] over them. The page
 * count the write uses is read from [prefs] when it runs.
 *
 * [held] is Home's undo queue's hidden keys: an app whose removal is held is not "On Home"
 * (gate M10), just as Home no longer draws it.
 */
class HomeAddController(
    private val prefs: AgentdroidPrefs,
    private val scope: CoroutineScope,
    private val held: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
) {
    private val layout: StateFlow<HomeLayout?> =
        prefs.layout.stateIn(scope, SharingStarted.Eagerly, null)

    private val pages: StateFlow<Int?> = prefs.settings.map { PageSet.appsPageCount(it) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val keysOnHome: StateFlow<Set<String>> = combine(layout, held) { l, h -> l?.withoutHeld(h)?.keysInUse() ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val adder: AddToHome = HomeAdder(
        currentLayout = { layout.value },
        knownPages = { pages.value },
        commit = { build ->
            scope.launch {
                val count = PageSet.appsPageCount(prefs.settings.first())
                prefs.updateLayout { build(it, count) }
            }
        },
        held = { held.value },
    )
}

/** Holds [HomeAddController] for the drawer. */
class AddToHomeVM : ViewModel(), KoinComponent {
    private val prefs: AgentdroidPrefs by inject()
    private val held = MutableStateFlow<Set<String>>(emptySet())
    private val controller = HomeAddController(prefs, viewModelScope, held)
    val keysOnHome: StateFlow<Set<String>> get() = controller.keysOnHome
    val adder: AddToHome get() = controller.adder

    /** Home's undo queue's hidden keys, as they change. */
    fun setHeld(keys: Set<String>) {
        held.value = keys
    }
}

/**
 * Provides [LocalAddToHome] and [LocalKeysOnHome] to [content]: the drawer in launcher mode.
 * [heldKeys] is Home's undo queue's hidden keys (`HomeComponent.heldKeys`), null when there is no Home.
 */
@Composable
fun ProvideAddToHome(heldKeys: StateFlow<Set<String>>?, content: @Composable () -> Unit) {
    val vm: AddToHomeVM = viewModel()
    LaunchedEffect(vm, heldKeys) { heldKeys?.collect(vm::setHeld) }
    val keys by vm.keysOnHome.collectAsState()
    CompositionLocalProvider(
        LocalAddToHome provides vm.adder,
        LocalKeysOnHome provides keys,
        content = content,
    )
}
