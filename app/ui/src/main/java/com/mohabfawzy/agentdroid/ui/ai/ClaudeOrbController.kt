package com.mohabfawzy.agentdroid.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.ui.ListeningOverlay
import com.mohabfawzy.agentdroid.ai.ui.ListeningState
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.ClaudeBackend
import com.mohabfawzy.agentdroid.data.VoiceInput
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import com.mohabfawzy.agentdroid.home.seams.OrbController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val RESULT_WAIT_MILLIS = 3_000L
private const val MIN_SPEECH_MILLIS = 1_000L

/**
 * The orb with Claude behind it. A tap opens the chat with the keyboard; a hold listens on
 * the device and, on release, opens the chat with what was said. Everything runs on the
 * main thread ([scope] must be a main scope). Nothing speech-related is created until the
 * first hold, and nothing that was said is ever logged.
 *
 * With [ClaudeBackend.ClaudeApp] the chat is never opened: a tap and a Wispr Flow hold open the
 * Claude app, and a hold hands what was said to it through [handoff]. A speech failure there is a
 * short message ([showError]), since there is no chat sheet to carry it.
 */
class ClaudeOrbController(
    private val speech: SpeechInput,
    private val settings: StateFlow<AiSettings>,
    private val hasKey: () -> Boolean,
    private val openChat: (ChatStart) -> Unit,
    private val handoff: ClaudeAppHandoff,
    private val showError: (AiError) -> Unit,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) : OrbController {
    private val _mode = MutableStateFlow(OrbMode.Idle)
    override val mode: StateFlow<OrbMode> = _mode.asStateFlow()

    override val contentDescription: Int = R.string.ai_orb_label

    private val _overlay = MutableStateFlow<ListeningState?>(null)

    /** What the listening overlay shows; null while it is hidden. */
    val overlay: StateFlow<ListeningState?> = _overlay.asStateFlow()

    private var listening = false
    private var finishing: Job? = null
    private var heldAt = 0L

    /** A Final or Failed that arrived before it was waited for. */
    private var kept: SpeechEvent? = null
    private var waiter: CompletableDeferred<SpeechEvent>? = null

    private fun inClaudeApp() = settings.value.backend == ClaudeBackend.ClaudeApp

    override fun onTap(actions: HomeActions) = if (inClaudeApp()) handoff.open() else openChat(ChatStart.Keyboard)

    override fun onHoldStart(actions: HomeActions) {
        if (listening || finishing?.isActive == true) return
        // No key is fine in Claude app mode: nothing goes to the API.
        val keyboardOnly = settings.value.voiceInput == VoiceInput.WisprFlow || (!inClaudeApp() && !hasKey())
        if (keyboardOnly) {
            deliver(ChatStart.Keyboard)
            return
        }
        when (speech.availability()) {
            SpeechAvailability.NoOnDeviceRecognizer -> deliver(ChatStart.Keyboard)
            SpeechAvailability.NoPermission -> deliver(ChatStart.SpeechFailed(AiError.MicPermission))
            SpeechAvailability.Ready -> {
                heldAt = now()
                kept = null
                listening = true
                _mode.value = OrbMode.Listening
                _overlay.value = ListeningState.Listening("")
                speech.start(settings.value.speechLanguage, ::onSpeech)
            }
        }
    }

    private fun onSpeech(event: SpeechEvent) {
        if (!listening && finishing?.isActive != true) return
        when (event) {
            SpeechEvent.Ready -> Unit
            is SpeechEvent.Partial -> if (listening) _overlay.value = ListeningState.Listening(event.text)
            is SpeechEvent.Final, is SpeechEvent.Failed -> {
                kept = event
                waiter?.complete(event)
            }
        }
    }

    override fun onHoldEnd(cancelled: Boolean) {
        if (!listening) return
        listening = false
        if (cancelled) {
            speech.cancel()
            kept = null
            hide()
            return
        }
        val heldFor = now() - heldAt
        speech.stop()
        _overlay.value = ListeningState.Finishing
        val deferred = CompletableDeferred<SpeechEvent>()
        waiter = deferred
        kept?.let { deferred.complete(it) }
        finishing = scope.launch {
            val result = withTimeoutOrNull(RESULT_WAIT_MILLIS) { deferred.await() }
            if (result == null) speech.cancel()
            val start = startFor(result, heldFor)
            if (start != null) deliver(start)
            kept = null
            waiter = null
            hide()
        }
    }

    private fun deliver(start: ChatStart) {
        if (!inClaudeApp()) {
            openChat(start)
            return
        }
        when (start) {
            ChatStart.Keyboard -> handoff.open()
            is ChatStart.Send -> handoff.send(start.text)
            // The chat sheet is the only place with an Allow button for the mic;
            // a toast would leave no way to grant it in this mode.
            is ChatStart.SpeechFailed ->
                if (start.error == AiError.MicPermission) openChat(start) else showError(start.error)
        }
    }

    private fun startFor(result: SpeechEvent?, heldFor: Long): ChatStart? = when {
        result is SpeechEvent.Final && result.text.isNotBlank() -> ChatStart.Send(result.text.trim(), true)
        result is SpeechEvent.Failed && result.error != AiError.SpeechNotUnderstood -> ChatStart.SpeechFailed(result.error)
        // Heard nothing: a quick press was probably a slip, a long one deserves an answer.
        heldFor >= MIN_SPEECH_MILLIS -> ChatStart.SpeechFailed(AiError.SpeechNotUnderstood)
        else -> null
    }

    private fun hide() {
        _overlay.value = null
        _mode.value = OrbMode.Idle
    }

    @Composable
    override fun Overlay(modifier: Modifier) {
        val state by overlay.collectAsState()
        state?.let { ListeningOverlay(it, modifier) }
    }
}
