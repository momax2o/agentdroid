package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.ui.targetChipTag
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import com.mohabfawzy.agentdroid.ui.ai.ChatStart
import com.mohabfawzy.agentdroid.ui.ai.ClaudeOrbController
import com.mohabfawzy.agentdroid.ui.ai.FakeHandoff
import com.mohabfawzy.agentdroid.ui.ai.FakeSpeechInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real orb gesture driving the real controller and overlay: a hold, a move over a chip's
 * bounds and an up resolve to that chip; a move off it and an up resolve to the default.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class OrbPickGestureTest {
    @get:Rule
    val rule = createComposeRule()

    private val actions = object : HomeActions {
        override fun openSearch(query: String, keyboard: Boolean) = Unit
        override fun openPage(kind: PageKind) = Unit
    }
    private val speech = FakeSpeechInput(SpeechAvailability.Ready)
    private val handoff = FakeHandoff()
    private val opened = mutableListOf<ChatStart>()
    private val controller = ClaudeOrbController(
        speech = speech,
        settings = MutableStateFlow(AiSettings(defaultTarget = AskTarget.ClaudeApp)),
        hasKey = { true },
        openChat = { opened += it },
        handoff = handoff,
        showError = { _: AiError -> },
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()),
        now = { 0L },
    )

    private fun setContent() {
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .size(56.dp)
                            .testTag("orb")
                            .orbGestures(
                                onTap = {},
                                onHoldStart = { controller.onHoldStart(actions) },
                                onHoldEnd = { controller.onHoldEnd(it) },
                                onHoldMove = { controller.onHoldMove(it) },
                            ),
                    )
                    controller.Overlay(Modifier)
                }
            }
        }
    }

    /** Starts a hold on the orb and waits for the chips to be on screen. */
    private fun holdAndShowChips() {
        rule.onNodeWithTag("orb").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()
        speech.emit(SpeechEvent.Final("hi"))
    }

    /** Where a chip's centre is, in the orb node's own coordinates (what a touch move takes). */
    private fun chipFromOrb(target: AskTarget): Offset {
        val chip = rule.onNodeWithTag(targetChipTag(target)).fetchSemanticsNode().boundsInRoot
        val orb = rule.onNodeWithTag("orb").fetchSemanticsNode().boundsInRoot
        return chip.center - orb.topLeft
    }

    @Test
    fun aMoveOverAChipAndAnUpResolveToThatChip() {
        setContent()
        holdAndShowChips()
        val onChatGpt = chipFromOrb(AskTarget.ChatGpt)
        rule.onNodeWithTag("orb").performTouchInput { moveTo(onChatGpt) }
        rule.waitForIdle()
        rule.onNodeWithTag("orb").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("send:ChatGpt:hi"), handoff.calls)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aMoveOffTheChipAndAnUpOnTheOrbResolveToTheDefault() {
        setContent()
        holdAndShowChips()
        val onChatGpt = chipFromOrb(AskTarget.ChatGpt)
        rule.onNodeWithTag("orb").performTouchInput { moveTo(onChatGpt) }
        rule.waitForIdle()
        rule.onNodeWithTag("orb").performTouchInput { moveTo(center) }
        rule.waitForIdle()
        rule.onNodeWithTag("orb").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("send:ClaudeApp:hi"), handoff.calls)
    }

    @Test
    fun aDragDownReleaseCancelsEvenAfterTouchingAChip() {
        setContent()
        holdAndShowChips()
        val onChatGpt = chipFromOrb(AskTarget.ChatGpt)
        rule.onNodeWithTag("orb").performTouchInput { moveTo(onChatGpt) }
        rule.waitForIdle()
        rule.onNodeWithTag("orb").performTouchInput { moveTo(center + Offset(0f, 200f)) }
        rule.waitForIdle()
        rule.onNodeWithTag("orb").performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(handoff.calls.isEmpty())
        assertTrue(opened.isEmpty())
    }
}
