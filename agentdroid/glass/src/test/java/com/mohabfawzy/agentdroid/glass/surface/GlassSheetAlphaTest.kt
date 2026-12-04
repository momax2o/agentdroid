package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The sheet fades through a draw-phase alpha: changing it repaints, but does not
 * recompose the caller and does not rebuild the cached brush, path and outline.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassSheetAlphaTest {
    @get:Rule
    val rule = createComposeRule()

    /** A rectangle that counts how often `drawWithCache` builds its cache. */
    private class CountingShape : Shape {
        var builds = 0
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            builds++
            return RectangleShape.createOutline(size, layoutDirection, density)
        }
    }

    private fun centreRed(tag: String): Float {
        val map = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return map[map.width / 2, map.height / 2].red
    }

    @Test
    fun alphaRepaintsWithoutRecomposingOrRebuildingTheCache() {
        var alpha by mutableFloatStateOf(1f)
        var compositions = 0
        val shape = CountingShape()
        rule.setContent {
            compositions++
            Box(Modifier.testTag("host").size(40.dp).background(Color.Black)) {
                Box(
                    Modifier
                        .size(40.dp)
                        .drawFace(
                            shape = shape,
                            top = Color.White,
                            bottom = Color.White,
                            outline = null,
                            highlight = Color.White,
                            alpha = { alpha },
                        )
                )
            }
        }
        rule.waitForIdle()
        assertEquals(1f, centreRed("host"), 0.02f)
        val buildsAtStart = shape.builds
        assertTrue("the cache was never built", buildsAtStart >= 1)

        alpha = 0.5f
        rule.waitForIdle()
        assertEquals(0.5f, centreRed("host"), 0.03f)

        alpha = 0f
        rule.waitForIdle()
        assertEquals(0f, centreRed("host"), 0.02f)

        assertEquals("the caller recomposed", 1, compositions)
        assertEquals("the cache was rebuilt", buildsAtStart, shape.builds)
    }

    @Test
    fun sheetBackgroundDefaultsToFullAlphaAndZeroDrawsNothing() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                val colors = DefaultGlassColors.copy(sheetTop = Color.White, sheetBottom = Color.White)
                Column {
                    Box(Modifier.testTag("full").size(40.dp).background(Color.Black)) {
                        Box(Modifier.size(40.dp).glassSheetBackground(colors))
                    }
                    Box(Modifier.testTag("none").size(40.dp).background(Color.Black)) {
                        Box(Modifier.size(40.dp).glassSheetBackground(colors, alpha = { 0f }))
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(1f, centreRed("full"), 0.02f)
        assertEquals(0f, centreRed("none"), 0.02f)
    }
}
