package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.api.ConnectionTestResult
import com.mohabfawzy.agentdroid.ai.api.ModelCatalog
import com.mohabfawzy.agentdroid.ai.chat.UsageSummary
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
import com.mohabfawzy.agentdroid.data.SpeechLanguage
import com.mohabfawzy.agentdroid.data.VoiceInput
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import java.text.NumberFormat
import java.util.Locale

const val PasteKeyTag = "ai-settings-paste"
const val RemoveKeyTag = "ai-settings-remove"
const val TestConnectionTag = "ai-settings-test"
const val TestResultTag = "ai-settings-test-result"
const val ClearHistoryTag = "ai-settings-clear"
const val ArtifactsSignInTag = "ai-settings-artifacts-sign-in"
const val ArtifactsSignOutTag = "ai-settings-artifacts-sign-out"
fun targetRowTag(target: AskTarget) = "ai-settings-target-${target.name}"
fun modelRowTag(id: String) = "ai-settings-model-$id"

sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Done(val result: ConnectionTestResult) : TestState
}

/** A pasted key is waiting for the owner to agree to replace the saved one. Last four characters only. */
data class ReplacePrompt(val oldLastFour: String, val newLastFour: String)

data class AiSettingsState(
    val keyLastFour: String?,
    val settings: AiSettings,
    val usage: UsageSummary,
    val test: TestState,
    val replacePrompt: ReplacePrompt? = null,
    /** A key is stored but can't be read now (the phone is locked). */
    val keyLocked: Boolean = false,
    /** The app targets that are not on this phone. */
    val notInstalled: Set<AskTarget> = emptySet(),
    /** claude.ai has a session on this phone (the cookie's name is checked, never its value). */
    val artifactsSignedIn: Boolean = false,
)

data class AiSettingsCallbacks(
    val onPasteKey: () -> Unit,
    val onRemoveKey: () -> Unit,
    val onTest: () -> Unit,
    val onModel: (String) -> Unit,
    val onDefaultTarget: (AskTarget) -> Unit = {},
    val onVoiceInput: (VoiceInput) -> Unit,
    val onLanguage: (SpeechLanguage) -> Unit,
    val onSpeak: (Boolean) -> Unit,
    val onClearHistory: () -> Unit,
    val onBack: () -> Unit,
    val onConfirmReplace: () -> Unit = {},
    val onDismissReplace: () -> Unit = {},
    val onArtifactsSignIn: () -> Unit = {},
    val onArtifactsSignOut: () -> Unit = {},
)

/** The Claude settings: one card per section in a scrolling column. The key is never an editable field. */
@Composable
fun AiSettingsContent(state: AiSettingsState, callbacks: AiSettingsCallbacks, modifier: Modifier = Modifier) {
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTheme.colors.wallpaperBase)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                stringResource(R.string.ai_settings_title),
                style = GlassTheme.typography.pageTitle,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            GlassIconButton(GlassIcons.Close, stringResource(R.string.ai_chat_close), callbacks.onBack)
        }

        DefaultTargetCard(state, callbacks)
        BasicText(stringResource(R.string.ai_target_hint), style = GlassTheme.typography.meta)
        KeyCard(state, callbacks, onRemove = { confirmRemove = true })
        ArtifactsCard(state, callbacks)
        TestCard(state.test, callbacks.onTest)
        ModelCard(state.settings.model, callbacks.onModel)
        VoiceCard(state.settings, callbacks)
        UsageCard(state.usage)
        GlassCard(Modifier.fillMaxWidth()) {
            GlassButton(
                stringResource(R.string.ai_settings_clear),
                onClick = { confirmClear = true },
                // Outlined, never red: red is only for "needs you".
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(ClearHistoryTag),
            )
        }
        BasicText(stringResource(R.string.ai_chat_privacy), style = GlassTheme.typography.meta)
        BasicText(stringResource(R.string.ai_settings_privacy_local), style = GlassTheme.typography.meta)
    }

    if (confirmRemove) {
        ConfirmDialog(
            message = stringResource(R.string.ai_settings_key_remove_confirm),
            confirmLabel = stringResource(R.string.ai_dialog_remove),
            danger = true,
            onConfirm = { confirmRemove = false; callbacks.onRemoveKey() },
            onDismiss = { confirmRemove = false },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            message = stringResource(R.string.ai_settings_clear_confirm),
            confirmLabel = stringResource(R.string.ai_dialog_delete),
            danger = true,
            onConfirm = { confirmClear = false; callbacks.onClearHistory() },
            onDismiss = { confirmClear = false },
        )
    }
    state.replacePrompt?.let { prompt ->
        ConfirmDialog(
            message = stringResource(R.string.ai_settings_key_replace_confirm, prompt.oldLastFour, prompt.newLastFour),
            confirmLabel = stringResource(R.string.ai_dialog_replace),
            danger = false,
            onConfirm = callbacks.onConfirmReplace,
            onDismiss = callbacks.onDismissReplace,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    BasicText(text, style = GlassTheme.typography.title, modifier = Modifier.semantics { heading() })
}

private fun AskTarget.noteRes(): Int = when (this) {
    AskTarget.Agentdroid -> R.string.ai_target_agentdroid_note
    AskTarget.ClaudeApp -> R.string.ai_target_claude_note
    AskTarget.ChatGpt -> R.string.ai_target_chatgpt_note
    AskTarget.MausBot -> R.string.ai_target_mausbot_note
}

@Composable
private fun DefaultTargetCard(state: AiSettingsState, callbacks: AiSettingsCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.ai_settings_backend))
        for (target in AskTarget.entries) {
            // Not installed can still be picked: the orb then says so when it is used.
            val missing = target in state.notInstalled
            RadioRow(
                label = stringResource(target.labelRes),
                note = stringResource(if (missing) R.string.ai_target_not_installed else target.noteRes()),
                selected = state.settings.defaultTarget == target,
                onSelect = { callbacks.onDefaultTarget(target) },
                modifier = Modifier.testTag(targetRowTag(target)),
            )
        }
    }
}

