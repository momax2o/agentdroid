package com.mohabfawzy.agentdroid.home.agents

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.AgentStatus
import com.mohabfawzy.agentdroid.home.seams.AgentSummary
import com.mohabfawzy.agentdroid.home.seams.AgentsState
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import java.time.LocalDateTime
import java.time.ZoneId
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
class AgentsPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val connected = AgentsState.Connected("Desk PC", TestAgents.all)

    private fun showContent(
        state: AgentsState,
        canPair: Boolean = false,
        fontScale: Float = 1f,
        onOpen: (String) -> Unit = {},
        onStop: (AgentSummary) -> Unit = {},
        onSend: (String?, String) -> Unit = { _, _ -> },
        onRetry: () -> Unit = {},
        onPair: () -> Unit = {},
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GlassTheme(reduceMotion = true) {
                    AgentsContent(
                        state = state,
                        canPair = canPair,
                        listState = rememberLazyListState(),
                        onOpen = onOpen,
                        onStop = onStop,
                        onSend = onSend,
                        onRetry = onRetry,
                        onPair = onPair,
                        nowMillis = { TestAgents.Now },
                    )
                }
            }
        }
    }

    private var clock = 1_000L
    private fun queue(canCommit: () -> Boolean = { true }) = UndoQueue({ clock }, canCommit)

    private fun showPage(source: FakeAgentSource, queue: UndoQueue) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                AgentsPage(
                    source = source,
                    queue = queue,
                    undoTimeoutMillis = 5_000L,
                    listState = rememberLazyListState(),
                    nowMillis = { TestAgents.Now },
                )
            }
        }
    }

    private fun ImageBitmap.pixels(): List<Color> {
        val map = toPixelMap()
        return buildList { for (y in 0 until height) for (x in 0 until width) add(map[x, y]) }
    }

    private fun Color.luminance() = (red + green + blue) / 3f
    private fun Color.isRed() = red > 0.8f && green < 0.4f && blue < 0.4f

    /** Every status chip, one under the other, each under its own tag. */
    private fun showAllChips() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Column {
                    for (status in AgentStatus.entries) {
                        Box(Modifier.testTag("chip_${status.name}")) { StatusChip(status) }
                    }
                }
            }
        }
    }

    private fun chipPixels(status: AgentStatus): List<Color> =
        rule.onNodeWithTag("chip_${status.name}").captureToImage().pixels()

    // --- Empty state ---------------------------------------------------------------------------------------

    @Test
    fun notPairedShowsStepsAndHonestLine() {
        showContent(AgentsState.NotPaired, canPair = false)
        rule.onNodeWithText("Pair with MausBot on your PC").assertIsDisplayed()
        rule.onNodeWithText("Open MausBot on your PC.").assertIsDisplayed()
        rule.onNodeWithText("Choose Pair a device. It shows a 6-digit code.").assertIsDisplayed()
        rule.onNodeWithText("Enter the code here within 2 minutes.").assertIsDisplayed()
        rule.onNodeWithText("Pairing isn't available in this build yet.").assertIsDisplayed()
        rule.onAllNodesWithText("Pair").assertCountEquals(0)
    }

    @Test
    fun pairButtonWhenCanPair() {
        var pairs = 0
        showContent(AgentsState.NotPaired, canPair = true, onPair = { pairs++ })
        rule.onNodeWithText("Pair").assertIsDisplayed().performClick()
        assertEquals(1, pairs)
        rule.onAllNodesWithText("Pairing isn't available in this build yet.").assertCountEquals(0)
    }

    @Test
    fun tellBarIsHiddenInTheEmptyState() {
        showContent(AgentsState.NotPaired)
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Send").assertCountEquals(0)
    }

    @Test
    fun tellBarShowsWhenPaired() {
        showContent(connected)
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Tell @agent what to do").assertIsDisplayed()
    }

    // --- Rows ----------------------------------------------------------------------------------------------

    @Test
    fun rowShowsWordAndIcon() {
        showContent(connected)
        val words = mapOf(
            "w" to "Working", "n" to "Needs you", "i" to "Idle", "f" to "Failed", "s" to "Stopped",
        )
        for ((id, word) in words) {
            val chip = hasTestTag(agentStatusTag(id))
            rule.onNode(chip, useUnmergedTree = true).assertIsDisplayed()
            rule.onNode(hasText(word) and hasAnyAncestor(chip), useUnmergedTree = true).assertExists()
            rule.onNode(hasTestTag(StatusIconTag) and hasAnyAncestor(chip), useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun rowShowsNameStepAndElapsed() {
        showContent(connected)
        rule.onNodeWithText("Dev").assertIsDisplayed()
        rule.onNodeWithText("Checkout bug · 6m").assertIsDisplayed()
        rule.onNodeWithText("3 drafts ready · 1h 4m").assertIsDisplayed()
        // No step: the elapsed time stands alone.
        rule.onNodeWithText("30m").assertIsDisplayed()
        rule.onNodeWithText("Deploy script · 3d").assertIsDisplayed()
    }

    @Test
    fun needsYouChipIsRedWithBlackText() {
        showAllChips()
        val chip = rule.onNodeWithTag("chip_NeedsYou").captureToImage()
        val fill = chip.toPixelMap()[6, chip.height / 2]
        assertEquals("fill is #FF3B30, was $fill", 0xFF / 255f, fill.red, 0.03f)
        assertEquals("fill is #FF3B30, was $fill", 0x3B / 255f, fill.green, 0.03f)
        assertEquals("fill is #FF3B30, was $fill", 0x30 / 255f, fill.blue, 0.03f)
        val glyphs = rule.onNodeWithText("Needs you").captureToImage().pixels()
        assertTrue("the word is drawn black", glyphs.minOf { it.luminance() } < 0.08f)
        assertTrue("the word is not white", glyphs.maxOf { it.luminance() } < 0.6f)
    }

    @Test
    fun failedChipIsNotRed() {
        showAllChips()
        // The detector must see the one red chip, or "no red" below proves nothing.
        assertTrue("Needs you is red", chipPixels(AgentStatus.NeedsYou).any { it.isRed() })
        val failed = chipPixels(AgentStatus.Failed)
        assertTrue("Failed is drawn", failed.any { it.luminance() > 0.5f })
        assertTrue("Failed is not red", failed.none { it.isRed() })
        rule.onNodeWithText("Failed").assertIsDisplayed()
    }

    @Test
    fun onlyNeedsYouIsRed() {
        showAllChips()
        for (status in AgentStatus.entries) {
            val red = chipPixels(status).any { it.isRed() }
            assertEquals("$status red?", status == AgentStatus.NeedsYou, red)
        }
    }

    @Test
    fun stopOnlyForWorkingAndNeedsYou() {
        showContent(connected)
        rule.onNodeWithContentDescription("Stop Dev").assertIsDisplayed()
        rule.onNodeWithContentDescription("Stop Researcher").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Stop Writer").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Stop Ops").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Stop Archivist").assertCountEquals(0)
    }

    @Test
    fun stopIsAlsoATalkBackActionOnTheRow() {
        showContent(connected)
        val actions = rule.onNodeWithTag(agentRowTag("w")).fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Stop Dev"), actions.map { it.label })
        val idleActions = rule.onNodeWithTag(agentRowTag("i")).fetchSemanticsNode().config
        assertTrue(SemanticsActions.CustomActions !in idleActions)
    }

    @Test
    fun stopRedIsTheStopButtonWithABlackIcon() {
        showContent(connected)
        val button = rule.onNodeWithContentDescription("Stop Dev").captureToImage()
        val centre = button.pixels()
        assertTrue("red circle", centre.any { it.isRed() })
        // The icon is black on the red circle: some pixel inside the circle is near black.
        val inner = button.toPixelMap()
        var dark = 0
        for (y in 14 until button.height - 14) for (x in 14 until button.width - 14) {
            if (inner[x, y].luminance() < 0.1f && inner[x, y].alpha > 0.5f) dark++
        }
        assertTrue("black icon pixels: $dark", dark > 10)
    }

    @Test
    fun stopSeparated16dpFromChip() {
        showContent(connected)
        rule.onNodeWithTag(agentRowTag("w")).performScrollTo()
        val chip = rule.onNodeWithTag(agentStatusTag("w"), useUnmergedTree = true).getBoundsInRoot()
        val stop = rule.onNodeWithContentDescription("Stop Dev").getBoundsInRoot()
        val gap = stop.left - chip.right
        assertTrue("gap between the chip and Stop is $gap", gap >= 16.dp - 0.5.dp)
        assertTrue("Stop is ${stop.width} wide", stop.width >= 48.dp - 0.5.dp)
        assertTrue("Stop is ${stop.height} tall", stop.height >= 48.dp - 0.5.dp)
    }

    @Test
    fun stopAsksFirst() {
        val stopped = mutableListOf<String>()
        showContent(connected, onStop = { stopped += it.id })
        rule.onNodeWithContentDescription("Stop Dev").performClick()
        rule.onNodeWithText("Stop Dev?").assertIsDisplayed()
        rule.onNodeWithText("It stops right away. This can't be undone.").assertIsDisplayed()
        assertEquals("nothing runs before the confirm", emptyList<String>(), stopped)
        rule.onNodeWithTag(StopConfirmTag).performClick()
        assertEquals(listOf("w"), stopped)
        rule.onAllNodesWithText("Stop Dev?").assertCountEquals(0)
    }

    @Test
    fun cancellingTheStopDialogStopsNothing() {
        val stopped = mutableListOf<String>()
        showContent(connected, onStop = { stopped += it.id })
        rule.onNodeWithContentDescription("Stop Dev").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), stopped)
        rule.onAllNodesWithText("Stop Dev?").assertCountEquals(0)
    }

    @Test
    fun noSwipeToStop() {
        val stopped = mutableListOf<String>()
        showContent(connected, onStop = { stopped += it.id })
        rule.onNodeWithTag(agentRowTag("w")).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        // (Letting go inside the row still counts as a tap on it, as for any button; on Home the pager takes
        // the swipe. What matters here: no swipe reaches Stop.)
        assertEquals("a swipe stops nothing", emptyList<String>(), stopped)
        rule.onAllNodesWithText("Stop Dev?").assertCountEquals(0)
    }

    @Test
    fun tappingARowOpensItsThread() {
        val opened = mutableListOf<String>()
        showContent(connected, onOpen = { opened += it })
        rule.onNodeWithTag(agentRowTag("i")).performClick()
        assertEquals(listOf("i"), opened)
    }

    @Test
    fun offlineBannerShowsLastSeen() {
        val seen = LocalDateTime.of(2026, 12, 4, 10, 42).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        var retries = 0
        showContent(
            AgentsState.Unreachable("Desk PC", seen, listOf(TestAgents.working)),
            onRetry = { retries++ },
        )
        rule.onNodeWithText("Desk PC is asleep · Last seen 10:42. Instructions will wait.").assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertEquals(1, retries)
        // The last-known rows are still there.
        rule.onNodeWithText("Dev").assertIsDisplayed()
    }

    @Test
    fun connectedHasNoBanner() {
        showContent(connected)
        rule.onAllNodesWithText("Retry").assertCountEquals(0)
    }

    @Test
    fun rowsAt48dpMinimum() {
        showContent(connected)
        for (agent in TestAgents.all) {
            val bounds = rule.onNodeWithTag(agentRowTag(agent.id)).getBoundsInRoot()
            assertTrue("${agent.name} row is ${bounds.height} tall", bounds.height >= 56.dp - 0.5.dp)
        }
    }

    @Test
    fun rowsAndStopSurviveDoubleFontScale() {
        showContent(connected, fontScale = 2f)
        // At 2x only the first rows are on screen (real fonts make rows taller): scroll each into view first.
        for (agent in listOf(TestAgents.working, TestAgents.needsYou)) {
            rule.onNodeWithTag(agentRowTag(agent.id)).performScrollTo()
            val bounds = rule.onNodeWithTag(agentRowTag(agent.id)).getBoundsInRoot()
            assertTrue("${agent.name} row is ${bounds.height} tall", bounds.height >= 56.dp - 0.5.dp)
        }
        rule.onNodeWithTag(agentRowTag("w")).performScrollTo()
        val chip = rule.onNodeWithTag(agentStatusTag("w"), useUnmergedTree = true).getBoundsInRoot()
        val stop = rule.onNodeWithContentDescription("Stop Dev").getBoundsInRoot()
        assertTrue("gap ${stop.left - chip.right}", stop.left - chip.right >= 16.dp - 0.5.dp)
        rule.onNodeWithText("Checkout bug · 6m").assertIsDisplayed()
    }

    @Test
    fun headerShowsThePcChipOnlyWhenPaired() {
        showContent(connected)
        rule.onNodeWithText("Desk PC").assertIsDisplayed()
        // The section header is a heading for TalkBack.
        rule.onNode(hasText("Your team · 5") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertExists()
    }

    @Test
    fun headerHasNoPcChipWhenNotPaired() {
        showContent(AgentsState.NotPaired)
        rule.onAllNodesWithText("Desk PC").assertCountEquals(0)
        rule.onNodeWithText("Agents").assertIsDisplayed()
    }

    // --- The Tell bar and the held send --------------------------------------------------------------------

    @Test
    fun sendParsesTheMentionAndClearsTheField() {
        val sent = mutableListOf<Pair<String?, String>>()
        showContent(connected, onSend = { id, text -> sent += id to text })
        rule.onNode(hasSetTextAction()).performTextInput("@dev ship it")
        rule.onNodeWithContentDescription("Send").performClick()
        assertEquals(listOf<Pair<String?, String>>("w" to "ship it"), sent)
        rule.onNodeWithText("@dev ship it").assertDoesNotExist()
    }

    @Test
    fun sendIsDisabledWithNothingToSend() {
        val sent = mutableListOf<Pair<String?, String>>()
        showContent(connected, onSend = { id, text -> sent += id to text })
        rule.onNodeWithContentDescription("Send").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("@Dev")
        rule.onNodeWithContentDescription("Send").performClick()
        assertEquals(emptyList<Pair<String?, String>>(), sent)
    }

    @Test
    fun sendIsHeld() {
        val source = FakeAgentSource(connected)
        val q = queue()
        showPage(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("@Dev ship it")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        assertEquals("nothing is sent while the hold runs", emptyList<Pair<String?, String>>(), source.sends)
        val offer = q.current.value
        assertNotNull("the send is on the undo queue", offer)
        assertEquals("Sending in 5 s", offer!!.label)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(listOf<Pair<String?, String>>("w" to "ship it"), source.sends)
    }

    @Test
    fun undoDropsAHeldSend() {
        val source = FakeAgentSource(connected)
        val q = queue()
        showPage(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("@Dev ship it")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        val offer = q.current.value!!
        q.undo(offer.id)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(emptyList<Pair<String?, String>>(), source.sends)
    }

    @Test
    fun aHeldSendIsDroppedWhenHomeIsNotResumed() {
        val source = FakeAgentSource(connected)
        var resumed = true
        val q = queue(canCommit = { resumed })
        showPage(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("hello everyone")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        val offer = q.current.value!!
        resumed = false
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(emptyList<Pair<String?, String>>(), source.sends)
    }

    @Test
    fun aBroadcastSendsNoAgentId() {
        val source = FakeAgentSource(connected)
        val q = queue()
        showPage(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("hello everyone")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        rule.runOnIdle { runBlocking { q.expire(q.current.value!!.id) } }
        assertEquals(listOf<Pair<String?, String>>(null to "hello everyone"), source.sends)
    }

    @Test
    fun aFailedSendSaysSo() {
        val source = FakeAgentSource(connected).apply { sendResult = Result.failure(IllegalStateException("down")) }
        val q = queue()
        showPage(source, q)
        rule.onNode(hasSetTextAction()).performTextInput("@Dev ship it")
        rule.onNodeWithContentDescription("Send").performClick()
        rule.waitForIdle()
        rule.runOnIdle { runBlocking { q.expire(q.current.value!!.id) } }
        rule.onNodeWithText("Couldn't send. Try again.").assertIsDisplayed()
    }

    // --- Stop through the page -----------------------------------------------------------------------------

    @Test
    fun stopRunsImmediatelyAfterTheConfirmWithNoUndoHold() {
        val source = FakeAgentSource(connected)
        val q = queue()
        showPage(source, q)
        rule.onNodeWithContentDescription("Stop Dev").performClick()
        assertEquals(emptyList<String>(), source.stops)
        rule.onNodeWithTag(StopConfirmTag).performClick()
        rule.waitForIdle()
        assertEquals(listOf("w"), source.stops)
        assertNull("Stop is never held (spec 8.5)", q.current.value)
    }

    @Test
    fun aFailedStopSaysSo() {
        val source = FakeAgentSource(connected).apply { stopResult = Result.failure(IllegalStateException("down")) }
        showPage(source, queue())
        rule.onNodeWithContentDescription("Stop Dev").performClick()
        rule.onNodeWithTag(StopConfirmTag).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Couldn't stop Dev. Try again.").assertIsDisplayed()
    }

    @Test
    fun pageShowsNothingBeforeTheFirstState() {
        // A source that has not emitted yet must not flash the pairing steps.
        val source = object : com.mohabfawzy.agentdroid.home.seams.AgentSource by FakeAgentSource() {
            override val state = kotlinx.coroutines.flow.emptyFlow<AgentsState>()
        }
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                AgentsPage(source, queue(), 5_000L, rememberLazyListState(), nowMillis = { TestAgents.Now })
            }
        }
        rule.onAllNodesWithText("Pair with MausBot on your PC").assertCountEquals(0)
    }

    // --- leading (Plan 5a) --------------------------------------------------------------------------------

    private fun showWithLeading(state: AgentsState) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                AgentsContent(
                    state = state,
                    canPair = false,
                    listState = rememberLazyListState(),
                    onOpen = {},
                    onStop = {},
                    onSend = { _, _ -> },
                    onRetry = {},
                    onPair = {},
                    leading = {
                        item(key = "lead") { Box(Modifier.testTag("lead").height(40.dp).fillMaxWidth()) }
                    },
                    nowMillis = { TestAgents.Now },
                )
            }
        }
    }

    @Test
    fun leadingRendersAboveEmptyState() {
        showWithLeading(AgentsState.NotPaired)
        val lead = rule.onNodeWithTag("lead").getBoundsInRoot()
        val title = rule.onNodeWithText("Pair with MausBot on your PC").getBoundsInRoot()
        assertTrue("lead ${lead.top} above title ${title.top}", lead.top < title.top)
    }

    @Test
    fun leadingRendersAboveAgentRows() {
        showWithLeading(connected)
        val lead = rule.onNodeWithTag("lead").getBoundsInRoot()
        val row = rule.onNodeWithTag(agentRowTag("w")).getBoundsInRoot()
        assertTrue("lead ${lead.top} above row ${row.top}", lead.top < row.top)
    }
}
