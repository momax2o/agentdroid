package com.mohabfawzy.agentdroid.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.draggable2D
import androidx.compose.foundation.gestures.rememberDraggable2DState
import androidx.compose.ui.test.swipe
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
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
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.resolve
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.launcher.scaffold.keyboardFilterBarFits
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
 * Home in landscape (a Pixel 8 turned on its side: 914x411dp) and, as twins, in portrait,
 * which must stay exactly as it was. The dock slot stands in for upstream's `GridItem`, whose
 * label-less form is `fillMaxWidth().aspectRatio(1f)`: that is what made the dock a third of the screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    // ---- dock and page area ----

    private val pages = listOf(
        HomePage(PageRef(PageKind.Agents), "Agents"),
        HomePage(PageRef(PageKind.Today), "Today"),
        HomePage(PageRef(PageKind.Apps, 0), "Your apps"),
        HomePage(PageRef(PageKind.Artifacts), "Artifacts"),
    )

    private fun setHome() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                val controller = rememberHomePagerController(1) { pages.size }
                HomeShell(
                    pages = pages,
                    controller = controller,
                    insets = PaddingValues(0.dp),
                    onOpenDrawer = {},
                    pageContent = { page, padding ->
                        // The pager composes the neighbours too; only Today's box is tagged.
                        val tag = if (page.ref.kind == PageKind.Today) Modifier.testTag("page_content") else Modifier
                        Box(Modifier.fillMaxSize().padding(padding).then(tag))
                    },
                    dock = {
                        HomeDock(
                            cells = DockLayout.arrange(4, aiEnabled = true),
                            orbMode = OrbMode.Still,
                            orbDescription = "Search",
                            needsYou = false,
                            breathKey = 0,
                            actions = NoDockActions,
                            slot = { Box(Modifier.fillMaxWidth().aspectRatio(1f)) },
                        )
                    },
                )
            }
        }
    }

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeDockIsCompact() {
        setHome()
        val root = rule.onRoot().getBoundsInRoot().height.value
        val dock = rule.onNodeWithTag(HomeDockTag).getBoundsInRoot().height.value
        assertTrue("dock $dock of $root", dock <= root * 0.25f)
        // 64dp cell + the bar's 8dp above and below, plus the 12dp the orb rises above the bar.
        assertEquals(80f + 12f, dock, 0.6f)
    }

    @Test
    @Config(qualifiers = Portrait)
    fun portraitDockCarriesTheRaisedOrb() {
        setHome()
        val dock = rule.onNodeWithTag(HomeDockTag).getBoundsInRoot().height.value
        // The 96dp orb rises 32dp above a bar that is 76dp tall (the notch needs the room).
        assertEquals(32f + 76f, dock, 0.6f)
    }

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeTodayGetsMostOfTheScreen() {
        setHome()
        val root = rule.onRoot().getBoundsInRoot().height.value
        val content = rule.onNodeWithTag("page_content").getBoundsInRoot().height.value
        // Before the fix the dock and chrome left about 130px (50dp) of 411dp.
        assertTrue("content $content of $root", content >= root * 0.6f)
    }

    @Test
    @Config(qualifiers = Portrait)
    fun portraitTodayHeightLeavesRoomForTheRaisedOrb() {
        setHome()
        val root = rule.onRoot().getBoundsInRoot().height.value
        val content = rule.onNodeWithTag("page_content").getBoundsInRoot().height.value
        // The chrome is the 48dp dots row and the dock, raised orb included.
        assertEquals(root - 48f - (32f + 76f), content, 0.6f)
    }

    // ---- Your apps ----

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

    /** Two full columns: 12 apps in 6 rows, 2 per row. */
    private val twelveApps: ResolvedHome<Application> = HomeLayout(
        grid = (0 until 6).flatMap { y ->
            (0..1).map { x -> GridEntry("a${x}_$y", 0, x, y, item = HomeItem.App("app://a${x}_$y")) }
        },
    ).resolve { fakeApp(it) }

    /** An app is a 48dp icon and a 28dp label. */
    private val cells = AppsGridCells(
        app = { app -> Box(Modifier.requiredSize(width = 48.dp, height = 76.dp).testTag("cell_${app.key}")) },
        stack = { id, modifier -> Box(modifier.height(100.dp).testTag("stack_$id")) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    @Composable
    private fun Page(width: Int, height: Int) {
        GlassTheme(reduceMotion = true) {
            Box(Modifier.size(width = width.dp, height = height.dp).testTag("page")) {
                AppsGridContent(
                    page = 0,
                    resolved = twelveApps,
                    editMode = false,
                    cells = cells,
                    modifier = Modifier.size(width = width.dp, height = height.dp),
                    folderSheet = { _, _, _ -> },
                )
            }
        }
    }

    private fun bounds(): List<DpRect> =
        twelveApps.grid.map { rule.onNodeWithTag("cell_app://${it.entry.id}").getBoundsInRoot() }

    private fun intersects(a: DpRect, b: DpRect) =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeAppsNeverOverlap() {
        // The page between the status bar and the compact chrome: about 411 - 24 - 128 = 260dp.
        rule.setContent { Page(914, 260) }
        val all = bounds()
        for (i in all.indices) for (j in i + 1 until all.size) {
            assertFalse("${all[i]} overlaps ${all[j]}", intersects(all[i], all[j]))
        }
    }

    @Test
    @Config(qualifiers = Landscape)
    fun landscapeAppsPageScrollsToItsLastRow() {
        rule.setContent { Page(914, 260) }
        // 6 rows of 88dp: the last row starts at 440dp, below the 260dp page.
        val last = rule.onNodeWithTag("cell_app://a0_5")
        assertTrue("before ${last.getUnclippedBoundsInRoot()}", last.getUnclippedBoundsInRoot().top.value >= 260f)
        repeat(3) {
            rule.onNodeWithTag("page").performTouchInput { swipeUp() }
            rule.waitForIdle()
        }
        val after = rule.onNodeWithTag("cell_app://a0_5").getUnclippedBoundsInRoot()
        assertTrue("after $after", after.top.value < 260f)
    }

    @Test
    @Config(qualifiers = Portrait)
    fun portraitAppsKeepSixRowsInThePage() {
        rule.setContent { Page(360, 600) }
        // Row 5 of 100dp cells, the 76dp cell centred in it: top at 500 + 12.
        assertEquals(512f, rule.onNodeWithTag("cell_app://a0_5").getBoundsInRoot().top.value, 0.6f)
    }

    /**
     * Like the scaffold: a draggable2D parent (its drag opens search/the drawer at the grid's
     * bottom edge) that only sees what the grid's own scroll leaves over.
     */
    @Test
    @Config(qualifiers = Landscape)
    fun dragUpInAnEmptyGapScrollsTheGridAndLeavesTheParentAlone() {
        val scroll = ScrollState(0)
        var parentDrags = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(
                    Modifier
                        .size(width = 914.dp, height = 260.dp)
                        .draggable2D(rememberDraggable2DState { parentDrags++ })
                        .testTag("page"),
                ) {
                    AppsGridContent(
                        page = 0,
                        resolved = twelveApps,
                        editMode = false,
                        cells = cells,
                        modifier = Modifier.fillMaxSize(),
                        scroll = scroll,
                        folderSheet = { _, _, _ -> },
                    )
                }
            }
        }
        // x = 700dp is in column 3, which holds no app: an empty gap.
        rule.onNodeWithTag("page").performTouchInput {
            swipe(Offset(700f, 200f), Offset(700f, 120f), durationMillis = 300)
        }
        rule.waitForIdle()
        assertTrue("grid scrolled ${scroll.value}", scroll.value > 0)
        assertEquals("parent drag", 0, parentDrags)
    }

    @Test
    @Config(qualifiers = Landscape)
    fun overscrollOfADragThatBeganInsideTheGridNeverReachesTheParent() {
        val scroll = ScrollState(0)
        var parentDrags = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(
                    Modifier
                        .size(width = 914.dp, height = 260.dp)
                        .nestedScroll(object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                            ): Offset {
                                // The scaffold only reacts to the finger's own leftover, not to a fling's.
                                if (available.y != 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) parentDrags++
                                return Offset.Zero
                            }
                        })
                        .testTag("page"),
                ) {
                    AppsGridContent(
                        page = 0, resolved = twelveApps, editMode = false, cells = cells,
                        modifier = Modifier.fillMaxSize(), scroll = scroll, folderSheet = { _, _, _ -> },
                    )
                }
            }
        }
        // 10dp short of the bottom, then a 100dp drag up: 90dp is left over at the edge.
        rule.runOnIdle { kotlinx.coroutines.runBlocking { scroll.scrollTo(scroll.maxValue - 10) } }
        rule.onNodeWithTag("page").performTouchInput {
            swipe(Offset(700f, 200f), Offset(700f, 100f), durationMillis = 300)
        }
        rule.waitForIdle()
        assertEquals(scroll.maxValue, scroll.value)
        assertEquals("parent saw the leftover", 0, parentDrags)
    }

    @Test
    fun gridHeightKeepsRowsAtTheFloor() {
        assertEquals(600, gridHeight(600, 6, 0))
        assertEquals(600, gridHeight(600, 6, 88))
        assertEquals(528, gridHeight(260, 6, 88))
    }

    @Test
    fun pageTouchesFollowTheTallGridAndItsScroll() {
        val size = GridSize()
        val occupied = listOf(GridEntry("a", 0, 0, 5, item = HomeItem.App("app://a")))
        // 914x260 page, 16dp sides; the grid is 528 tall (88 per row), so row 5 is 440..528.
        fun empty(y: Float, scrollY: Int) = isEmptyAtPage(
            Offset(16f + 5f, y), IntSize(914, 260), 16, 0, 16, 0, size, occupied,
            minCellHeight = 88, scrollY = scrollY,
        )
        // Unscrolled, a touch at y=100 is in row 1: empty. Scrolled to the end (268), it is row 4.
        assertTrue(empty(100f, 0))
        assertTrue(empty(100f, 268))
        // Scrolled to the end, the last row is on screen at 172..260 and holds the app.
        assertFalse(empty(200f, 268))
        // The same touch unscrolled is row 2: empty.
        assertTrue(empty(200f, 0))
        // Portrait defaults are untouched: six 100dp rows.
        assertFalse(isEmptyAtPage(Offset(21f, 550f), IntSize(360, 600), 16, 0, 16, 0, size, occupied))
    }

    // ---- Search ----

    private fun config(w: Int, h: Int) = Configuration().apply { screenWidthDp = w; screenHeightDp = h }

    @Test
    fun filterChipRowIsLeftOutOnlyOnShortLandscapeWindows() {
        assertFalse(keyboardFilterBarFits(config(914, 411)))
        assertTrue(keyboardFilterBarFits(config(411, 914)))
        assertTrue(keyboardFilterBarFits(config(1280, 800)))
    }
}
