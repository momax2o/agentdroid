package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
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

@RunWith(RobolectricTestRunner::class)
class StackDotsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(
        count: Int,
        current: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
        onStep: (() -> Unit)? = null,
        onLongPress: (() -> Unit)? = null,
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                GlassTheme(reduceMotion = true) {
                    StackDots(count, current, onStep = onStep, onLongPress = onLongPress)
                }
            }
        }
    }

    /** R18: the active dot is a 20x6dp pill, the others 6dp dots. */
    @Test
    fun activeDotIsPill() {
        show(count = 3, current = 1)
        val active = rule.onNodeWithTag(StackDotActiveTag).getBoundsInRoot()
        assertEquals(20.dp, active.width)
        assertEquals(6.dp, active.height)
        rule.onAllNodesWithTag(StackDotTag).assertCountEquals(2)
        val dot = rule.onAllNodesWithTag(StackDotTag)[0].getBoundsInRoot()
        assertEquals(6.dp, dot.width)
        assertEquals(6.dp, dot.height)
    }

    /** The dots sit centred in a 48dp-tall row, which is the whole tap target. */
    @Test
    fun dotRowFitsInside48dp() {
        show(count = 3, current = 0)
        val row = rule.onNodeWithTag(StackDotsTag).getBoundsInRoot()
        assertEquals(48.dp, row.height)
        val dots = rule.onAllNodesWithTag(StackDotTag).fetchSemanticsNodes().size +
            rule.onAllNodesWithTag(StackDotActiveTag).fetchSemanticsNodes().size
        assertEquals(3, dots)
        val active = rule.onNodeWithTag(StackDotActiveTag).getBoundsInRoot()
        assertTrue(active.top >= row.top && active.bottom <= row.bottom)
        assertTrue(active.left >= row.left && active.right <= row.right)
        // Centred vertically.
        assertEquals((row.height - 6.dp) / 2, active.top - row.top)
    }

    @Test
    fun fewerThanTwoDrawsNothing() {
        show(count = 1, current = 0)
        rule.onAllNodesWithTag(StackDotsTag).assertCountEquals(0)
        rule.onAllNodesWithTag(StackDotActiveTag).assertCountEquals(0)
    }

    @Test
    fun tapStepsAndLongPressOpens() {
        var steps = 0
        var longs = 0
        show(count = 3, current = 0, onStep = { steps++ }, onLongPress = { longs++ })
        rule.onNodeWithTag(StackDotsTag).performClick()
        assertEquals(1, steps)
        rule.onNodeWithTag(StackDotsTag).performTouchInput { longClick() }
        assertEquals(1, longs)
        assertEquals(1, steps)
    }

    /** Right-to-left: the first dot is on the right, so the active first dot is right of the second. */
    @Test
    fun dotsMirrorInRtl() {
        show(count = 3, current = 0, direction = LayoutDirection.Rtl)
        val active = rule.onNodeWithTag(StackDotActiveTag).getBoundsInRoot()
        val first = rule.onAllNodesWithTag(StackDotTag)[0].getBoundsInRoot()
        assertTrue(active.left > first.left)
    }
}
