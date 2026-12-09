package com.mohabfawzy.agentdroid.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.ui.ListeningOverlay
import com.mohabfawzy.agentdroid.ai.ui.ListeningState
import com.mohabfawzy.agentdroid.ai.ui.PickerChip
import com.mohabfawzy.agentdroid.ai.ui.TargetPicker
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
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
 * The orb with Claude behind it. A tap opens the default target ([AiSettings.defaultTarget]); a hold
 * listens on the device and, on release, sends what was said. While held, the other available apps
 * show above the orb: sliding onto one before letting go sends there instead ([onHoldMove] reports the
 * finger, [Overlay] reports where the chips are). Everything runs on the main thread ([scope] must be a
 * main scope). Nothing speech-related is created until the first hold, and nothing that was said is
 * ever logged.
 *
 * A target that is Agentdroid opens the chat sheet; an app target is handed the text through [handoff],
 * and a speech failure there is a short message ([showError], except a missing microphone, whose Allow
 * button lives in the chat sheet).
 */
class ClaudeOrbController(
    private val speech: SpeechInput,
    private val settings: StateFlow<AiSettings>,
    private val hasKey: () -> Boolean,
    private val openChat: (ChatStart) -> Unit,
    private val handoff: AppHandoff,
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

    private val _picker = MutableStateFlow<TargetPicker?>(null)

    /** The apps to slide onto while the orb is held; null when there is nothing to pick or no hold. */
    val picker: StateFlow<TargetPicker?> = _picker.asStateFlow()

    /** Where each chip is on screen (root coordinates), reported by the overlay. */
    private val chipBounds = mutableMapOf<AskTarget, Rect>()
    private var offered: List<PickerChip> = emptyList()
    private var holdDefault = AskTarget.Agentdroid
    private var hovered: AskTarget? = null
    private var anchor: Offset? = null

    private var listening = false
    private var finishing: Job? = null
    private var heldAt = 0L

    /** A Final or Failed that arrived before it was waited for. */
    private var kept: SpeechEvent? = null
    private var waiter: CompletableDeferred<SpeechEvent>? = null

    private fun defaultTarget() = settings.value.defaultTarget

    override fun onTap(actions: HomeActions) = deliver(ChatStart.Keyboard, defaultTarget())

    override fun onHoldStart(actions: HomeActions) {
        if (listening || finishing?.isActive == true) return
        val target = defaultTarget()
        // No key is fine for an app target: nothing goes to the API.
        val keyboardOnly = settings.value.voiceInput == VoiceInput.WisprFlow || (target == AskTarget.Agentdroid && !hasKey())
        if (keyboardOnly) {
            deliver(ChatStart.Keyboard, target)
            return
        }
        when (speech.availability()) {
            SpeechAvailability.NoOnDeviceRecognizer -> deliver(ChatStart.Keyboard, target)
            SpeechAvailability.NoPermission -> deliver(ChatStart.SpeechFailed(AiError.MicPermission), target)
            SpeechAvailability.Ready -> {
                heldAt = now()
                kept = null
                holdDefault = target
                hovered = null
                anchor = null
                chipBounds.clear()
                offered = offeredChips(target)
                publishPicker()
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

    /** The available apps other than [default], then [default] itself. Empty when there is nothing else to pick. */
    private fun offeredChips(default: AskTarget): List<PickerChip> {
        val others = AskTarget.entries
            .filter { it != default && (if (it == AskTarget.Agentdroid) hasKey() else handoff.isInstalled(it)) }
        if (others.isEmpty()) return emptyList()
        return others.map { PickerChip(it, isDefault = false) } + PickerChip(default, isDefault = true)
    }

    private fun publishPicker() {
        val chips = offered
        _picker.value = if (chips.isEmpty()) null else {
            TargetPicker(chips, chips.indexOfFirst { it.target == (hovered ?: holdDefault) }, anchor)
        }
    }

    /** The overlay's report of where a chip is, in root coordinates. */
    internal fun onChipBounds(target: AskTarget, bounds: Rect) {
        chipBounds[target] = bounds
    }

    /** The finger during a hold, in root coordinates. The first one is where it landed. */
    override fun onHoldMove(position: Offset) {
        if (!listening) return
        val first = anchor == null
        if (first) anchor = position
        val over = chipBounds.entries.firstOrNull { position in it.value }?.key
        if (first || over != hovered) {
            hovered = over
            publishPicker()
        }
    }

    override fun onHoldEnd(cancelled: Boolean) {
        if (!listening) return
        listening = false
        // Over a chip: that app. Anywhere else (the orb included): the default.
        val target = hovered ?: holdDefault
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
            if (start != null) deliver(start, target)
            kept = null
            waiter = null
            hide()
        }
    }

    private fun deliver(start: ChatStart, target: AskTarget) {
        if (target == AskTarget.Agentdroid) {
            openChat(start)
            return
        }
        when (start) {
            ChatStart.Keyboard -> handoff.open(target)
            is ChatStart.Send -> handoff.send(target, start.text)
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
        _picker.value = null
        chipBounds.clear()
        hovered = null
        anchor = null
        _mode.value = OrbMode.Idle
    }

    @Composable
    override fun Overlay(modifier: Modifier) {
        val state by overlay.collectAsState()
        val picker by picker.collectAsState()
        state?.let { ListeningOverlay(it, modifier, picker, ::onChipBounds) }
    }
}
