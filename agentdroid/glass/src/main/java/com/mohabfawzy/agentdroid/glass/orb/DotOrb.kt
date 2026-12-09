package com.mohabfawzy.agentdroid.glass.orb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

private const val DOT_FRACTION = 0.62f

/** The break-out orb's near-solid backing (about #0B0B0D at 92%): red on white is 3.6:1, on this 5.8:1. */
private val BackingColor = Color(0xFF0B0B0D).copy(alpha = 0.92f)

/** A ring dot of the break-out orb at rest; it does not breathe, only the red core does. */
private const val BREAKOUT_RING_ALPHA = 0.9f

/** The farthest a break-out orb's dot centre may be from the middle, in dot cells (the disc's radius is 4.5). */
private const val BREAKOUT_DOT_REACH = 4.5f

/** Dot centres in px and each dot's cell, computed once per size and diameter. */
internal class OrbLayout(size: OrbSize, diameterPx: Float) {
    val pitch = diameterPx / size.pattern.size
    val radius = pitch * DOT_FRACTION / 2f
    val count = size.pattern.size * size.pattern.size
    val x = FloatArray(count)
    val y = FloatArray(count)
    val cells = Array(count) { OrbCell.Off }

    /** Whether dot i is drawn: a round orb draws only the dots inside its disc, never the square's corners. */
    val drawn = BooleanArray(count) { true }

    init {
        val n = size.pattern.size
        for (r in 0 until n) for (c in 0 until n) {
            val i = r * n + c
            x[i] = (c + 0.5f) * pitch
            y[i] = (r + 0.5f) * pitch
            cells[i] = size.pattern.cell(r, c)
        }
        if (size.breakout) {
            // The disc and the grid share one centre; a dot belongs to it when the whole dot is within 4.5 cells.
            val centre = diameterPx / 2f
            val limit = BREAKOUT_DOT_REACH * pitch - radius
            for (i in 0 until count) {
                val dx = x[i] - centre
                val dy = y[i] - centre
                drawn[i] = dx * dx + dy * dy <= limit * limit
            }
        }
    }
}

/**
 * The dot-matrix orb. [OrbMode.Idle] breathes for 3 s after it appears (or
 * after [breathKey] changes) and then stops: no frames are requested while it
 * is still. [OrbMode.Still] never animates, and neither does anything under the
 * system's "remove animations". Only [contentDescription] is exposed to
 * accessibility; hold and tap handling belong to the caller.
 *
 * A [OrbSize.breakout] orb sits on a near-solid black disc and has a red core: dim and breathing
 * (3 breaths of 3 s, then rest at mid-dim) when idle, full bright red and breathing for as long as
 * [needsYou] holds, and full red with the listening motion while listening.
 */
@Composable
fun DotOrb(
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: OrbSize = OrbSize.Dock,
    diameter: Dp = size.defaultDiameter,
    mode: OrbMode = OrbMode.Idle,
    needsYou: Boolean = false,
    breathKey: Any? = Unit,
) {
    val colors = GlassTheme.colors
    val reduceMotion = GlassTheme.reduceMotion
    val diameterPx = with(LocalDensity.current) { diameter.toPx() }
    val layout = remember(size, diameterPx) { OrbLayout(size, diameterPx) }
    var phase by remember { mutableFloatStateOf(0f) }

    val breakout = size.breakout
    // The break-out orb's idle breath is slower; listening keeps the existing 1.5 s motion.
    val cycleMs = if (breakout && mode != OrbMode.Listening) OrbTiming.BREAKOUT_CYCLE_MS else OrbTiming.CYCLE_MS
    val burstMs = if (breakout) OrbTiming.BREAKOUT_BURST_MS else OrbTiming.IDLE_BREATH_MS
    val continuous = breakout && needsYou

    LaunchedEffect(mode, breathKey, reduceMotion, cycleMs, burstMs, continuous) {
        phase = 0f
        var startNanos = -1L
        var elapsedMs = 0L
        // Hoisted so the loop does not build a new lambda every frame.
        val onFrame: (Long) -> Unit = { nanos ->
            if (startNanos < 0L) startNanos = nanos
            elapsedMs = (nanos - startNanos) / 1_000_000L
            phase = (elapsedMs % cycleMs).toFloat() / cycleMs
        }
        while (OrbTiming.isAnimating(mode, elapsedMs, reduceMotion, burstMs, continuous)) {
            withFrameNanos(onFrame)
        }
        phase = 0f
    }

    val coreColor = if (needsYou || breakout) colors.needsYou else colors.orbCore
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(modifier = modifier.size(diameter).then(semanticsModifier)) {
        // Three floats per frame; the dots themselves are precomputed.
        val p = phase
        val listening = mode == OrbMode.Listening
        val coreScale = when {
            breakout && !listening -> BreakoutCurve.idleScale(p)
            else -> OrbCurve.coreScale(p)
        }
        val coreAlpha = when {
            !breakout || listening -> OrbCurve.coreAlpha(p)
            needsYou -> 1f
            else -> BreakoutCurve.idleAlpha(p)
        }
        val ringAlpha = if (breakout && !listening) BREAKOUT_RING_ALPHA else OrbCurve.ringAlpha(p)
        if (breakout) drawCircle(color = BackingColor, radius = this.size.minDimension / 2f)
        for (i in 0 until layout.count) {
            if (!layout.drawn[i]) continue
            val center = Offset(layout.x[i], layout.y[i])
            when (layout.cells[i]) {
                OrbCell.Core -> drawCircle(
                    color = coreColor.copy(alpha = coreAlpha),
                    radius = layout.radius * coreScale,
                    center = center,
                )
                OrbCell.Ring -> drawCircle(
                    color = colors.orbRing.copy(alpha = ringAlpha),
                    radius = layout.radius,
                    center = center,
                )
                OrbCell.Off -> drawCircle(
                    color = colors.orbOff,
                    radius = layout.radius,
                    center = center,
                )
            }
        }
    }
}
