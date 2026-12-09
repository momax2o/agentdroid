package com.mohabfawzy.agentdroid.ui.drawer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.DrawerView
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.drawer.AlphabetIndex
import com.mohabfawzy.agentdroid.home.drawer.LetterScrubberTag
import de.mm20.launcher2.preferences.ui.GridSettings
import de.mm20.launcher2.search.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/**
 * The drawer's three views (Grid, Dense, List) on a phone in portrait and in landscape. Apps are
 * fakes drawn by injected cells (no Koin, no icon service), as in [DrawerSectionsTest]; the real
 * `GridItem` and upstream `ListItem` are reached only on a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h800dp")
class DrawerViewsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun fakeApp(label: String): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> "app://$label"
            "getLabel" -> label
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "fake $label"
            else -> null
        }
    } as Application

    /** Seven apps under A, two under B and one under M: enough to wrap a 5 or 6 column row. */
    private val sample = listOf(
        "Alarm", "Amazon", "Arc", "Asana", "Audible", "Authy", "Avast",
        "Bank", "Books",
        "Maps",
    ).map(::fakeApp)

    private val everyLetter = ('A'..'Z').map { fakeApp("${it}pp") }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun headerOf(letter: String) = hasText(letter) and isHeading

    private fun setDrawer(
        view: DrawerView,
        apps: List<Application> = sample,
        width: Dp = 360.dp,
        height: Dp = 600.dp,
        configuredColumns: Int = 5,
        onState: (LazyListState) -> Unit = {},
    ) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                val state = rememberLazyListState()
                onState(state)
                val columns = view.drawerColumns(configuredColumns)
                val sorted = AlphabetIndex.sortedForSections(apps) { it.label }
                val sections = AlphabetIndex.build(sorted.map { it.label }, columns, firstItemIndex = 0)
                Box(Modifier.size(width = width, height = height).testTag("root")) {
                    LazyColumn(state = state, contentPadding = PaddingValues().withTrailingGutter()) {
                        DrawerSections(
                            forNow = emptyList(),
                            apps = sorted,
                            sections = sections,
                            columns = columns,
                            view = view,
                            itemContent = { item ->
                                Box(Modifier.size(width = 40.dp, height = 40.dp).testTag("cell_${item.label}")) {
                                    Text(item.label)
                                }
                            },
                            listContent = { app ->
                                Box(Modifier.size(width = 200.dp, height = 48.dp).testTag("cell_${app.label}")) {
                                    Text(app.label)
                                }
                            },
                        )
                    }
                    DrawerScrubberOverlay(state = state, sections = sections)
                }
            }
        }
    }

    private fun top(label: String) = rule.onNodeWithTag("cell_$label", useUnmergedTree = true).getBoundsInRoot().top.value
    private fun left(label: String) = rule.onNodeWithTag("cell_$label", useUnmergedTree = true).getBoundsInRoot().left.value

    // What each view asks of the grid ----------------------------------------------

    @Test
    fun gridViewIsTodaysDrawerUnchanged() {
        val configured = GridSettings(columnCount = 5, iconSize = 48, showLabels = true, showList = false)
        assertEquals(5, DrawerView.Grid.drawerColumns(5))
        assertEquals(configured, configured.forDrawerView(DrawerView.Grid))
    }

    @Test
    fun denseViewIsSixColumnsOfSmallerIcons() {
        assertEquals(6, DrawerView.Dense.drawerColumns(5))
        // The same six whatever the Icons setting says: the dense view owns its numbers.
        assertEquals(6, DrawerView.Dense.drawerColumns(3))
        val dense = GridSettings(columnCount = 5, iconSize = 48, showLabels = false).forDrawerView(DrawerView.Dense)
        assertEquals(6, dense.columnCount)
        assertEquals(40, dense.iconSize)
        assertEquals("labels stay as the owner set them", false, dense.showLabels)
        // An owner who already chose smaller icons keeps them.
        assertEquals(32, GridSettings(iconSize = 32).forDrawerView(DrawerView.Dense).iconSize)
    }

    @Test
    fun listViewIsOneColumnOfRows() {
        assertEquals(1, DrawerView.List.drawerColumns(5))
        val list = GridSettings(columnCount = 5).forDrawerView(DrawerView.List)
        assertEquals(1, list.columnCount)
        assertTrue(list.showList)
        assertEquals("the owner's icon size carries over", 48, list.iconSize)
    }

    // Rendering ---------------------------------------------------------------------

    @Test
    fun gridWrapsAfterFiveApps() {
        setDrawer(DrawerView.Grid)
        rule.waitForIdle()
        // Alarm..Audible fill the first row; Authy and Avast start the second.
        assertEquals(top("Alarm"), top("Audible"), 0.5f)
        assertTrue(top("Authy") > top("Alarm"))
        assertEquals(top("Authy"), top("Avast"), 0.5f)
        // Five across: Audible is the fifth cell.
        assertTrue(left("Audible") > left("Asana"))
    }

    @Test
    fun denseWrapsAfterSixApps() {
        setDrawer(DrawerView.Dense)
        rule.waitForIdle()
        assertEquals(top("Alarm"), top("Authy"), 0.5f)
        assertTrue("Avast is alone on the second row", top("Avast") > top("Alarm"))
        // The sixth cell sits on the first row, where the grid had wrapped.
        assertEquals(top("Alarm"), top("Authy"), 0.5f)
    }

    @Test
    fun listShowsOneAppPerRowUnderItsLetter() {
        setDrawer(DrawerView.List)
        rule.waitForIdle()
        val labels = listOf("Alarm", "Amazon", "Arc", "Asana", "Audible", "Authy", "Avast")
        val tops = labels.map { top(it) }
        assertEquals("one app per row, top to bottom", tops.sorted(), tops)
        assertEquals("every row on its own line", labels.size, tops.toSet().size)
        for (label in labels) assertEquals("all rows start at the same edge", left("Alarm"), left(label), 0.5f)
    }

    @Test
    fun listShowsTheSectionLetters() {
        setDrawer(DrawerView.List)
        rule.waitForIdle()
        for (letter in listOf("A", "B", "M")) rule.onNode(headerOf(letter)).assertIsDisplayed()
        // Each letter sits above its own apps and below the previous letter's apps.
        val a = rule.onNode(headerOf("A")).getBoundsInRoot().top.value
        val b = rule.onNode(headerOf("B")).getBoundsInRoot().top.value
        val m = rule.onNode(headerOf("M")).getBoundsInRoot().top.value
        assertTrue(a < top("Alarm") && top("Avast") < b)
        assertTrue(b < top("Bank") && top("Books") < m)
        assertTrue(m < top("Maps"))
    }

    @Test
    fun listKeepsStableItemKeys() {
        lateinit var state: LazyListState
        setDrawer(DrawerView.List, apps = listOf("Alarm", "Apple", "Maps").map(::fakeApp), onState = { state = it })
        rule.waitForIdle()
        assertEquals(
            listOf("letter-A", "row-A-0", "row-A-1", "letter-M", "row-M-0"),
            state.layoutInfo.visibleItemsInfo.map { it.key },
        )
    }

    @Test
    fun scrubberJumpsToTheRightLetterInTheList() {
        lateinit var state: LazyListState
        setDrawer(DrawerView.List, apps = everyLetter, onState = { state = it })
        rule.waitForIdle()
        rule.onNode(headerOf("M")).assertDoesNotExist()
        rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).performTouchInput {
            // M is the 13th of 26 letters: the middle of the strip.
            click(Offset(width / 2f, height * (12.5f / 26f)))
        }
        rule.waitForIdle()
        assertEquals("letter-M", state.layoutInfo.visibleItemsInfo.first().key)
        rule.onNode(headerOf("M")).assertIsDisplayed()
    }

    // Landscape ---------------------------------------------------------------------

    private fun landscapeRenders(view: DrawerView) {
        setDrawer(view, width = 800.dp, height = 360.dp)
        rule.waitForIdle()
        rule.onNode(headerOf("A")).assertIsDisplayed()
        rule.onNodeWithTag("cell_Alarm", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun gridRendersInLandscape() = landscapeRenders(DrawerView.Grid)

    @Test
    fun denseRendersInLandscape() = landscapeRenders(DrawerView.Dense)

    @Test
    fun listRendersInLandscape() = landscapeRenders(DrawerView.List)

    @Test
    fun everyLetterIsReachableOnAShortLandscapeStrip() {
        lateinit var state: LazyListState
        // 26 letters at 16dp each is 416dp; a landscape phone leaves about 330dp.
        setDrawer(DrawerView.List, apps = everyLetter, height = 330.dp, onState = { state = it })
        rule.waitForIdle()
        for ((index, letter) in ('A'..'Z').withIndex()) {
            rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).performTouchInput {
                click(Offset(width / 2f, height * ((index + 0.5f) / 26f)))
            }
            rule.waitForIdle()
            // The last letters cannot scroll to the top of a list that ends there, so look for the header.
            val keys = state.layoutInfo.visibleItemsInfo.map { it.key }
            assertTrue("touching $letter shows $keys", "letter-$letter" in keys)
            if (index < 20) assertEquals("touching $letter", "letter-$letter", keys.first())
        }
    }
}
