package com.mohabfawzy.agentdroid.glass.wallpaper

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The Dot field wallpaper, as pure Kotlin: a near-black base, two faint
 * radial glows and a 14dp grid of faint white dots. It is rendered once and
 * set as a static bitmap, so nothing here ever runs while Home is idle.
 */
object DotField {
    /** An elliptical glow. Centre and radii are fractions of width and height. */
    data class Glow(
        val centerX: Float,
        val centerY: Float,
        val radiusX: Float,
        val radiusY: Float,
        val color: Color,
        val peakAlpha: Float,
    )

    /** A subtle charcoal / cool-grey glow. Red is reserved for "needs you", so the wallpaper has none. */
    val CharcoalGlow = Glow(0.88f, 0.04f, 0.70f, 0.20f, Color(0xFF59606B), 0.30f)
    val SlateGlow = Glow(-0.10f, 1.05f, 0.80f, 0.55f, Color(0xFF6E6E87), 0.17f)

    /** Dot opacity at full coverage. */
    const val DOT_ALPHA = 0.07f
    const val DOT_SPACING_DP = 14f
    const val DOT_RADIUS_DP = 1.5f

    /** The glow's alpha at (x, y): the CSS `radial-gradient(..., transparent 70%)`. */
    fun glowAlpha(glow: Glow, x: Float, y: Float): Float {
        val dx = (x - glow.centerX) / glow.radiusX
        val dy = (y - glow.centerY) / glow.radiusY
        val d = sqrt(dx * dx + dy * dy)
        return glow.peakAlpha * max(0f, 1f - d / 0.7f)
    }

    /**
     * The wallpaper without dots at (x, y), both in 0..1: base, slate glow, then
     * charcoal glow. Returned as an 8-bit sRGB colour, which is what the bitmap holds.
     */
    fun baseColorAt(xFraction: Float, yFraction: Float): Color {
        var color = DefaultGlassColors.wallpaperBase
        val slate = glowAlpha(SlateGlow, xFraction, yFraction)
        if (slate > 0f) color = SlateGlow.color.copy(alpha = slate).compositeOver(color)
        val charcoal = glowAlpha(CharcoalGlow, xFraction, yFraction)
        if (charcoal > 0f) color = CharcoalGlow.color.copy(alpha = charcoal).compositeOver(color)
        return color
    }

    /** Renders the wallpaper as `width * height` ARGB pixels. Pure Kotlin, no Canvas. */
    fun renderPixels(widthPx: Int, heightPx: Int, density: Float): IntArray {
        val width = widthPx
        val height = heightPx
        val pixels = IntArray(width * height)
        val spacing = DOT_SPACING_DP * density
        val radius = DOT_RADIUS_DP * density
        val white = Color.White
        for (py in 0 until height) {
            val cy = (floor(py / spacing) + 0.5f) * spacing
            val dy = py + 0.5f - cy
            val y = py.toFloat() / height
            for (px in 0 until width) {
                val cx = (floor(px / spacing) + 0.5f) * spacing
                val dx = px + 0.5f - cx
                val distance = sqrt(dx * dx + dy * dy)
                val coverage = min(1f, max(0f, radius + 0.5f - distance))
                val base = baseColorAt(px.toFloat() / width, y)
                pixels[py * width + px] = if (coverage > 0f) {
                    white.copy(alpha = DOT_ALPHA * coverage).compositeOver(base).toArgb()
                } else {
                    base.toArgb()
                }
            }
        }
        return pixels
    }
}
