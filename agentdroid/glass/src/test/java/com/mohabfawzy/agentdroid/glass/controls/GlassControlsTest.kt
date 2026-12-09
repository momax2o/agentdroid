package com.mohabfawzy.agentdroid.glass.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.centerRight
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassControlsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun buttonsAreAtLeast48dpTall() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                Box {
                    GlassButton("Primary", {}, Modifier.testTag("primary"), GlassButtonStyle.Primary)
                    GlassButton("Secondary", {}, Modifier.testTag("secondary"), GlassButtonStyle.Secondary)
                    GlassButton("Danger", {}, Modifier.testTag("danger"), GlassButtonStyle.Danger,
                        icon = GlassIcons.Stop)
                }
            }
        }
        for (tag in listOf("primary", "secondary", "danger")) {
            rule.onNodeWithTag(tag).assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun buttonColoursFollowTheRedRule() {
        val c = DefaultGlassColors
        assertEquals(c.needsYou to Color.Black, GlassButtonDefaults.colors(GlassButtonStyle.Danger, c))
        assertEquals(Color.White to Color.Black, GlassButtonDefaults.colors(GlassButtonStyle.Primary, c))
        assertEquals(Color.Transparent, GlassButtonDefaults.colors(GlassButtonStyle.Secondary, c).first)
        assertEquals(c.textPrimary, GlassButtonDefaults.colors(GlassButtonStyle.Secondary, c).second)
    }

    @Test
    fun disabledButtonDoesNotClick() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassButton("Send", { clicks++ }, Modifier.testTag("b"), enabled = false)
            }
        }
        rule.onNodeWithTag("b").performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun enabledButtonClicks() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassButton("Send", { clicks++ }, Modifier.testTag("b"))
            }
        }
        rule.onNodeWithTag("b").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun buttonLabelWrapsAtDoubleFontScale() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                GlassTheme(reduceMotion = false, arabic = false) {
                    Box(Modifier.width(160.dp)) {
                        GlassButton("Allow and send now", {}, Modifier.testTag("b"))
                    }
                }
            }
        }
        val layout = textLayout("Allow and send now")
        assertFalse("label must not overflow", layout.hasVisualOverflow)
        assertTrue("label must wrap, was ${layout.lineCount} line(s)", layout.lineCount > 1)
        assertTrue(rule.onNodeWithTag("b").getBoundsInRoot().height > 48.dp)
    }

    @Test
    fun chipGrowsAtDoubleFontScale() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                GlassTheme(reduceMotion = false, arabic = false) {
                    Box(Modifier.width(160.dp)) {
                        GlassChip("Contacts and calendar", selected = false, onClick = {},
                            modifier = Modifier.testTag("c"))
                    }
                }
            }
        }
        val layout = textLayout("Contacts and calendar")
        assertFalse("chip label must not overflow", layout.hasVisualOverflow)
        assertTrue(layout.lineCount > 1)
        assertTrue(rule.onNodeWithTag("c").getBoundsInRoot().height > 48.dp)
    }

    @Test
    fun chipLabelStaysOnOneLineInAScrollingRow() {
        // The keyboard filter bar puts chips in a horizontally scrolling Row,
        // which measures them with unbounded width.
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                androidx.compose.foundation.layout.Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    GlassChip("Online results", selected = false, onClick = {})
                    GlassChip("App shortcuts", selected = true, onClick = {})
                }
            }
        }
        assertEquals(1, textLayout("Online results").lineCount)
        assertEquals(1, textLayout("App shortcuts").lineCount)
    }

    @Test
    fun chipIsAtLeast48dpTallAtNormalScale() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassChip("Apps", selected = true, onClick = {}, modifier = Modifier.testTag("c"),
                    icon = GlassIcons.Grid)
            }
        }
        rule.onNodeWithTag("c").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun chipIsToggleableAndReportsSelection() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassChip("Files", selected = true, onClick = { clicks++ }, modifier = Modifier.testTag("c"))
            }
        }
        rule.onNodeWithTag("c").assertIsToggleable()
        rule.onNodeWithTag("c").assertIsOn()
        rule.onNodeWithTag("c").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun badgeCapsAt99AndHidesAtZero() {
        var count by mutableStateOf(150)
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                NeedsYouBadge(count, "Needs you")
            }
        }
        rule.onNodeWithText("99+", useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("Needs you").assertExists()
        rule.onNodeWithContentDescription("Needs you").assertWidthIsAtLeast(24.dp)
        rule.onNodeWithContentDescription("Needs you").assertHeightIsAtLeast(24.dp)
        rule.runOnUiThread { count = 7 }
        rule.onNodeWithText("7", useUnmergedTree = true).assertExists()
        rule.runOnUiThread { count = 0 }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithContentDescription("Needs you").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun dotSpeaksOnlyWhenGivenADescription() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                Box {
                    NeedsYouDot("Agent is blocked")
                    NeedsYouDot(null)
                }
            }
        }
        assertEquals(1, rule.onAllNodesWithContentDescription("Agent is blocked").fetchSemanticsNodes().size)
    }

    @Test
    fun textFieldTypesAndFiresIme() {
        var text by mutableStateOf("")
        var typed = ""
        var ime = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassTextField(
                    value = text,
                    onValueChange = { typed = it; text = it },
                    placeholder = "Search",
                    leadingIcon = GlassIcons.Search,
                    onImeAction = { ime++ },
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        rule.onNode(hasSetTextAction()).performTextInput("sara")
        assertEquals("sara", typed)
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, ime)
        rule.onNodeWithTag("field").assertHeightIsAtLeast(56.dp)
    }

    @Test
    fun placeholderKeepsFullTextAtDoubleFontScale() {
        val long = "Search apps, contacts, files and anything else on this phone"
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                GlassTheme(reduceMotion = false, arabic = false) {
                    Box(Modifier.width(240.dp)) {
                        GlassTextField("", {}, long, Modifier.testTag("field"), leadingIcon = GlassIcons.Search)
                    }
                }
            }
        }
        rule.onNodeWithContentDescription(long, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("field").assertHeightIsAtLeast(56.dp)
        assertTrue(rule.onNodeWithTag("field").getBoundsInRoot().width <= 240.dp)
    }

    @Test
    fun iconButtonHas48dpTargetAndLabel() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassIconButton(GlassIcons.Up, "Apps and search", { clicks++ })
            }
        }
        val node = rule.onNodeWithContentDescription("Apps and search")
        node.assertWidthIsAtLeast(48.dp)
        node.assertHeightIsAtLeast(48.dp)
        val bounds = node.getBoundsInRoot()
        assertEquals(48f, bounds.width.value, 0.5f)
        assertEquals(48f, bounds.height.value, 0.5f)
        node.performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun disabledIconButtonKeepsItsTargetAndIgnoresTaps() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassIconButton(GlassIcons.Up, "Send", { clicks++ }, enabled = false)
            }
        }
        val node = rule.onNodeWithContentDescription("Send")
        val bounds = node.getBoundsInRoot()
        assertEquals(48f, bounds.width.value, 0.5f)
        assertEquals(48f, bounds.height.value, 0.5f)
        node.assertIsNotEnabled()
        node.performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun pageDotsAnnounceAndNavigate() {
        val selected = mutableListOf<Int>()
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                PageDots(
                    pageCount = 4,
                    currentPage = 1,
                    pageLabels = listOf("Agents", "Today", "Apps", "Artifacts"),
                    onSelectPage = { selected += it },
                    modifier = Modifier.testTag("dots"),
                )
            }
        }
        val node = rule.onNodeWithContentDescription("Page 2 of 4: Today")
        node.assertHeightIsAtLeast(48.dp)
        val actions = node.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Go to Agents", "Go to Apps", "Go to Artifacts"), actions.map { it.label })
        val goTo = actions.first { it.label == "Go to Artifacts" }
        rule.runOnUiThread { goTo.action() }
        assertEquals(listOf(3), selected)
        node.performTouchInput { click(centerRight) }
        assertEquals(listOf(3, 2), selected) // right of the current dot: next page
    }

    // Taps on the dots row. Geometry in dp for 4 pages: 6dp dots, 8dp gaps, 20dp active.
    private fun tapDots(
        count: Int,
        current: Int,
        rtl: Boolean,
        side: Int, // -1 = visually left of the current dot, +1 = right
        reduceMotion: Boolean = true,
    ): List<Int> {
        val selected = mutableListOf<Int>()
        rule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                GlassTheme(reduceMotion = reduceMotion, arabic = false) {
                    PageDots(count, current, List(count) { "P$it" }, { selected += it }, Modifier.testTag("dots"))
                }
            }
        }
        rule.onNodeWithTag("dots").performTouchInput {
            val dot = 6.dp.toPx()
            val gap = 8.dp.toPx()
            val total = count * dot + 14.dp.toPx() + (count - 1) * gap
            val start = (width - total) / 2f
            val logical = start + current * (dot + gap) + 10.dp.toPx()
            val centre = if (rtl) width - logical else logical
            click(Offset(centre + side * 12.dp.toPx(), height / 2f))
        }
        return selected
    }

    @Test
    fun tapLeftOfCurrentDotGoesBackOne() {
        assertEquals(listOf(1), tapDots(4, 2, rtl = false, side = -1))
    }

    @Test
    fun tapRightOfCurrentDotGoesForwardOne() {
        assertEquals(listOf(3), tapDots(5, 2, rtl = false, side = +1))
    }

    @Test
    fun tapLeftOnFirstPageDoesNothing() {
        assertEquals(emptyList<Int>(), tapDots(4, 0, rtl = false, side = -1))
        rule.waitForIdle()
    }

    @Test
    fun tapRightOnLastPageDoesNothing() {
        assertEquals(emptyList<Int>(), tapDots(4, 3, rtl = false, side = +1))
    }

    @Test
    fun tapRightOnFirstPageAndLeftOnLastPageStillStep() {
        assertEquals(listOf(1), tapDots(4, 0, rtl = false, side = +1))
    }

    @Test
    fun tapLeftOnLastPageStepsBack() {
        assertEquals(listOf(2), tapDots(4, 3, rtl = false, side = -1))
    }

    @Test
    fun rtlMirrorsTheTapMeaning() {
        // Visual left is the "next" side in RTL.
        assertEquals(listOf(3), tapDots(5, 2, rtl = true, side = -1))
    }

    @Test
    fun rtlVisualRightGoesBack() {
        assertEquals(listOf(1), tapDots(5, 2, rtl = true, side = +1))
    }

    @Test
    fun rtlClampsAtTheEnds() {
        // Page 0 sits on the visual right in RTL, so a visual-right tap is "back" and does nothing.
        assertEquals(emptyList<Int>(), tapDots(4, 0, rtl = true, side = +1))
    }

    @Test
    fun pageDotsRowIsFullWidthAnd48dpTall() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                Box(Modifier.width(300.dp)) {
                    PageDots(4, 0, listOf("A", "B", "C", "D"), {}, Modifier.testTag("dots"))
                }
            }
        }
        val b = rule.onNodeWithTag("dots").getBoundsInRoot()
        assertEquals(300f, b.width.value, 0.5f)
        assertEquals(48f, b.height.value, 0.5f)
    }

    @Test
    fun pageDotsAnimateInTheDrawPhaseWithoutChangingSize() {
        var page by mutableStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                Box(Modifier.testTag("host").background(Color.Black)) {
                    PageDots(3, page, listOf("A", "B", "C"), {}, Modifier.testTag("dots"))
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        val host = rule.onNodeWithTag("host")
        val sizeBefore = host.getBoundsInRoot()
        val dotsBefore = rule.onNodeWithTag("dots").getBoundsInRoot()
        val startImage = host.captureToImage().toPixelMap()

        rule.runOnUiThread { page = 2 }
        rule.mainClock.advanceTimeByFrame()
        var changedMidway = false
        repeat(6) {
            rule.mainClock.advanceTimeBy(16)
            assertEquals(sizeBefore, host.getBoundsInRoot())
            assertEquals(dotsBefore, rule.onNodeWithTag("dots").getBoundsInRoot())
            val now = host.captureToImage().toPixelMap()
            if (!samePixels(now, startImage)) changedMidway = true
        }
        assertTrue("the dots should be mid-animation, not snapped", changedMidway)
        rule.mainClock.advanceTimeBy(2000)
        assertEquals(sizeBefore, host.getBoundsInRoot())
        rule.onNodeWithContentDescription("Page 3 of 3: C").assertExists()
    }

    private fun samePixels(a: androidx.compose.ui.graphics.PixelMap, b: androidx.compose.ui.graphics.PixelMap): Boolean {
        for (y in 0 until a.height) for (x in 0 until a.width) if (a[x, y] != b[x, y]) return false
        return true
    }

    private fun textLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val ok = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertTrue("no text layout for \"$text\"", ok == true && results.isNotEmpty())
        return results.first()
    }
}
