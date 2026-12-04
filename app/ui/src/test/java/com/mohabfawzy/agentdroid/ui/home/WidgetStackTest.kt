package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.widgets.AppWidget
import de.mm20.launcher2.widgets.AppWidgetConfig
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.Widget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

/**
 * The stack inside an outer pager of 3 pages (the Home pager in small): the stack
 * sits on page 0 under an "outside" strip. The widgets are plain boxes of
 * different heights, drawn through the content lambda so no AppWidgetHost is needed.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class WidgetStackTest {
    @get:Rule
    val rule = createComposeRule()

    private val weather = WeatherWidget(UUID.randomUUID())
    private val music = MusicWidget(UUID.randomUUID())
    private val calendar = CalendarWidget(UUID.randomUUID())
    private val three: List<Widget> = listOf(weather, music, calendar)

    private lateinit var outer: PagerState
    private var menus = 0

    private fun show(
        widgets: List<Widget> = three,
        editMode: Boolean = false,
        hidden: Set<String> = emptySet(),
    ) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalHiddenKeys provides hidden) {
                    outer = rememberPagerState { 3 }
                    HorizontalPager(outer, Modifier.fillMaxSize(), key = { it }) { page ->
                        Column(Modifier.fillMaxSize().testTag("page_$page")) {
                            Box(Modifier.fillMaxWidth().height(100.dp).testTag("outside_$page"))
                            if (page == 0) {
                                WidgetStackContent(
                                    widgets = widgets,
                                    editMode = editMode,
                                    onOpenMenu = { menus++ },
                                    modifier = Modifier.testTag("stack"),
                                ) { widget ->
                                    val tall = when (widget.id) {
                                        weather.id -> 40
                                        music.id -> 90
                                        else -> 60
                                    }
                                    Box(Modifier.fillMaxWidth().height(tall.dp).testTag("widget_${widget.id}"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun position(): String =
        rule.onNodeWithTag("stack").fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()

    private fun swipeStack(durationMillis: Long = 300) =
        rule.onNodeWithTag("stack").performTouchInput { swipeLeft(durationMillis = durationMillis) }

    @Test
    fun swipeChangesWidget() {
        show()
        assertTrue(position(), position().startsWith("Widget 1 of 3"))
        swipeStack()
        rule.waitForIdle()
        assertTrue(position(), position().startsWith("Widget 2 of 3"))
        assertEquals(0, outer.currentPage)
    }

    @Test
    fun swipePastLastWidgetDoesNotChangePage() {
        show()
        repeat(2) { swipeStack(); rule.waitForIdle() }
        assertTrue(position(), position().startsWith("Widget 3 of 3"))
        swipeStack()
        rule.waitForIdle()
        assertTrue(position(), position().startsWith("Widget 3 of 3"))
        assertEquals(0, outer.currentPage)
    }

    @Test
    fun flingInsideStackDoesNotChangePage() {
        show()
        repeat(2) { swipeStack(); rule.waitForIdle() }
        swipeStack(durationMillis = 50)
        rule.waitForIdle()
        assertEquals(0, outer.currentPage)
        assertTrue(position(), position().startsWith("Widget 3 of 3"))
    }

    @Test
    fun swipeOutsideStackChangesPage() {
        show()
        rule.onNodeWithTag("outside_0").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, outer.currentPage)
    }

    /** F21: a stack of one has no inner pager and must not swallow page swipes. */
    @Test
    fun singleWidgetDoesNotBlockPageSwipe() {
        show(widgets = listOf(weather))
        rule.onNodeWithTag("stack").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, outer.currentPage)
    }

    @Test
    fun dotsShowPosition() {
        show()
        assertEquals("Widget 1 of 3: Weather", position())
        swipeStack()
        rule.waitForIdle()
        assertEquals("Widget 2 of 3: Media", position())
        rule.onAllNodesWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotTag).assertCountEquals(2)
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotActiveTag).assertExists()
    }

    @Test
    fun singleWidgetHasNoDots() {
        show(widgets = listOf(weather))
        rule.onAllNodesWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).assertCountEquals(0)
    }

    @Test
    fun hiddenWidgetIsSkipped() {
        show(hidden = setOf(music.id.toString()))
        assertEquals("Widget 1 of 2: Weather", position())
        swipeStack()
        rule.waitForIdle()
        assertEquals("Widget 2 of 2: Calendar", position())
    }

    @Test
    fun stackWithNoVisibleWidgetDrawsNothing() {
        show(hidden = three.map { it.id.toString() }.toSet())
        rule.onAllNodesWithTag("stack").assertCountEquals(0)
    }

    @Test
    fun customActionsMoveBetweenWidgets() {
        show()
        rule.onNodeWithTag("stack").performCustomAccessibilityActionWithLabel("Next widget")
        rule.waitForIdle()
        assertEquals("Widget 2 of 3: Media", position())
        rule.onNodeWithTag("stack").performCustomAccessibilityActionWithLabel("Previous widget")
        rule.waitForIdle()
        assertEquals("Widget 1 of 3: Weather", position())
        rule.onNodeWithTag("stack").performCustomAccessibilityActionWithLabel("Stack options")
        assertEquals(1, menus)
    }

    /** F23: a tap on the dots steps to the next widget, wrapping from the last to the first. */
    @Test
    fun tapDotsStepsToNextWidget() {
        show()
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performClick()
        rule.waitForIdle()
        assertEquals("Widget 2 of 3: Media", position())
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performClick()
        rule.waitForIdle()
        assertEquals("Widget 1 of 3: Weather", position())
    }

    @Test
    fun longPressDotsOpensMenu() {
        show()
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performTouchInput { longClick() }
        assertEquals(1, menus)
    }

    /** F22: the pager is as tall as the tallest member, whichever one is showing. */
    @Test
    fun stackHeightIsTheTallestMember() {
        show()
        rule.waitForIdle()
        val first = rule.onNodeWithTag(StackPagerTag).getBoundsInRoot().height
        // The tallest member (90dp) plus the page's 16dp padding on both sides.
        assertEquals(122.dp, first)
        swipeStack()
        rule.waitForIdle()
        assertEquals(first, rule.onNodeWithTag(StackPagerTag).getBoundsInRoot().height)
        swipeStack()
        rule.waitForIdle()
        assertEquals(first, rule.onNodeWithTag(StackPagerTag).getBoundsInRoot().height)
    }

    @Test
    fun editModeShowsOptionsButton() {
        show(editMode = true)
        rule.onNodeWithTag(StackOptionsButtonTag).performClick()
        assertEquals(1, menus)
    }

    @Test
    fun normalModeHasNoOptionsButton() {
        show(editMode = false)
        rule.onAllNodesWithTag(StackOptionsButtonTag).assertCountEquals(0)
    }

    /** The strip under the card belongs to the stack: swiping it steps the widget, not the Home page. */
    @Test
    fun swipeOnDotsChangesWidgetNotPage() {
        show()
        rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals("Widget 2 of 3: Media", position())
        assertEquals(0, outer.currentPage)
        // Past the last widget it still stays put.
        repeat(3) {
            rule.onNodeWithTag(com.mohabfawzy.agentdroid.home.ui.StackDotsTag).performTouchInput { swipeLeft() }
            rule.waitForIdle()
        }
        assertEquals("Widget 3 of 3: Calendar", position())
        assertEquals(0, outer.currentPage)
    }

    /** An in-place update keeps the ID and changes the object: the slot must resolve the fresh one. */
    @Test
    fun updatedWidgetCopyStillResolvesAndMoves() {
        val old = AppWidget(UUID.randomUUID(), AppWidgetConfig(widgetId = 1, height = 100))
        val updated = old.copy(config = old.config.copy(widgetId = 2))
        val all = listOf<Widget>(weather, updated, calendar)
        assertEquals(2, (currentWidgetOf(all, old.id) as AppWidget).config.widgetId)
        assertEquals(1 to 2, moveIndexes(all, all, old.id, 1))
        assertEquals(1 to 0, moveIndexes(all, all, old.id, -1))
        assertEquals(null, moveIndexes(all, all, old.id, 5))
    }
}
