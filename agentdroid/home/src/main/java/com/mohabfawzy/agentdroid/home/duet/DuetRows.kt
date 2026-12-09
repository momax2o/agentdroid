package com.mohabfawzy.agentdroid.home.duet

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.duet.DuetSession
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.surface.IconTile
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.glass.theme.wallpaperMeta
import com.mohabfawzy.agentdroid.glass.theme.wallpaperBody
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.agents.AgentsSectionHeader
import com.mohabfawzy.agentdroid.home.agents.StatusChip
import com.mohabfawzy.agentdroid.home.seams.AgentStatus
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.home.today.TimeText
import java.time.Instant
import java.time.ZoneId

/** Test tags. */
fun duetRowTag(sessionId: String) = "duet_row_$sessionId"
fun duetStatusTag(sessionId: String) = "duet_status_$sessionId"
fun duetNewReplyDotTag(sessionId: String) = "duet_new_reply_$sessionId"

private val RowMinHeight = 56.dp

/**
 * The Claude Duet section for the Agents page: a header, then the access card, the empty line or
 * one [DuetRow] per session (newest first), then the footer that says these are live only.
 */
fun LazyListScope.duetSection(state: DuetUiState, onOpen: (sessionId: String) -> Unit, onTurnOn: () -> Unit) {
    item(key = "duet-header") {
        AgentsSectionHeader(stringResource(R.string.duet_section_title))
    }
    when (state) {
        DuetUiState.AccessOff -> item(key = "duet-access") { DuetAccessCard(onTurnOn) }
        is DuetUiState.Live -> if (state.sessions.isEmpty()) {
            item(key = "duet-empty") {
                BasicText(
                    text = stringResource(R.string.duet_empty),
                    style = GlassTheme.typography.wallpaperBody,
                )
            }
        } else {
            items(state.sessions.newestFirst(), key = { "duet-${it.id}" }) { session ->
                DuetRow(session = session, onOpen = { onOpen(session.id) })
            }
        }
    }
    item(key = "duet-footer") {
        BasicText(text = stringResource(R.string.duet_live_only), style = GlassTheme.typography.wallpaperMeta)
    }
}

/** By the time the owner sees on each row, then by when the notification last changed. */
internal fun List<DuetSession>.newestFirst(): List<DuetSession> =
    sortedWith(
        compareByDescending<DuetSession> { it.messages.lastOrNull()?.atMillis ?: it.lastPostedAtMillis }
            .thenByDescending { it.lastPostedAtMillis },
    )

/** The clock time the row and the bubbles print, in the phone's 12 or 24 hour form. */
@Composable
internal fun rememberTimeText(atMillis: Long): String {
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    return remember(atMillis, is24h) {
        TimeText.time(Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalTime(), is24h)
    }
}

/**
 * One session: one click target, at least 56dp tall. Red (the chip) only for [DuetSession.needsYou];
 * a new reply that asks nothing shows a grey dot, and a session the owner answered says so in words.
 */
@Composable
fun DuetRow(session: DuetSession, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val typography = GlassTheme.typography
    val colors = GlassTheme.colors
    val last = session.messages.lastOrNull()
    val title = session.title ?: stringResource(R.string.duet_claude)
    val text = last?.text.orEmpty()
    val time = rememberTimeText(last?.atMillis ?: session.lastPostedAtMillis)
    val ownerLast = last?.fromOwner == true
    val statusWords = when {
        session.needsYou -> stringResource(R.string.agents_status_needs_you)
        ownerLast -> stringResource(R.string.duet_you_replied)
        session.hasNewReply -> stringResource(R.string.duet_new_reply)
        else -> ""
    }
    val label = if (statusWords.isEmpty()) {
        stringResource(R.string.duet_row_a11y_plain, title, text)
    } else {
        stringResource(R.string.duet_row_a11y, title, statusWords, text)
    }
    GlassCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(duetRowTag(session.id))
                .clip(GlassTheme.shapes.card)
                .clickable(onClickLabel = stringResource(R.string.duet_open), role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = label }
                .defaultMinSize(minHeight = RowMinHeight)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(size = 40.dp) {
                Image(
                    painter = painterResource(GlassIcons.Spark),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(text = title, style = typography.title)
                if (text.isNotEmpty()) {
                    BasicText(text = text, style = typography.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(text = time, style = typography.meta)
                    if (ownerLast && !session.needsYou) {
                        Spacer(Modifier.width(8.dp))
                        BasicText(text = stringResource(R.string.duet_you_replied), style = typography.meta)
                    } else if (session.hasNewReply && !session.needsYou) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .testTag(duetNewReplyDotTag(session.id))
                                .size(8.dp)
                                .background(colors.textSecondary, CircleShape),
                        )
                    }
                }
                if (session.needsYou) {
                    Spacer(Modifier.size(4.dp))
                    StatusChip(AgentStatus.NeedsYou, Modifier.testTag(duetStatusTag(session.id)))
                }
            }
        }
    }
}

/** Access is off: what Duet needs and a Turn on button (the system's notification access screen). */
@Composable
fun DuetAccessCard(onTurnOn: () -> Unit, modifier: Modifier = Modifier) {
    val typography = GlassTheme.typography
    GlassCard(modifier = modifier.fillMaxWidth()) {
        BasicText(
            text = stringResource(R.string.duet_access_off_title),
            style = typography.title,
        )
        Spacer(Modifier.size(8.dp))
        BasicText(
            text = stringResource(R.string.duet_access_off_body),
            style = GlassTheme.typography.wallpaperBody,
        )
        Spacer(Modifier.size(16.dp))
        GlassButton(
            text = stringResource(R.string.duet_turn_on),
            onClick = onTurnOn,
            style = GlassButtonStyle.Secondary,
        )
    }
}
