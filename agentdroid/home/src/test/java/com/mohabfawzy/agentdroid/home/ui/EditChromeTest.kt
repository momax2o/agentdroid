package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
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
class EditChromeTest {
    @get:Rule
    val rule = createComposeRule()

    private val labels = listOf("Wallpaper", "Widgets", "Pages", "Settings")

    private fun showBottomBar(
        fontScale: Float = 1f,
        calls: MutableList<String> = mutableListOf(),
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.width(360.dp)) {
                        EditBottomBar(
                            onWallpaper = { calls += "wallpaper" },
                            onWidgets = { calls += "widgets" },
                            onPages = { calls += "pages" },
                            onSettings = { calls += "settings" },
                        )
                    }
                }
            }
        }
    }

    private fun showTopBar(removeZoneActive: Boolean, onDone: () -> Unit = {}) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                // Black behind, so a pill's corner shows as outside the shape.
                Box(Modifier.width(360.dp).background(Color.Black)) {
                    EditTopBar(onDone = onDone, removeZoneActive = removeZoneActive)
                }
            }
        }
    }

    private fun itemBounds(): List<DpRect> =
        List(labels.size) { rule.onNodeWithTag("${EditBottomBarItemTag}_$it").getBoundsInRoot() }

    private fun ImageBitmap.luminance(x: Int, y: Int): Float {
        val p = toPixelMap()[x, y]
        return (p.red + p.green + p.blue) / 3f
    }

    /** Spec 3: 48dp targets with 8dp gaps, whether the four sit in one row or wrap. */
    @Test
    fun bottomBarItemsAre48dpWith8dpGaps() {
        showBottomBar()
        val bounds = itemBounds()
        bounds.forEachIndexed { i, b ->
            assertTrue("item $i is ${b.width} wide", b.width >= 48.dp)
            assertTrue("item $i is ${b.height} tall", b.height >= 48.dp)
        }
        // Every pair has at least 8dp between them, and neighbours in order have exactly 8dp.
        for (i in 0 until bounds.lastIndex) {
            val a = bounds[i]
            val b = bounds[i + 1]
            val sameRow = a.top < b.bottom && b.top < a.bottom
            val gap = if (sameRow) b.left - a.right else b.top - a.bottom
            assertEquals("gap between item $i and ${i + 1}", 8f, gap.value, 1f)
        }
        // Four items on a 360dp phone sit in one row.
        assertEquals(1, bounds.map { it.top }.distinct().size)
    }

    @Test
    fun bottomBarButtonsCallTheirSeams() {
        val calls = mutableListOf<String>()
        showBottomBar(calls = calls)
        for (label in labels) rule.onNodeWithText(label).performClick()
        assertEquals(listOf("wallpaper", "widgets", "pages", "settings"), calls)
    }

    /** Spec 3: 2x text. The labels wrap to a second row rather than being cut, and keep their targets. */
    @Test
    fun bottomBarSurvivesDoubleFontScale() {
        showBottomBar(fontScale = 2f)
        val bounds = itemBounds()
        bounds.forEach { b ->
            assertTrue("inside the 360dp bar: $b", b.left >= 0.dp && b.right <= 360.dp)
            assertTrue("48dp tall at 2x: ${b.height}", b.height >= 48.dp)
        }
        labels.forEachIndexed { i, label ->
            val result = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
                .action?.invoke(result)
            assertEquals("$label on one line", 1, result.single().lineCount)
            val text = rule.onNodeWithText(label).getBoundsInRoot()
            val item = bounds[i]
            assertTrue(
                "$label ($text) sits inside its 48dp item ($item)",
                text.left >= item.left && text.right <= item.right && text.top >= item.top && text.bottom <= item.bottom,
            )
        }
        // It wrapped: not all four fit on one 360dp row at 2x.
        assertTrue(bounds.map { it.top }.distinct().size > 1)
    }

    /** The mockup's Done: a white pill with black text. */
    @Test
    fun doneIsWhitePill() {
        showTopBar(removeZoneActive = false)
        val done = rule.onNodeWithTag(EditDoneTag).captureToImage()
        val inside = done.toPixelMap()[6, done.height / 2]
        for (channel in listOf(inside.red, inside.green, inside.blue)) {
            assertEquals("fill is white, was $inside", 1f, channel, 0.02f)
        }
        // A pill: its corner is outside the shape.
        assertTrue("the corner is not filled", done.luminance(0, 0) < 0.5f)
        val glyphs = rule.onNodeWithText("Done").captureToImage()
        var darkest = 1f
        for (y in 0 until glyphs.height) for (x in 0 until glyphs.width) {
            darkest = minOf(darkest, glyphs.luminance(x, y))
        }
        assertTrue("the label is black, darkest pixel was $darkest", darkest < 0.08f)
        assertTrue(rule.onNodeWithTag(EditDoneTag).getBoundsInRoot().height >= 48.dp)
    }

    @Test
    fun doneCallsOnDone() {
        var done = 0
        showTopBar(removeZoneActive = false, onDone = { done++ })
        rule.onNodeWithText("EDITING HOME").assertIsDisplayed()
        rule.onNodeWithText("Done").performClick()
        assertEquals(1, done)
    }

    /** R32: while dragging, the top bar is a full-width "Drop here to remove" zone, in the one red. */
    @Test
    fun removeZoneLabelWhileDragging() {
        showTopBar(removeZoneActive = true)
        rule.onNodeWithText("Drop here to remove").assertIsDisplayed()
        rule.onAllNodesWithText("Done").assertCountEquals(0)
        rule.onAllNodesWithText("EDITING HOME").assertCountEquals(0)
        val zone = rule.onNodeWithTag(RemoveZoneTag)
        assertEquals(360f, zone.getBoundsInRoot().width.value, 0.5f)
        val image = zone.captureToImage()
        val fill = image.toPixelMap()[8, image.height / 2]
        assertEquals("red", 1f, fill.red, 0.02f)
        assertEquals("red", 0x3B / 255f, fill.green, 0.03f)
        assertEquals("red", 0x30 / 255f, fill.blue, 0.03f)
    }

    @Test
    fun removeZoneIsGoneWhenNotDragging() {
        showTopBar(removeZoneActive = false)
        rule.onAllNodesWithText("Drop here to remove").assertCountEquals(0)
        rule.onAllNodesWithTag(RemoveZoneTag).assertCountEquals(0)
    }
}
