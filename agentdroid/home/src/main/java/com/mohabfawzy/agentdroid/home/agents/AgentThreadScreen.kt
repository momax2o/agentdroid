package com.mohabfawzy.agentdroid.home.agents

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.AgentSummary
import com.mohabfawzy.agentdroid.home.seams.AgentThread
import com.mohabfawzy.agentdroid.home.seams.Approval
import com.mohabfawzy.agentdroid.home.seams.ThreadEntry

/** Test tags. */
const val ApprovalCardTag = "approval_card"
const val ApprovalAllowTag = "approval_allow"
const val ApprovalDenyTag = "approval_deny"
const val ThreadStopTag = "thread_stop"

private val ThreadSidePadding = 20.dp

/**
 * One agent's thread: the log (messages and steps) and how long it worked, then, pinned above the
 * reply bar, the approval card when the agent is waiting on one, then the reply bar and the red
 * Stop button, 16dp below it, with a confirm step.
 *
 * [onAnswer] and [onReply] fire when the user taps; holding them out for the Undo window is the
 * caller's business (see [AgentsPage]). [onStop] fires only after the confirm. Back (the button and
 * the system gesture) calls [onBack].
 */
@Composable
fun AgentThreadScreen(
    thread: AgentThread,
    onReply: (String) -> Unit,
    onAnswer: (allow: Boolean) -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    notice: String? = null,
    onDismissNotice: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    var confirmStop by remember { mutableStateOf(false) }
    val agent = thread.agent
    val worked = thread.workedForMillis
    val listState = rememberLazyListState()
    val itemCount = thread.entries.size + if (worked != null) 1 else 0
    // New lines arrive at the bottom: follow them. Only when the count changes, never per frame.
    LaunchedEffect(itemCount) {
        if (itemCount > 0) listState.scrollToItem(itemCount - 1)
    }

    Column(modifier.fillMaxSize().padding(horizontal = ThreadSidePadding)) {
        ThreadHeader(agent, onBack)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(thread.entries, key = { it.id }) { entry ->
                when (entry) {
                    is ThreadEntry.Message -> MessageBubble(entry, agent.name)
                    is ThreadEntry.Step -> StepLine(entry.text)
                }
            }
            if (worked != null) {
                item(key = "worked") {
                    val elapsed = Elapsed.short(0L, worked)
                    val steps = thread.stepCount
                    BasicText(
                        text = if (steps != null) {
                            pluralStringResource(R.plurals.agents_worked_for, steps, elapsed, steps)
                        } else {
                            stringResource(R.string.agents_worked_for_short, elapsed)
                        },
                        style = GlassTheme.typography.meta,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
        Column(Modifier.imePadding().padding(top = 8.dp, bottom = 16.dp)) {
            thread.approval?.let {
                ApprovalCard(it, onAnswer)
                Spacer(Modifier.size(12.dp))
            }
            if (notice != null) {
                NoticeLine(notice, onDismissNotice)
                Spacer(Modifier.size(8.dp))
            }
            TellBar(placeholder = stringResource(R.string.agents_reply_hint, agent.name), onSend = onReply)
            if (agent.status.canStop()) {
                // 16dp below the reply bar: Stop must not sit under a thumb aiming at Send.
                Spacer(Modifier.size(GlassTheme.spacing.dangerGap))
                GlassButton(
                    text = stringResource(R.string.agents_stop),
                    onClick = { confirmStop = true },
                    style = GlassButtonStyle.Danger,
                    icon = GlassIcons.Stop,
                    modifier = Modifier.fillMaxWidth().testTag(ThreadStopTag),
                )
            }
        }
    }

    if (confirmStop) {
        ConfirmStopDialog(
            name = agent.name,
            onConfirm = {
                confirmStop = false
                onStop()
            },
            onDismiss = { confirmStop = false },
        )
    }
}

@Composable
private fun ThreadHeader(agent: AgentSummary, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackButton(onBack)
        BasicText(
            text = agent.name,
            style = GlassTheme.typography.greeting,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        StatusChip(agent.status)
    }
}

/** A 48dp target holding the Chev icon turned to point back, whichever way the text runs. */
@Composable
private fun BackButton(onClick: () -> Unit) {
    val label = stringResource(R.string.agents_back)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = Modifier
            .size(GlassTheme.spacing.touchTarget)
            .clip(GlassTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(GlassIcons.Chev),
            contentDescription = null,
            modifier = Modifier.size(24.dp).rotate(if (rtl) 0f else 180f),
            colorFilter = ColorFilter.tint(GlassTheme.colors.textPrimary),
        )
    }
}

/** The agent's lines sit at the start on a grey fill; the user's sit at the end, outlined. */
@Composable
private fun MessageBubble(entry: ThreadEntry.Message, agentName: String) {
    val colors = GlassTheme.colors
    val typography = GlassTheme.typography
    val shape = GlassTheme.shapes.inner
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (entry.fromAgent) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .then(
                    if (entry.fromAgent) {
                        Modifier.background(colors.fieldFill, shape)
                    } else {
                        Modifier.border(1.dp, colors.outlineStrong, shape)
                    },
                )
                .padding(12.dp),
        ) {
            BasicText(
                text = if (entry.fromAgent) agentName else stringResource(R.string.agents_from_you),
                style = typography.meta,
            )
            BasicText(text = entry.text, style = typography.body)
        }
    }
}

@Composable
private fun StepLine(text: String) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(horizontal = 4.dp)) {
        Image(
            painter = painterResource(GlassIcons.Check),
            contentDescription = null,
            modifier = Modifier.padding(top = 2.dp).size(16.dp),
            colorFilter = ColorFilter.tint(GlassTheme.colors.textMeta),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(text = text, style = GlassTheme.typography.meta, modifier = Modifier.weight(1f))
    }
}

/**
 * "Approval needed", what the agent wants to run, the command in an inset, and Allow (Primary)
 * and Deny (Secondary) at the bottom of the card, 16dp apart.
 */
@Composable
private fun ApprovalCard(approval: Approval, onAnswer: (Boolean) -> Unit) {
    val colors = GlassTheme.colors
    val typography = GlassTheme.typography
    GlassCard(modifier = Modifier.fillMaxWidth().testTag(ApprovalCardTag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(GlassIcons.Alert),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = stringResource(R.string.agents_approval_title),
                style = typography.bodyStrong,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.size(8.dp))
        BasicText(text = approval.title, style = typography.title)
        Spacer(Modifier.size(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .background(colors.wallpaperBase, GlassTheme.shapes.inner)
                .border(1.dp, colors.glassOutline, GlassTheme.shapes.inner)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            BasicText(
                text = approval.command,
                style = typography.body.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp),
            )
        }
        Spacer(Modifier.size(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GlassTheme.spacing.dangerGap)) {
            GlassButton(
                text = stringResource(R.string.agents_allow),
                onClick = { onAnswer(true) },
                modifier = Modifier.weight(1f).testTag(ApprovalAllowTag),
            )
            GlassButton(
                text = stringResource(R.string.agents_deny),
                onClick = { onAnswer(false) },
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.weight(1f).testTag(ApprovalDenyTag),
            )
        }
    }
}
