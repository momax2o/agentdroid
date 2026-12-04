package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/**
 * WCAG 2 contrast ratio, `(L1 + 0.05) / (L2 + 0.05)` with L1 the lighter.
 * A translucent [foreground] is composited over [background] first, so the
 * ratio is for what the eye sees. [background] must be opaque.
 */
fun contrastRatio(foreground: Color, background: Color): Double {
    require(background.alpha == 1f) { "background must be opaque, composite it first" }
    val seen = foreground.compositeOver(background)
    val a = seen.luminance().toDouble()
    val b = background.luminance().toDouble()
    return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}
