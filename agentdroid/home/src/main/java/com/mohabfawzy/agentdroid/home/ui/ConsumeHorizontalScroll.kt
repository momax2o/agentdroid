package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * Put on a widget stack's outer box with `Modifier.nestedScroll`. A stack
 * "consumes the swipe within its bounds" (spec 7): when the inner pager is at
 * its first or last widget, the horizontal scroll and fling it cannot use are
 * taken here, so they never reach the Home pager and change the page.
 *
 * Only the horizontal part is taken. Vertical scroll still reaches Today's
 * column. A stack of one has no inner pager, so it must not apply this at all
 * (F21), or it would swallow every page swipe that starts on it.
 */
object ConsumeHorizontalScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(available.x, 0f)
}
