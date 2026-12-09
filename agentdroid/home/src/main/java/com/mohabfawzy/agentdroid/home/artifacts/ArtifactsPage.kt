package com.mohabfawzy.agentdroid.home.artifacts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.glass.theme.wallpaperBody
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.agents.NoticeLine
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.home.undo.undoRemovedLabel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Test tags. */
const val ArtifactTabsTag = "artifact_tabs"
const val PinNewTag = "artifact_pin_new"
const val UnpinActionTag = "artifact_unpin_action"
const val UnpinCancelTag = "artifact_unpin_cancel"
fun artifactTabTag(artifactId: String) = "artifact_tab_$artifactId"

private val PageSidePadding = 20.dp
private val TabHeight = 48.dp

/**
 * The Artifacts page, wired: the live [ArtifactSource] list, and Unpin held on [queue] (the tab is
 * hidden while the hold runs; the source is told only when the hold runs out, and Undo brings
 * the tab back). Nothing is drawn until the source has emitted once, so a pinned artifact never
 * flashes the empty state.
 */
@Composable
fun ArtifactsPage(
    source: ArtifactSource,
    surface: ArtifactSurface,
    queue: UndoQueue,
    undoTimeoutMillis: Long,
    pageVisible: Boolean,
    modifier: Modifier = Modifier,
    /** An artifact the owner asked to see (from search); its tab is selected, then [onRequestConsumed] runs. */
    requestedId: String? = null,
    onRequestConsumed: () -> Unit = {},
) {
    val pinned by source.pinned.collectAsState(initial = null)
    val held by queue.hiddenKeys.collectAsState()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var notice by remember { mutableStateOf<String?>(null) }
    // Unpins handed to the source: hidden until the source stops listing them.
    var unpinning by remember { mutableStateOf(emptySet<String>()) }

    val all = pinned
    LaunchedEffect(all) {
        if (all != null && unpinning.isNotEmpty()) {
            val live = all.mapTo(HashSet()) { it.id }
            unpinning = unpinning.filterTo(HashSet()) { it in live }
        }
    }
    if (all == null) return

    val hidden = held + unpinning
    val shown = all.filter { it.id !in hidden }
    ArtifactsContent(
        pinned = shown,
        canPin = source.canPin,
        pageVisible = pageVisible,
        surface = surface,
        onUnpin = { id ->
            val artifact = all.firstOrNull { it.id == id } ?: return@ArtifactsContent
            notice = null
            val label = resources.undoRemovedLabel(artifact.title)
            scope.launch {
                withContext(NonCancellable) {
                    queue.offer(label, undoTimeoutMillis, setOf(id)) {
                        unpinning = unpinning + id
                        runCatching { source.unpin(id) }.onFailure {
                            unpinning = unpinning - id
                            notice = resources.getString(R.string.artifacts_failed_unpin, artifact.title)
                        }
                    }
                }
            }
        },
        modifier = modifier,
        notice = notice,
        onDismissNotice = { notice = null },
        requestedId = requestedId,
        onRequestConsumed = onRequestConsumed,
    )
}

/**
 * Header, the selected artifact's [surface], and the tabs at the bottom. [onUnpin] runs when the
 * user asks to unpin (long-press a tab, or tap the selected one); holding it back is the
 * caller's business (see [ArtifactsPage]).
 */
@Composable
fun ArtifactsContent(
    pinned: List<PinnedArtifact>,
    canPin: Boolean,
    pageVisible: Boolean,
    surface: ArtifactSurface,
    onUnpin: (String) -> Unit,
    modifier: Modifier = Modifier,
    notice: String? = null,
    onDismissNotice: () -> Unit = {},
    requestedId: String? = null,
    onRequestConsumed: () -> Unit = {},
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(requestedId) {
        val id = requestedId ?: return@LaunchedEffect
        if (pinned.any { it.id == id }) selectedId = id
        onRequestConsumed()
    }
    var showPinSheet by remember { mutableStateOf(false) }
    // The unpinned one falls away, so the first tab takes over.
    val selected = pinned.firstOrNull { it.id == selectedId } ?: pinned.firstOrNull()

    Column(modifier.fillMaxSize()) {
        ArtifactsHeader(onPinNew = { showPinSheet = true })
        if (selected == null) {
            ArtifactsEmptyState(canPin = canPin, modifier = Modifier.weight(1f))
        } else {
            surface.Content(selected, pageVisible, Modifier.weight(1f))
        }
        if (notice != null) {
            NoticeLine(notice, onDismissNotice, Modifier.padding(horizontal = PageSidePadding))
        }
        if (selected != null) {
            ArtifactTabs(
                pinned = pinned,
                selectedId = selected.id,
                onSelect = { selectedId = it },
                onUnpin = onUnpin,
            )
        }
    }

    if (showPinSheet) PinExplainerSheet(canPin = canPin, onDismiss = { showPinSheet = false })
}

@Composable
private fun ArtifactsHeader(onPinNew: () -> Unit) {
    val label = stringResource(R.string.artifacts_pin_new)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageSidePadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = stringResource(R.string.artifacts_title),
            style = GlassTheme.typography.pageTitle,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
        )
        // An action, not a filter: it reads as a button, not a checkbox.
        GlassChip(
            text = label,
            selected = false,
            onClick = onPinNew,
            icon = GlassIcons.Pushpin,
            modifier = Modifier.testTag(PinNewTag).clearAndSetSemantics {
                text = AnnotatedString(label)
                role = Role.Button
                onClick { onPinNew(); true }
            },
        )
    }
}

