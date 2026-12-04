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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
 * layout it is handed, so a stale [currentLayout] can only make the answer
 * wrong, never overwrite or double-place an app.
 *
 * @param currentLayout the last known layout, or null before the first load.
 * @param appsPages how many Your apps pages exist.
 * @param commit applies a transform to the stored layout (`AgentdroidPrefs.updateLayout`).
 */
class HomeAdder(
    private val currentLayout: () -> HomeLayout?,
    private val appsPages: () -> Int,
    private val commit: (transform: (HomeLayout) -> HomeLayout) -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : AddToHome {
    override fun add(key: String): Boolean {
        val pages = appsPages()
        val known = currentLayout()
        if (known != null) {
            if (key in known.keysInUse()) return true
            if (known.addApp(key, pages, GridSize(), newId = "check") == null) return false
        }
        commit { layout ->
            if (key in layout.keysInUse()) layout
            else layout.addApp(key, pages, GridSize(), newId()) ?: layout
        }
        return true
    }
}

/** Holds Home's layout while the drawer is on screen, and adds apps to it. */
class AddToHomeVM : ViewModel(), KoinComponent {
    private val prefs: AgentdroidPrefs by inject()

    private val layout: StateFlow<HomeLayout?> =
        prefs.layout.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val pages: StateFlow<Int> = prefs.settings.map(PageSet::appsPageCount)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    /** Collected by the drawer: keeps [layout] current while it is open. */
    val keysOnHome: StateFlow<Set<String>> = layout.map { it?.keysInUse() ?: emptySet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val adder: AddToHome = HomeAdder(
        currentLayout = { layout.value },
        appsPages = { pages.value },
        commit = { transform -> viewModelScope.launch { prefs.updateLayout(transform) } },
    )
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
