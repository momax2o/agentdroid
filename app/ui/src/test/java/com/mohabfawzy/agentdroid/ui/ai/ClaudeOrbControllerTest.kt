package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.ui.ListeningState
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.SpeechLanguage
import com.mohabfawzy.agentdroid.data.VoiceInput
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSpeechInput(var availability: SpeechAvailability = SpeechAvailability.Ready) : SpeechInput {
    var availabilityCalls = 0
    var starts = 0
    var stops = 0
    var cancels = 0
    var language: SpeechLanguage? = null
    private var listener: ((SpeechEvent) -> Unit)? = null

    override fun availability(): SpeechAvailability = availability.also { availabilityCalls++ }

    override fun start(language: SpeechLanguage, onEvent: (SpeechEvent) -> Unit) {
        starts++
        this.language = language
        listener = onEvent
    }

    override fun stop() { stops++ }
    override fun cancel() { cancels++ }
    override fun downloadLanguage(language: SpeechLanguage) = Unit

    fun emit(event: SpeechEvent) = listener!!.invoke(event)
}

private object NoActions : HomeActions {
    override fun openSearch(query: String, keyboard: Boolean) = Unit
    override fun openPage(kind: PageKind) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
private class Harness(
    scope: TestScope,
    settings: AiSettings = AiSettings(),
    hasKey: Boolean = true,
    availability: SpeechAvailability = SpeechAvailability.Ready,
) {
    val speech = FakeSpeechInput(availability)
    val opened = mutableListOf<ChatStart>()
    var clock = 0L
    val controller = ClaudeOrbController(
        speech = speech,
        settings = MutableStateFlow(settings),
        hasKey = { hasKey },
        openChat = { opened += it },
        scope = CoroutineScope(UnconfinedTestDispatcher(scope.testScheduler) + SupervisorJob()),
        now = { clock },
    )

    fun hold(ms: Long, cancelled: Boolean = false) {
        controller.onHoldStart(NoActions)
        clock += ms
        controller.onHoldEnd(cancelled)
    }
}

class ClaudeOrbControllerTest {
    @Test
    fun tapOpensKeyboard() = runTest {
        val h = Harness(this)
        h.controller.onTap(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.Keyboard), h.opened)
    }

    @Test
    fun wisprFlowHoldOpensKeyboard() = runTest {
        val h = Harness(this, settings = AiSettings(voiceInput = VoiceInput.WisprFlow))
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.Keyboard), h.opened)
        assertEquals(0, h.speech.starts)
    }

    @Test
    fun noKeyHoldOpensKeyboard() = runTest {
        val h = Harness(this, hasKey = false)
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.Keyboard), h.opened)
        assertEquals(0, h.speech.starts)
    }

    @Test
    fun noRecognizerHoldOpensKeyboard() = runTest {
        val h = Harness(this, availability = SpeechAvailability.NoOnDeviceRecognizer)
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.Keyboard), h.opened)
        assertEquals(0, h.speech.starts)
    }

    @Test
    fun noPermissionOpensMicPermission() = runTest {
        val h = Harness(this, availability = SpeechAvailability.NoPermission)
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.SpeechFailed(AiError.MicPermission)), h.opened)
        assertEquals(0, h.speech.starts)
    }

    @Test
    fun holdListensAndReleaseSendsVoice() = runTest {
        val h = Harness(this, settings = AiSettings(speechLanguage = SpeechLanguage.ArabicEgypt))
        h.controller.onHoldStart(NoActions)
        assertEquals(OrbMode.Listening, h.controller.mode.value)
        assertEquals(ListeningState.Listening(""), h.controller.overlay.value)
        assertEquals(SpeechLanguage.ArabicEgypt, h.speech.language)
        h.speech.emit(SpeechEvent.Partial("set an alarm"))
        assertEquals(ListeningState.Listening("set an alarm"), h.controller.overlay.value)
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = false)
        assertEquals(1, h.speech.stops)
        assertEquals(ListeningState.Finishing, h.controller.overlay.value)
        assertTrue(h.opened.isEmpty())
        h.speech.emit(SpeechEvent.Final("set an alarm for 7"))
        assertEquals(listOf<ChatStart>(ChatStart.Send("set an alarm for 7", true)), h.opened)
        assertEquals(OrbMode.Idle, h.controller.mode.value)
        assertNull(h.controller.overlay.value)
    }

    @Test
    fun finalBeforeReleaseIsUsed() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.speech.emit(SpeechEvent.Final("open maps"))
        assertTrue(h.opened.isEmpty())
        h.clock += 1_500
        h.controller.onHoldEnd(cancelled = false)
        assertEquals(listOf<ChatStart>(ChatStart.Send("open maps", true)), h.opened)
        assertNull(h.controller.overlay.value)
    }

    @Test
    fun quickEmptyHoldDoesNothing() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.clock += 400
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final(""))
        assertTrue(h.opened.isEmpty())
        assertEquals(OrbMode.Idle, h.controller.mode.value)
        assertNull(h.controller.overlay.value)
    }

    @Test
    fun silentHoldOpensNotUnderstood() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.clock += 1_500
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final(""))
        assertEquals(listOf<ChatStart>(ChatStart.SpeechFailed(AiError.SpeechNotUnderstood)), h.opened)
    }

    @Test
    fun otherFailureOpensTheError() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.clock += 300
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Failed(AiError.SpeechPackMissing))
        assertEquals(listOf<ChatStart>(ChatStart.SpeechFailed(AiError.SpeechPackMissing)), h.opened)
    }

    @Test
    fun finalResultTimeoutEndsListening() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.controller.onHoldEnd(cancelled = false)
        assertEquals(ListeningState.Finishing, h.controller.overlay.value)
        advanceTimeBy(2_900)
        runCurrent()
        assertEquals(ListeningState.Finishing, h.controller.overlay.value)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(OrbMode.Idle, h.controller.mode.value)
        assertNull(h.controller.overlay.value)
        assertEquals(1, h.speech.cancels)
    }

    @Test
    fun cancelledHoldCancelsRecognizer() = runTest {
        val h = Harness(this)
        h.hold(2_000, cancelled = true)
        assertEquals(1, h.speech.cancels)
        assertEquals(0, h.speech.stops)
        assertTrue(h.opened.isEmpty())
        assertEquals(OrbMode.Idle, h.controller.mode.value)
        assertNull(h.controller.overlay.value)
    }

    @Test
    fun nothingCreatedBeforeFirstHold() = runTest {
        val h = Harness(this)
        h.controller.onTap(NoActions)
        assertEquals(0, h.speech.starts)
        assertEquals(0, h.speech.availabilityCalls)
    }
}
