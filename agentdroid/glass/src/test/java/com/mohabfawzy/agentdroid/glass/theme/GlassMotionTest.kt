package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassMotionTest {
    @Test
    fun spatialIsNoBounceMediumSpring() {
        val s = GlassMotion.spatial<Float>(false) as SpringSpec<Float>
        assertEquals(Spring.DampingRatioNoBouncy, s.dampingRatio, 0f)
        assertEquals(Spring.StiffnessMedium, s.stiffness, 0f)
    }

    @Test
    fun orbHasSlightBounce() {
        val s = GlassMotion.orb<Float>(false) as SpringSpec<Float>
        assertEquals(Spring.DampingRatioLowBouncy, s.dampingRatio, 0f)
        assertEquals(Spring.StiffnessMedium, s.stiffness, 0f)
        assertTrue(s.dampingRatio < Spring.DampingRatioNoBouncy)
    }

    @Test
    fun fadeUsesEaseOutWithin150to250() {
        val s = GlassMotion.fade<Float>(false) as TweenSpec<Float>
        assertEquals(200, s.durationMillis)
        assertEquals(GlassMotion.EaseOut, s.easing)
        for (ms in listOf(150, 250)) {
            assertEquals(ms, (GlassMotion.fade<Float>(false, ms) as TweenSpec<Float>).durationMillis)
        }
        for (bad in listOf(149, 251, 300)) {
            try {
                GlassMotion.fade<Float>(false, bad)
                throw AssertionError("fade($bad) should throw")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun reduceMotionSnapsEverything() {
        assertTrue(GlassMotion.spatial<Float>(true) is SnapSpec<*>)
        assertTrue(GlassMotion.orb<Float>(true) is SnapSpec<*>)
        assertTrue(GlassMotion.fade<Float>(true) is SnapSpec<*>)
    }
}
