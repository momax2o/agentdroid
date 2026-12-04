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

    @Test
    fun redGlowPeaksTopRight() {
        val red = DotField.baseColorAt(0.88f, 0.04f).red * 255f
        assertEquals(89f, red, 2f)
    }

    /** Review focus 1: text must stay readable on the glass cards wherever they sit. */
    @Test
    fun metaTextPassesOnGlassWhereCardsSit() {
        val colors = DefaultGlassColors
        var worst = Double.MAX_VALUE
        for (i in 0..80) for (j in 0..80) {
            val x = i / 80f
            val y = 0.15f + 0.70f * j / 80f
            val surface = colors.glassTop.compositeOver(DotField.baseColorPreciseAt(x, y))
            for (token in listOf(colors.textMeta, colors.textSecondary, colors.textPrimary)) {
                val ratio = contrastRatio(token, surface)
                if (ratio < worst) worst = ratio
                assertTrue("contrast $ratio at ($x, $y) for $token", ratio >= 4.5)
            }
        }
        println("worst contrast on glass: $worst")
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
