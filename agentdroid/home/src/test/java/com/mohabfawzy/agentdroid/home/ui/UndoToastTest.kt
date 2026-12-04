package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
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
class UndoToastTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(text: String, fontScale: Float = 1f, onUndo: () -> Unit = {}) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.width(360.dp)) { UndoToast(text, onUndo) }
                }
            }
        }
    }

    private fun ImageBitmap.luminance(x: Int, y: Int): Float {
        val p = toPixelMap()[x, y]
        return (p.red + p.green + p.blue) / 3f
    }

    /** R20: #F2F2F2 with black text, in both the message and the Undo label. */
    @Test
    fun undoToastIsLightWithBlackText() {
        show("Weather removed")
        val toast = rule.onNodeWithTag(UndoToastTag).captureToImage()
        // Inside the left cap of the pill, clear of the text: the toast's own fill.
        val fill = toast.toPixelMap()[6, toast.height / 2]
        for (channel in listOf(fill.red, fill.green, fill.blue)) {
            assertEquals("fill is #F2F2F2, was $fill", 0xF2 / 255f, channel, 0.02f)
        }
        for (text in listOf("Weather removed", "Undo")) {
            val glyphs = rule.onNodeWithText(text).captureToImage()
            var darkest = 1f
            for (y in 0 until glyphs.height) for (x in 0 until glyphs.width) {
                darkest = minOf(darkest, glyphs.luminance(x, y))
            }
            assertTrue("$text is drawn black, darkest pixel was $darkest", darkest < 0.08f)
        }
    }

    @Test
    fun undoButtonIs48dp() {
        var undone = 0
        show("Weather removed") { undone++ }
        val bounds = rule.onNodeWithText("Undo").getBoundsInRoot()
        assertTrue("Undo is ${bounds.width} wide", bounds.width >= 48.dp)
        assertTrue("Undo is ${bounds.height} tall", bounds.height >= 48.dp)
        rule.onNodeWithText("Undo").performClick()
        assertEquals(1, undone)
    }

    @Test
    fun toastTextWrapsAtDoubleFontScale() {
        val long = "Weather and Music removed from Today"
        show(long, fontScale = 2f)
        val result = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(long).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(result)
        val layout = result.single()
        assertTrue("wraps onto more than one line, was ${layout.lineCount}", layout.lineCount > 1)
        assertTrue("no line is cut off", !layout.didOverflowHeight && !layout.didOverflowWidth)
        // Nothing sticks out of the toast, and the button keeps its 48dp.
        val toast = rule.onNodeWithTag(UndoToastTag).getBoundsInRoot()
        val text = rule.onNodeWithText(long).getBoundsInRoot()
        val undo = rule.onNodeWithText("Undo").getBoundsInRoot()
        assertTrue("text inside toast", text.top >= toast.top && text.bottom <= toast.bottom)
        assertTrue("Undo inside toast", undo.top >= toast.top && undo.bottom <= toast.bottom)
        assertTrue("Undo is still 48dp tall", undo.height >= 48.dp)
    }
}
