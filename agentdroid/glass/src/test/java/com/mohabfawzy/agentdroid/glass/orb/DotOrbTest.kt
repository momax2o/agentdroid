package com.mohabfawzy.agentdroid.glass.orb

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
class DotOrbTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    // A frame loop that never exits would hang, so bound the run.
    @Test(timeout = 10_000)
    fun idleOrbSettles() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = false) { DotOrb("Talk to Claude", mode = OrbMode.Idle) }
        }
        composeTestRule.waitForIdle()
        assertTrue(
            "the breath ran its 3 s",
            composeTestRule.mainClock.currentTime >= 3000,
        )
        // Settled: nothing is left that would advance the clock further.
        val settledAt = composeTestRule.mainClock.currentTime
        composeTestRule.waitForIdle()
        assertEquals(settledAt, composeTestRule.mainClock.currentTime)
    }

    @Test(timeout = 10_000)
    fun reducedMotionOrbIsStill() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = true) { DotOrb("Talk to Claude", mode = OrbMode.Listening) }
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.mainClock.currentTime < 100)
    }

    @Test(timeout = 10_000)
    fun stillOrbNeverAnimates() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = false) { DotOrb("Talk to Claude", mode = OrbMode.Still) }
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.mainClock.currentTime < 100)
    }

    @Test(timeout = 10_000)
    fun settledIdleOrbDrawsTheRestFrame() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = false) {
                Column {
                    DotOrb("idle", Modifier.testTag("idle"), mode = OrbMode.Idle)
                    DotOrb("still", Modifier.testTag("still"), mode = OrbMode.Still)
                }
            }
        }
        composeTestRule.waitForIdle()
        val idle = composeTestRule.onNodeWithTag("idle").captureToImage().toPixelMap()
        val still = composeTestRule.onNodeWithTag("still").captureToImage().toPixelMap()
        assertEquals(still.width, idle.width)
        assertEquals(still.height, idle.height)
        var differing = 0
        for (y in 0 until still.height) for (x in 0 until still.width) {
            if (idle[x, y] != still[x, y]) differing++
        }
        assertEquals("a settled idle orb must equal the rest frame", 0, differing)
    }

    /**
     * Plan 3 Task 4 carry: the orb's core is drawn white at rest, and red only
     * when something needs you. Still orbs draw the rest frame, so the centre
     * dot (a core cell of the 7x7 pattern) is at full scale and alpha.
     */
    @Test(timeout = 10_000)
    fun coreIsWhiteAndRedOnlyWhenItNeedsYou() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = true) {
                Column {
                    DotOrb("calm", Modifier.testTag("calm"), mode = OrbMode.Still)
                    DotOrb("needs", Modifier.testTag("needs"), mode = OrbMode.Still, needsYou = true)
                }
            }
        }
        composeTestRule.waitForIdle()
        val calm = composeTestRule.onNodeWithTag("calm").captureToImage().toPixelMap()
        val needs = composeTestRule.onNodeWithTag("needs").captureToImage().toPixelMap()
        val c = calm[calm.width / 2, calm.height / 2]
        assertTrue("calm core is white, was $c", c.red > 0.9f && c.green > 0.9f && c.blue > 0.9f)
        val n = needs[needs.width / 2, needs.height / 2]
        assertTrue("needs-you core is red, was $n", n.red > 0.9f && n.green < 0.4f && n.blue < 0.4f)
        // The ring is never red: the corner-adjacent ring dot keeps its grey.
        val ringX = (calm.width * 1.5f / 7f).toInt()
        val ringY = (calm.height * 0.5f / 7f).toInt()
        assertEquals(calm[ringX, ringY], needs[ringX, ringY])
    }

    @Test
    fun orbExposesItsLabel() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = true) { DotOrb("Talk to Claude") }
        }
        val node = composeTestRule.onNodeWithContentDescription("Talk to Claude").fetchSemanticsNode()
        val config = node.config
        assertEquals(listOf("Talk to Claude"), config[SemanticsProperties.ContentDescription])
        assertFalse(config.contains(SemanticsProperties.Text))
        assertFalse(config.contains(SemanticsActions.OnClick))
        assertFalse(config.contains(SemanticsProperties.Role))
    }

    private fun centre(tag: String) = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
        .let { it[it.width / 2, it.height / 2] }

    /** The break-out orb's core is dim red when idle and full bright red when something needs you. */
    @Test(timeout = 10_000)
    fun breakoutCoreIsDimRedIdleAndFullRedWhenItNeedsYou() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = true) {
                Column {
                    DotOrb("idle", Modifier.testTag("idle"), size = OrbSize.Breakout, mode = OrbMode.Idle)
                    DotOrb(
                        "needs", Modifier.testTag("needs"),
                        size = OrbSize.Breakout, mode = OrbMode.Idle, needsYou = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val idle = centre("idle")
        val needs = centre("needs")
        assertTrue("idle core is dim red, was $idle", idle.red in 0.3f..0.65f && idle.green < 0.2f && idle.blue < 0.2f)
        assertTrue("needs-you core is full red, was $needs", needs.red > 0.95f && needs.green < 0.3f && needs.blue < 0.3f)
    }

    /** Idle breathing is a burst: 3 breaths of 3 s, then the clock has nothing left to advance. */
    @Test(timeout = 10_000)
    fun breakoutIdleBreathStopsAfterTheBurst() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = false) { DotOrb("orb", size = OrbSize.Breakout, mode = OrbMode.Idle) }
        }
        composeTestRule.waitForIdle()
        val settledAt = composeTestRule.mainClock.currentTime
        assertTrue("three breaths of 3 s, ran $settledAt ms", settledAt >= 9000)
        composeTestRule.waitForIdle()
        assertEquals(settledAt, composeTestRule.mainClock.currentTime)
    }

    /** Backing disc: the orb's corner outside the circle is clear, inside it is near-black. */
    @Test(timeout = 10_000)
    fun breakoutOrbSitsOnABlackDisc() {
        composeTestRule.setContent {
            GlassTheme(reduceMotion = true) {
                DotOrb("orb", Modifier.testTag("orb"), size = OrbSize.Breakout, mode = OrbMode.Still)
            }
        }
        composeTestRule.waitForIdle()
        val px = composeTestRule.onNodeWithTag("orb").captureToImage().toPixelMap()
        // Just inside the circle at the top, in the gap between two dots, the disc is dark and mostly opaque.
        val inside = px[(px.width * 5f / 9f).toInt(), 2]
        // The capture is composited on white: 92% of #0B0B0D over white is about 0.12.
        assertTrue("disc is near-black, was $inside", inside.red < 0.2f)
        val corner = px[1, 1]
        assertTrue("corner is outside the disc, was $corner", corner.red > 0.9f)
    }
}
