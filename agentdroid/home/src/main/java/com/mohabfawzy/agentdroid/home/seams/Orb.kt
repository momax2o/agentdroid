package com.mohabfawzy.agentdroid.home.seams

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.home.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the orb (and later the AI) may ask Home to do. Plan 3 implements it. */
interface HomeActions {
    fun openSearch(query: String = "", keyboard: Boolean = true)
    fun openPage(kind: PageKind)
}

/** Plan 4 (voice and chat) replaces the default. */
interface OrbController {
    val mode: StateFlow<OrbMode>

    @get:StringRes
    val contentDescription: Int
    fun onTap(actions: HomeActions)
    fun onHoldStart(actions: HomeActions)
    fun onHoldEnd(cancelled: Boolean)

    /** The finger during a hold, in root coordinates; the first call is where it landed. */
    fun onHoldMove(position: Offset) = Unit

    /** Drawn over all of Home, above everything else. The default draws nothing. */
    @Composable
    fun Overlay(modifier: Modifier) = Unit
}

/**
 * The default orb opens search with the keyboard, on tap and on hold (which is also
 * the Wispr Flow path). It breathes for 3 seconds when Home appears, then rests.
 */
object SearchOrbController : OrbController {
    override val mode: StateFlow<OrbMode> = MutableStateFlow(OrbMode.Idle).asStateFlow()
    override val contentDescription: Int = R.string.home_orb_search

    override fun onTap(actions: HomeActions) = actions.openSearch(keyboard = true)
    override fun onHoldStart(actions: HomeActions) = actions.openSearch(keyboard = true)
    override fun onHoldEnd(cancelled: Boolean) = Unit
}
