package com.mohabfawzy.agentdroid.ui.drawer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.DrawerView
import de.mm20.launcher2.preferences.ui.GridSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.compose.koinInject

/** The dense view's columns: one more than the 5 of the A-Z grid. */
const val DenseColumns = 6

/** The dense view's icon size in dp, never larger than the owner's own Icons setting. */
const val DenseIconSize = 40

/**
 * How many apps share a row in this view. [configured] is the Icons setting's column count,
 * which only the A-Z grid follows: the dense view owns its six and the list is one per row.
 */
fun DrawerView.drawerColumns(configured: Int): Int = when (this) {
    DrawerView.Grid -> configured
    DrawerView.Dense -> DenseColumns
    DrawerView.List -> 1
}

/**
 * The grid settings the drawer (and only the drawer) runs with in this view. Grid is the owner's
 * settings untouched. Dense keeps their labels choice and shrinks the icons to at most
 * [DenseIconSize]. List is one column, and `showList` tells the Work and Private tabs to use
 * upstream's list rows too.
 */
fun GridSettings.forDrawerView(view: DrawerView): GridSettings = when (view) {
    DrawerView.Grid -> this
    DrawerView.Dense -> copy(columnCount = DenseColumns, iconSize = minOf(iconSize, DenseIconSize))
    DrawerView.List -> copy(columnCount = 1, showList = true)
}

/** The owner's chosen drawer view, live: a change in the Home settings sheet shows at once. */
@Composable
fun rememberDrawerView(): DrawerView {
    val prefs = koinInject<AgentdroidPrefs>()
    val flow = remember(prefs) { prefs.settings.map { it.drawerView }.distinctUntilChanged() }
    val view by flow.collectAsState(initial = DrawerView.Grid)
    return view
}

/**
 * One row of the A-Z list: upstream's own list item (icon, name, long-press details with the
 * app menu), so launching and the menu behave as in search results. [expanded] is the key of
 * the app whose details are open, so only one is.
 */
@Composable
fun DrawerListItem(app: Application, expanded: String?, onExpand: (String?) -> Unit) {
    ListItem(
        modifier = Modifier.fillMaxWidth(),
        item = app,
        showDetails = expanded == app.key,
        onShowDetails = { onExpand(if (it) app.key else null) },
    )
}
