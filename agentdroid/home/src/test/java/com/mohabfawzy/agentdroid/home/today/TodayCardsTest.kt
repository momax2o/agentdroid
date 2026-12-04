package com.mohabfawzy.agentdroid.home.today

import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.WaitingItem
import com.mohabfawzy.agentdroid.home.seams.WaitingOrigin
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class TodayCardsTest {
    @get:Rule
    val rule = createComposeRule()

    private val resources: Resources
        get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private val waitingGreeting = GreetingModel(
        Salutation.Morning,
        listOf(DayClause.Waiting(4), DayClause.Free(t(10), t(14))),
    )
    private val calmGreeting = GreetingModel(Salutation.Morning, listOf(DayClause.Clear))

    private fun show(
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                GlassTheme(reduceMotion = true) { Box(Modifier.width(360.dp)) { content() } }
            }
        }
    }

    private val openWaiting get() = resources.getString(R.string.home_waiting_open)

    private fun hasClickLabel(label: String) = SemanticsMatcher("has click label $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Test
    fun greetingIsOneButtonWhenWaiting() {
        var opened = 0
        show { GreetingLine(waitingGreeting, is24h = true, staleMinutes = null, onOpenWaiting = { opened++ }) }
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        val button = rule.onAllNodes(hasClickLabel(openWaiting))
        button.assertCountEquals(1)
        button[0].assertHeightIsAtLeast(48.dp)
        button[0].performClick()
        assertEquals(1, opened)
    }

    @Test
    fun greetingNotClickableWhenNothingWaits() {
        show { GreetingLine(calmGreeting, is24h = true, staleMinutes = null, onOpenWaiting = null) }
        rule.onAllNodes(hasClickAction()).assertCountEquals(0)
        rule.onNodeWithText("Morning. the rest of today is clear.").assertExists()
    }

    @Test
    fun renderGreetingFindsTheChips() {
        val rendering = renderGreeting(waitingGreeting, is24h = false, res = resources)
        assertEquals("Morning.  4 things  need you, and you're free  10–2 .", rendering.text)
        assertEquals(2, rendering.chips.size)
        assertEquals(" 4 things ", rendering.text.substring(rendering.chips[0].start, rendering.chips[0].end))
        assertEquals(ChipKind.Waiting, rendering.chips[0].kind)
        assertEquals(" 10–2 ", rendering.text.substring(rendering.chips[1].start, rendering.chips[1].end))
        assertEquals(ChipKind.Free, rendering.chips[1].kind)
    }

    @Test
    fun renderGreetingWithoutChips() {
        val rendering = renderGreeting(calmGreeting, is24h = true, res = resources)
        assertEquals("Morning. the rest of today is clear.", rendering.text)
        assertTrue(rendering.chips.isEmpty())
    }

    @Test
    fun greetingWrapsAtDoubleFontScale() {
        show(fontScale = 2f) { GreetingLine(waitingGreeting, is24h = true, staleMinutes = null, onOpenWaiting = {}) }
        val layout = textLayoutOf(hasText("Morning.", substring = true))
        assertTrue("wrapped onto more than one line", layout.lineCount > 1)
        assertFalse("no ellipsis, no clipping", layout.hasVisualOverflow)
        for (line in 0 until layout.lineCount) assertFalse(layout.isLineEllipsized(line))
    }

    /** C1: the chips of a new text must never be measured against the old text's layout. */
    @Test
    fun greetingSurvivesAModelChange() {
        val model = androidx.compose.runtime.mutableStateOf(
            GreetingModel(Salutation.Morning, listOf(DayClause.Free(t(10), t(14)))),
        )
        show { GreetingLine(model.value, is24h = false, staleMinutes = null, onOpenWaiting = {}) }
        rule.waitForIdle()
        model.value = waitingGreeting
        rule.waitForIdle()
        val layout = textLayoutOf(hasText("Morning.", substring = true))
        val rendering = renderGreeting(waitingGreeting, is24h = false, res = resources)
        assertEquals(rendering.text, layout.layoutInput.text.text)
        val paths = chipPaths(layout, rendering.chips)
        assertEquals(2, paths.size)
        assertTrue(paths.all { !it.path.isEmpty })
    }

    @Test
    fun greetingMirrorsInRtl() {
        show(direction = LayoutDirection.Rtl) {
            GreetingLine(waitingGreeting, is24h = true, staleMinutes = null, onOpenWaiting = {})
        }
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
    }

    @Test
    fun staleLineShowsMinutes() {
        show { GreetingLine(waitingGreeting, is24h = true, staleMinutes = 12, onOpenWaiting = {}) }
        rule.onNodeWithText("updated 12 min ago").assertExists()
    }

    private fun timeline(vararg events: TimedEvent, now: LocalTime = t(9, 41)) =
        DayTimeline.build(now, events.toList())

    @Test
    fun timelineSentenceVisible() {
        val model = timeline(TimedEvent("Design review", t(11), t(12)))
        show { TimelineCard(model, is24h = true, hasCalendarAccess = true, onTurnOn = {}) }
        rule.onNodeWithText("Next: Design review at 11:00").assertExists()
        rule.onNodeWithText("Next in 1h 19m").assertExists()
    }

    @Test
    fun timelineDescribesEveryMeeting() {
        val model = timeline(TimedEvent("Design review", t(11), t(12)), TimedEvent("Lunch", t(13), t(14)))
        val text = timelineDescription(model, is24h = true, res = resources)
        assertEquals("Next: Design review at 11:00. Design review, 11:00 to 12:00. Lunch, 13:00 to 14:00", text)
    }

    @Test
    fun noCalendarAccessShowsTurnOn() {
        var turnedOn = 0
        show { TimelineCard(null, is24h = true, hasCalendarAccess = false, onTurnOn = { turnedOn++ }) }
        rule.onNodeWithText("Calendar access is off").assertExists()
        rule.onNodeWithText("Turn on").performClick()
        assertEquals(1, turnedOn)
    }

    @Test
    fun timelineSurvivesLargeFontAndRtl() {
        val model = timeline(TimedEvent("A", t(9), t(10)), TimedEvent("B", t(12), t(13)))
        show(fontScale = 2f, direction = LayoutDirection.Rtl) {
            TimelineCard(model, is24h = true, hasCalendarAccess = true, onTurnOn = {})
        }
        rule.onNodeWithText("Now: A until 10:00").assertExists()
    }

    private fun item(id: String, label: String = "Duet") =
        WaitingItem(id, WaitingOrigin.Duet, label, "Approve $id", "from $label")

    @Test
    fun waitingCardHiddenWhenEmpty() {
        show { WaitingCard(WaitingSnapshot(emptyList(), null), onOpen = {}) }
        rule.onNodeWithText("Waiting on you").assertDoesNotExist()
    }

    @Test
    fun waitingCardListsItemsAndOpensThem() {
        val opened = mutableListOf<String?>()
        val items = (1..5).map { item("i$it") }
        show { WaitingCard(WaitingSnapshot(items, null), onOpen = { opened += it }) }
        rule.onNodeWithText("Waiting on you").assertExists()
        rule.onNodeWithText("Approve i1").performClick()
        rule.onNodeWithText("See all 5").performClick()
        rule.onNodeWithText("Approve i4").assertDoesNotExist()
        assertEquals(listOf<String?>("i1", null), opened)
    }

    /** 5a F27: source tags are grey, never red. */
    @Test
    fun waitingSourceTagsAreGreyNotRed() {
        show { WaitingCard(WaitingSnapshot(listOf(item("a", "MausBot")), null), onOpen = {}) }
        val color = textLayoutOf(hasText("MausBot")).layoutInput.style.color
        assertNotEquals(Color(0xFFFF3B30), color)
        val spread = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
        assertTrue("grey: r, g, b within 2/255", spread < 3f / 255f)
    }

    @Test
    fun waitingPillIsOneButtonAtLeast48dp() {
        var opened = 0
        show { WaitingPill(count = 3, onOpen = { opened++ }) }
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        rule.onAllNodes(hasClickAction())[0].assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("3 things need you").assertExists()
        rule.onAllNodes(hasClickAction())[0].performClick()
        assertEquals(1, opened)
    }

    @Test
    fun plainHeaderAndStatusLine() {
        show {
            PlainClockHeader("09:41", "Wednesday, 4 December · 18°")
            StatusLine(null)
        }
        rule.onNodeWithText("09:41").assertExists()
        rule.onNodeWithText("Wednesday, 4 December · 18°").assertExists()
    }

    private fun textLayoutOf(matcher: SemanticsMatcher): TextLayoutResult {
        val node = rule.onAllNodes(matcher)[0].fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }
}
