package com.mohabfawzy.agentdroid.glass.wallpaper

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        val cx: Float,
        val cy: Float,
        val rx: Float,
        val ry: Float,
        val color: Color,
        val peak: Float,
    )

    val RedGlow = Glow(0.88f, 0.04f, 0.70f, 0.20f, Color(0xFFFF3B30), 0.34f)
    val SlateGlow = Glow(-0.10f, 1.05f, 0.80f, 0.55f, Color(0xFF6E6E87), 0.18f)

    /** Dot opacity at full coverage. */
    const val DOT_ALPHA = 0.07f
    const val SPACING_DP = 14f
    const val DOT_RADIUS_DP = 1.5f

    /** The glow's alpha at (x, y): the CSS `radial-gradient(..., transparent 70%)`. */
    fun glowAlpha(glow: Glow, x: Float, y: Float): Float {
        val dx = (x - glow.cx) / glow.rx
        val dy = (y - glow.cy) / glow.ry
        val d = sqrt(dx * dx + dy * dy)
        return glow.peak * max(0f, 1f - d / 0.7f)
    }

    /**
     * The wallpaper without dots at (x, y), both in 0..1: base, slate glow, then
     * red glow. Returned as an 8-bit sRGB colour, which is what the bitmap holds.
     */
    fun baseColorAt(x: Float, y: Float): Color {
        if (glowAlpha(SlateGlow, x, y) <= 0f && glowAlpha(RedGlow, x, y) <= 0f) {
            return DefaultGlassColors.wallpaperBase
        }
        return baseColorPreciseAt(x, y).convert(ColorSpaces.Srgb)
    }

    /**
     * [baseColorAt] before 8-bit rounding (float16, extended sRGB). Compose's sRGB
     * `Color` quantises every blend step to 8 bits, so this is the one to use
     * when judging contrast against the design's continuous values.
     */
    internal fun baseColorPreciseAt(x: Float, y: Float): Color {
        val base = DefaultGlassColors.wallpaperBase
        var r = base.red
        var g = base.green
        var b = base.blue
        for (glow in GLOWS_BOTTOM_TO_TOP) {
            val a = glowAlpha(glow, x, y)
            if (a <= 0f) continue
            r += (glow.color.red - r) * a
            g += (glow.color.green - g) * a
            b += (glow.color.blue - b) * a
        }
        return Color(r, g, b, 1f, ColorSpaces.ExtendedSrgb)
    }

    private val GLOWS_BOTTOM_TO_TOP = listOf(SlateGlow, RedGlow)

    /** Renders the wallpaper as `width * height` ARGB pixels. Pure Kotlin, no Canvas. */
    fun renderPixels(width: Int, height: Int, density: Float): IntArray {
        val pixels = IntArray(width * height)
        val spacing = SPACING_DP * density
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

    /** [renderPixels] on `Dispatchers.Default`. */
    suspend fun render(width: Int, height: Int, density: Float): IntArray =
        withContext(Dispatchers.Default) { renderPixels(width, height, density) }
}
