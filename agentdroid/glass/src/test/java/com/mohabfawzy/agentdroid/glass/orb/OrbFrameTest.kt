package com.mohabfawzy.agentdroid.glass.orb

import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbFrameTest {
    private val colors = DefaultGlassColors

    @Test
    fun patternsAreSquareSymmetricAndCounted() {
        val dock = OrbSize.Dock.pattern
        val large = OrbSize.Large.pattern
        assertEquals(7, dock.rows.size)
        assertEquals(13, large.rows.size)
        assertEquals(24, dock.count(OrbCell.Ring))
        assertEquals(21, dock.count(OrbCell.Core))
        assertEquals(60, large.count(OrbCell.Ring))
        assertEquals(69, large.count(OrbCell.Core))
        for (pattern in listOf(dock, large)) {
            val n = pattern.rows.size
            for (row in pattern.rows) assertEquals("square", n, row.length)
            for (r in 0 until n) for (c in 0 until n) {
                assertEquals("mirror left-right", pattern.cell(r, c), pattern.cell(r, n - 1 - c))
                assertEquals("mirror top-bottom", pattern.cell(r, c), pattern.cell(n - 1 - r, c))
            }
        }
    }

    @Test
    fun phaseZeroIsRest() {
        for (size in OrbSize.values()) {
            val dots = orbFrame(size, 0f, needsYou = false, colors = colors)
            val n = size.pattern.rows.size
            assertEquals(n * n, dots.size)
            for (dot in dots) {
                when (size.pattern.cell(dot.row, dot.col)) {
                    OrbCell.Core -> {
                        assertEquals(1f, dot.scale, 0.001f)
                        assertEquals(1f, dot.alpha, 0.001f)
                    }
                    OrbCell.Ring -> {
                        assertEquals(1f, dot.scale, 0.001f)
                        assertEquals(0.9f, dot.alpha, 0.001f)
                    }
                    OrbCell.Off -> {
                        assertEquals(colors.orbOff, dot.color)
                        assertEquals(1f, dot.scale, 0.001f)
                        assertEquals(1f, dot.alpha, 0.001f)
                    }
                }
            }
        }
    }

    @Test
    fun troughAtPointFortyFive() {
        val dots = orbFrame(OrbSize.Dock, 0.45f, needsYou = false, colors = colors)
        for (dot in dots) {
            when (OrbSize.Dock.pattern.cell(dot.row, dot.col)) {
                OrbCell.Core -> {
                    assertEquals(0.55f, dot.scale, 0.001f)
                    assertEquals(0.55f, dot.alpha, 0.001f)
                }
                OrbCell.Ring -> {
                    assertEquals(1f, dot.scale, 0.001f)
                    assertEquals(0.35f, dot.alpha, 0.001f)
                }
                OrbCell.Off -> assertEquals(1f, dot.alpha, 0.001f)
            }
        }
    }

    @Test
    fun theSharedCurveMatchesTheFrame() {
        for (p in listOf(0f, 0.1f, 0.3f, 0.45f, 0.6f, 0.9f)) {
            val dots = orbFrame(OrbSize.Dock, p, needsYou = false, colors = colors)
            val core = dots.first { OrbSize.Dock.pattern.cell(it.row, it.col) == OrbCell.Core }
            val ring = dots.first { OrbSize.Dock.pattern.cell(it.row, it.col) == OrbCell.Ring }
            assertEquals(OrbCurve.coreScale(p), core.scale, 0f)
            assertEquals(OrbCurve.coreAlpha(p), core.alpha, 0f)
            assertEquals(OrbCurve.ringAlpha(p), ring.alpha, 0f)
        }
        // Eased, not linear: ease-out is ahead of a straight line early on.
        assertTrue(OrbCurve.coreScale(0.1f) < 1f - 0.45f * (0.1f / 0.45f))
    }

    @Test
    fun coreIsWhiteUnlessNeedsYou() {
        val calm = orbFrame(OrbSize.Dock, 0f, needsYou = false, colors = colors)
        assertTrue(calm.none { it.color == colors.needsYou })
        assertEquals(21, calm.count { it.color == colors.orbCore })

        val red = orbFrame(OrbSize.Dock, 0f, needsYou = true, colors = colors)
        assertEquals(21, red.count { it.color == colors.needsYou })
        assertTrue(red.none { it.color == colors.orbCore })
        assertEquals(24, red.count { it.color == colors.orbRing })
    }

    @Test
    fun idleBreathesThreeSecondsThenStops() {
        assertTrue(OrbTiming.isAnimating(OrbMode.Idle, 2999, false))
        assertFalse(OrbTiming.isAnimating(OrbMode.Idle, 3000, false))
        assertFalse(OrbTiming.isAnimating(OrbMode.Still, 0, false))
        assertTrue(OrbTiming.isAnimating(OrbMode.Listening, 10_000_000, false))
        assertFalse(OrbTiming.isAnimating(OrbMode.Listening, 0, true))
        assertFalse(OrbTiming.isAnimating(OrbMode.Idle, 0, true))
    }

    @Test
    fun breakoutOrbIsNineByNineAndRound() {
        val pattern = OrbSize.Breakout.pattern
        assertEquals(9, pattern.size)
        assertTrue(OrbSize.Breakout.breakout)
        assertEquals(96.dp, OrbSize.Breakout.defaultDiameter)
        // The corners are off: it is a circle, not a square of dots.
        assertEquals(OrbCell.Off, pattern.cell(0, 0))
        assertEquals(OrbCell.Core, pattern.cell(4, 4))
        assertFalse(OrbSize.Dock.breakout)
    }

    @Test
    fun breakoutIdleBreathStaysWithinTheDimBand() {
        assertEquals(0.45f, BreakoutCurve.idleAlpha(0f), 0.001f)
        assertEquals(0.45f, BreakoutCurve.idleAlpha(1f), 0.001f)
        var p = 0f
        while (p <= 1f) {
            val a = BreakoutCurve.idleAlpha(p)
            assertTrue("alpha $a at $p", a >= 0.35f - 0.001f && a <= 0.55f + 0.001f)
            p += 0.01f
        }
        assertEquals(0.55f, BreakoutCurve.idleAlpha(0.25f), 0.001f)
        assertEquals(0.35f, BreakoutCurve.idleAlpha(0.75f), 0.001f)
        assertEquals(1f, BreakoutCurve.idleScale(0f), 0.001f)
    }

    @Test
    fun breakoutIdleIsThreeBreathsThenRestsUnlessSomethingNeedsYou() {
        assertEquals(9000L, OrbTiming.BREAKOUT_BURST_MS)
        val burst = OrbTiming.BREAKOUT_BURST_MS
        assertTrue(OrbTiming.isAnimating(OrbMode.Idle, burst - 1, false, burst))
        assertFalse(OrbTiming.isAnimating(OrbMode.Idle, burst, false, burst))
        // Needs you: continuous. Listening: continuous. Reduced motion: never.
        assertTrue(OrbTiming.isAnimating(OrbMode.Idle, burst * 10, false, burst, continuous = true))
        assertTrue(OrbTiming.isAnimating(OrbMode.Listening, burst * 10, false, burst))
        assertFalse(OrbTiming.isAnimating(OrbMode.Idle, 0, true, burst, continuous = true))
        assertFalse(OrbTiming.isAnimating(OrbMode.Still, 0, false, burst, continuous = true))
    }

    /** The 9x9 orb is round: every dot it draws, whole, lies inside the disc, and the corners are not drawn. */
    @Test
    fun breakoutDrawsOnlyDotsInsideTheDisc() {
        val diameter = 96f
        val layout = OrbLayout(OrbSize.Breakout, diameter)
        val centre = diameter / 2f
        var drawn = 0
        for (i in 0 until layout.count) {
            if (!layout.drawn[i]) continue
            drawn++
            val dist = kotlin.math.hypot(layout.x[i] - centre, layout.y[i] - centre)
            assertTrue("dot $i at $dist", dist + layout.radius <= centre + 0.001f)
        }
        assertTrue(drawn in 50..70)
        assertFalse(layout.drawn[0])
        assertFalse(layout.drawn[8])
        assertFalse(layout.drawn[80])
        // The grid's middle is the disc's middle.
        assertEquals(centre, layout.x[40], 0.001f)
        assertEquals(centre, layout.y[40], 0.001f)
        // The old 7x7 orb still draws all its dots.
        val dock = OrbLayout(OrbSize.Dock, 72f)
        assertTrue(dock.drawn.all { it })
    }
}