@Composable
private fun KeyCard(state: AiSettingsState, callbacks: AiSettingsCallbacks, onRemove: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionTitle(stringResource(R.string.ai_settings_key))
            val line = when {
                state.keyLastFour != null -> stringResource(R.string.ai_settings_key_set, state.keyLastFour)
                state.keyLocked -> stringResource(R.string.ai_settings_key_locked)
                else -> stringResource(R.string.ai_settings_key_none)
            }
            BasicText(line, style = GlassTheme.typography.body)
            GlassButton(
                stringResource(R.string.ai_settings_key_paste),
                onClick = callbacks.onPasteKey,
                modifier = Modifier.fillMaxWidth().testTag(PasteKeyTag),
            )
            // Always reachable: it is the way out of a failed save or a broken Keystore alias.
            GlassButton(
                stringResource(R.string.ai_settings_key_remove),
                onClick = onRemove,
                // Outlined, never red: red is only for "needs you". The confirm dialog guards it.
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth().testTag(RemoveKeyTag),
            )
        }
    }
}

/** Sign in to claude.ai for the Artifacts page. Sign-in itself happens in its own screen, never here. */
@Composable
private fun ArtifactsCard(state: AiSettingsState, callbacks: AiSettingsCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionTitle(stringResource(R.string.ai_settings_artifacts))
            BasicText(stringResource(R.string.ai_settings_artifacts_body), style = GlassTheme.typography.meta)
            val line = if (state.artifactsSignedIn) {
                stringResource(R.string.ai_settings_artifacts_signed_in)
            } else {
                stringResource(R.string.ai_settings_artifacts_signed_out)
            }
            BasicText(line, style = GlassTheme.typography.body)
            if (state.artifactsSignedIn) {
                GlassButton(
                    stringResource(R.string.ai_settings_artifacts_sign_out),
                    onClick = callbacks.onArtifactsSignOut,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth().testTag(ArtifactsSignOutTag),
                )
            } else {
                GlassButton(
                    stringResource(R.string.ai_settings_artifacts_sign_in),
                    onClick = callbacks.onArtifactsSignIn,
                    modifier = Modifier.fillMaxWidth().testTag(ArtifactsSignInTag),
                )
            }
        }
    }
}

