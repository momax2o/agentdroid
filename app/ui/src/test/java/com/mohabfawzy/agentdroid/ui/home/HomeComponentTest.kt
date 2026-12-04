package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.draggable2D
import androidx.compose.foundation.gestures.rememberDraggable2DState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import java.time.LocalDate
import java.time.LocalTime
import com.mohabfawzy.agentdroid.home.seams.HomeActions
import de.mm20.launcher2.ui.launcher.scaffold.Gesture
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.ScaffoldAnimation
import de.mm20.launcher2.ui.launcher.scaffold.ScaffoldConfiguration
import de.mm20.launcher2.ui.launcher.scaffold.ScaffoldGesture
import de.mm20.launcher2.ui.launcher.scaffold.components.SearchComponent
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeComponentTest {
    @get:Rule
    val rule = createComposeRule()

    /** The real Today layout with stand-in slots, so no Koin is needed. Plain mode, nothing to scroll. */
    @androidx.compose.runtime.Composable
    private fun TodayStandIn(home: HomeComponent, modifier: Modifier) {
        GlassTheme(reduceMotion = true) {
            TodayContent(
                state = TodayState.Loading.copy(aiEnabled = false, now = LocalTime.of(9, 41), loaded = true),
                date = LocalDate.of(2026, 12, 4),
                staleMinutes = null,
                scroll = home.todayScroll,
                actions = TodayActions(openWaiting = {}, turnOnCalendar = {}),
                slots = TodaySlots(
                    media = {},
                    stack = { _, _ -> },
                    favorite = {},
                    pinnedChat = {},
                ),
                modifier = modifier,
            )
        }
    }

    /** A scaffold state as the launcher builds it: swipe up opens the drawer (search). */
    private fun scaffoldState(home: HomeComponent, scope: CoroutineScope): LauncherScaffoldState {
        val search = SearchComponent()
        return LauncherScaffoldState(
            config = ScaffoldConfiguration(
                homeComponent = home,
                searchComponent = search,
                swipeUp = ScaffoldGesture(search, ScaffoldAnimation.Push),
                backgroundColor = Color.Black,
            ),
            size = Size(1080f, 2000f),
            touchSlop = 8f,
            rubberbandThreshold = 100f,
            velocityThreshold = 100f,
            maxSearchBarOffset = 100f,
            onHapticFeedback = {},
            coroutineScope = scope,
        )
    }

    /**
     * I1: the stub Today page cannot scroll. Before it is composed its scroll
     * state is unattached (maxValue Int.MAX_VALUE); after, it is attached with
     * nothing to scroll (maxValue 0). Either way it is at both edges.
     */
    @Test
    fun stubTodayCountsAsBothEdges() {
        val home = HomeComponent()
        home.settledKind = PageKind.Today
        assertEquals(true, home.isAtTop.value)
        assertEquals(true, home.isAtBottom.value)

        rule.setContent { TodayStandIn(home, Modifier.fillMaxSize()) }
        rule.runOnIdle {
            assertEquals(0, home.todayScroll.maxValue)
            assertEquals(true, home.isAtTop.value)
            assertEquals(true, home.isAtBottom.value)
        }
    }

    /**
     * I1: a swipe up on Today's body reaches the scaffold as the start of the
     * drawer gesture. The host below is the scaffold's own touch path: its
     * nested-scroll connection (post-scroll goes to onDrag) and its 2D drag.
     */
    @Test
    fun swipeUpOnTodayStartsTheDrawerGesture() {
        val home = HomeComponent()
        home.settledKind = PageKind.Today
        lateinit var state: LauncherScaffoldState
        rule.setContent {
            val scope = rememberCoroutineScope()
            state = remember { scaffoldState(home, scope) }
            val connection = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        state.onDrag(available)
                        return available
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(connection)
                    .draggable2D(rememberDraggable2DState { state.onDrag(it) }),
            ) {
                TodayStandIn(home, Modifier.fillMaxSize().testTag("today"))
            }
        }
        rule.onNodeWithTag("today").performTouchInput { swipeUp() }
        rule.runOnIdle { assertEquals(Gesture.SwipeUp, state.currentGesture) }
    }

    /**
     * I2: the scaffold recreates its state when its configuration or size
     * changes. Home's actions (the orb's tap) must reach the new state.
     */
    @Test
    fun actionsFollowTheLiveScaffoldState() {
        val home = HomeComponent()
        lateinit var first: LauncherScaffoldState
        lateinit var second: LauncherScaffoldState
        lateinit var actions: HomeActions
        var useSecond by mutableStateOf(false)
        rule.setContent {
            val scope = rememberCoroutineScope()
            first = remember { scaffoldState(home, scope) }
            second = remember { scaffoldState(home, scope) }
            val controller = rememberHomePagerController(0) { 1 }
            actions = rememberHomeActions(
                state = if (useSecond) second else first,
                controller = controller,
                pages = { emptyList() },
                search = {},
            )
        }
        rule.runOnIdle { useSecond = true }
        rule.runOnIdle { actions.openSearch(keyboard = true) }
        rule.waitUntil(timeoutMillis = 5_000) { second.isSearchBarFocused }
        rule.runOnIdle {
            assertEquals(Gesture.SwipeUp, second.currentGesture)
            assertTrue(second.isSearchBarFocused)
            assertNull(first.currentGesture)
            assertFalse(first.isSearchBarFocused)
        }
    }
}
