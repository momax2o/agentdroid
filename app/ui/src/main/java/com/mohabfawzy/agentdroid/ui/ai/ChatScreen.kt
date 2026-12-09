package com.mohabfawzy.agentdroid.ui.ai

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import com.mohabfawzy.agentdroid.ai.chat.ChatEngine
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.ui.ChatCallbacks
import com.mohabfawzy.agentdroid.ai.ui.ChatContent
import com.mohabfawzy.agentdroid.ai.ui.ListeningState
import com.mohabfawzy.agentdroid.ai.voice.AnswerSpeaker
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

private val errorJson = Json

/**
 * The wiring of the chat sheet: it reads the engine, the speech input and the speaker from
 * Koin and hands [ChatContent] its state and callbacks. [startId] counts the starts the
 * activity was given; each one is acted on once, even across a rotation (it is saved here).
 */
@Composable
internal fun ChatScreen(
    start: ChatStart,
    startId: Int,
    onFinish: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val engine = koinInject<ChatEngine>()
    val keys = koinInject<ApiKeyStore>()
    val speech = koinInject<SpeechInput>()
    val speaker = koinInject<AnswerSpeaker>()
    val prefs = koinInject<AgentdroidPrefs>()

    val state by engine.state.collectAsState()
    val settings by prefs.ai.collectAsState(initial = AiSettings())
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }

    var input by rememberSaveable { mutableStateOf("") }
    var bannerJson by rememberSaveable { mutableStateOf<String?>(null) }
    val banner: AiError? = bannerJson?.let { errorJson.decodeFromString(AiError.serializer(), it) }
    fun setBanner(error: AiError?) {
        bannerJson = error?.let { errorJson.encodeToString(AiError.serializer(), it) }
    }

    var listening by remember { mutableStateOf<ListeningState?>(null) }
    var handledStart by rememberSaveable { mutableIntStateOf(-1) }

    // The key read can be slow (Keystore): never on the main thread.
    fun send(text: String, viaVoice: Boolean) {
        speaker.stop()
        scope.launch(Dispatchers.Default) {
            val accepted = engine.send(text, viaVoice)
            if (accepted) {
                input = ""
                setBanner(null)
            } else if (text.isNotBlank()) {
                // No key: keep what was said or typed, and say why.
                input = text
                setBanner(AiError.NoKey)
            }
        }
    }

    fun startListening() {
        speaker.stop()
        when (speech.availability()) {
            SpeechAvailability.NoOnDeviceRecognizer -> setBanner(AiError.SpeechUnavailable)
            SpeechAvailability.NoPermission -> setBanner(AiError.MicPermission)
            SpeechAvailability.Ready -> {
                setBanner(null)
                listening = ListeningState.Listening("")
                speech.start(settings.speechLanguage) { event ->
                    when (event) {
                        SpeechEvent.Ready -> Unit
                        is SpeechEvent.Partial -> listening = ListeningState.Listening(event.text)
                        is SpeechEvent.Final -> {
                            listening = null
                            if (event.text.isBlank()) setBanner(AiError.SpeechNotUnderstood) else send(event.text, true)
                        }
                        is SpeechEvent.Failed -> {
                            listening = null
                            setBanner(event.error)
                        }
                    }
                }
            }
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening()
    }

    // The initial action runs once per start, and not again after a rotation or a restore.
    LaunchedEffect(startId) {
        if (handledStart == startId) return@LaunchedEffect
        handledStart = startId
        when (val action = initialAction(start, keys.hasKey.value)) {
            is InitialAction.Send -> send(action.text, action.viaVoice)
            is InitialAction.Prefill -> {
                input = action.text
                setBanner(action.banner)
            }
            is InitialAction.Banner -> setBanner(action.error)
            InitialAction.FocusKeyboard -> focus.requestFocus()
        }
    }

    // Speak the answer when the turn that was streaming here finishes, if it was asked by voice.
    val lastTurn = state.conversations.lastOrNull()?.turns?.lastOrNull()
    var previous by remember { mutableStateOf<Pair<String, TurnStatus>?>(null) }
    LaunchedEffect(lastTurn?.id, lastTurn?.status) {
        val before = previous
        previous = lastTurn?.let { it.id to it.status }
        if (lastTurn != null && lastTurn.status == TurnStatus.Done && lastTurn.viaVoice && settings.speakAnswers &&
            before == lastTurn.id to TurnStatus.Streaming
        ) {
            speaker.speak(lastTurn.answer)
        }
    }

    DisposableEffect(Unit) {
        // A rotation drops this composition's callbacks: end the session they belong to.
        onDispose { if (listening != null) speech.cancel() }
    }

    val callbacks = ChatCallbacks(
        onInputChange = { input = it },
        onSend = {
            val text = input.trim()
            if (text.isNotEmpty()) send(text, false)
        },
        onStop = {
            speaker.stop()
            engine.cancel()
        },
        onMic = {
            if (listening != null) {
                speech.stop()
                listening = ListeningState.Finishing
            } else {
                startListening()
            }
        },
        onClose = onFinish,
        onNewChat = {
            speaker.stop()
            engine.newChat()
            setBanner(null)
        },
        onErrorAction = { turnId, action ->
            when (action) {
                AiAction.OpenSettings -> onOpenSettings()
                AiAction.Allow -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                AiAction.TryAgain -> startListening()
                AiAction.TypeInstead -> {
                    setBanner(null)
                    val refused = state.conversations.lastOrNull()?.turns
                        ?.firstOrNull { it.id == turnId && it.status == TurnStatus.Refused }
                    if (refused != null) input = refused.userText
                    focus.requestFocus()
                }
                AiAction.Download -> speech.downloadLanguage(settings.speechLanguage)
                AiAction.Retry -> if (turnId != null) {
                    speaker.stop()
                    scope.launch(Dispatchers.Default) { engine.retry(turnId) }
                }
                AiAction.NewChat -> {
                    engine.newChat()
                    setBanner(null)
                }
            }
        },
        onToggleStep = engine::setChecked,
        onConfirmPlan = engine::confirmPlan,
        onCancelPlan = engine::cancelPlan,
        onOpenStep = engine::openStep,
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onFinish)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassSheet(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                // The sheet takes its own taps: only the scrim around it closes the chat.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
            onDismissRequest = onFinish,
        ) {
            ChatContent(
                state = state,
                input = input,
                listening = listening,
                banner = banner,
                canCall = false, // Calls are dial-only: there is no CALL_PHONE permission to check.
                callbacks = callbacks,
                focusRequester = focus,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
