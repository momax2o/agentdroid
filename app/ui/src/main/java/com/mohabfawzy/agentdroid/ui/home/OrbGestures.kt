package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull

/** How far down, from where the finger landed, a hold must be released to cancel it. */
private val CancelDrag = 96.dp

private enum class FirstPhase { Tap, Moved, Cancelled }

/**
 * The orb's gesture: a tap, or a hold that listens.
 *
 * - Up before the long press timeout: [onTap].
 * - At the timeout: a LongPress haptic and [onHoldStart]. From then on every change is
 *   consumed, so a parent that scrolls or drags never sees the finger. Up calls
 *   [onHoldEnd] with `cancelled = true` when the finger ended 96dp or more below where it
 *   landed (a drag down cancels), otherwise false.
 * - During the hold, [onHoldMove] gets the finger's position in root coordinates: once where it
 *   landed, then on every move. A parent can match it against what is drawn over the orb.
 * - A cancelled pointer (or an up that someone else consumed), or the modifier leaving the tree, during a hold calls
 *   [onHoldEnd] with `cancelled = true`.
 * - A move past the touch slop before the timeout is neither tap nor hold: the gesture is
 *   left to the parent.
 */
fun Modifier.orbGestures(
    onTap: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: (cancelled: Boolean) -> Unit,
    onHoldMove: (rootPosition: Offset) -> Unit = {},
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    val move by rememberUpdatedState(onHoldMove)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptics = LocalHapticFeedback.current
    val hapticsNow by rememberUpdatedState(haptics)
    onGloballyPositioned { coordinates = it }.pointerInput(Unit) {
        // Falls back to the orb's own coordinates before it has been placed.
        fun root(local: Offset) = coordinates?.takeIf { it.isAttached }?.localToRoot(local) ?: local
        val cancelDragPx = CancelDrag.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val phase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var result = FirstPhase.Cancelled
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || change.isConsumed) {
                        result = FirstPhase.Cancelled
                        break
                    }
                    if (!change.pressed) {
                        change.consume()
                        result = FirstPhase.Tap
                        break
                    }
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        result = FirstPhase.Moved
                        break
                    }
                }
                result
            }
            when (phase) {
                FirstPhase.Tap -> tap()
                FirstPhase.Moved, FirstPhase.Cancelled -> Unit
                null -> {
                    hapticsNow.performHapticFeedback(HapticFeedbackType.LongPress)
                    start()
                    move(root(down.position))
                    var finished = false
                    try {
                        while (!finished) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            // An up that was already consumed is a cancelled pointer (Compose sends one on a system cancel).
                            val takenAway = change?.isConsumed == true
                            event.changes.forEach { it.consume() }
                            if (change == null) {
                                finished = true
                                end(true)
                            } else if (!change.pressed) {
                                finished = true
                                end(takenAway || (change.position.y - down.position.y) >= cancelDragPx)
                            } else if (change.position != change.previousPosition) {
                                move(root(change.position))
                            }
                        }
                    } finally {
                        // Pointer cancelled, or the modifier left the tree, mid hold.
                        if (!finished) end(true)
                    }
                }
            }
        }
    }
}
