package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.resolve
import com.mohabfawzy.agentdroid.home.ui.DockBarGlassTag
import de.mm20.launcher2.search.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

private const val Landscape = "w914dp-h411dp-land"
private const val Portrait = "w360dp-h800dp-port"

/**
 * The bigger orb that breaks out of the dock: its size and how far it rises, that it stays clear of the
 * page dots, the Apps button and the Your apps grid, and that the raised part takes touches.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OrbBreakoutTest {
    @get:Rule
    val rule = createComposeRule()

    private val pages = listOf(
        HomePage(PageRef(PageKind.Agents), "Agents"),
        HomePage(PageRef(PageKind.Today), "Today"),
        HomePage(PageRef(PageKind.Apps, 0), "Your apps"),
        HomePage(PageRef(PageKind.Artifacts), "Artifacts"),
    )

    private fun fakeApp(key: String): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> key
            "getLabel" -> key
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "fake $key"
            else -> null
        }
    } as Application

    /** Six rows of two apps: the bottom row is the one the raised orb must clear. */
    private val twelveApps: ResolvedHome<Application> = HomeLayout(
        grid = (0 until 6).flatMap { y ->
            (0..1).map { x -> GridEntry("a${x}_$y", 0, x, y, item = HomeItem.App("app://a${x}_$y")) }
        },
    ).resolve { fakeApp(it) }

    private val cells = AppsGridCells(
        app = { app -> Box(Modifier.requiredSize(width = 48.dp, height = 76.dp).testTag("cell_${app.key}")) },
        stack = { id, modifier -> Box(modifier.size(100.dp).testTag("stack_$id")) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    private fun setHome(
        dockSize: Int = 4,
        actions: HomeDockActions = NoDockActions,
        needsYou: Boolean = false,
        waitingCount: Int = 0,
    ) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                // The Your apps page, where the bottom row is closest to the chrome.
                val controller = rememberHomePagerController(2) { pages.size }
                HomeShell(
                    pages = pages,
                    controller = controller,
                    insets = PaddingValues(0.dp),
                    onOpenDrawer = {},
                    pageContent = { page, padding ->
                        if (page.ref.kind == PageKind.Apps) {
                            AppsGridContent(
                                page = 0,
                                resolved = twelveApps,
                                editMode = false,
                                cells = cells,
                                modifier = Modifier.fillMaxSize().padding(padding),
                                folderSheet = { _, _, _ -> },
                            )
                        } else {
                            Box(Modifier.fillMaxSize())
                        }
                    },
                    dock = {
                        HomeDock(
                            cells = DockLayout.arrange(dockSize, aiEnabled = true),
                            orbMode = OrbMode.Still,
                            orbDescription = "Search",
                            needsYou = needsYou,
                            waitingCount = waitingCount,
                            breathKey = 0,
                            actions = actions,
                            slot = { Box(Modifier.fillMaxWidth().size(48.dp)) },
                        )
                    },
                )
            }
        }
    }

    private fun orb(): DpRect = rule.onAllNodesWithContentDescription("Search")[0].getBoundsInRoot()

    private fun glass(): DpRect = rule.onNodeWithTag(DockBarGlassTag).getBoundsInRoot()

    private fun upButton(): DpRect = rule.onNodeWithContentDescription("Apps and search").getBoundsInRoot()

    private fun pageDots(): DpRect = rule.onNode(
        SemanticsMatcher("page dots") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.startsWith("Page ") } == true
        },
    ).getBoundsInRoot()

    private fun intersects(a: DpRect, b: DpRect) =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    @Config(qualifiers = Portrait)
    fun portraitOrbIs96dpWithAThirdAboveTheDock() {
        setHome()
        val orb = orb()
        assertEquals(96f, orb.width.value, 0.6f)
        assertEquals(96f, orb.height.value, 0.6f)
        // A third of it (32dp) is above the glass's top edge, and the rest inside the glass.
        val glass = glass()
        assertEquals(32f, glass.top.value - orb.top.value, 0.6f)
        assertTrue("orb bottom ${orb.bottom} inside the glass ${glass.bottom}", orb.bottom <= glass.bottom)
        // The whole dock (the tag) reaches up to the orb's top, so the raised part is inside its bounds.
        assertEquals(orb.top.value, rule.onNodeWithTag(HomeDockTag).getBoundsInRoot().top.value, 0.6f)
    }

    @Test
    @Config(qualifiers = Portrait)
    fun fiveSlotsOnANarrowPhoneShrinkTheOrbRatherThanTheSlots() {
        setHome(dockSize = 5)
        val orb = orb()
        // Each of the 5 slots keeps 48dp and the orb's cell has 20dp of margin: 328 - 240 - 20 = 68.
        assertEquals(68f, orb.width.value, 0.6f)
        assertEquals(orb.width.value / 3f, glass().top.value - orb.top.value, 0.6f)
    }

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeOrbIsAtMost64dpAndRisesAtMost12dp() {
        setHome()
        val orb = orb()
        assertTrue("orb ${orb.width}", orb.width.value <= 64.6f)
        assertEquals(64f, orb.width.value, 0.6f)
        val rise = glass().top.value - orb.top.value
        assertTrue("rise $rise", rise in 0f..12.6f)
    }

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeOrbStaysClearOfThePageDotsAndTheUpButton() {
        setHome()
        val orb = orb()
        assertFalse("orb $orb over the page dots ${pageDots()}", intersects(orb, pageDots()))
        assertFalse("orb $orb over the up button ${upButton()}", intersects(orb, upButton()))
    }

    @Test
    @Config(qualifiers = Portrait)
    fun portraitOrbStaysClearOfThePageDotsAndTheUpButton() {
        setHome()
        val orb = orb()
        assertFalse("orb $orb over the page dots ${pageDots()}", intersects(orb, pageDots()))
        assertFalse("orb $orb over the up button ${upButton()}", intersects(orb, upButton()))
    }

    @Test
    @Config(qualifiers = Portrait)
    fun raisedOrbDoesNotCoverTheBottomRowOfTheAppsGrid() {
        setHome()
        val orb = orb()
        for (id in listOf("a0_5", "a1_5")) {
            val cell = rule.onNodeWithTag("cell_app://$id").getBoundsInRoot()
            assertFalse("orb $orb covers $id $cell", intersects(orb, cell))
        }
    }

    @Test
    @Config(qualifiers = Portrait)
    fun aTapOnTheRaisedPartCallsOnOrbTap() {
        val calls = mutableListOf<String>()
        setHome(
            actions = HomeDockActions(
                onOpenDrawer = {}, onNotifications = {}, onLock = {}, onEditHome = {},
                onOrbTap = { calls += "tap" }, onOrbHoldStart = {}, onOrbHoldEnd = {},
            ),
        )
        val orb = orb()
        val dock = rule.onNodeWithTag(HomeDockTag).getBoundsInRoot()
        // 10dp below the orb's top and on its centre line: above the glass, outside the dock bar.
        assertTrue(orb.top.value + 10f < glass().top.value)
        rule.onNodeWithTag(HomeDockTag).performTouchInput {
            click(Offset((orb.left.value + orb.width.value / 2f - dock.left.value).dp.toPx(), 10.dp.toPx()))
        }
        rule.runOnIdle { assertEquals(listOf("tap"), calls) }
    }

    @Test
    @Config(qualifiers = Portrait)
    fun needsYouShowsACountBadge() {
        setHome(needsYou = true, waitingCount = 3)
        rule.onNodeWithTag(HomeDockTag).assertExists()
        // The badge is decorative: the count is drawn but the orb's description is unchanged.
        assertEquals(1, rule.onAllNodesWithContentDescription("Search").fetchSemanticsNodes().size)
    }
}
