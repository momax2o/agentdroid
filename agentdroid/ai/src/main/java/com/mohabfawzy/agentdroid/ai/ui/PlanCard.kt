package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.isSilent
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** What Claude wants the phone to do. Nothing runs until the owner taps "Do N things". */
@Composable
fun PlanCard(
    rows: List<PlanRow>,
    phase: PlanPhase,
    canCall: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onOpenStep: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (phase == PlanPhase.None) return
    val typography = GlassTheme.typography
    GlassCard(modifier.fillMaxWidth()) {
        BasicText(stringResource(R.string.ai_plan_label), style = typography.label)
        when (phase) {
            PlanPhase.NotRun -> MetaLine(stringResource(R.string.ai_plan_not_run))
            PlanPhase.Cancelled -> MetaLine(stringResource(R.string.ai_plan_cancelled))
            else -> {
                for (row in rows) {
                    PlanRowItem(row, phase, canCall, onToggle, onOpenStep)
                }
                if (phase == PlanPhase.Proposed) {
                    val count = rows.count { it.checked && it.step !is PlanStep.Unresolved }
                    Spacer(Modifier.size(8.dp))
                    BasicText(stringResource(R.string.ai_plan_hint), style = typography.meta)
                    Spacer(Modifier.size(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        GlassButton(
                            stringResource(R.string.ai_plan_cancel),
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            style = GlassButtonStyle.Secondary,
                        )
                        GlassButton(
                            pluralStringResource(R.plurals.ai_plan_do, count, count),
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                            enabled = count > 0,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaLine(text: String) {
    BasicText(text, style = GlassTheme.typography.meta, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PlanRowItem(
    row: PlanRow,
    phase: PlanPhase,
    canCall: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onOpenStep: (String) -> Unit,
) {
    val step = row.step
    val id = step.toolUseId
    val typography = GlassTheme.typography
    val colors = GlassTheme.colors
    val detail = stepDetail(step)
    val note = stepNote(step, canCall)
    val unresolved = step is PlanStep.Unresolved
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    val showDetail = detail != null && (expanded || step is PlanStep.Message)

    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(enabled = detail != null && step !is PlanStep.Message) { expanded = !expanded }
            .padding(top = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (phase == PlanPhase.Proposed) {
            PlanCheckbox(checked = row.checked && !unresolved, enabled = !unresolved, tag = "plan-check-$id") { onToggle(id, it) }
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp, horizontal = if (phase == PlanPhase.Proposed) 4.dp else 0.dp)) {
            BasicText(stepTitle(step), style = typography.bodyStrong)
            if (showDetail) BasicText(detail, style = typography.body.copy(color = colors.textSecondary))
            if (note != null && !unresolved) BasicText(note, style = typography.meta)
        }
        if (phase == PlanPhase.Ran) {
            Spacer(Modifier.width(12.dp))
            if (row.outcome == StepOutcome.NotOpenedYet) {
                GlassButton(stringResource(R.string.ai_outcome_open), onClick = { onOpenStep(id) }, style = GlassButtonStyle.Secondary)
            } else {
                BasicText(
                    outcomeWord(row),
                    style = typography.meta.copy(color = colors.textSecondary),
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun outcomeWord(row: PlanRow): String = when (row.outcome) {
    // An alarm or timer only starts an intent: it is "Sent to Clock", never "Done".
    StepOutcome.Done ->
        stringResource(if (row.step.isSilent) R.string.ai_outcome_sent_to_clock else R.string.ai_outcome_done)
    StepOutcome.Opened -> stringResource(R.string.ai_outcome_opened)
    StepOutcome.NotOpenedYet -> stringResource(R.string.ai_outcome_open)
    StepOutcome.Failed -> stringResource(R.string.ai_outcome_failed)
    StepOutcome.Skipped, null -> stringResource(R.string.ai_outcome_skipped)
}

/** A 48dp tick box. Glass has none, so this is built from its tokens. */
@Composable
private fun PlanCheckbox(checked: Boolean, enabled: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    val colors = GlassTheme.colors
    val shape = GlassTheme.shapes.inner
    Box(
        Modifier
            .size(GlassTheme.spacing.touchTarget)
            .testTag(tag)
            .alpha(if (enabled) 1f else 0.38f)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(shape)
                .background(if (checked) colors.actionFill else androidx.compose.ui.graphics.Color.Transparent)
                .then(if (checked) Modifier else Modifier.border(1.5.dp, colors.outlineStrong, shape)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Image(
                    painter = painterResource(GlassIcons.Check),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(colors.onActionFill),
                )
            }
        }
    }
}
