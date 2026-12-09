package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.ui.ListeningState
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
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

internal class FakeSpeechInput(var availability: SpeechAvailability = SpeechAvailability.Ready) : SpeechInput {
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

internal class FakeHandoff(val installed: MutableSet<AskTarget> = AskTarget.entries.toMutableSet()) : AppHandoff {
    val calls = mutableListOf<String>()
    override fun isInstalled(target: AskTarget) = target in installed
    override fun open(target: AskTarget) { calls += "open:${target.name}" }
    override fun send(target: AskTarget, text: String) { calls += "send:${target.name}:$text" }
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
    installed: Set<AskTarget> = AskTarget.entries.toSet(),
) {
    val speech = FakeSpeechInput(availability)
    val opened = mutableListOf<ChatStart>()
    val handoff = FakeHandoff(installed.toMutableSet())
    val errors = mutableListOf<AiError>()
    var clock = 0L
    val controller = ClaudeOrbController(
        speech = speech,
        settings = MutableStateFlow(settings),
        hasKey = { hasKey },
        openChat = { opened += it },
        handoff = handoff,
        showError = { errors += it },
        scope = CoroutineScope(UnconfinedTestDispatcher(scope.testScheduler) + SupervisorJob()),
        now = { clock },
    )

    /** Puts the chips in a row at y 0..50, 100 wide each, left to right, as the overlay would report them. */
    fun chips(vararg targets: AskTarget) {
        targets.forEachIndexed { i, t -> controller.onChipBounds(t, Rect(i * 120f, 0f, i * 120f + 100f, 50f)) }
    }

    fun chipCenter(index: Int) = Offset(index * 120f + 50f, 25f)

    fun hold(ms: Long, cancelled: Boolean = false) {
        controller.onHoldStart(NoActions)
        clock += ms
        controller.onHoldEnd(cancelled)
    }
}

class ClaudeOrbControllerTest {
    private val claudeApp = AiSettings(defaultTarget = AskTarget.ClaudeApp)

