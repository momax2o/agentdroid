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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

private const val DOT_FRACTION = 0.62f

/** Dot centres in px and each dot's cell, computed once per size and diameter. */
private class OrbLayout(size: OrbSize, diameterPx: Float) {
    val pitch = diameterPx / size.pattern.size
    val radius = pitch * DOT_FRACTION / 2f
    val count = size.pattern.size * size.pattern.size
    val x = FloatArray(count)
    val y = FloatArray(count)
    val cells = Array(count) { OrbCell.Off }

    init {
        val n = size.pattern.size
        for (r in 0 until n) for (c in 0 until n) {
            val i = r * n + c
            x[i] = (c + 0.5f) * pitch
            y[i] = (r + 0.5f) * pitch
            cells[i] = size.pattern.cell(r, c)
        }
    }
}

/**
 * The dot-matrix orb. [OrbMode.Idle] breathes for 3 s after it appears (or
 * after [breathKey] changes) and then stops: no frames are requested while it
 * is still. [OrbMode.Still] never animates, and neither does anything under the
 * system's "remove animations". Only [contentDescription] is exposed to
 * accessibility; hold and tap handling belong to the caller.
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

    LaunchedEffect(mode, breathKey, reduceMotion) {
        phase = 0f
        var startNanos = -1L
        var elapsedMs = 0L
        // Hoisted so the loop does not build a new lambda every frame.
        val onFrame: (Long) -> Unit = { nanos ->
            if (startNanos < 0L) startNanos = nanos
            elapsedMs = (nanos - startNanos) / 1_000_000L
            phase = (elapsedMs % OrbTiming.CYCLE_MS).toFloat() / OrbTiming.CYCLE_MS
        }
        while (OrbTiming.isAnimating(mode, elapsedMs, reduceMotion)) {
            withFrameNanos(onFrame)
        }
        phase = 0f
    }

    val coreColor = if (needsYou) colors.needsYou else colors.orbCore
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(modifier = modifier.size(diameter).then(semanticsModifier)) {
        // Three floats per frame; the dots themselves are precomputed.
        val p = phase
        val coreScale = OrbCurve.coreScale(p)
        val coreAlpha = OrbCurve.coreAlpha(p)
        val ringAlpha = OrbCurve.ringAlpha(p)
        for (i in 0 until layout.count) {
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