@Composable
private fun TestCard(test: TestState, onTest: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(
                stringResource(R.string.ai_settings_test),
                onClick = onTest,
                style = GlassButtonStyle.Secondary,
                enabled = test !is TestState.Running,
                modifier = Modifier.fillMaxWidth().testTag(TestConnectionTag),
            )
            when (test) {
                TestState.Idle -> Unit
                TestState.Running -> BasicText(stringResource(R.string.ai_settings_test_running), style = GlassTheme.typography.body)
                is TestState.Done -> Box(Modifier.testTag(TestResultTag)) {
                    when (val result = test.result) {
                        is ConnectionTestResult.Ok -> BasicText(okLine(result), style = GlassTheme.typography.body)
                        is ConnectionTestResult.Failed -> AiErrorLine(result.error, { action ->
                            if (action == AiAction.Retry || action == AiAction.TryAgain) onTest()
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun okLine(ok: ConnectionTestResult.Ok): String {
    val info = ModelCatalog.find(ok.model)
    val name = info?.let { stringResource(it.label).substringBefore(" ·") } ?: ok.model
    val total = seconds(ok.totalMillis)
    val first = ok.firstTextMillis
    return if (first != null) {
        stringResource(R.string.ai_settings_test_ok, name, seconds(first), total)
    } else {
        stringResource(R.string.ai_settings_test_ok_no_first, name, total)
    }
}

private fun seconds(millis: Long): String = String.format(Locale.getDefault(), "%.1f", millis / 1000.0)

@Composable
private fun ModelCard(selected: String, onModel: (String) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.ai_settings_model))
        for (info in ModelCatalog.all) {
            RadioRow(
                label = stringResource(info.label),
                note = if (info.id == ModelCatalog.DEFAULT) stringResource(R.string.ai_model_default_mark) else null,
                selected = info.id == selected,
                onSelect = { onModel(info.id) },
                modifier = Modifier.testTag(modelRowTag(info.id)),
            )
        }
    }
}

@Composable
private fun VoiceCard(settings: AiSettings, callbacks: AiSettingsCallbacks) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.ai_settings_voice))
        RadioRow(stringResource(R.string.ai_voice_on_device), null, settings.voiceInput == VoiceInput.OnDevice, { callbacks.onVoiceInput(VoiceInput.OnDevice) })
        RadioRow(stringResource(R.string.ai_voice_wispr), null, settings.voiceInput == VoiceInput.WisprFlow, { callbacks.onVoiceInput(VoiceInput.WisprFlow) })
        Box(Modifier.padding(top = 8.dp)) { SectionTitle(stringResource(R.string.ai_settings_language)) }
        RadioRow(stringResource(R.string.ai_lang_auto), null, settings.speechLanguage == SpeechLanguage.Auto, { callbacks.onLanguage(SpeechLanguage.Auto) })
        RadioRow(stringResource(R.string.ai_lang_en), null, settings.speechLanguage == SpeechLanguage.English, { callbacks.onLanguage(SpeechLanguage.English) })
        RadioRow(stringResource(R.string.ai_lang_ar), null, settings.speechLanguage == SpeechLanguage.ArabicEgypt, { callbacks.onLanguage(SpeechLanguage.ArabicEgypt) })
        SwitchRow(stringResource(R.string.ai_settings_speak), settings.speakAnswers, callbacks.onSpeak)
    }
}

@Composable
private fun UsageCard(usage: UsageSummary) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.ai_settings_usage))
            val tokens = NumberFormat.getIntegerInstance().format(usage.tokens)
            val cost = String.format(Locale.US, "$%.2f", usage.costUsd)
            val res = if (usage.unpriced) R.string.ai_settings_usage_unpriced else R.string.ai_settings_usage_line
            BasicText(stringResource(res, "Claude", tokens, cost), style = GlassTheme.typography.body)
        }
    }
}

@Composable
private fun RadioRow(label: String, note: String?, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = GlassTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).border(2.dp, colors.outlineStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(colors.actionFill))
        }
        Column(Modifier.weight(1f)) {
            BasicText(label, style = GlassTheme.typography.body)
            if (note != null) BasicText(note, style = GlassTheme.typography.meta)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = GlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, style = GlassTheme.typography.body, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(CircleShape)
                .background(if (checked) colors.actionFill else colors.fieldFill)
                .border(1.dp, colors.outlineStrong, CircleShape),
        ) {
            Box(
                Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(4.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (checked) colors.onActionFill else colors.textSecondary),
            )
        }
    }
}

@Composable
private fun ConfirmDialog(message: String, confirmLabel: String, danger: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasicText(message, style = GlassTheme.typography.body)
                GlassButton(
                    confirmLabel,
                    onClick = onConfirm,
                    // A destructive confirm stays emphasised (white), not red.
                    style = GlassButtonStyle.Primary,
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassButton(
                    stringResource(R.string.ai_dialog_cancel),
                    onClick = onDismiss,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
