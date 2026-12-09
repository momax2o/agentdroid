package com.mohabfawzy.agentdroid.home.duet

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.duet.DuetMessage
import com.mohabfawzy.agentdroid.duet.DuetSession
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.agents.AgentsSectionHeader
import com.mohabfawzy.agentdroid.home.seams.DuetUiState

/** Test tags. */
const val DuetOwnerBubbleTag = "duet_owner_bubble"
const val DuetOwnerTextTag = "duet_owner_text"
const val DuetErrorIconTag = "duet_error_icon"

/** The owner's bubble fill: `.me` in the agents mockup. */
private val OwnerBubble = Color(0xFF1C1C1E)

private val SheetSidePadding = 20.dp

/**
 * The "waiting on you" list: sessions that need the owner, a line when none do, the access card when
 * notification access is off. Close sits at the bottom.
 */
@Composable
fun DuetListContent(
    state: DuetUiState,
    onOpen: (String) -> Unit,
    onTurnOn: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    notice: String? = null,
) {
    Column(modifier.fillMaxSize().padding(horizontal = SheetSidePadding)) {
        AgentsSectionHeader(
            text = stringResource(R.string.home_waiting_title),
            modifier = Modifier.padding(vertical = 12.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                DuetUiState.AccessOff -> item(key = "duet-access") { DuetAccessCard(onTurnOn) }
                is DuetUiState.Live -> {
                    val waiting = state.sessions.filter { it.needsYou }.newestFirst()
                    if (waiting.isEmpty()) {
                        item(key = "duet-nothing") {
                            BasicText(
                                text = stringResource(R.string.duet_nothing_waiting),
                                style = GlassTheme.typography.body.copy(color = GlassTheme.colors.textSecondary),
                            )
                        }
                    } else {
                        items(waiting, key = { "duet-${it.id}" }) { session ->
                            DuetRow(session = session, onOpen = { onOpen(session.id) })
                        }
                    }
                }
            }
        }
        if (notice != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(GlassIcons.Alert),
                    contentDescription = null,
                    modifier = Modifier.testTag(DuetErrorIconTag).size(16.dp),
                    colorFilter = ColorFilter.tint(GlassTheme.colors.textSecondary),
                )
                Spacer(Modifier.width(8.dp))
                BasicText(text = notice, style = GlassTheme.typography.meta.copy(color = GlassTheme.colors.textSecondary))
            }
        }
        GlassButton(
            text = stringResource(R.string.duet_close),
            onClick = onClose,
            style = GlassButtonStyle.Secondary,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
        )
    }
}

/**
 * One session's thread, top to bottom: Back and the title, the bubbles, a held reply, the answer-in-
 * Claude text for approvals, an error line, the reply bar, and Open in Claude. [held] is a reply
 * waiting out its Undo hold: it shows as a pending bubble and the reply bar goes away until it lands.
 */
@Composable
fun DuetThreadContent(
    session: DuetSession,
    draft: String,
    held: String?,
    error: String?,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenInClaude: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typography = GlassTheme.typography
    val listState = rememberLazyListState()
    val itemCount = session.messages.size + if (held != null) 1 else 0
    LaunchedEffect(itemCount) {
        if (itemCount > 0) listState.scrollToItem(itemCount - 1)
    }
    val sendable = draft.isNotBlank()
    Column(modifier.fillMaxSize().imePadding().padding(horizontal = SheetSidePadding)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            // The chevron points the way the text runs; Back turns it the other way, in both directions.
            GlassIconButton(
                icon = GlassIcons.Chev,
                contentDescription = stringResource(R.string.duet_back),
                onClick = onBack,
                modifier = Modifier.rotate(if (rtl) 0f else 180f),
            )
            BasicText(
                text = session.title ?: stringResource(R.string.duet_claude),
                style = typography.greeting,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(session.messages) { message -> MessageBubble(message) }
            if (held != null) {
                item(key = "duet-held") {
                    Bubble(text = held, fromOwner = true, meta = stringResource(R.string.duet_sending))
                }
            }
        }
        if (session.otherActionTitles.isNotEmpty()) {
            ApprovalAnswer(
                titles = session.otherActionTitles,
                onOpenInClaude = onOpenInClaude,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        if (error != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(GlassIcons.Alert),
                    contentDescription = null,
                    modifier = Modifier.testTag(DuetErrorIconTag).size(16.dp),
                    colorFilter = ColorFilter.tint(GlassTheme.colors.textSecondary),
                )
                Spacer(Modifier.width(8.dp))
                BasicText(text = error, style = typography.meta.copy(color = GlassTheme.colors.textSecondary))
            }
        }
        if (session.canReply && held == null) {
            GlassTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = stringResource(R.string.duet_reply_hint),
                modifier = Modifier.fillMaxWidth(),
                trailing = {
                    GlassIconButton(
                        icon = GlassIcons.Send,
                        contentDescription = stringResource(R.string.duet_send),
                        onClick = onSend,
                        enabled = sendable,
                        mirrorInRtl = true,
                    )
                },
                imeAction = ImeAction.Send,
                onImeAction = { if (sendable) onSend() },
            )
        }
        GlassButton(
            text = stringResource(R.string.duet_open_in_claude),
            onClick = onOpenInClaude,
            style = GlassButtonStyle.Secondary,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
        )
    }
}

/**
 * Claude is asking the owner to choose between actions this build never fires (R6). They show as one
 * line of text, never as buttons; Open in Claude below is the way to answer.
 * SEAM(approval): Task 7 may put the real approval buttons here once a real approval has been read.
 */
@Composable
fun ApprovalAnswer(titles: List<String>, onOpenInClaude: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        text = stringResource(R.string.duet_answer_in_claude, titles.joinToString(" · ")),
        style = GlassTheme.typography.body,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun MessageBubble(message: DuetMessage) {
    if (message.fromOwner) {
        Bubble(text = message.text, fromOwner = true, meta = null)
    } else {
        val meta = stringResource(R.string.duet_sender_time, stringResource(R.string.duet_claude), rememberTimeText(message.atMillis))
        Bubble(text = message.text, fromOwner = false, meta = meta)
    }
}

/**
 * Claude's bubbles sit at the start with a "Claude · time" line above; the owner's sit at the end on
 * `#1C1C1E`. Start and end flip in right-to-left. Text wraps, never ellipsizes, so it grows with the
 * font scale.
 */
@Composable
private fun Bubble(text: String, fromOwner: Boolean, meta: String?) {
    val colors = GlassTheme.colors
    val typography = GlassTheme.typography
    val shape = GlassTheme.shapes.inner
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxBubble = maxWidth * 0.85f
        Column(
            modifier = Modifier
                .align(if (fromOwner) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = maxBubble),
            horizontalAlignment = if (fromOwner) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (meta != null && !fromOwner) BasicText(text = meta, style = typography.meta)
            Column(
                modifier = (if (fromOwner) Modifier.testTag(DuetOwnerBubbleTag) else Modifier)
                    .background(if (fromOwner) OwnerBubble else colors.fieldFill, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                BasicText(
                    text = text,
                    style = typography.body,
                    modifier = if (fromOwner) Modifier.testTag(DuetOwnerTextTag) else Modifier,
                )
            }
            if (meta != null && fromOwner) BasicText(text = meta, style = typography.meta)
        }
    }
}
