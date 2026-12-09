package com.mohabfawzy.agentdroid.glass.wallpaper

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Plain JVM: no Android classes are touched. */
class DotFieldTest {
    @Test
    fun centreIsPureBase() {
        assertEquals(Color(0xFF040404), DotField.baseColorAt(0.5f, 0.5f))
    }

    /** Red only ever means "needs you": the wallpaper has no red in it anywhere. */
    @Test
    fun glowPeaksTopRightInCoolGreyNotRed() {
        val c = DotField.baseColorAt(0.88f, 0.04f)
        val base = DefaultGlassColors.wallpaperBase
        assertTrue("glow must lift the base", c.blue > base.blue + 0.05f)
        assertTrue("glow must not lean red: $c", c.red <= c.blue)
        assertEquals(c.red, c.green, 0.03f)
        for (i in 0..40) for (j in 0..40) {
            val p = DotField.baseColorAt(i / 40f, j / 40f)
            assertTrue("red lean at ($i, $j): $p", p.red <= p.blue + 0.004f && p.red <= p.green + 0.01f)
        }
    }

    /** Review focus 1: text must stay readable on the glass cards wherever they sit. */
    @Test
    fun metaTextPassesOnGlassWhereCardsSit() {
        val colors = DefaultGlassColors
        for (i in 0..80) for (j in 0..80) {
            val x = i / 80f
            val y = 0.15f + 0.70f * j / 80f
            val surface = colors.glassTop.compositeOver(DotField.baseColorAt(x, y))
            for (token in listOf(colors.textMeta, colors.textSecondary, colors.textPrimary)) {
                val ratio = contrastRatio(token, surface)
                assertTrue("contrast $ratio at ($x, $y) for $token", ratio >= 4.5)
            }
        }
    }

    @Test
    fun renderPaintsFaintDots() {
        val px = DotField.renderPixels(200, 200, 1f)
        assertEquals(40_000, px.size)
        val centre = px[7 * 200 + 7]
        val between = px[14 * 200 + 14]
        assertTrue("dot centre must be brighter", brightness(centre) > brightness(between))
        val expected = DotField.baseColorAt(14 / 200f, 14 / 200f).toArgb()
        for (shift in listOf(24, 16, 8, 0)) {
            val d = abs(((between ushr shift) and 0xFF) - ((expected ushr shift) and 0xFF))
            assertTrue("channel shift $shift differs by $d", d <= 1)
        }
    }

    private fun brightness(argb: Int) =
        ((argb shr 16) and 0xFF) + ((argb shr 8) and 0xFF) + (argb and 0xFF)
}
