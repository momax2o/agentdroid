package com.mohabfawzy.agentdroid.home.agents

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.AgentSource
import com.mohabfawzy.agentdroid.home.seams.AgentStatus
import com.mohabfawzy.agentdroid.home.seams.AgentSummary
import com.mohabfawzy.agentdroid.home.seams.AgentThread
import com.mohabfawzy.agentdroid.home.seams.AgentsState
import com.mohabfawzy.agentdroid.home.today.TimeText
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Test tags. */
const val StatusIconTag = "agent_status_icon"
const val StopConfirmTag = "agent_stop_confirm"
const val StopCancelTag = "agent_stop_cancel"
fun agentRowTag(agentId: String) = "agent_row_$agentId"
fun agentStatusTag(agentId: String) = "agent_status_$agentId"

private val PageSidePadding = 20.dp
private val RowMinHeight = 56.dp

/** Only these two have anything to stop (F28). */
internal fun AgentStatus.canStop(): Boolean = this == AgentStatus.Working || this == AgentStatus.NeedsYou

/**
 * The Agents page, wired: the live [AgentSource] state, the thread overlay and every held action.
 * Send, Allow and Deny go through [queue] and run only when the hold runs out (a held send the
 * queue drops, because Home is not resumed or the phone is locked, is never sent). Stop is
 * different: it asks first, then runs at once, with no hold (spec 8.5).
 *
 * Nothing is shown until the source has emitted once, so a connected source never flashes the
 * pairing steps.
 */
@Composable
fun AgentsPage(
    source: AgentSource,
    queue: UndoQueue,
    undoTimeoutMillis: Long,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    nowMillis: () -> Long = System::currentTimeMillis,
    leading: LazyListScope.() -> Unit = {},
) {
    val state by source.state.collectAsState(initial = null)
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    val seconds = ((undoTimeoutMillis + 999L) / 1000L).toInt()
    val sendingLabel = stringResource(R.string.home_undo_sending, seconds)
    val allowingLabel = stringResource(R.string.home_undo_allowing, seconds)
    val denyingLabel = stringResource(R.string.home_undo_denying, seconds)
    val failedSend = stringResource(R.string.agents_failed_send)

    /** Hands [commit] to the queue; it runs when the hold ends, unless the user undoes it. */
    fun hold(label: String, hiddenKeys: Set<String>, commit: suspend () -> Unit) {
        notice = null
        scope.launch { withContext(NonCancellable) { queue.offer(label, undoTimeoutMillis, hiddenKeys, commit = commit) } }
    }

    fun stop(agent: AgentSummary) {
        notice = null
        scope.launch {
            source.stop(agent.id).onFailure { notice = resources.getString(R.string.agents_failed_stop, agent.name) }
        }
    }

    // Wrapped, so "not emitted yet" (null) differs from "the source says there is no such thread".
    val threadFlow = remember(openId, source) {
        (openId?.let(source::thread) ?: emptyFlow()).map { ThreadLoad(it) }
    }
    val load by threadFlow.collectAsState(initial = null)
    val thread = load?.thread
    // Approvals answered and handed to the source: hidden until the thread stops carrying them.
    var answered by remember { mutableStateOf(emptySet<String>()) }
    // The thread went away while open (agent removed, or a stale saved ID): back to the list.
    LaunchedEffect(load) {
        if (load != null && load?.thread == null) openId = null
    }
    LaunchedEffect(thread) {
        val live = thread?.approval?.id
        if (answered.isNotEmpty() && live !in answered) answered = emptySet()
    }
    // Held and committing answers alike: a card never flashes back while its answer is in flight.
    val held by queue.hiddenKeys.collectAsState()
    val threadOpen = openId != null

    Box(modifier.fillMaxSize()) {
        val current = state
        if (current != null) {
            AgentsContent(
                state = current,
                canPair = source.canPair,
                listState = listState,
                onOpen = { openId = it },
                onStop = ::stop,
                onSend = { agentId, text ->
                    hold(sendingLabel, emptySet()) {
                        source.send(agentId, text).onFailure { notice = failedSend }
                    }
                },
                // The seam has no retry call. Visible again is how a source reconnects (it connects only while shown).
                onRetry = {
                    source.setVisible(false)
                    source.setVisible(true)
                },
                onPair = source::beginPairing,
                // Under the thread: out of TalkBack's reach, and the thread takes the notice.
                modifier = if (threadOpen) Modifier.clearAndSetSemantics { } else Modifier,
                notice = if (threadOpen) null else notice,
                onDismissNotice = { notice = null },
                nowMillis = nowMillis,
                leading = leading,
            )
        }
        if (threadOpen) {
            val shown = thread?.hidingApprovalHeldBy(held + answered)
            if (shown == null) {
                BackHandler { openId = null }
            } else {
                AgentThreadScreen(
                    thread = shown,
                    onReply = { text ->
                        hold(sendingLabel, emptySet()) {
                            source.send(shown.agent.id, text).onFailure { notice = failedSend }
                        }
                    },
                    onAnswer = { allow ->
                        val approval = thread?.approval
                        if (approval != null) {
                            hold(if (allow) allowingLabel else denyingLabel, setOf(approval.id)) {
                                // From here the card stays gone until the source stops listing it:
                                // a second answer must not be possible while this one is in flight.
                                answered = answered + approval.id
                                source.answerApproval(shown.agent.id, approval.id, allow).onFailure {
                                    answered = answered - approval.id
                                    notice = failedSend
                                }
                            }
                        }
                    },
                    onStop = { stop(shown.agent) },
                    onBack = { openId = null },
                    modifier = Modifier
                        .background(GlassTheme.colors.wallpaperBase)
                        // Opaque to touches too: nothing under the thread may be tapped through it.
                        .pointerInput(Unit) { },
                    notice = notice,
                    onDismissNotice = { notice = null },
                )
            }
        }
    }
}

