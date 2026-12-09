package com.mohabfawzy.agentdroid.ui.ai

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.R as AiR
import com.mohabfawzy.agentdroid.data.ClaudeBackend
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.koin.compose.koinInject

/** Sends a search query to Claude. Nothing calls it until the owner presses Enter or taps the row. */
fun interface AskClaude {
    fun ask(query: String)
}

/** The search surface's way to ask Claude. Null means Claude is off: no row, and Enter is unchanged. */
val LocalAskClaude: ProvidableCompositionLocal<AskClaude?> = staticCompositionLocalOf { null }

enum class EnterAction { Ask, LaunchBest, Nothing }

/** True when any of the search result lists has an entry (apps, contacts, a calculator answer, ...). */
fun hasAnyResult(vararg results: Collection<*>): Boolean = results.any { it.isNotEmpty() }

/**
 * What Enter does in the search bar. Enter keeps launching the best match when there is one
 * (F16); it asks Claude only when the query is not blank and no result list has anything. With results on
 * screen the owner taps the Ask row instead. A blank query never asks.
 */
fun enterAction(askAvailable: Boolean, query: String, launchOnEnter: Boolean, hasResults: Boolean): EnterAction = when {
    query.isBlank() -> if (launchOnEnter) EnterAction.LaunchBest else EnterAction.Nothing
    hasResults -> if (launchOnEnter) EnterAction.LaunchBest else EnterAction.Nothing
    askAvailable -> EnterAction.Ask
    launchOnEnter -> EnterAction.LaunchBest
    else -> EnterAction.Nothing
}

/**
 * The [AskClaude] for a launcher surface: null while the AI switch is off. Asking opens the
 * chat with the query sent, or hands it to the Claude app ([AskClaudeEntry]); the entry is opened lazily by Koin.
 */
@Composable
fun rememberAskClaude(): AskClaude? {
    val entry = koinInject<AskClaudeEntry>()
    val context = LocalContext.current
    val available by entry.available.collectAsState(initial = false)
    val backend by entry.backend.collectAsState(initial = ClaudeBackend.Api)
    return remember(entry, context, available, backend) {
        if (available) AskClaude { query -> entry.ask(context, query, backend) } else null
    }
}

/** The Ask row as a list item, only while Claude is on and the query is not blank. */
fun LazyListScope.askClaudeItem(query: String, ask: AskClaude?) {
    if (ask == null || query.isBlank()) return
    item(key = "ask_claude") {
        AskClaudeRow(query, onAsk = { ask.ask(query) }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

/** "Ask Claude · Enter" with the query under it. At least 56dp tall; tapping it asks. */
@Composable
fun AskClaudeRow(query: String, onAsk: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(AiR.string.ai_ask_row_desc, query)
    val colors = GlassTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        onClick = onAsk,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(GlassIcons.Spark),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(AiR.string.ai_ask_row), style = GlassTheme.typography.bodyStrong)
                BasicText(query, style = GlassTheme.typography.meta, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
