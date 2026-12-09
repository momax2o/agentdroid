package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import com.mohabfawzy.agentdroid.data.AskTarget
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.glass.orb.DotOrb
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.orb.OrbSize
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** How far above where the finger landed the centre of the chip row sits. */
private val PICKER_ABOVE = 188.dp

sealed interface ListeningState {
    data class Listening(val partial: String) : ListeningState
    data object Finishing : ListeningState
}

/** A dimmed full-screen scrim with the live orb, the words heard so far and how to finish. */
@Composable
fun ListeningOverlay(
    state: ListeningState,
    modifier: Modifier = Modifier,
    picker: TargetPicker? = null,
    onChipBounds: (AskTarget, Rect) -> Unit = { _, _ -> },
) {
    val typography = GlassTheme.typography
    val colors = GlassTheme.colors
    Box(
        modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            // The scrim swallows taps so nothing underneath can be pressed while listening.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            BasicText(stringResource(R.string.ai_listening_label), style = typography.label)
            DotOrb(contentDescription = null, size = OrbSize.Large, mode = OrbMode.Listening)
            val text = when (state) {
                is ListeningState.Listening -> state.partial.takeIf { it.isNotBlank() }?.let { "“$it”" }
                ListeningState.Finishing -> stringResource(R.string.ai_listening_finishing)
            }
            if (text != null) {
                BasicText(text, style = typography.greeting.copy(textAlign = TextAlign.Center, color = colors.textPrimary))
            }
        }
        // The apps to slide onto, above where the finger landed on the orb. Gone once the hold is released.
        if (picker != null && state is ListeningState.Listening) {
            val anchorY = picker.anchor?.y
            val rowModifier = if (anchorY != null) {
                val above = with(LocalDensity.current) { PICKER_ABOVE.toPx() }
                Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (anchorY - above).roundToInt()) }
            } else {
                Modifier.align(Alignment.BottomCenter).padding(bottom = PICKER_ABOVE - 28.dp)
            }
            val haptics = LocalHapticFeedback.current
            // A tick each time the finger moves onto a different chip (not on the first frame).
            var seen by remember { mutableIntStateOf(picker.highlighted) }
            LaunchedEffect(picker.highlighted) {
                if (picker.highlighted != seen) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                seen = picker.highlighted
            }
            TargetChipRow(picker, onChipBounds, rowModifier)
        }
        BasicText(
            stringResource(R.string.ai_listening_hint),
            style = typography.meta.copy(textAlign = TextAlign.Center, color = colors.textSecondary),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 48.dp),
        )
    }
}
