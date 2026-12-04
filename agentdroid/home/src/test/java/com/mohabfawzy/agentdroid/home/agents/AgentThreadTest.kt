package com.mohabfawzy.agentdroid.home.agents

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.AgentThread
import com.mohabfawzy.agentdroid.home.seams.Approval
import com.mohabfawzy.agentdroid.home.seams.AgentsState
import com.mohabfawzy.agentdroid.home.seams.ThreadEntry
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class AgentThreadTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val approval = Approval("ap1", "Run a shell command", "rm -rf build/")

    private fun thread(approval: Approval? = this.approval) = AgentThread(
        agent = TestAgents.working,
        entries = listOf(
            ThreadEntry.Message("m1", 1L, fromAgent = false, text = "Fix the checkout bug"),
            ThreadEntry.Step("s1", 2L, "Opened checkout.kt"),
            ThreadEntry.Message("m2", 3L, fromAgent = true, text = "Found it: a null total"),
        ),
        approval = approval,
        workedForMillis = 4 * TestAgents.Minute,
        stepCount = 7,
    )

    private fun showThread(
        thread: AgentThread = thread(),
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        onReply: (String) -> Unit = {},
        onAnswer: (Boolean) -> Unit = {},
        onStop: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                GlassTheme(reduceMotion = true) {
                    AgentThreadScreen(
                        thread = thread,
                        onReply = onReply,
                        onAnswer = onAnswer,
                        onStop = onStop,
                        onBack = onBack,
                    )
                }
            }
        }
    }

    private var clock = 1_000L
    private fun queue() = UndoQueue({ clock })

    /** The whole page over a fake source, with the thread of agent "w" open. */
    private fun openThread(source: FakeAgentSource, queue: UndoQueue) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                AgentsPage(source, queue, 5_000L, rememberLazyListState(), nowMillis = { TestAgents.Now })
            }
        }
        rule.onNodeWithTag(agentRowTag("w")).performClick()
        rule.waitForIdle()
    }

    private fun sourceWithThread(thread: AgentThread = thread()) = FakeAgentSource(
        AgentsState.Connected("Desk PC", TestAgents.all),
    ).also { it.setThread(thread) }

    // --- Layout --------------------------------------------------------------------------------------------

    @Test
    fun threadShowsTheLogAndHowLongItWorked() {
        showThread()
        rule.onNodeWithText("Fix the checkout bug").assertIsDisplayed()
        rule.onNodeWithText("Opened checkout.kt").assertIsDisplayed()
        rule.onNodeWithText("Found it: a null total").assertIsDisplayed()
        rule.onNodeWithText("Worked for 4m · 7 steps").assertIsDisplayed()
        // The agent's name heads the thread (it also labels the agent's own lines).
        rule.onNode(hasText("Dev") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertIsDisplayed()
    }

    @Test
    fun noApprovalNoCard() {
        showThread(thread(approval = null))
        rule.onAllNodesWithText("Approval needed").assertCountEquals(0)
        rule.onAllNodesWithText("Allow").assertCountEquals(0)
    }

    @Test
    fun approvalCardShowsTheTitleAndTheCommandInMonospace() {
        showThread()
        rule.onNodeWithText("Approval needed").assertIsDisplayed()
        rule.onNodeWithText("Run a shell command").assertIsDisplayed()
        val command = rule.onNodeWithText("rm -rf build/")
        command.assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        rule.runOnUiThread {
            command.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        }
        assertEquals(FontFamily.Monospace, results.single().layoutInput.style.fontFamily)
    }

    @Test
    fun approvalButtonsAtBottomWith16dp() {
        showThread()
        val root = rule.onRoot().getBoundsInRoot()
        val card = rule.onNodeWithTag(ApprovalCardTag).getBoundsInRoot()
        val allow = rule.onNodeWithTag(ApprovalAllowTag).getBoundsInRoot()
        val deny = rule.onNodeWithTag(ApprovalDenyTag).getBoundsInRoot()
        assertTrue("Allow is in the bottom 40%: ${allow.top} of ${root.height}", allow.top >= root.height * 0.6f)
        assertTrue("Deny is in the bottom 40%", deny.top >= root.height * 0.6f)
        assertTrue("Allow sits at the bottom of the card", allow.bottom <= card.bottom && card.bottom - allow.bottom <= 24.dp)
        assertTrue("Deny sits at the bottom of the card", deny.bottom <= card.bottom && card.bottom - deny.bottom <= 24.dp)
        assertTrue("Allow is 48dp tall: ${allow.height}", allow.height >= 48.dp - 0.5.dp)
        assertTrue("Deny is 48dp tall: ${deny.height}", deny.height >= 48.dp - 0.5.dp)
        val gap = deny.left - allow.right
        assertTrue("the gap between Allow and Deny is $gap", gap >= 16.dp - 0.5.dp)
    }

    @Test
    fun allowIsThePrimaryButtonAndDenyTheSecondary() {
        showThread()
        val allow = rule.onNodeWithTag(ApprovalAllowTag).captureToImage()
        val deny = rule.onNodeWithTag(ApprovalDenyTag).captureToImage()
        val allowFill = allow.toPixelMap()[10, allow.height / 2]
        val denyFill = deny.toPixelMap()[10, deny.height / 2]
        assertTrue("Allow is filled white: $allowFill", allowFill.red > 0.9f && allowFill.green > 0.9f)
        assertTrue("Deny is not filled white: $denyFill", denyFill.red < 0.5f)
    }

    @Test
    fun rtlMirrorsTheApprovalButtons() {
        showThread(direction = LayoutDirection.Rtl)
        val allow = rule.onNodeWithTag(ApprovalAllowTag).getBoundsInRoot()
        val deny = rule.onNodeWithTag(ApprovalDenyTag).getBoundsInRoot()
        assertTrue("Allow is to the right of Deny", allow.left >= deny.right + 16.dp - 0.5.dp)
    }

    @Test
    fun answersAreForwardedWithAllowOrDeny() {
        val answers = mutableListOf<Boolean>()
        showThread(onAnswer = { answers += it })
        rule.onNodeWithTag(ApprovalAllowTag).performClick()
        rule.onNodeWithTag(ApprovalDenyTag).performClick()
        assertEquals(listOf(true, false), answers)
    }

    @Test
    fun stopAtBottomAsksFirst() {
        var stops = 0
        showThread(onStop = { stops++ })
        val root = rule.onRoot().getBoundsInRoot()
        val stop = rule.onNodeWithTag(ThreadStopTag).getBoundsInRoot()
        val reply = rule.onNode(hasSetTextAction()).getBoundsInRoot()
        assertTrue("Stop is below the reply bar by 16dp: ${stop.top - reply.bottom}", stop.top - reply.bottom >= 16.dp - 0.5.dp)
        assertTrue("Stop is full width: ${stop.width} of ${root.width}", stop.width >= root.width - 48.dp)
        assertTrue("Stop is in the bottom 40%", stop.top >= root.height * 0.6f)
        assertTrue("Stop is 48dp tall", stop.height >= 48.dp - 0.5.dp)
        val fill = rule.onNodeWithTag(ThreadStopTag).captureToImage().toPixelMap().let { it[10, it.height / 2] }
        assertTrue("Stop is red: $fill", fill.red > 0.8f && fill.green < 0.4f)

        rule.onNodeWithTag(ThreadStopTag).performClick()
        rule.onNodeWithText("Stop Dev?").assertIsDisplayed()
        assertEquals("nothing runs before the confirm", 0, stops)
        rule.onNodeWithTag(StopConfirmTag).performClick()
        assertEquals(1, stops)
        rule.onAllNodesWithText("Stop Dev?").assertCountEquals(0)
    }

    @Test
    fun cancellingTheThreadStopStopsNothing() {
        var stops = 0
        showThread(onStop = { stops++ })
        rule.onNodeWithTag(ThreadStopTag).performClick()
        rule.onNodeWithTag(StopCancelTag).performClick()
        assertEquals(0, stops)
        rule.onAllNodesWithText("Stop Dev?").assertCountEquals(0)
    }

    @Test
    fun backCloses() {
        var backs = 0
        showThread(onBack = { backs++ })
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, backs)
    }

    @Test
    fun theBackButtonCloses() {
        var backs = 0
        showThread(onBack = { backs++ })
        rule.onNodeWithContentDescription("Back to agents").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun approvalAndStopSurviveDoubleFontScale() {
        showThread(fontScale = 2f)
        rule.onNodeWithTag(ApprovalAllowTag).assertIsDisplayed()
        rule.onNodeWithTag(ApprovalDenyTag).assertIsDisplayed()
        rule.onNodeWithTag(ThreadStopTag).assertIsDisplayed()
        val allow = rule.onNodeWithTag(ApprovalAllowTag).getBoundsInRoot()
        assertTrue("Allow is ${allow.height} tall", allow.height >= 48.dp - 0.5.dp)
    }

    // --- Through the page: the Undo hold -------------------------------------------------------------------

    @Test
    fun allowIsHeldThenAnswers() {
        val source = sourceWithThread()
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ApprovalAllowTag).performClick()
        rule.waitForIdle()
        assertEquals("nothing is answered while the hold runs", emptyList<Any>(), source.answers)
        val offer = q.current.value
        assertNotNull("Allow is on the undo queue", offer)
        assertEquals("Allowing in 5 s", offer!!.label)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(listOf(Triple("w", "ap1", true)), source.answers)
    }

    @Test
    fun denyIsHeldThenAnswers() {
        val source = sourceWithThread()
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ApprovalDenyTag).performClick()
        rule.waitForIdle()
        assertEquals(emptyList<Any>(), source.answers)
        val offer = q.current.value!!
        assertEquals("Denying in 5 s", offer.label)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(listOf(Triple("w", "ap1", false)), source.answers)
    }

    @Test
    fun undoBringsTheApprovalBackAndAnswersNothing() {
        val source = sourceWithThread()
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ApprovalAllowTag).performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Approval needed").assertCountEquals(0)
        q.undo(q.current.value!!.id)
        rule.waitForIdle()
        rule.onNodeWithText("Approval needed").assertIsDisplayed()
        assertEquals(emptyList<Any>(), source.answers)
    }

    @Test
    fun replyIsHeldThenSent() {
        val source = sourceWithThread()
        val q = queue()
        openThread(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("go on")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        assertEquals(emptyList<Pair<String?, String>>(), source.sends)
        val offer = q.current.value!!
        assertEquals("Sending in 5 s", offer.label)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(listOf<Pair<String?, String>>("w" to "go on"), source.sends)
    }

    @Test
    fun threadStopRunsRightAfterTheConfirmWithNoHold() {
        val source = sourceWithThread()
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ThreadStopTag).performClick()
        rule.onNodeWithTag(StopConfirmTag).performClick()
        rule.waitForIdle()
        assertEquals(listOf("w"), source.stops)
        assertNull(q.current.value)
    }

    @Test
    fun backFromTheThreadShowsTheAgentsAgain() {
        val source = sourceWithThread()
        openThread(source, queue())
        rule.onAllNodesWithText("Your team · 5").assertCountEquals(0)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("Your team · 5").assertIsDisplayed()
        rule.onAllNodesWithText("Worked for 4m · 7 steps").assertCountEquals(0)
    }

    @Test
    fun noSecondAnswerWhileTheFirstIsInFlight() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val source = object : FakeAgentSource(AgentsState.Connected("Desk PC", TestAgents.all)) {
            override suspend fun answerApproval(agentId: String, approvalId: String, allow: Boolean): Result<Unit> {
                answers += Triple(agentId, approvalId, allow)
                gate.await()
                return Result.success(Unit)
            }
        }.also { it.setThread(thread()) }
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ApprovalAllowTag).performClick()
        rule.waitForIdle()
        // Expire off the UI thread: the commit suspends on the gate.
        val job = kotlinx.coroutines.GlobalScope.launch { q.expire(q.current.value!!.id) }
        rule.waitUntil(2_000) { source.answers.size == 1 }
        rule.waitForIdle()
        rule.onAllNodesWithTag(ApprovalAllowTag).assertCountEquals(0)
        rule.onAllNodesWithTag(ApprovalDenyTag).assertCountEquals(0)
        gate.complete(Unit)
        runBlocking { job.join() }
        assertEquals(1, source.answers.size)
    }

    @Test
    fun aFailedAnswerBringsTheCardBackWithAnError() {
        val source = sourceWithThread().apply { answerResult = Result.failure(IllegalStateException("down")) }
        val q = queue()
        openThread(source, q)
        rule.onNodeWithTag(ApprovalAllowTag).performClick()
        rule.waitForIdle()
        rule.runOnIdle { runBlocking { q.expire(q.current.value!!.id) } }
        rule.waitForIdle()
        rule.onNodeWithTag(ApprovalAllowTag).assertIsDisplayed()
        rule.onNodeWithText("Couldn't send. Try again.").assertIsDisplayed()
    }

    @Test
    fun aThreadThatResolvesToNullClosesTheOverlay() {
        val source = sourceWithThread()
        openThread(source, queue())
        rule.onAllNodesWithText("Your team · 5").assertCountEquals(0)
        source.threads.getValue("w").value = null
        rule.waitForIdle()
        rule.onNodeWithText("Your team · 5").assertIsDisplayed()
        rule.onAllNodesWithText("Worked for 4m · 7 steps").assertCountEquals(0)
    }
}