private class ThreadLoad(val thread: AgentThread?)

/** While an answer to the approval is held, the card is gone; Undo brings it back. */
private fun AgentThread.hidingApprovalHeldBy(hiddenKeys: Set<String>): AgentThread {
    val id = approval?.id ?: return this
    return if (id in hiddenKeys) copy(approval = null) else this
}

/**
 * The page itself. [onStop] runs only after the user confirmed in the dialog this shows; [onSend]
 * gets the Tell bar's text already split into the addressed agent and the message. Holding either
 * back is the caller's business (see [AgentsPage]).
 */
@Composable
fun AgentsContent(
    state: AgentsState,
    canPair: Boolean,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    onStop: (AgentSummary) -> Unit,
    onSend: (agentId: String?, text: String) -> Unit,
    onRetry: () -> Unit,
    onPair: () -> Unit,
    leading: LazyListScope.() -> Unit = {},
    modifier: Modifier = Modifier,
    notice: String? = null,
    onDismissNotice: () -> Unit = {},
    nowMillis: () -> Long = System::currentTimeMillis,
) {
    var pendingStop by remember { mutableStateOf<AgentSummary?>(null) }
    val agents = when (state) {
        AgentsState.NotPaired -> emptyList()
        is AgentsState.Connected -> state.agents
        is AgentsState.Unreachable -> state.lastKnown
    }
    val pcName = when (state) {
        AgentsState.NotPaired -> null
        is AgentsState.Connected -> state.pcName
        is AgentsState.Unreachable -> state.pcName
    }
    val dimmed = state is AgentsState.Unreachable

    Column(modifier.fillMaxSize()) {
        AgentsHeader(pcName)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = PageSidePadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // First in every state: Plan 5a's Duet section sits above the pairing steps and the agent rows.
            leading()
            if (state is AgentsState.NotPaired) {
                item(key = "empty") { PairEmptyState(canPair = canPair, onPair = onPair) }
            } else {
                if (state is AgentsState.Unreachable) {
                    item(key = "offline") {
                        OfflineBanner(pcName = state.pcName, lastSeenMillis = state.lastSeenMillis, onRetry = onRetry)
                    }
                }
                item(key = "section") {
                    AgentsSectionHeader(stringResource(R.string.agents_team, agents.size))
                }
                items(agents, key = { it.id }) { agent ->
                    AgentRow(
                        agent = agent,
                        elapsed = Elapsed.short(agent.statusSinceMillis, nowMillis()),
                        dimmed = dimmed,
                        onOpen = { onOpen(agent.id) },
                        onRequestStop = { pendingStop = agent },
                    )
                }
            }
        }
        if (state !is AgentsState.NotPaired) {
            Column(
                modifier = Modifier
                    .imePadding()
                    .padding(start = PageSidePadding, end = PageSidePadding, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (notice != null) NoticeLine(notice, onDismissNotice)
                TellBar(
                    placeholder = stringResource(R.string.agents_tell_hint),
                    canSend = { Mentions.parse(it, agents).second.isNotBlank() },
                    onSend = { text ->
                        val (agentId, message) = Mentions.parse(text, agents)
                        onSend(agentId, message)
                    },
                )
            }
        }
    }

    pendingStop?.let { agent ->
        ConfirmStopDialog(
            name = agent.name,
            onConfirm = {
                pendingStop = null
                onStop(agent)
            },
            onDismiss = { pendingStop = null },
        )
    }
}

