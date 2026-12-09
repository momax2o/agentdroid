package com.mohabfawzy.agentdroid.ui.duet

import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mohabfawzy.agentdroid.duet.ReplyResult
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.duet.DuetListContent
import com.mohabfawzy.agentdroid.home.duet.DuetThreadContent
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.mohabfawzy.agentdroid.ui.home.LocalUndoQueue
import com.mohabfawzy.agentdroid.ui.home.LocalUndoTimeoutMillis
import org.koin.compose.koinInject

/** The Duet sheet on Home: the controller and source come from Koin, the hold from Home's undo queue. */
@Composable
fun DuetSheetHost(setScaffoldLocked: (Boolean) -> Unit, editMode: Boolean, modifier: Modifier = Modifier) {
    DuetSheetHostContent(
        controller = koinInject(),
        source = koinInject(),
        queue = LocalUndoQueue.current,
        timeoutMillis = LocalUndoTimeoutMillis.current,
        setScaffoldLocked = setScaffoldLocked,
        modifier = modifier,
        blocked = editMode,
    )
}

/**
 * The sheet itself, drawn in place (not a dialog) so Home's Undo toast stays above it. A reply is
 * held on [queue]; a hold that is dropped because Home was left runs the offer's undo, which puts
 * the draft back and says why. Draft, held text and error are kept per session while the host lives.
 */
@Composable
internal fun DuetSheetHostContent(
    controller: DuetSheetController,
    source: DuetSource,
    queue: UndoQueue,
    timeoutMillis: Long,
    setScaffoldLocked: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isKeyguardLocked: (() -> Boolean)? = null,
    blocked: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val request by controller.request.collectAsState()
    val state by source.state.collectAsState(initial = DuetUiState.Live(emptyList()))
    val pending by queue.current.collectAsState()

    // R11: access is re-read when Home resumes, never on a timer.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { source.refreshAccess() }

    val lockNow by rememberUpdatedState(setScaffoldLocked)
    // Edit mode owns the scaffold lock: the sheet never opens over it, and a request made while
    // blocked is dropped so it does not pop out after Done.
    val open = request != null && !blocked
    LaunchedEffect(blocked, request) { if (blocked && request != null) controller.close() }
    // Saved, so a restored process (empty controller, scaffold restored locked) can unlock what
    // this host locked.
    var didLock by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(open) {
        if (open) {
            didLock = true
            lockNow(true)
        }
        onDispose {
            if (open) {
                didLock = false
                lockNow(false)
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!open && didLock) {
            didLock = false
            lockNow(false)
        }
    }

    // Shown on the sheet when a held reply could not be sent and the unsent text was kept.
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(open) { if (!open) notice = null }

    val drafts = remember { mutableStateMapOf<String, String>() }
    val held = remember { mutableStateMapOf<String, String>() }
    val errors = remember { mutableStateMapOf<String, String>() }

    val keyguardLocked: () -> Boolean = isKeyguardLocked ?: {
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    }
    val homeAway = { !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || keyguardLocked() }
    val sendingLabel = stringResource(R.string.home_undo_sending, ((timeoutMillis + 999L) / 1000L).toInt())
    val goneText = stringResource(R.string.duet_reply_gone)
    val failedText = stringResource(R.string.duet_reply_failed)
    val notSentText = stringResource(R.string.duet_reply_not_sent)

    fun send(id: String) {
        val text = drafts[id].orEmpty()
        if (text.isBlank()) return
        held[id] = text
        drafts[id] = ""
        errors.remove(id)
        notice = null
        scope.launch {
            withContext(NonCancellable) {
                queue.offer(
                    label = sendingLabel,
                    timeoutMillis = timeoutMillis,
                    hiddenKeys = emptySet(),
                    // The default Drop: a held send never goes out while Home is away.
                    onUndo = {
                        // Runs for the owner's Undo and for a hold dropped on leave.
                        held.remove(id)
                        drafts[id] = text
                        if (homeAway()) errors[id] = notSentText
                    },
                ) {
                    if (homeAway()) {
                        held.remove(id)
                        drafts[id] = text
                        errors[id] = notSentText
                    } else {
                        when (source.reply(id, text)) {
                            ReplyResult.Sent -> {
                                held.remove(id)
                                errors.remove(id)
                            }
                            ReplyResult.Gone -> {
                                // Keep the text; say so where the owner will see it.
                                held.remove(id)
                                drafts[id] = text
                                notice = goneText
                                if (controller.request.value == null) controller.showList()
                            }
                            ReplyResult.Failed -> {
                                held.remove(id)
                                drafts[id] = text
                                errors[id] = failedText
                            }
                        }
                    }
                }
            }
        }
    }

    if (!open) return
    val current = request!!
    val live = (state as? DuetUiState.Live)?.sessions.orEmpty()
    val session = (current as? DuetSheetRequest.Session)?.let { r -> live.firstOrNull { it.id == r.id } }
    val fromList = (current as? DuetSheetRequest.Session)?.fromList == true

    BackHandler {
        if (session != null && fromList) controller.showList() else controller.close()
    }

    Box(modifier.fillMaxSize()) {
        // The scrim is a sibling of the sheet, so it adds no semantics of its own.
        Box(
            Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f))
                .pointerInput(Unit) { detectTapGestures { controller.close() } },
        )
        GlassSheet(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                // Leaves room for the Undo toast, which sits above the sheet.
                .padding(bottom = if (pending != null) 72.dp else 0.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            onDismissRequest = { controller.close() },
        ) {
            if (session != null) {
                DuetThreadContent(
                    session = session,
                    draft = drafts[session.id].orEmpty(),
                    held = held[session.id],
                    error = errors[session.id] ?: notice,
                    onDraftChange = { drafts[session.id] = it },
                    onSend = { send(session.id) },
                    onOpenInClaude = { source.openInClaude(session.id) },
                    onBack = { if (fromList) controller.showList() else controller.close() },
                )
            } else {
                DuetListContent(
                    state = state,
                    notice = notice,
                    onOpen = controller::showSession,
                    onTurnOn = source::openAccessSettings,
                    onClose = controller::close,
                )
            }
        }
    }
}
