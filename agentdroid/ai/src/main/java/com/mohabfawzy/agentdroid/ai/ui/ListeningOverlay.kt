package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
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

sealed interface ListeningState {
    data class Listening(val partial: String) : ListeningState
    data object Finishing : ListeningState
}

/** A dimmed full-screen scrim with the live orb, the words heard so far and how to finish. */
@Composable
fun ListeningOverlay(state: ListeningState, modifier: Modifier = Modifier) {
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
        BasicText(
            stringResource(R.string.ai_listening_hint),
            style = typography.meta.copy(textAlign = TextAlign.Center, color = colors.textSecondary),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 48.dp),
        )
    }
}
