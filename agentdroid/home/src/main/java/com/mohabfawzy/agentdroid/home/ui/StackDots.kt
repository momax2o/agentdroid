package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** Test tag of the whole 48dp-tall dots row (the tap target). */
const val StackDotsTag = "stack_dots"

/** Test tag of every inactive dot. */
const val StackDotTag = "stack_dot"

/** Test tag of the active dot (the 20x6dp pill). */
const val StackDotActiveTag = "stack_dot_active"

private val DotColor = Color.White.copy(alpha = 0.35f)

/**
 * The dots under a widget stack (R18): 6dp dots, the active one a 20x6dp
 * `textPrimary` pill, centred in a full-width 48dp-tall row. Draws nothing
 * when [count] is below 2, since a stack of one has nothing to step to.
 *
 * The whole row is the tap target: [onStep] fires on a tap (F23: the tap
 * alternative to swiping) and [onLongPress] on a long-press (the stack menu).
 * The row has no semantics of its own: the stack itself reads "Widget 2 of 3"
 * and offers Next, Previous and Stack options as custom actions. Dots flow
 * with the layout direction, so they mirror in right-to-left. Nothing animates.
 */
@Composable
fun StackDots(
    count: Int,
    current: Int,
    modifier: Modifier = Modifier,
    onStep: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    if (count < 2) return
    val active = GlassTheme.colors.textPrimary
    val at = current.coerceIn(0, count - 1)
    val step by rememberUpdatedState(onStep)
    val longPress by rememberUpdatedState(onLongPress)
    val tappable = if (onStep != null || onLongPress != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = { longPress?.invoke() },
                onTap = { step?.invoke() },
            )
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag(StackDotsTag)
            .then(tappable),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until count) {
                val isActive = i == at
                Box(
                    Modifier
                        .size(width = if (isActive) 20.dp else 6.dp, height = 6.dp)
                        .background(if (isActive) active else DotColor, CircleShape)
                        .testTag(if (isActive) StackDotActiveTag else StackDotTag),
                )
            }
        }
    }
}
