package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.actions
import com.mohabfawzy.agentdroid.ai.model.messageRes
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

private fun AiAction.labelRes(): Int = when (this) {
    AiAction.Retry -> R.string.ai_action_retry
    AiAction.OpenSettings -> R.string.ai_action_settings
    AiAction.TypeInstead -> R.string.ai_action_type
    AiAction.TryAgain -> R.string.ai_action_try_again
    AiAction.Allow -> R.string.ai_action_allow
    AiAction.Download -> R.string.ai_action_download
    AiAction.NewChat -> R.string.ai_action_new_chat
}

/**
 * One error: the Alert icon and a white sentence, then its actions. Errors are never red;
 * red means only "this needs you".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiErrorLine(error: AiError, onAction: (AiAction) -> Unit, modifier: Modifier = Modifier) {
    val colors = GlassTheme.colors
    val message = error.messageRes()
    val text = stringResource(message.res, *message.args.toTypedArray())
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Image(
                painter = painterResource(GlassIcons.Alert),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
            BasicText(text, style = GlassTheme.typography.body.copy(color = colors.textPrimary), modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (action in error.actions()) {
                GlassButton(stringResource(action.labelRes()), onClick = { onAction(action) }, style = GlassButtonStyle.Secondary)
            }
        }
    }
}
