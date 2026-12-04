package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Home's empty-space gestures: long press and double tap where nothing else is.
 *
 * The detector listens in [PointerEventPass.Final], after every child has had
 * the event. A gesture is dropped as soon as any of its changes is consumed (an
 * icon, a widget, a button took it) or it moves past the touch slop (a scroll or
 * a page swipe). It also only starts where [isEmptyAt] says the down landed on
 * empty space.
 *
 * - Held for the long-press timeout: [onLongPress].
 * - Two taps within the double-tap timeout: [onDoubleTap].
 * - A single tap: [onTap], if given (Home forwards it to the wallpaper).
 *
 * Nothing is consumed, so a page swipe that starts here still reaches the pager.
 */
fun Modifier.homeEmptySpaceGestures(
    isEmptyAt: (Offset) -> Boolean,
    onLongPress: () -> Unit,
    onDoubleTap: () -> Unit,
    onTap: ((Offset) -> Unit)? = null,
): Modifier = composed {
    val emptyAt by rememberUpdatedState(isEmptyAt)
    val longPress by rememberUpdatedState(onLongPress)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val tap by rememberUpdatedState(onTap)
    pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            if (down.isConsumed || !emptyAt(down.position)) return@awaitEachGesture

            val first = withTimeoutOrNull(longPressTimeout) { awaitCleanUp(down, slop) }
            when (first) {
                null -> {
                    // Still held, untouched by anything else: a long press.
                    longPress()
                    return@awaitEachGesture
                }
                Release.Cancelled -> return@awaitEachGesture
                Release.Up -> Unit
            }

            val second = withTimeoutOrNull(doubleTapTimeout) {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            }
            if (second == null) {
                tap?.invoke(down.position)
                return@awaitEachGesture
            }
            if (second.isConsumed || !emptyAt(second.position)) return@awaitEachGesture
            val secondUp = withTimeoutOrNull(longPressTimeout) { awaitCleanUp(second, slop) }
            if (secondUp == Release.Up) doubleTap()
        }
    }
}

private sealed interface Release {
    data object Up : Release
    data object Cancelled : Release
}

/**
 * Waits in the Final pass for [down]'s pointer to lift. Cancelled if anything
 * consumes a change, another finger comes down, or the pointer moves past
 * [slop] from where it went down.
 */
private suspend fun AwaitPointerEventScope.awaitCleanUp(down: PointerInputChange, slop: Float): Release {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        if (event.changes.any { it.isConsumed }) return Release.Cancelled
        if (event.changes.any { it.id != down.id && it.pressed }) return Release.Cancelled
        val change = event.changes.firstOrNull { it.id == down.id } ?: return Release.Cancelled
        if (!change.pressed) return Release.Up
        if ((change.position - down.position).getDistance() > slop) return Release.Cancelled
    }
}
