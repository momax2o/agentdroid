package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The home shell without Koin: the real pager, chrome and dock, with fake pages
 * and fake dock slots.
 */
@RunWith(RobolectricTestRunner::class)
class HomePagerTest {
    @get:Rule
    val rule = createComposeRule()

    private val pages = listOf(
        HomePage(PageRef(PageKind.Agents), "Agents"),
        HomePage(PageRef(PageKind.Today), "Today"),
        HomePage(PageRef(PageKind.Apps, 0), "Your apps"),
        HomePage(PageRef(PageKind.Artifacts), "Artifacts"),
    )

    private lateinit var controller: HomePagerController
    private lateinit var scope: CoroutineScope
    private var drawerOpened = 0

    // The undo clock: the queue stamps offers with it, the host counts down against it.
    private var clock = 1_000L
    private val breathKey = mutableIntStateOf(0)

    private fun setHome(
        homeIndex: Int = 1,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        reduceMotion: Boolean = true,
        orbMode: OrbMode = OrbMode.Still,
        queue: UndoQueue = UndoQueue({ clock }),
        extraPageContent: @Composable () -> Unit = {},
    ) {
        rule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirection,
                LocalUndoQueue provides queue,
            ) {
                GlassTheme(reduceMotion = reduceMotion) {
                    controller = rememberHomePagerController(homeIndex) { pages.size }
                    scope = rememberCoroutineScope()
                    HomeShell(
                        pages = pages,
                        controller = controller,
                        insets = PaddingValues(0.dp),
                        onOpenDrawer = { drawerOpened++ },
                        pageContent = { page, _ ->
                            Box(Modifier.fillMaxSize()) { Text("content ${page.label}") }
                            extraPageContent()
                        },
                        dock = {
                            HomeDock(
                                cells = DockLayout.arrange(4, aiEnabled = true),
                                orbMode = orbMode,
                                orbDescription = "Search",
                                needsYou = false,
                                breathKey = breathKey.intValue,
                                actions = NoDockActions,
                                slot = { position ->
                                    Box(Modifier.size(48.dp).semantics { contentDescription = "app$position" })
                                },
                            )
                        },
                        undoHost = { clearance -> UndoHost(clearance, now = { clock }) },
                    )
                }
            }
        }
    }

    @Test
    fun startsOnHomePage() {
        setHome(homeIndex = 1)
        rule.runOnIdle { assertEquals(1, controller.pagerState.currentPage) }
        rule.onNodeWithText("content Today").assertExists()
        rule.onNodeWithText("content Today").assertIsDisplayed()
    }

    @Test
    fun homePressScrollsToHomePage() {
        setHome(homeIndex = 1)
        rule.runOnIdle { scope.launch { controller.pagerState.scrollToPage(3) } }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(3, controller.pagerState.currentPage) }
        rule.runOnIdle { scope.launch { controller.goHome(1) } }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, controller.pagerState.currentPage) }
        rule.onNodeWithText("content Today").assertIsDisplayed()
    }

    @Test
    fun rtlMirrorsPageOrder() {
        setHome(homeIndex = 1, layoutDirection = LayoutDirection.Rtl)
        // Left to right in a right-to-left layout reveals the page on the left,
        // which is the next one: Your apps, not Agents.
        rule.onRoot().performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(2, controller.pagerState.currentPage) }
        rule.onNodeWithText("content Your apps").assertIsDisplayed()
    }

    @Test
    fun ltrSwipeRightReachesAgents() {
        setHome(homeIndex = 1)
        rule.onRoot().performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, controller.pagerState.currentPage) }
    }

    @Test
    fun dotsAndDockHiddenOnAgents() {
        setHome(homeIndex = 1)
        rule.onNodeWithTag(HomeDockTag).assertIsDisplayed()
        rule.onNodeWithContentDescription("Apps and search").assertIsDisplayed()
        rule.runOnIdle { scope.launch { controller.pagerState.scrollToPage(0) } }
        rule.waitForIdle()
        // Fully on Agents the chrome is gone: not drawn, not touchable, not in semantics.
        rule.onNodeWithTag(HomeDockTag).assertDoesNotExist()
        rule.onNodeWithContentDescription("Apps and search").assertDoesNotExist()
        rule.onNodeWithTag(HomeChromeTag).assertDoesNotExist()
    }

    @Test
    fun chromeFadesOutAsAgentsComesIntoView() {
        setHome(homeIndex = 1)
        rule.runOnIdle {
            assertEquals(0f, controller.pageFractionVisible(0), 0.001f)
            assertEquals(1f, controller.pageFractionVisible(1), 0.001f)
        }
        rule.runOnIdle { scope.launch { controller.pagerState.scrollToPage(1, -0.5f) } }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(0.5f, controller.pageFractionVisible(0), 0.01f)
            assertEquals(0.5f, controller.pageFractionVisible(1), 0.01f)
        }
        // Half-way there the chrome is still composed (it fades in the draw phase).
        rule.onNodeWithTag(HomeDockTag).assertExists()
    }

    @Test
    fun appsButtonOpensDrawer() {
        setHome(homeIndex = 1)
        rule.onNodeWithContentDescription("Apps and search").performClick()
        rule.runOnIdle { assertEquals(1, drawerOpened) }
    }

    /**
     * F12: a recomposition counter cannot see the orb's draw-phase frame loop,
     * so ask the clock. With animations on, the orb breathes for 3 s after it
     * appears or after its breath key changes; then Home must have nothing left
     * to do. waitForIdle never returns while a frame loop is still requesting
     * frames, so the timeout is what fails an orb that never stops.
     */
    @Test(timeout = 30_000)
    fun homeReachesIdle() {
        setHome(reduceMotion = false, orbMode = OrbMode.Idle)
        rule.mainClock.advanceTimeBy(3_500)
        rule.waitForIdle()
        val settledAt = rule.mainClock.currentTime
        rule.waitForIdle()
        assertEquals("nothing on Home asked for another frame", settledAt, rule.mainClock.currentTime)

        // Coming back to Home (resume, or settling on the Home page) breathes once more, then rests.
        rule.runOnIdle { breathKey.intValue++ }
        rule.mainClock.advanceTimeBy(3_500)
        rule.waitForIdle()
        val restedAt = rule.mainClock.currentTime
        rule.waitForIdle()
        assertEquals(restedAt, rule.mainClock.currentTime)
    }

    private fun offer(queue: UndoQueue, label: String, commit: () -> Unit) {
        rule.runOnIdle { runBlocking { queue.offer(label, 5_000, setOf("k"), commit = { commit() }) } }
    }

    @Test
    fun undoExpiryCommitsOnce() {
        val queue = UndoQueue({ clock })
        setHome(queue = queue)
        var commits = 0
        offer(queue, "Weather removed") { commits++ }
        rule.onNodeWithText("Weather removed").assertIsDisplayed()

        rule.mainClock.advanceTimeBy(4_900)
        rule.waitForIdle()
        assertEquals("nothing is written while the hold runs", 0, commits)
        rule.onNodeWithText("Weather removed").assertIsDisplayed()

        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        assertEquals(1, commits)
        rule.onNodeWithText("Weather removed").assertDoesNotExist()

        rule.mainClock.advanceTimeBy(20_000)
        rule.waitForIdle()
        assertEquals("a later tick never commits it again", 1, commits)
    }

    /** Expiring removes the toast, which ends the host's effect: the commit must still finish. */
    @Test
    fun aSlowCommitIsNotCutShortWhenTheToastLeaves() {
        val queue = UndoQueue({ clock })
        setHome(queue = queue)
        var started = 0
        var finished = 0
        rule.runOnIdle {
            runBlocking {
                queue.offer("Weather removed", 5_000, setOf("k")) {
                    started++
                    delay(50)
                    finished++
                }
            }
        }
        rule.mainClock.advanceTimeBy(5_100)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        assertEquals(1, started)
        assertEquals("the commit ran to its end", 1, finished)
    }

    @Test
    fun undoButtonDropsTheHoldWithoutCommitting() {
        val queue = UndoQueue({ clock })
        setHome(queue = queue)
        var commits = 0
        offer(queue, "Weather removed") { commits++ }
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Weather removed").assertDoesNotExist()
        rule.mainClock.advanceTimeBy(20_000)
        rule.waitForIdle()
        assertEquals(0, commits)
    }

    /** Held sends: Home paused or the phone locked at expiry behaves exactly like Undo. */
    @Test
    fun heldItemIsNotCommittedWhenCanCommitIsFalseAtExpiry() {
        var canCommit = true
        val queue = UndoQueue({ clock }, canCommit = { canCommit })
        setHome(queue = queue)
        var commits = 0
        offer(queue, "Sending in 5 s") { commits++ }
        canCommit = false // Home paused, or the keyguard came up, during the hold
        rule.mainClock.advanceTimeBy(5_100)
        rule.waitForIdle()
        assertEquals(0, commits)
        rule.onNodeWithText("Sending in 5 s").assertDoesNotExist()
        rule.mainClock.advanceTimeBy(20_000)
        rule.waitForIdle()
        assertEquals("dropped for good, not retried later", 0, commits)
    }

    /** F5: the label shows the timeout once and never ticks. */
    @Test
    fun sendingLabelNeverTicks() {
        val queue = UndoQueue({ clock })
        setHome(queue = queue)
        offer(queue, "Sending in 5 s") {}
        for (step in 1..4) {
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
            rule.onNodeWithText("Sending in 5 s").assertIsDisplayed()
        }
        rule.onNodeWithText("Sending in 4 s").assertDoesNotExist()
    }

    /** The toast is above the dock on every page, and in edit mode as on any other day. */
    @Test
    fun toastShowsAboveTheDockOnEveryPageAndInEditMode() {
        val queue = UndoQueue({ clock })
        setHome(queue = queue)
        offer(queue, "Weather removed") {}
        rule.onNodeWithText("Weather removed").assertIsDisplayed()
        val toast = rule.onNodeWithText("Weather removed").getBoundsInRoot()
        val dock = rule.onNodeWithTag(HomeDockTag).getBoundsInRoot()
        assertTrue("toast ${toast.bottom} is above the dock ${dock.top}", toast.bottom <= dock.top)
        for (page in 0 until pages.size) {
            rule.runOnIdle { scope.launch { controller.pagerState.scrollToPage(page) } }
            rule.waitForIdle()
            rule.onNodeWithText("Weather removed").assertIsDisplayed()
        }
    }

    @Test
    fun toastShowsInEditMode() {
        val queue = UndoQueue({ clock })
        var edit: EditModeController? = null
        rule.setContent {
            val scope = rememberCoroutineScope()
            val controller = rememberHomePagerController(1) { pages.size }
            val editMode = remember { EditModeController(scope, {}, {}) }
            edit = editMode
            CompositionLocalProvider(LocalUndoQueue provides queue) {
                GlassTheme(reduceMotion = true) {
                    HomeShell(
                        pages = pages,
                        controller = controller,
                        insets = PaddingValues(0.dp),
                        onOpenDrawer = {},
                        pageContent = { page, _ -> Box(Modifier.fillMaxSize()) { Text("content ${page.label}") } },
                        dock = { Box(Modifier.size(48.dp)) },
                        pagerHost = { pager, _, _ -> EditModeHost(editMode) { pager() } },
                        undoHost = { clearance -> UndoHost(clearance, now = { clock }) },
                    )
                }
            }
        }
        rule.runOnIdle { edit!!.enter() }
        rule.runOnIdle { assertTrue(edit!!.active) }
        offer(queue, "Weather removed") {}
        rule.onNodeWithText("Weather removed").assertIsDisplayed()
    }
}