    @Test
    fun claudeAppTapOpensTheAppNeverTheChat() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onTap(NoActions)
        assertEquals(listOf("open:ClaudeApp"), h.handoff.calls)
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun claudeAppHoldHandsWhatWasSaid() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final("  set an alarm "))
        assertEquals(listOf("send:ClaudeApp:set an alarm"), h.handoff.calls)
        assertTrue(h.opened.isEmpty())
        assertNull(h.controller.overlay.value)
        assertEquals(OrbMode.Idle, h.controller.mode.value)
    }

    @Test
    fun claudeAppHoldWithNoKeyStillListens() = runTest {
        val h = Harness(this, settings = claudeApp, hasKey = false)
        h.controller.onHoldStart(NoActions)
        assertEquals(1, h.speech.starts)
        assertEquals(OrbMode.Listening, h.controller.mode.value)
        assertTrue(h.handoff.calls.isEmpty())
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun claudeAppWisprFlowHoldOpensTheApp() = runTest {
        val h = Harness(this, settings = claudeApp.copy(voiceInput = VoiceInput.WisprFlow))
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf("open:ClaudeApp"), h.handoff.calls)
        assertEquals(0, h.speech.starts)
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun claudeAppMissingMicOpensTheChatForItsAllowButton() = runTest {
        val noMic = Harness(this, settings = claudeApp, availability = SpeechAvailability.NoPermission)
        noMic.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.SpeechFailed(AiError.MicPermission)), noMic.opened)
        assertTrue(noMic.errors.isEmpty())
        assertTrue(noMic.handoff.calls.isEmpty())
    }

    @Test
    fun claudeAppSpeechFailuresShowAMessageNeverTheChat() = runTest {

        val silent = Harness(this, settings = claudeApp)
        silent.controller.onHoldStart(NoActions)
        silent.clock += 1_500
        silent.controller.onHoldEnd(cancelled = false)
        silent.speech.emit(SpeechEvent.Final(""))
        assertEquals(listOf<AiError>(AiError.SpeechNotUnderstood), silent.errors)

        for (h in listOf(silent)) {
            assertTrue(h.opened.isEmpty())
            assertTrue(h.handoff.calls.isEmpty())
        }
    }

    @Test
    fun claudeAppWithoutARecognizerOpensTheApp() = runTest {
        val h = Harness(this, settings = claudeApp, availability = SpeechAvailability.NoOnDeviceRecognizer)
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf("open:ClaudeApp"), h.handoff.calls)
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun agentdroidDefaultNeverTouchesAnApp() = runTest {
        val h = Harness(this)
        h.controller.onTap(NoActions)
        h.hold(2_000)
        h.speech.emit(SpeechEvent.Final("open maps"))
        assertTrue(h.handoff.calls.isEmpty())
        assertEquals(2, h.opened.size)
    }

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

    // Slide to pick -----------------------------------------------------------------------------

    @Test
    fun releaseOverTheChatGptChipSendsThere() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.controller.onHoldMove(Offset(60f, 400f))
        h.chips(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid, AskTarget.ClaudeApp)
        h.controller.onHoldMove(h.chipCenter(0))
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final("hi"))
        assertEquals(listOf("send:ChatGpt:hi"), h.handoff.calls)
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun releaseOnTheOrbSendsToTheDefault() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.chips(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid, AskTarget.ClaudeApp)
        h.controller.onHoldMove(h.chipCenter(1))
        h.controller.onHoldMove(Offset(60f, 400f))
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final("hi"))
        assertEquals(listOf("send:ClaudeApp:hi"), h.handoff.calls)
    }

    @Test
    fun slidingOntoAgentdroidOpensTheChatWithSend() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.chips(AskTarget.Agentdroid, AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.ClaudeApp)
        h.controller.onHoldMove(h.chipCenter(0))
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final("open maps"))
        assertEquals(listOf<ChatStart>(ChatStart.Send("open maps", true)), h.opened)
        assertTrue(h.handoff.calls.isEmpty())
    }

    @Test
    fun aDragDownReleaseIsCancelledAndSendsNothing() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.chips(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid, AskTarget.ClaudeApp)
        h.controller.onHoldMove(h.chipCenter(0))
        h.clock += 2_000
        h.controller.onHoldEnd(cancelled = true)
        h.speech.emit(SpeechEvent.Final("hi"))
        assertTrue(h.handoff.calls.isEmpty())
        assertTrue(h.opened.isEmpty())
        assertNull(h.controller.picker.value)
        assertEquals(1, h.speech.cancels)
    }

    @Test
    fun aSlideWithNothingSaidStillFollowsTheSlipRules() = runTest {
        val h = Harness(this, settings = claudeApp)
        h.controller.onHoldStart(NoActions)
        h.chips(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid, AskTarget.ClaudeApp)
        h.controller.onHoldMove(h.chipCenter(0))
        h.clock += 300
        h.controller.onHoldEnd(cancelled = false)
        h.speech.emit(SpeechEvent.Final(""))
        assertTrue(h.handoff.calls.isEmpty())
        assertTrue(h.opened.isEmpty())
        assertTrue(h.errors.isEmpty())
    }

    @Test
    fun onlyAvailableTargetsAreOffered() = runTest {
        val h = Harness(this, settings = claudeApp, hasKey = false, installed = setOf(AskTarget.ClaudeApp, AskTarget.MausBot))
        h.controller.onHoldStart(NoActions)
        val picker = h.controller.picker.value!!
        // ChatGPT is not installed and Agentdroid has no key: only MausBot, then the default.
        assertEquals(listOf(AskTarget.MausBot, AskTarget.ClaudeApp), picker.chips.map { it.target })
        assertEquals(listOf(false, true), picker.chips.map { it.isDefault })
    }

    @Test
    fun theDefaultIsHighlightedUntilTheFingerIsOnAChip() = runTest {
        val h = Harness(this)
        h.controller.onHoldStart(NoActions)
        h.controller.onHoldMove(Offset(60f, 400f))
        val chips = h.controller.picker.value!!.chips
        assertEquals(listOf(AskTarget.ClaudeApp, AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid), chips.map { it.target })
        assertEquals(AskTarget.Agentdroid, chips[h.controller.picker.value!!.highlighted].target)
        assertEquals(Offset(60f, 400f), h.controller.picker.value!!.anchor)
        h.chips(AskTarget.ClaudeApp, AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.Agentdroid)
        h.controller.onHoldMove(h.chipCenter(1))
        assertEquals(1, h.controller.picker.value!!.highlighted)
        h.controller.onHoldMove(Offset(60f, 400f))
        assertEquals(3, h.controller.picker.value!!.highlighted)
    }

    @Test
    fun nothingToPickMeansNoRow() = runTest {
        val h = Harness(this, settings = claudeApp, hasKey = false, installed = setOf(AskTarget.ClaudeApp))
        h.controller.onHoldStart(NoActions)
        assertNull(h.controller.picker.value)
    }

    @Test
    fun noRowBeforeAHold() = runTest {
        val h = Harness(this)
        h.controller.onTap(NoActions)
        h.controller.onHoldMove(Offset(1f, 1f))
        assertNull(h.controller.picker.value)
    }

    @Test
    fun tapOpensTheDefaultTarget() = runTest {
        val h = Harness(this, settings = AiSettings(defaultTarget = AskTarget.ChatGpt))
        h.controller.onTap(NoActions)
        assertEquals(listOf("open:ChatGpt"), h.handoff.calls)
        assertTrue(h.opened.isEmpty())
    }

    @Test
    fun wisprFlowHoldOpensTheDefaultTarget() = runTest {
        val h = Harness(this, settings = AiSettings(defaultTarget = AskTarget.MausBot, voiceInput = VoiceInput.WisprFlow))
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf("open:MausBot"), h.handoff.calls)
        assertEquals(0, h.speech.starts)
        assertNull(h.controller.picker.value)
    }

    @Test
    fun aMissingMicOpensTheChatSheetWhateverTheTarget() = runTest {
        val h = Harness(this, settings = AiSettings(defaultTarget = AskTarget.ChatGpt), availability = SpeechAvailability.NoPermission)
        h.controller.onHoldStart(NoActions)
        assertEquals(listOf<ChatStart>(ChatStart.SpeechFailed(AiError.MicPermission)), h.opened)
        assertTrue(h.handoff.calls.isEmpty())
    }

    @Test
    fun anAppTargetNotInstalledStillGoesThroughTheHandoffWhichSaysSo() = runTest {
        val h = Harness(this, settings = AiSettings(defaultTarget = AskTarget.ChatGpt), installed = emptySet())
        h.controller.onTap(NoActions)
        assertEquals(listOf("open:ChatGpt"), h.handoff.calls)
    }
}