@Composable
private fun AgentsHeader(pcName: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageSidePadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = stringResource(R.string.agents_title),
            style = GlassTheme.typography.pageTitle,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
        )
        if (pcName != null) {
            // A label, not a control: it reads as the PC's name, with no checkbox role.
            GlassChip(
                text = pcName,
                selected = false,
                onClick = {},
                icon = GlassIcons.Pc,
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(pcName) },
            )
        }
    }
}

/** A section title (Doto, small caps style), announced as a heading. */
@Composable
fun AgentsSectionHeader(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = GlassTheme.typography.label,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun AgentRow(
    agent: AgentSummary,
    elapsed: String,
    dimmed: Boolean,
    onOpen: () -> Unit,
    onRequestStop: () -> Unit,
) {
    val typography = GlassTheme.typography
    val stoppable = agent.status.canStop()
    val stopLabel = stringResource(R.string.agents_stop_a11y, agent.name)
    val meta = if (agent.currentStep != null) "${agent.currentStep} · $elapsed" else elapsed
    val cardShape = GlassTheme.shapes.card
    GlassCard(
        modifier = Modifier.fillMaxWidth().then(if (dimmed) Modifier.alpha(0.6f) else Modifier),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(agentRowTag(agent.id))
                .clip(cardShape)
                .clickable(
                    onClickLabel = stringResource(R.string.agents_open_thread, agent.name),
                    role = Role.Button,
                    onClick = onOpen,
                )
                .then(
                    if (stoppable) {
                        Modifier.semantics {
                            customActions = listOf(CustomAccessibilityAction(stopLabel) { onRequestStop(); true })
                        }
                    } else {
                        Modifier
                    },
                )
                .defaultMinSize(minHeight = RowMinHeight)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(agent.name)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(agent.name, style = typography.title)
                BasicText(meta, style = typography.meta)
            }
            Spacer(Modifier.width(12.dp))
            StatusChip(agent.status, Modifier.testTag(agentStatusTag(agent.id)))
            if (stoppable) {
                // 16dp between Stop and the chip: a stop must not sit where a tap can slip onto it.
                Spacer(Modifier.width(GlassTheme.spacing.dangerGap))
                GlassIconButton(
                    icon = GlassIcons.Stop,
                    contentDescription = stopLabel,
                    onClick = onRequestStop,
                    danger = true,
                )
            }
        }
    }
}

/** The 40dp circle with the agent's Doto initial. The name beside it carries the meaning. */
@Composable
private fun Avatar(name: String) {
    val initial = remember(name) { name.trim().firstOrNull()?.uppercase() ?: "?" }
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(GlassTheme.colors.fieldFill, CircleShape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(initial, style = GlassTheme.typography.label.copy(letterSpacing = TextUnit.Unspecified))
    }
}

/**
 * One chip per [AgentStatus], always a word and an icon (R24). Red is `needsYou` with black
 * text and nothing else: Failed and Stopped are grey, because they ask for nothing. Working is
 * outlined with a still dot (idle means idle: nothing pulses).
 */
@Composable
fun StatusChip(status: AgentStatus, modifier: Modifier = Modifier) {
    val colors = GlassTheme.colors
    val shape = GlassTheme.shapes.pill
    val word = stringResource(
        when (status) {
            AgentStatus.Working -> R.string.agents_status_working
            AgentStatus.NeedsYou -> R.string.agents_status_needs_you
            AgentStatus.Idle -> R.string.agents_status_idle
            AgentStatus.Failed -> R.string.agents_status_failed
            AgentStatus.Stopped -> R.string.agents_status_stopped
        },
    )
    val content = when (status) {
        AgentStatus.Working -> colors.textPrimary
        AgentStatus.NeedsYou -> colors.onNeedsYou
        AgentStatus.Idle, AgentStatus.Stopped -> colors.textSecondary
        AgentStatus.Failed -> colors.textPrimary
    }
    val fill = when (status) {
        AgentStatus.NeedsYou -> colors.needsYou
        AgentStatus.Failed, AgentStatus.Stopped -> colors.fieldFill
        AgentStatus.Working, AgentStatus.Idle -> Color.Transparent
    }
    val outline = when (status) {
        AgentStatus.Working -> colors.outlineStrong
        AgentStatus.Idle -> colors.chipOutline
        else -> null
    }
    val icon: Int? = when (status) {
        AgentStatus.Working -> null // the still dot
        AgentStatus.NeedsYou, AgentStatus.Failed -> GlassIcons.Alert
        AgentStatus.Idle -> GlassIcons.Clock
        AgentStatus.Stopped -> GlassIcons.Stop
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 32.dp)
            .background(fill, shape)
            .then(if (outline != null) Modifier.border(1.dp, outline, shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon == null) {
            Box(Modifier.testTag(StatusIconTag).size(8.dp).background(content, CircleShape))
        } else {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.testTag(StatusIconTag).size(16.dp),
                colorFilter = ColorFilter.tint(content),
            )
        }
        Spacer(Modifier.width(6.dp))
        BasicText(word, style = GlassTheme.typography.chip.copy(color = content))
    }
}

