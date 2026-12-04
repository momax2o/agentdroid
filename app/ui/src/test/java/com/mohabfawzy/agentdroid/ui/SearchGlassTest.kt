package com.mohabfawzy.agentdroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.component.LauncherCard
import de.mm20.launcher2.ui.component.SearchBar
import de.mm20.launcher2.ui.component.SearchBarLevel
import de.mm20.launcher2.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Task 7b: the search bar, `LauncherCard` and the cards that use them, inside
 * `LauncherTheme` (Glass). Native graphics so the pill and the fills can be
 * probed pixel by pixel and 2x text can be measured.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchGlassTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun searchBarIsA56dpPillWithTappableActions() {
        rule.setContent {
            LauncherTheme {
                SearchBar(
                    modifier = Modifier.width(320.dp).testTag("bar"),
                    style = SearchBarStyle.Solid,
                    level = SearchBarLevel.Active,
                    value = "",
                    onValueChange = {},
                    menu = {
                        Box(
                            Modifier
                                .size(48.dp)
                                .testTag("menuAction")
                                .clickable(role = Role.Button) {}
                                .semantics { contentDescription = "More" },
                        )
                    },
                )
            }
        }
        rule.onNodeWithTag("bar").assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("Search", useUnmergedTree = true).assertIsDisplayed()

        // Every clickable inside the bar is at least 48dp each way.
        val clickables = rule.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        val nodes = clickables.fetchSemanticsNodes()
        assertTrue("the menu action must be found", nodes.isNotEmpty())
        val density = rule.density
        for (node in nodes) {
            val w = with(density) { node.size.width.toDp() }
            val h = with(density) { node.size.height.toDp() }
            assertTrue("clickable ${node.id} is $w x $h, below 48dp", w >= 48.dp && h >= 48.dp)
        }
        rule.onNodeWithTag("menuAction").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun searchBarIsAPill() {
        rule.setContent {
            LauncherTheme {
                Box(Modifier.background(Color.Black).testTag("host")) {
                    SearchBar(
                        modifier = Modifier.width(320.dp),
                        style = SearchBarStyle.Solid,
                        level = SearchBarLevel.Active,
                        value = "",
                        onValueChange = {},
                    )
                }
            }
        }
        val pixels = rule.onNodeWithTag("host").captureToImage().toPixelMap()
        val h = pixels.height
        val w = pixels.width
        // Mid-height at the left edge is inside a pill; the top-left corner is outside it.
        val corner = pixels[1, 1]
        val insideTop = pixels[w / 2, 6]
        assertEquals("corner must be untouched (${corner})", 0f, corner.red, 0.01f)
        assertTrue("glass must be drawn inside the pill (${insideTop})", insideTop.red > 0.05f)
        assertTrue("bar must be at least 56dp tall", h >= with(rule.density) { 56.dp.roundToPx() })
    }

    @Test
    fun searchBarLabelSurvivesDoubleFontScale() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                LauncherTheme {
                    SearchBar(
                        modifier = Modifier.width(240.dp),
                        style = SearchBarStyle.Solid,
                        level = SearchBarLevel.Active,
                        value = "",
                        onValueChange = {},
                    )
                }
            }
        }
        val results = mutableListOf<TextLayoutResult>()
        val node = rule.onNodeWithText("Search", useUnmergedTree = true).fetchSemanticsNode()
        val ok = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertTrue("no text layout for the placeholder", ok == true && results.isNotEmpty())
        val r = results.first()
        assertFalse("placeholder must not overflow at 2x (size=${r.size}, lines=${r.lineCount})", r.hasVisualOverflow)
    }

    @Test
    fun launcherCardStillHostsContent() {
        rule.setContent { LauncherTheme { LauncherCard { Text("x") } } }
        rule.onNodeWithText("x").assertIsDisplayed()
    }

    @Test
    fun transparentAndColouredCardsStillHostContent() {
        rule.setContent {
            LauncherTheme {
                Box {
                    LauncherCard(backgroundOpacity = 0f) { Text("clear") }
                    LauncherCard(color = Color(0xFF336699)) { Text("tinted") }
                }
            }
        }
        rule.onNodeWithText("clear").assertIsDisplayed()
        rule.onNodeWithText("tinted").assertIsDisplayed()
    }

    @Test
    fun defaultCardDrawsGlass() {
        val c = centre("glass") { LauncherCard(Modifier.size(80.dp)) {} }
        assertTrue("default card draws glass (r=${c.red})", c.red > 0.03f)
    }

    @Test
    fun cardAtZeroOpacityDrawsNothing() {
        val c = centre("clear") { LauncherCard(Modifier.size(80.dp), backgroundOpacity = 0f) {} }
        assertEquals("opacity 0 draws nothing", 0f, c.red, 0.005f)
    }

    @Test
    fun aSpecifiedColourReplacesTheGlass() {
        val c = centre("tinted") { LauncherCard(Modifier.size(80.dp), color = Color(0xFF336699)) {} }
        assertEquals(0x33 / 255f, c.red, 0.01f)
        assertEquals(0x66 / 255f, c.green, 0.01f)
        assertEquals(0x99 / 255f, c.blue, 0.01f)
    }

    @Test
    fun aCardHonoursItsShapeParameter() {
        val c = rule.let {
            it.setContent {
                LauncherTheme {
                    Box(Modifier.background(Color.Black).testTag("round")) {
                        LauncherCard(Modifier.size(80.dp), shape = androidx.compose.foundation.shape.CircleShape) {}
                    }
                }
            }
            it.onNodeWithTag("round").captureToImage().toPixelMap()
        }
        assertEquals("a circle leaves the corner empty", 0f, c[1, 1].red, 0.005f)
        assertTrue("and fills the middle", c[c.width / 2, c.height / 2].red > 0.03f)
    }
    @Test
    fun actionChipsAreNotClippedByTheCardCorners() {
        rule.setContent {
            LauncherTheme {
                Box(Modifier.background(Color.Black).width(360.dp).testTag("host")) {
                    SearchBar(
                        modifier = Modifier.testTag("bar"),
                        style = SearchBarStyle.Solid,
                        level = SearchBarLevel.Active,
                        value = "x",
                        onValueChange = {},
                        reverse = true,
                        actions = {
                            // Shaped like SearchBarActions: 48dp row, 8dp inset, 32dp chips with 4dp margin.
                            androidx.compose.foundation.layout.Row(
                                Modifier
                                    .height(48.dp)
                                    .padding(top = 8.dp)
                                    .padding(start = 8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .padding(4.dp)
                                        .size(width = 96.dp, height = 32.dp)
                                        .background(Color.Red)
                                        .testTag("chip")
                                )
                            }
                        },
                    )
                }
            }
        }
        val card = rule.onNodeWithTag("bar").getBoundsInRoot()
        assertTrue("card must have grown past the 56dp pill (${card.height})", card.height.value > 60f)
        // A clipped chip shows the host's background instead of its own red at that corner.
        val pixels = rule.onNodeWithTag("host").captureToImage().toPixelMap()
        val chip = rule.onNodeWithTag("chip").getBoundsInRoot()
        val d = rule.density
        val l = with(d) { chip.left.roundToPx() } + 2
        val r = with(d) { chip.right.roundToPx() } - 3
        val t = with(d) { chip.top.roundToPx() } + 2
        val b = with(d) { chip.bottom.roundToPx() } - 3
        for ((x, y) in listOf(l to t, r to t, l to b, r to b)) {
            val c = pixels[x, y]
            assertTrue("chip corner ($x, $y) is clipped: $c", c.red > 0.9f && c.green < 0.2f)
        }
    }

    @Test
    fun tapOnEmptyCardAreaDoesNotReachTheSiblingBehind() {
        var behind = 0
        rule.setContent {
            LauncherTheme {
                Box(Modifier.size(120.dp)) {
                    Box(Modifier.size(120.dp).clickable { behind++ })
                    LauncherCard(Modifier.size(120.dp).testTag("card")) {}
                }
            }
        }
        rule.onNodeWithTag("card").performClick()
        rule.waitForIdle()
        assertEquals("the card must swallow the tap", 0, behind)
    }

    @Test
    fun overlayCardIsOpaqueOverABrightBackground() {
        fun probe(overlay: Boolean): Color {
            val tag = if (overlay) "o" else "n"
            rule.setContent {
                LauncherTheme {
                    Box(Modifier.background(Color.White).testTag(tag)) {
                        LauncherCard(Modifier.size(80.dp), overlay = overlay) {}
                    }
                }
            }
            val p = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
            return p[p.width / 2, p.height / 2]
        }
        val dark = probe(true)
        assertTrue("overlay must be dark, was $dark", dark.red < 0.2f)
    }

    @Test
    fun normalCardStaysSeeThroughOverABrightBackground() {
        rule.setContent {
            LauncherTheme {
                Box(Modifier.background(Color.White).testTag("n")) {
                    LauncherCard(Modifier.size(80.dp)) {}
                }
            }
        }
        val p = rule.onNodeWithTag("n").captureToImage().toPixelMap()
        assertTrue("normal card shows the background (${p[40, 40]})", p[p.width / 2, p.height / 2].red > 0.5f)
    }


    /** Renders [card] on black and returns the centre pixel of its host. */
    private fun centre(tag: String, card: @Composable () -> Unit): Color {
        rule.setContent {
            LauncherTheme {
                Box(Modifier.background(Color.Black).testTag(tag)) { card() }
            }
        }
        val pixels = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }
}
