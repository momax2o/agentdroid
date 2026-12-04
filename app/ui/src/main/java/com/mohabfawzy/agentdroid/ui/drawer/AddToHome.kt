package com.mohabfawzy.agentdroid.ui.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.mohabfawzy.agentdroid.home.pages.PageSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
 * @param currentLayout the last known layout, or null before the first load.
 * @param knownPages the last known Your apps page count, or null before the first load.
 * @param commit reads the stored page count and applies `build(storedLayout, pages)` to
 *   the stored layout. Both come from the store when the write runs, not from a cache.
 */
class HomeAdder(
    private val currentLayout: () -> HomeLayout?,
    private val knownPages: () -> Int?,
    private val commit: (build: (HomeLayout, Int) -> HomeLayout) -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : AddToHome {
    override fun add(key: String): Boolean {
        val known = currentLayout()
        val knownPageCount = knownPages()
        if (known != null && knownPageCount != null) {
            if (key in known.keysInUse()) return true
            if (known.addApp(key, knownPageCount, GridSize(), newId = "check") == null) return false
        }
        commit { layout, pages ->
            if (key in layout.keysInUse()) layout
            else layout.addApp(key, pages, GridSize(), newId()) ?: layout
        }
        return true
    }
}

/**
 * Home's layout and page count, kept current (eagerly, so [adder] never reads an
 * uncollected flow's initial value), and the [AddToHome] over them. The page
 * count the write uses is read from [prefs] when it runs.
 */
class HomeAddController(private val prefs: AgentdroidPrefs, private val scope: CoroutineScope) {
    private val layout: StateFlow<HomeLayout?> =
        prefs.layout.stateIn(scope, SharingStarted.Eagerly, null)

    private val pages: StateFlow<Int?> = prefs.settings.map { PageSet.appsPageCount(it) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val keysOnHome: StateFlow<Set<String>> = layout.map { it?.keysInUse() ?: emptySet() }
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
    )
}

/** Holds [HomeAddController] for the drawer. */
class AddToHomeVM : ViewModel(), KoinComponent {
    private val prefs: AgentdroidPrefs by inject()
    private val controller = HomeAddController(prefs, viewModelScope)
    val keysOnHome: StateFlow<Set<String>> get() = controller.keysOnHome
    val adder: AddToHome get() = controller.adder
}

/** Provides [LocalAddToHome] and [LocalKeysOnHome] to [content]: the drawer in launcher mode. */
@Composable
fun ProvideAddToHome(content: @Composable () -> Unit) {
    val vm: AddToHomeVM = viewModel()
    val keys by vm.keysOnHome.collectAsState()
    CompositionLocalProvider(
        LocalAddToHome provides vm.adder,
        LocalKeysOnHome provides keys,
        content = content,
    )
}
