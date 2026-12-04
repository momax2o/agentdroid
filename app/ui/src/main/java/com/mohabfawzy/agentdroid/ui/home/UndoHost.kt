package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.home.ui.UndoToast
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Shows the [UndoToast] for [queue]'s current offer, above the dock on every
 * page and in or out of edit mode, and ends the hold when its time is up.
 *
 * One effect per offer, keyed by the offer's ID: it sleeps until the offer's
 * expiry and then asks the queue to [UndoQueue.expire] it. Nothing ticks and
 * nothing polls, so a Home with no offer does no work here at all. What the
 * queue does at expiry (commit, or drop when [UndoQueue]'s `canCommit` says
 * Home is not resumed or the phone is locked) is the queue's business.
 *
 * Expiring takes the offer out of the queue, which removes the toast and with
 * it this effect, so the commit runs non-cancellable: it must finish.
 */
@Composable
internal fun BoxScope.UndoHost(
    bottomClearance: Dp,
    modifier: Modifier = Modifier,
    queue: UndoQueue = LocalUndoQueue.current,
    now: () -> Long = System::currentTimeMillis,
) {
    val pending by queue.current.collectAsState()
    val offer = pending ?: return
    LaunchedEffect(offer.id) {
        delay((offer.expiresAtMillis - now()).coerceAtLeast(0L))
        withContext(NonCancellable) { queue.expire(offer.id) }
    }
    UndoToast(
        text = offer.label,
        onUndo = { queue.undo(offer.id) },
        modifier = modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = bottomClearance + 8.dp),
    )
}