/** Nothing pinned: how to pin from Claude's share menu, and the honest line when this build can't. */
@Composable
private fun ArtifactsEmptyState(canPin: Boolean, modifier: Modifier = Modifier) {
    val typography = GlassTheme.typography
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PageSidePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = stringResource(R.string.artifacts_empty_title),
            style = typography.greeting,
            modifier = Modifier.semantics { heading() },
        )
        BasicText(text = stringResource(R.string.artifacts_empty_body), style = typography.body)
        if (!canPin) PinUnavailableLine()
    }
}

@Composable
private fun PinUnavailableLine() {
    BasicText(
        text = stringResource(R.string.artifacts_pin_unavailable),
        style = GlassTheme.typography.wallpaperBody,
    )
}

/**
 * "Pin new": the empty-state copy and, when this build can't pin, the honest line (R21). A Glass
 * bottom sheet in its own window; the handle is its Close button.
 */
@Composable
fun PinExplainerSheet(canPin: Boolean, onDismiss: () -> Unit) {
    val typography = GlassTheme.typography
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // The scrim is a sibling of the sheet, so it adds no semantics of its own.
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
            GlassSheet(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .pointerInput(Unit) { detectTapGestures { } },
                onDismissRequest = onDismiss,
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BasicText(
                        text = stringResource(R.string.artifacts_pin_new),
                        style = typography.title,
                        modifier = Modifier.semantics { heading() },
                    )
                    BasicText(text = stringResource(R.string.artifacts_empty_body), style = typography.body)
                    if (!canPin) PinUnavailableLine()
                }
            }
        }
    }
}

/**
 * One tab per artifact, 48dp tall, at the bottom, scrolling sideways. The selected tab is filled
 * and carries a check (shape and fill, never red). Long-press a tab, or tap the selected one, for Unpin;
 * TalkBack gets "Unpin {title}" as an action. Tab order mirrors in right-to-left.
 */
@Composable
fun ArtifactTabs(
    pinned: List<PinnedArtifact>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onUnpin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuFor by remember { mutableStateOf<PinnedArtifact?>(null) }
    LazyRow(
        modifier = modifier.fillMaxWidth().testTag(ArtifactTabsTag),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(pinned, key = { _, artifact -> artifact.id }) { index, artifact ->
            val isSelected = artifact.id == selectedId
            ArtifactTab(
                artifact = artifact,
                position = index + 1,
                count = pinned.size,
                selected = isSelected,
                onClick = { if (isSelected) menuFor = artifact else onSelect(artifact.id) },
                onUnpinRequest = { menuFor = artifact },
                onUnpinNow = { onUnpin(artifact.id) },
            )
        }
    }
    menuFor?.let { artifact ->
        UnpinMenu(
            title = artifact.title,
            onUnpin = {
                menuFor = null
                onUnpin(artifact.id)
            },
            onDismiss = { menuFor = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtifactTab(
    artifact: PinnedArtifact,
    position: Int,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onUnpinRequest: () -> Unit,
    onUnpinNow: () -> Unit,
) {
    val colors = GlassTheme.colors
    val shape = GlassTheme.shapes.pill
    val content = if (selected) colors.onActionFill else colors.textSecondary
    val description = stringResource(R.string.artifacts_tab_a11y, artifact.title, position, count)
    val unpinLabel = stringResource(R.string.artifacts_unpin_a11y, artifact.title)
    Row(
        modifier = Modifier
            .testTag(artifactTabTag(artifact.id))
            .defaultMinSize(minHeight = TabHeight)
            .widthIn(max = 220.dp)
            .clip(shape)
            .background(if (selected) colors.actionFill else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(1.dp, colors.chipOutline, shape))
            .combinedClickable(
                role = Role.Tab,
                onLongClickLabel = unpinLabel,
                onLongClick = onUnpinRequest,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = description
                customActions = listOf(CustomAccessibilityAction(unpinLabel) { onUnpinNow(); true })
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Image(
                painter = painterResource(GlassIcons.Check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(content),
            )
            Spacer(Modifier.size(6.dp))
        }
        // Two lines at most; the full title is in the tab's TalkBack description.
        BasicText(
            text = artifact.title,
            style = GlassTheme.typography.chip.copy(color = content),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** What long-press opens: the artifact's name and Unpin (held on the Undo queue by the caller), 16dp from Cancel. */
@Composable
private fun UnpinMenu(title: String, onUnpin: () -> Unit, onDismiss: () -> Unit) {
    val colors = GlassTheme.colors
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
                text = title,
                style = GlassTheme.typography.title,
                modifier = Modifier.semantics { heading() },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GlassTheme.spacing.dangerGap)) {
                GlassButton(
                    text = stringResource(R.string.agents_cancel),
                    onClick = onDismiss,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.weight(1f).testTag(UnpinCancelTag),
                )
                GlassButton(
                    text = stringResource(R.string.artifacts_unpin),
                    onClick = onUnpin,
                    style = GlassButtonStyle.Primary,
                    modifier = Modifier.weight(1f).testTag(UnpinActionTag),
                )
            }
        }
    }
}
