package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.ChatState
import com.mohabfawzy.agentdroid.ai.model.ChatTurn
import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatCallbacks(
    val onInputChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onStop: () -> Unit,
    val onMic: () -> Unit,
    val onClose: () -> Unit,
    val onNewChat: () -> Unit,
    /** [turnId] is null for the banner. */
    val onErrorAction: (turnId: String?, action: AiAction) -> Unit,
    val onToggleStep: (turnId: String, toolUseId: String, checked: Boolean) -> Unit,
    val onConfirmPlan: (turnId: String) -> Unit,
    val onCancelPlan: (turnId: String) -> Unit,
    val onOpenStep: (turnId: String, toolUseId: String) -> Unit,
)

private sealed interface ChatItem {
    val key: String

    data class Separator(override val key: String, val millis: Long) : ChatItem
    data class Turn(val turn: ChatTurn) : ChatItem {
        override val key: String get() = turn.id
    }
}

/** The content of the Claude sheet: header, transcript, banner and input bar. */
@Composable
fun ChatContent(
    state: ChatState,
    input: String,
    listening: ListeningState?,
    banner: AiError?,
    canCall: Boolean,
    callbacks: ChatCallbacks,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val typography = GlassTheme.typography
    val items = remember(state.conversations) {
        buildList {
            val last = state.conversations.lastIndex
            state.conversations.forEachIndexed { i, c ->
                if (c.turns.isEmpty()) return@forEachIndexed
                if (i != last) add(ChatItem.Separator("sep-${c.id}", c.turns.first().atMillis))
                c.turns.forEach { add(ChatItem.Turn(it)) }
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(items.size) { if (items.isNotEmpty()) listState.scrollToItem(items.lastIndex) }

    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(stringResource(R.string.ai_chat_title), style = typography.label, modifier = Modifier.weight(1f))
            GlassChip(stringResource(R.string.ai_action_new_chat), selected = false, onClick = callbacks.onNewChat)
            GlassIconButton(GlassIcons.Close, stringResource(R.string.ai_chat_close), callbacks.onClose)
        }

        if (items.isEmpty()) {
            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasicText(stringResource(R.string.ai_chat_empty), style = typography.greeting)
                BasicText(stringResource(R.string.ai_chat_privacy), style = typography.meta)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(items, key = { it.key }) { item ->
                    when (item) {
                        is ChatItem.Separator -> BasicText(
                            stringResource(R.string.ai_chat_earlier, shortDate(item.millis)),
                            style = typography.meta,
                            modifier = Modifier.fillMaxWidth(),
                            // Centered rule-less divider text.
                        )
                        is ChatItem.Turn -> TurnItem(item.turn, canCall, callbacks)
                    }
                }
            }
        }

        if (banner != null) {
            AiErrorLine(banner, { callbacks.onErrorAction(null, it) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        InputBar(state.busy, input, listening, callbacks, focusRequester)
    }
}

@Composable
private fun shortDate(millis: Long): String {
    val locale: Locale = LocalConfiguration.current.locales[0]
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "d MMM")
    return SimpleDateFormat(pattern, locale).format(Date(millis))
}

@Composable
private fun TurnItem(turn: ChatTurn, canCall: Boolean, callbacks: ChatCallbacks) {
    val typography = GlassTheme.typography
    val colors = GlassTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (turn.viaVoice) BasicText(stringResource(R.string.ai_chat_heard), style = typography.label)
            BasicText(
                if (turn.viaVoice) "“${turn.userText}”" else turn.userText,
                style = typography.body.copy(textAlign = TextAlign.End),
            )
        }
        when {
            turn.answer.isNotEmpty() -> BasicText(turn.answer, style = typography.body)
            turn.status == TurnStatus.Streaming ->
                BasicText(stringResource(R.string.ai_chat_thinking), style = typography.body.copy(color = colors.textSecondary))
        }
        if (turn.planPhase != PlanPhase.None && turn.plan.isNotEmpty()) {
            PlanCard(
                rows = turn.plan,
                phase = turn.planPhase,
                canCall = canCall,
                onToggle = { id, on -> callbacks.onToggleStep(turn.id, id, on) },
                onConfirm = { callbacks.onConfirmPlan(turn.id) },
                onCancel = { callbacks.onCancelPlan(turn.id) },
                onOpenStep = { callbacks.onOpenStep(turn.id, it) },
            )
        }
        val error = turn.error ?: when (turn.status) {
            TurnStatus.Refused -> AiError.Refused
            TurnStatus.CutShort -> AiError.CutShort
            else -> null
        }
        when {
            error != null -> AiErrorLine(error, { callbacks.onErrorAction(turn.id, it) })
            turn.status == TurnStatus.Stopped -> {
                BasicText(stringResource(R.string.ai_chat_stopped), style = typography.meta)
                GlassButton(
                    stringResource(R.string.ai_action_retry),
                    onClick = { callbacks.onErrorAction(turn.id, AiAction.Retry) },
                    style = GlassButtonStyle.Secondary,
                )
            }
            turn.status == TurnStatus.Failed ->
                BasicText(stringResource(R.string.ai_chat_stopped), style = typography.meta)
        }
    }
}

@Composable
private fun InputBar(
    busy: Boolean,
    input: String,
    listening: ListeningState?,
    callbacks: ChatCallbacks,
    focusRequester: FocusRequester,
) {
    val hint = when (listening) {
        is ListeningState.Listening -> listening.partial.ifBlank { stringResource(R.string.ai_chat_input_hint) }
        ListeningState.Finishing -> stringResource(R.string.ai_listening_finishing)
        null -> stringResource(R.string.ai_chat_input_hint)
    }
    val canSend = input.isNotBlank()
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassTextField(
            value = input,
            onValueChange = callbacks.onInputChange,
            placeholder = hint,
            modifier = Modifier.weight(1f),
            imeAction = ImeAction.Send,
            onImeAction = { if (!busy && canSend) callbacks.onSend() },
            focusRequester = focusRequester,
        )
        if (listening != null) {
            GlassIconButton(GlassIcons.Stop, stringResource(R.string.ai_chat_mic_stop), callbacks.onMic)
        } else {
            GlassIconButton(GlassIcons.Mic, stringResource(R.string.ai_chat_mic), callbacks.onMic)
        }
        if (busy) {
            GlassIconButton(GlassIcons.Stop, stringResource(R.string.ai_chat_stop), callbacks.onStop)
        } else {
            GlassIconButton(GlassIcons.Send, stringResource(R.string.ai_chat_send), callbacks.onSend, enabled = canSend, mirrorInRtl = true)
        }
    }
}
