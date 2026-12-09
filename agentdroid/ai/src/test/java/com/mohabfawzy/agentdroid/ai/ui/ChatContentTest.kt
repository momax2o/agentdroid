package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.ChatState
import com.mohabfawzy.agentdroid.ai.model.ChatTurn
import com.mohabfawzy.agentdroid.ai.model.Conversation
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val noop = ChatCallbacks({}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _, _ -> }, {}, {}, { _, _ -> })

    private fun turn(id: String, user: String, voice: Boolean = false, status: TurnStatus = TurnStatus.Done, answer: String = "ok") =
        ChatTurn(id, 1_764_800_000_000L, user, voice, answer, status)

    private fun conv(id: String, vararg turns: ChatTurn) =
        Conversation(id, 1, 1_764_800_000_000L, 1_764_800_000_000L, turns = turns.toList())

    private fun show(
        state: ChatState,
        input: String = "",
        banner: AiError? = null,
        callbacks: ChatCallbacks = noop,
        listening: ListeningState? = null,
        wrap: @androidx.compose.runtime.Composable (@androidx.compose.runtime.Composable () -> Unit) -> Unit = { it() },
    ) {
        val fr = FocusRequester()
        rule.setContent {
            wrap {
                GlassTheme(reduceMotion = true, arabic = false) {
                    ChatContent(state, input, listening, banner, true, callbacks, fr, Modifier.fillMaxSize())
                }
            }
        }
    }

    @Test
    fun voiceTurnShowsHeardLabel() {
        show(ChatState(loaded = true, conversations = listOf(conv("c1", turn("t1", "call mum", voice = true)))))
        rule.onNodeWithText("CLAUDE HEARD").assertIsDisplayed()
        rule.onNodeWithText("“call mum”").assertIsDisplayed()
    }

    @Test
    fun streamingShowsStopNotSend() {
        show(ChatState(loaded = true, busy = true, conversations = listOf(conv("c1", turn("t1", "hi", status = TurnStatus.Streaming, answer="")))))
        rule.onNodeWithContentDescription("Stop").assertIsDisplayed()
        rule.onNodeWithContentDescription("Send").assertDoesNotExist()
        rule.onNodeWithText("Thinking…").assertIsDisplayed()
    }

    @Test
    fun errorLineShowsItsActions() {
        var got: Pair<String?, AiAction>? = null
        show(
            ChatState(loaded = true),
            banner = AiError.Offline,
            callbacks = noop.copy(onErrorAction = { id, a -> got = id to a }),
        )
        rule.onNodeWithText("You're offline.").assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertEquals(null to AiAction.Retry, got)
    }

    @Test
    fun stoppedTurnOffersRetry() {
        var got: Pair<String?, AiAction>? = null
        show(
            ChatState(loaded = true, conversations = listOf(conv("c1", turn("t1", "hi", status = TurnStatus.Stopped, answer = "")))),
            callbacks = noop.copy(onErrorAction = { id, a -> got = id to a }),
        )
        rule.onNodeWithText("Stopped").assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertEquals("t1" to AiAction.Retry, got)
    }

    @Test
    fun earlierSeparatorOnOldConversations() {
        show(ChatState(loaded = true, conversations = listOf(conv("old", turn("t1", "first")), conv("new", turn("t2", "second")))))
        rule.onNodeWithText("Earlier", substring = true).assertIsDisplayed()
        rule.onNodeWithText("first").assertIsDisplayed()
    }

    @Test
    fun emptyStateShowsPrivacyLine() {
        show(ChatState(loaded = true))
        rule.onNodeWithText("Ask anything, or ask Claude to set an alarm, text someone or open an app.").assertIsDisplayed()
        rule.onNodeWithText("What you type or say, plus the date, time and time zone, goes to Anthropic. Nothing else is attached.").assertIsDisplayed()
    }

    @Test
    fun fitsAtDoubleFontScale() {
        show(
            ChatState(loaded = true),
            wrap = { content -> CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) { content() } },
        )
        val root = rule.onRoot().getBoundsInRoot()
        for (d in listOf("Talk", "Send", "Close")) {
            val n = rule.onNodeWithContentDescription(d)
            n.assertIsDisplayed()
            n.assertHeightIsAtLeast(48.dp)
            n.assertWidthIsAtLeast(48.dp)
            val b = n.getBoundsInRoot()
            assertTrue("$d right edge ${b.right} within ${root.right}", b.right <= root.right && b.left >= root.left)
        }
        rule.onNodeWithText("New chat").assertIsDisplayed()
        val mic = rule.onNodeWithContentDescription("Talk").getBoundsInRoot()
        val send = rule.onNodeWithContentDescription("Send").getBoundsInRoot()
        assertTrue(send.left - mic.right >= 16.dp)
    }

    @Test
    fun rtlMirrorsInputBar() {
        show(
            ChatState(loaded = true),
            wrap = { content -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() } },
        )
        val field = rule.onNode(hasSetTextAction()).getBoundsInRoot()
        val mic = rule.onNodeWithContentDescription("Talk").getBoundsInRoot()
        val send = rule.onNodeWithContentDescription("Send").getBoundsInRoot()
        assertTrue(field.left > mic.left)
        assertTrue(mic.left > send.left)
    }
}
