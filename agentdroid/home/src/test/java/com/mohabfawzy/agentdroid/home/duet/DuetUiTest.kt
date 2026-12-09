package com.mohabfawzy.agentdroid.home.duet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.duet.DuetSession
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DuetUiTest {
    @get:Rule
    val rule = createComposeRule()

    private fun themed(fontScale: Float = 1f, rtl: Boolean = false, arabic: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                GlassTheme(reduceMotion = true, arabic = arabic) { content() }
            }
        }
    }

    private fun showSection(
        state: DuetUiState,
        onOpen: (String) -> Unit = {},
        onTurnOn: () -> Unit = {},
    ) = themed {
        LazyColumn(Modifier.fillMaxSize()) { duetSection(state, onOpen, onTurnOn) }
    }

    private fun showThread(
        session: DuetSession,
        draft: String = "",
        held: String? = null,
        error: String? = null,
        onDraftChange: (String) -> Unit = {},
        onSend: () -> Unit = {},
        onOpenInClaude: () -> Unit = {},
    ) = themed {
        DuetThreadContent(
            session = session,
            draft = draft,
            held = held,
            error = error,
            onDraftChange = onDraftChange,
            onSend = onSend,
            onOpenInClaude = onOpenInClaude,
            onBack = {},
        )
    }

    private fun ImageBitmap.pixels(): List<Color> {
        val map = toPixelMap()
        return buildList { for (y in 0 until height) for (x in 0 until width) add(map[x, y]) }
    }

    private fun Color.isRed() = red > 0.8f && green < 0.4f && blue < 0.4f
    private fun Color.luminance() = (red + green + blue) / 3f

    // --- The section ---------------------------------------------------------------------------------------

    @Test
    fun sectionShowsRowsNewestFirst() {
        val older = session(id = "a", title = "Alpha", messages = listOf(claude("First", 1_000L)))
        val newer = session(id = "b", title = "Beta", messages = listOf(claude("Second", 5_000L)))
        showSection(DuetUiState.Live(listOf(older, newer)))
        val alpha = rule.onNodeWithTag(duetRowTag("a")).getBoundsInRoot()
        val beta = rule.onNodeWithTag(duetRowTag("b")).getBoundsInRoot()
        assertTrue("Beta (newer) above Alpha: ${beta.top} < ${alpha.top}", beta.top < alpha.top)
        rule.onNodeWithText("Claude Duet").assertIsDisplayed()
        rule.onNodeWithText("Shows Duet messages while their notifications are live.").assertIsDisplayed()
    }

    @Test
    fun sectionTitleIsAHeading() {
        showSection(DuetUiState.Live(emptyList()))
        rule.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText("Claude Duet"),
        ).assertIsDisplayed()
    }

    @Test
    fun needsYouRowHasRedChipWithBlackText() {
        showSection(DuetUiState.Live(listOf(session(id = "a", needsYou = true))))
        val chip = rule.onNodeWithTag(duetStatusTag("a"), useUnmergedTree = true).captureToImage()
        val fill = chip.toPixelMap()[6, chip.height / 2]
        assertEquals("fill is #FF3B30, was $fill", 0xFF / 255f, fill.red, 0.03f)
        assertEquals("fill is #FF3B30, was $fill", 0x3B / 255f, fill.green, 0.03f)
        val glyphs = rule.onNodeWithText("Needs you", useUnmergedTree = true).captureToImage().pixels()
        assertTrue("the word is drawn black", glyphs.minOf { it.luminance() } < 0.08f)
    }

    @Test
    fun repliedRowSaysYouReplied() {
        val s = session(
            id = "a",
            messages = listOf(claude("Which branch?", 1_000L), owner("main", 2_000L)),
            needsYou = false,
            hasNewReply = false,
        )
        showSection(DuetUiState.Live(listOf(s)))
        rule.onNodeWithText("You replied").assertIsDisplayed()
        rule.onAllNodesWithText("Needs you", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun newReplyOnlyRowShowsNoRed() {
        val s = session(id = "a", messages = listOf(claude("Done, it builds.", 1_000L)), needsYou = false, hasNewReply = true)
        showSection(DuetUiState.Live(listOf(s)))
        rule.onAllNodesWithText("Needs you", useUnmergedTree = true).assertCountEquals(0)
        val pixels = rule.onNodeWithTag(duetRowTag("a")).captureToImage().pixels()
        assertTrue("the row is drawn", pixels.any { it.luminance() > 0.5f })
        assertTrue("no red anywhere in a new-reply-only row", pixels.none { it.isRed() })
        // The neutral dot is there, and the row says so in words.
        rule.onNodeWithTag(duetNewReplyDotTag("a"), useUnmergedTree = true).assertIsDisplayed()
        val label = rule.onNodeWithTag(duetRowTag("a")).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue(label, label.contains("New reply"))
    }

    @Test
    fun accessOffShowsTurnOn() {
        var turnOns = 0
        showSection(DuetUiState.AccessOff, onTurnOn = { turnOns++ })
        rule.onNodeWithText("Notification access is off").assertIsDisplayed()
        rule.onNodeWithText("Duet messages show here once Agentdroid can read notifications. They stay on your phone.")
            .assertIsDisplayed()
        rule.onNode(hasText("Turn on") and hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, turnOns)
    }

    @Test
    fun emptyStateIsHonest() {
        showSection(DuetUiState.Live(emptyList()))
        rule.onNodeWithText("No Duet messages right now. New ones from Claude Duet show up here.").assertIsDisplayed()
        rule.onAllNodesWithText("Turn on").assertCountEquals(0)
    }

    @Test
    fun rowIsOneButtonAtLeast56dp() {
        val text = "Which branch should I use for the checkout fix?"
        var opened: String? = null
        showSection(
            DuetUiState.Live(listOf(session(id = "a", title = "Checkout fix", messages = listOf(claude(text, 1_000L))))),
            onOpen = { opened = it },
        )
        val row = rule.onNodeWithTag(duetRowTag("a"))
        row.assertHeightIsAtLeast(56.dp)
        val config = row.fetchSemanticsNode().config
        assertTrue(config.contains(SemanticsActions.OnClick))
        assertEquals("Open", config[SemanticsActions.OnClick].label)
        val label = config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue(label, label.contains(text))
        assertTrue(label, label.contains("Checkout fix"))
        row.performClick()
        assertEquals("a", opened)
    }

    @Test
    fun longArabicMessageWrapsAtDoubleFontScale() {
        val arabic = "مرحبا بالعالم، هذه رسالة طويلة جدا من كلود. ".repeat(7).take(300)
        assertEquals(300, arabic.length)
        val s = session(
            id = "ar",
            title = "إصلاح",
            messages = listOf(claude(arabic, 1_000L), owner(arabic, 2_000L)),
            needsYou = false,
            hasNewReply = false,
        )
        themed(fontScale = 2f, rtl = true, arabic = true) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { LazyColumn { duetSection(DuetUiState.Live(listOf(s)), {}, {}) } }
                Box(Modifier.weight(2f)) {
                    DuetThreadContent(s, "", null, null, {}, {}, {}, {})
                }
            }
        }
        val label = rule.onNodeWithTag(duetRowTag("ar")).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue("the row's label holds the full text", label.contains(arabic))

        val textNode = rule.onNodeWithTag(DuetOwnerTextTag, useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        textNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertTrue("the bubble text was laid out", results.isNotEmpty())
        assertFalse("the bubble text does not overflow", results.first().hasVisualOverflow)

        val bubble = rule.onNodeWithTag(DuetOwnerBubbleTag, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("the owner bubble sits at the left edge in RTL, left=${bubble.left}", bubble.left < 32.dp)
    }

    // --- The thread ----------------------------------------------------------------------------------------

    private val thread = session(
        id = "t",
        title = "Checkout fix",
        messages = listOf(claude("Which branch?", 1_000L), owner("main", 2_000L), claude("On it.", 3_000L)),
        needsYou = false,
        hasNewReply = true,
    )

    @Test
    fun threadShowsBubblesAndReplyBar() {
        showThread(thread)
        rule.onNodeWithText("Checkout fix").assertIsDisplayed()
        rule.onNodeWithText("Which branch?").assertIsDisplayed()
        rule.onNodeWithText("main").assertIsDisplayed()
        rule.onAllNodes(hasText("Claude · ", substring = true)).assertCountEquals(2)
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithText("Reply to Claude").assertIsDisplayed()
        rule.onNodeWithContentDescription("Send").assertIsDisplayed()
        rule.onNode(hasText("Open in Claude") and hasClickAction()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun noReplyBarWhenCannotReply() {
        var opens = 0
        showThread(thread.copy(canReply = false), onOpenInClaude = { opens++ })
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onAllNodesWithText("Reply to Claude").assertCountEquals(0)
        rule.onNode(hasText("Open in Claude") and hasClickAction()).performClick()
        assertEquals(1, opens)
    }

    @Test
    fun sendDisabledWhenBlank() {
        var sends = 0
        showThread(thread, draft = "   ", onSend = { sends++ })
        rule.onNodeWithContentDescription("Send").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Send").performClick()
        assertEquals(0, sends)
    }

    @Test
    fun sendWorksWithText() {
        var sends = 0
        var draft by mutableStateOf("")
        themed {
            DuetThreadContent(thread, draft, null, null, { draft = it }, { sends++ }, {}, {})
        }
        rule.onNodeWithContentDescription("Send").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Use main")
        rule.onNodeWithContentDescription("Send").assertIsEnabled().performClick()
        assertEquals(1, sends)
        assertEquals("Use main", draft)
    }

    @Test
    fun sendAndOpenAre16dpApart() {
        showThread(thread, draft = "hi")
        val send = rule.onNodeWithContentDescription("Send").getBoundsInRoot()
        val open = rule.onNode(hasText("Open in Claude") and hasClickAction()).getBoundsInRoot()
        val gap = open.top - send.bottom
        assertTrue("gap $gap >= 16dp", gap >= 16.dp)
    }

    @Test
    fun approvalShowsTitlesAsTextNotButtons() {
        var opens = 0
        showThread(
            thread.copy(canReply = false, otherActionTitles = listOf("Approve", "Deny")),
            onOpenInClaude = { opens++ },
        )
        rule.onNode(hasText("Approve · Deny", substring = true)).assertIsDisplayed()
        rule.onAllNodes(hasText("Approve") and hasClickAction()).assertCountEquals(0)
        rule.onAllNodes(hasText("Deny") and hasClickAction()).assertCountEquals(0)
        rule.onNode(hasText("Open in Claude") and hasClickAction()).performClick()
        assertEquals(1, opens)
    }

    @Test
    fun heldDraftShowsAsPendingBubble() {
        showThread(thread, held = "Ship it")
        rule.onNodeWithText("Ship it").assertIsDisplayed()
        rule.onNodeWithText("Sending…").assertIsDisplayed()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onAllNodesWithText("Reply to Claude").assertCountEquals(0)
    }

    @Test
    fun errorLineHasIconAndWords() {
        showThread(thread, error = "Couldn't send. Try again, or open Claude.")
        rule.onNodeWithText("Couldn't send. Try again, or open Claude.").assertIsDisplayed()
        rule.onNodeWithTag(DuetErrorIconTag, useUnmergedTree = true).assertIsDisplayed()
    }
}