/** "Desk PC is asleep · Last seen 10:42. Instructions will wait." with Retry. */
@Composable
internal fun OfflineBanner(pcName: String, lastSeenMillis: Long, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    val lastSeen = remember(lastSeenMillis, is24h) {
        TimeText.time(Instant.ofEpochMilli(lastSeenMillis).atZone(ZoneId.systemDefault()).toLocalTime(), is24h)
    }
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Image(
                painter = painterResource(GlassIcons.Alert),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(GlassTheme.colors.textPrimary),
            )
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = stringResource(R.string.agents_offline, pcName, lastSeen),
                style = GlassTheme.typography.body,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.size(12.dp))
        GlassButton(
            text = stringResource(R.string.agents_retry),
            onClick = onRetry,
            style = GlassButtonStyle.Secondary,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/** NotPaired: what to do on the PC, then Pair when this build can, else the honest line (R21). */
@Composable
internal fun PairEmptyState(canPair: Boolean, onPair: () -> Unit, modifier: Modifier = Modifier) {
    val typography = GlassTheme.typography
    Column(modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BasicText(
            text = stringResource(R.string.agents_empty_title),
            style = typography.greeting,
            modifier = Modifier.semantics { heading() },
        )
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            val steps = listOf(
                R.string.agents_empty_step1,
                R.string.agents_empty_step2,
                R.string.agents_empty_step3,
            )
            steps.forEachIndexed { index, step ->
                if (index > 0) Spacer(Modifier.size(12.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier.size(32.dp).background(GlassTheme.colors.fieldFill, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("${index + 1}", style = typography.label.copy(letterSpacing = TextUnit.Unspecified))
                    }
                    Spacer(Modifier.width(12.dp))
                    BasicText(
                        text = stringResource(step),
                        style = typography.body,
                        modifier = Modifier.weight(1f).padding(top = 4.dp),
                    )
                }
            }
        }
        if (canPair) {
            GlassButton(
                text = stringResource(R.string.agents_pair),
                onClick = onPair,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            BasicText(
                text = stringResource(R.string.agents_pair_unavailable),
                style = typography.body.copy(color = GlassTheme.colors.textSecondary),
            )
        }
    }
}

/**
 * The Tell bar: a field and a Send button. [onSend] gets the text as typed and the field clears;
 * Send is dimmed and does nothing while [canSend] says there is nothing to send. The mic comes with Plan 4.
 */
@Composable
fun TellBar(
    placeholder: String,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    canSend: (String) -> Boolean = { it.isNotBlank() },
) {
    var text by rememberSaveable { mutableStateOf("") }
    val sendable = canSend(text)
    val submit = {
        if (canSend(text)) {
            onSend(text)
            text = ""
        }
    }
    GlassTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = placeholder,
        modifier = modifier.fillMaxWidth(),
        trailing = {
            GlassIconButton(
                icon = GlassIcons.Send,
                contentDescription = stringResource(R.string.agents_send),
                onClick = submit,
                enabled = sendable,
                mirrorInRtl = true,
            )
        },
        imeAction = ImeAction.Send,
        onImeAction = submit,
    )
}

/** A failure line above the bar. Tap to dismiss; it reads out once (polite live region). */
@Composable
internal fun NoticeLine(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = GlassTheme.typography.body.copy(color = GlassTheme.colors.textSecondary),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.agents_dismiss_notice), role = Role.Button, onClick = onDismiss)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(vertical = 12.dp),
    )
}

/** "Stop Dev?": Cancel and Stop 16dp apart. Stop acts at once; there is no Undo after it (spec 8.5). */
@Composable
internal fun ConfirmStopDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = GlassTheme.colors
    val typography = GlassTheme.typography
    val shape = GlassTheme.shapes.card
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .background(colors.sheetBottom, shape)
                .border(1.dp, colors.glassOutline, shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = stringResource(R.string.agents_stop_confirm_title, name),
                style = typography.title,
                modifier = Modifier.semantics { heading() },
            )
            BasicText(
                text = stringResource(R.string.agents_stop_confirm_body),
                style = typography.body.copy(color = colors.textSecondary),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GlassTheme.spacing.dangerGap)) {
                GlassButton(
                    text = stringResource(R.string.agents_cancel),
                    onClick = onDismiss,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.weight(1f).testTag(StopCancelTag),
                )
                GlassButton(
                    text = stringResource(R.string.agents_stop),
                    onClick = onConfirm,
                    style = GlassButtonStyle.Danger,
                    modifier = Modifier.weight(1f).testTag(StopConfirmTag),
                )
            }
        }
    }
}
