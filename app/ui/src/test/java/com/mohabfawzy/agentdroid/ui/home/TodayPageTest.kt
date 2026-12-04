package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.WaitingItem
import com.mohabfawzy.agentdroid.home.seams.WaitingOrigin
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import com.mohabfawzy.agentdroid.home.today.TimedEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class TodayPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val resources get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private fun state(
        ai: Boolean = true,
        items: List<WaitingItem> = emptyList(),
        playing: Boolean = false,
        hasMusicWidget: Boolean = false,
        battery: BatteryInfo? = null,
        stacks: List<String> = emptyList(),
        events: List<TimedEvent> = emptyList(),
        access: Boolean = true,
    ) = TodayState(
        aiEnabled = ai,
        now = t(9, 41),
        is24h = true,
        events = events,
        hasCalendarAccess = access,
        waiting = WaitingSnapshot(items, null),
        battery = battery,
        weather = null,
        playing = playing,
        todayHasMusicWidget = hasMusicWidget,
        favorites = emptyList(),
        stackIds = stacks,
    )

    private fun waiting(n: Int) = (1..n).map { WaitingItem("w$it", WaitingOrigin.Duet, "Duet", "Approve $it", null) }

    private val slots = TodaySlots(
        media = { m -> Box(m.fillMaxWidth().height(40.dp).testTag("media")) },
        stack = { id, m -> Box(m.fillMaxWidth().height(60.dp).testTag("stack_$id")) },
        favorite = { Box(Modifier.height(10.dp)) },
        pinnedChat = { m -> Box(m.fillMaxWidth().height(30.dp).testTag("pinned")) },
    )
    private val actions = TodayActions(openWaiting = {}, turnOnCalendar = {})

    private fun show(
        state: TodayState,
        scroll: ScrollState = ScrollState(0),
        hits: TodayHitMap = TodayHitMap(),
        pageHeight: Int = 800,
        slots: TodaySlots = this.slots,
        actions: TodayActions = this.actions,
        stale: Int? = null,
    ) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalTodayHits provides hits) {
                    Box(Modifier.width(360.dp).height(pageHeight.dp).onPlaced { hits.page = it }) {
                        TodayContent(
                            state = state,
                            date = LocalDate.of(2026, 12, 4),
                            staleMinutes = stale,
                            scroll = scroll,
                            actions = actions,
                            slots = slots,
                            modifier = Modifier.testTag("page"),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun aiOffShowsClockAndNoGreeting() {
        show(state(ai = false))
        rule.onNodeWithText("09:41").assertExists()
        // The date line is there (the day of the week of 4 December 2026 is a Friday).
        rule.onNodeWithText("Friday", substring = true).assertExists()
        rule.onNodeWithText("Morning", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Today").assertDoesNotExist() // no timeline card
    }

    @Test
    fun aiOnShowsGreetingAndTimeline() {
        show(state(ai = true, events = listOf(TimedEvent("Design review", t(11), t(12)))))
        rule.onNodeWithText("Morning.", substring = true).assertExists()
        rule.onNodeWithText("Next: Design review at 11:00").assertExists()
        rule.onNodeWithText("09:41").assertDoesNotExist()
    }

    @Test
    fun aiOffShowsWaitingPillOnlyWithItems() {
        show(state(ai = false, items = waiting(3)))
        rule.onNodeWithText("3 things need you").assertExists()
    }

    @Test
    fun aiOffShowsNoWaitingPillWithoutItems() {
        show(state(ai = false))
        rule.onNodeWithText("need you", substring = true).assertDoesNotExist()
    }

    @Test
    fun mediaCardShownWhilePlaying() {
        show(state(playing = true))
        rule.onAllNodesWithTag("media").assertCountEquals(1)
    }

    @Test
    fun mediaCardSkippedWhenMusicWidgetPresent() {
        show(state(playing = true, hasMusicWidget = true))
        rule.onAllNodesWithTag("media").assertCountEquals(0)
    }

    @Test
    fun mediaCardHiddenWhenStopped() {
        show(state(playing = false))
        rule.onAllNodesWithTag("media").assertCountEquals(0)
    }

    @Test
    fun batteryLineOnlyWhenChargingOrLow() {
        assertNull(statusLineText(BatteryInfo(64, charging = false), resources))
        assertEquals("Battery 15%", statusLineText(BatteryInfo(15, charging = false), resources))
        assertNull(statusLineText(BatteryInfo(16, charging = false), resources))
        assertEquals("Charging · 64%", statusLineText(BatteryInfo(64, charging = true), resources))
        assertEquals("Charging · 10%", statusLineText(BatteryInfo(10, charging = true), resources))
        assertNull(statusLineText(null, resources))
    }

    @Test
    fun batteryLineShowsInTheContent() {
        show(state(battery = BatteryInfo(15, false)))
        rule.onNodeWithText("Battery 15%").assertExists()
    }

    @Test
    fun batteryLineAbsentAtSixtyFourPercent() {
        show(state(battery = BatteryInfo(64, false)))
        rule.onNodeWithText("Battery", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Charging", substring = true).assertDoesNotExist()
    }

    @Test
    fun staleLineAndStacksAndPinnedChatFollowTheCards() {
        show(state(items = waiting(1), stacks = listOf("a", "b")), stale = 12)
        rule.onNodeWithText("updated 12 min ago").assertExists()
        val timeline = rule.onNodeWithText("Today").getBoundsInRoot()
        val waitingCard = rule.onNodeWithText("Waiting on you").getBoundsInRoot()
        val a = rule.onNodeWithTag("stack_a").getBoundsInRoot()
        val b = rule.onNodeWithTag("stack_b").getBoundsInRoot()
        val pinned = rule.onNodeWithTag("pinned").getBoundsInRoot()
        assertTrue(timeline.top < waitingCard.top)
        assertTrue(waitingCard.top < a.top)
        assertTrue(a.top < b.top)
        assertTrue(b.top < pinned.top)
        // 12dp between cards.
        assertEquals(12.dp, b.top - a.bottom)
        assertEquals(12.dp, pinned.top - b.bottom)
    }

    /** Home reads its edge logic from the ScrollState it passes in: the page must attach that very object. */
    @Test
    fun theGivenScrollStateIsTheOneThatScrolls() {
        val scroll = ScrollState(0)
        show(state(stacks = listOf("a", "b", "c", "d", "e", "f")), scroll = scroll, pageHeight = 400)
        assertEquals(0, scroll.value)
        rule.onNodeWithTag("page").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue("the swipe moved the passed ScrollState (${scroll.value})", scroll.value > 0)
        assertTrue(scroll.maxValue in 1 until Int.MAX_VALUE)
    }

    @Test
    fun hitMapFollowsCardsAndScroll() {
        val hits = TodayHitMap()
        val scroll = ScrollState(0)
        var density = 1f
        rule.setContent {
            density = LocalDensity.current.density
            GlassTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalTodayHits provides hits) {
                    Box(Modifier.width(360.dp).height(400.dp).onPlaced { hits.page = it }) {
                        TodayContent(
                            state(stacks = listOf("a", "b", "c", "d", "e", "f"), ai = false),
                            LocalDate.of(2026, 12, 4), null, scroll, actions, slots,
                            Modifier.testTag("page"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        fun centreOf(tag: String): Offset {
            val b = rule.onNodeWithTag(tag).getBoundsInRoot()
            return Offset(((b.left + b.right).value / 2f) * density, ((b.top + b.bottom).value / 2f) * density)
        }
        assertFalse("over a stack", hits.isEmptyAt(centreOf("stack_a")))
        assertTrue("in the side padding", hits.isEmptyAt(Offset(5f * density, centreOf("stack_a").y)))
        assertTrue("on the clock header, which is no card", hits.isEmptyAt(Offset(100f * density, 20f * density)))

        runBlocking { scroll.scrollTo(150) }
        rule.waitForIdle()
        assertFalse("still over the stack that moved", hits.isEmptyAt(centreOf("stack_b")))
        assertTrue(scroll.value > 0)
    }

    @Test
    fun isEmptyAtTodayIsPureGeometry() {
        val cards = listOf(Rect(20f, 100f, 340f, 200f), Rect(20f, 212f, 340f, 300f))
        assertFalse(isEmptyAtToday(Offset(100f, 150f), cards))
        assertFalse(isEmptyAtToday(Offset(20f, 100f), cards))      // top-left edge is inside
        assertTrue(isEmptyAtToday(Offset(340f, 150f), cards))       // right edge is outside
        assertTrue(isEmptyAtToday(Offset(100f, 205f), cards))       // the 12dp gap
        assertTrue(isEmptyAtToday(Offset(10f, 150f), cards))        // the side padding
        assertTrue(isEmptyAtToday(Offset(10f, 10f), emptyList()))
    }

    @Test
    fun emptyUntilHomeGivesThePageItsCoordinates() {
        assertTrue(TodayHitMap().isEmptyAt(Offset(100f, 100f)))
    }

    @Test
    fun staleMinutesAreWholeMinutesAtLeastOne() {
        assertNull(staleMinutes(null, 1_000_000))
        assertEquals(12, staleMinutes(1_000_000, 1_000_000 + 12 * 60_000L + 59_000))
        assertEquals(1, staleMinutes(1_000_000, 1_000_000 + 5_000))
    }

    @Test
    fun calendarEventsAreClippedToTheDay() {
        val zone = ZoneId.of("UTC")
        val day = LocalDate.of(2026, 12, 4)
        fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
            LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

        assertEquals(
            TimedEvent("Review", t(11), t(12, 30)),
            timedEventOf("Review", ms(2026, 12, 4, 11, 0), ms(2026, 12, 4, 12, 30), day, zone),
        )
        // Started yesterday, ends tomorrow: the whole day.
        assertEquals(
            TimedEvent("Trip", LocalTime.MIDNIGHT, t(23, 59)),
            timedEventOf("Trip", ms(2026, 12, 3, 18, 0), ms(2026, 12, 5, 9, 0), day, zone),
        )
        // A reminder with no length gets 15 minutes.
        assertEquals(
            TimedEvent("Call", t(14), t(14, 15)),
            timedEventOf("Call", ms(2026, 12, 4, 14, 0), ms(2026, 12, 4, 14, 0), day, zone),
        )
        // Ended exactly at the start of the day: over, not a phantom 00:00-00:15 meeting.
        assertNull(timedEventOf("Late", ms(2026, 12, 3, 22, 0), ms(2026, 12, 4, 0, 0), day, zone))
        // Not on this day at all.
        assertNull(timedEventOf("Later", ms(2026, 12, 5, 10, 0), ms(2026, 12, 5, 11, 0), day, zone))
        assertNull(timedEventOf("Earlier", ms(2026, 12, 3, 10, 0), ms(2026, 12, 3, 11, 0), day, zone))
    }
}
