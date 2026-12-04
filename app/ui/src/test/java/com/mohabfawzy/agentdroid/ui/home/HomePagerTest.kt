package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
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

    private fun setHome(homeIndex: Int = 1, layoutDirection: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                GlassTheme(reduceMotion = true) {
                    controller = rememberHomePagerController(homeIndex) { pages.size }
                    scope = rememberCoroutineScope()
                    HomeShell(
                        pages = pages,
                        controller = controller,
                        insets = PaddingValues(0.dp),
                        onOpenDrawer = { drawerOpened++ },
                        pageContent = { page, _ ->
                            Box(Modifier.fillMaxSize()) { Text("content ${page.label}") }
                        },
                        dock = {
                            HomeDock(
                                cells = DockLayout.arrange(4, aiEnabled = true),
                                orbMode = OrbMode.Still,
                                orbDescription = "Search",
                                needsYou = false,
                                breathKey = 0,
                                actions = NoDockActions,
                                slot = { position ->
                                    Box(Modifier.size(48.dp).semantics { contentDescription = "app$position" })
                                },
                            )
                        },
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
}
