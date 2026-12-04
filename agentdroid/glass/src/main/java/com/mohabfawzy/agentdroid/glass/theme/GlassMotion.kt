package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

object GlassMotion {
    val EaseOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** Pages and sheets: settles without overshoot. */
    fun <T> spatial(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )

    /** The orb only: a slight bounce. */
    fun <T> orb(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)

    /** Fades: 150 to 250 ms, ease out. */
    fun <T> fade(reduceMotion: Boolean, durationMillis: Int = 200): FiniteAnimationSpec<T> {
        require(durationMillis in 150..250) { "fade duration must be 150..250 ms, was $durationMillis" }
        return if (reduceMotion) snap() else tween(durationMillis, easing = EaseOut)
    }
}
