package com.mohabfawzy.agentdroid.glass.orb

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.mohabfawzy.agentdroid.glass.theme.GlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class OrbMode { Still, Idle, Listening }

object OrbTiming {
    const val CYCLE_MS = 1500L
    const val IDLE_BREATH_MS = 3000L

    /** The break-out orb breathes slower: 3 s a breath, 3 breaths on each return to Home. */
    const val BREAKOUT_CYCLE_MS = 3000L
    const val BREAKOUT_BURST_BREATHS = 3
    const val BREAKOUT_BURST_MS = BREAKOUT_CYCLE_MS * BREAKOUT_BURST_BREATHS

    /**
     * Whether the orb still needs frames. Idle means idle: it stops after [burstMs]. [continuous]
     * (something needs you) keeps an idle orb breathing; listening always does.
     */
    fun isAnimating(
        mode: OrbMode,
        elapsedMs: Long,
        reduceMotion: Boolean,
        burstMs: Long = IDLE_BREATH_MS,
        continuous: Boolean = false,
    ): Boolean {
        if (reduceMotion) return false
        return when (mode) {
            OrbMode.Still -> false
            OrbMode.Idle -> continuous || elapsedMs < burstMs
            OrbMode.Listening -> true
        }
    }
}

/**
 * The break-out orb's idle breath: the red core rises and falls between 35% and 55% alpha around a
 * mid-dim rest of 45%, and dips a little in size. Phase 0 (and 1) is rest, so a whole number of
 * breaths ends exactly at the resting look.
 */
object BreakoutCurve {
    const val DIM_REST = 0.45f
    const val DIM_MIN = 0.35f
    const val DIM_MAX = 0.55f
    private const val SCALE_TROUGH = 0.88f

    fun idleAlpha(phase: Float): Float = DIM_REST + (DIM_MAX - DIM_REST) * sin(2.0 * PI * phase).toFloat()

    fun idleScale(phase: Float): Float {
        val dip = 0.5f - 0.5f * cos(2.0 * PI * phase).toFloat()
        return 1f + (SCALE_TROUGH - 1f) * dip
    }
}

/**
 * The breathing curve: three floats per phase, and no allocation. The draw loop
 * calls these directly; [orbFrame] is built from them, so tests cover the maths.
 * Phase p is in [0, 1): rest at 0, trough at [TROUGH], rest again at 1.
 */
object OrbCurve {
    const val TROUGH = 0.45f
    private const val CORE_SCALE_TROUGH = 0.55f
    private const val CORE_ALPHA_TROUGH = 0.55f
    private const val RING_ALPHA_REST = 0.9f
    private const val RING_ALPHA_TROUGH = 0.35f

    /** 0 at rest, 1 at the trough; each segment eased with EaseOut. */
    fun depth(phase: Float): Float {
        val p = phase - floor(phase)
        return if (p < TROUGH) {
            GlassMotion.EaseOut.transform(p / TROUGH)
        } else {
            1f - GlassMotion.EaseOut.transform((p - TROUGH) / (1f - TROUGH))
        }
    }

    fun coreScale(phase: Float): Float = lerp(1f, CORE_SCALE_TROUGH, depth(phase))
    fun coreAlpha(phase: Float): Float = lerp(1f, CORE_ALPHA_TROUGH, depth(phase))
    fun ringAlpha(phase: Float): Float = lerp(RING_ALPHA_REST, RING_ALPHA_TROUGH, depth(phase))

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}

@Immutable
data class OrbDot(val row: Int, val col: Int, val color: Color, val scale: Float, val alpha: Float)

/**
 * One frame as data, for tests and tools. It allocates, so [DotOrb] never calls
 * it. [mode] is reserved for the listening ripple (Plan 4) and is unused for now.
 */
@Suppress("UNUSED_PARAMETER")
fun orbFrame(
    size: OrbSize,
    phase: Float,
    needsYou: Boolean,
    colors: GlassColors,
    mode: OrbMode = OrbMode.Idle,
): List<OrbDot> {
    val pattern = size.pattern
    val coreColor = if (needsYou) colors.needsYou else colors.orbCore
    val coreScale = OrbCurve.coreScale(phase)
    val coreAlpha = OrbCurve.coreAlpha(phase)
    val ringAlpha = OrbCurve.ringAlpha(phase)
    val dots = ArrayList<OrbDot>(pattern.size * pattern.size)
    for (r in 0 until pattern.size) for (c in 0 until pattern.size) {
        dots += when (pattern.cell(r, c)) {
            OrbCell.Core -> OrbDot(r, c, coreColor, coreScale, coreAlpha)
            OrbCell.Ring -> OrbDot(r, c, colors.orbRing, 1f, ringAlpha)
            OrbCell.Off -> OrbDot(r, c, colors.orbOff, 1f, 1f)
        }
    }
    return dots
}
