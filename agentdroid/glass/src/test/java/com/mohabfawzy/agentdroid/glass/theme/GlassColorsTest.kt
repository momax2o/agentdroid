package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GlassColorsTest {
    private val c = DefaultGlassColors

    private val textTokens
        get() = mapOf(
            "textPrimary" to c.textPrimary,
            "textSecondary" to c.textSecondary,
            "textMeta" to c.textMeta,
            "dotoText" to c.dotoText,
        )

    @Test
    fun textTokensPassOnPlainGlass() {
        val bg = c.glassTop.compositeOver(c.wallpaperBase)
        for ((name, t) in textTokens) {
            val ratio = contrastRatio(t, bg)
            assertTrue("$name on plain glass is $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun textTokensPassOnSheet() {
        for (sheet in listOf(c.sheetTop, c.sheetBottom)) {
            val bg = sheet.compositeOver(c.wallpaperBase)
            for ((name, t) in textTokens) {
                val ratio = contrastRatio(t, bg)
                assertTrue("$name on sheet is $ratio", ratio >= 4.5)
            }
        }
    }

    @Test
    fun textOnRedIsBlack() {
        assertEquals(Color.Black, c.onNeedsYou)
        assertTrue(contrastRatio(c.onNeedsYou, c.needsYou) >= 4.5)
    }

    @Test
    fun dotoColourIsAtLeastD0() {
        assertTrue(c.dotoText.luminance() >= Color(0xFFD0D0D0).luminance())
    }

    @Test
    fun contrastRatioMatchesWcagReferenceValues() {
        assertEquals(21.0, contrastRatio(Color.White, Color.Black), 0.001)
        assertEquals(1.0, contrastRatio(Color.Black, Color.Black), 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun contrastRatioRequiresOpaqueBackground() {
        contrastRatio(Color.White, Color.Black.copy(alpha = 0.5f))
    }

    @Test
    fun onlyNeedsYouIsChromatic() {
        val all = mapOf(
            "wallpaperBase" to c.wallpaperBase,
            "textPrimary" to c.textPrimary,
            "textSecondary" to c.textSecondary,
            "textMeta" to c.textMeta,
            "dotoText" to c.dotoText,
            "onNeedsYou" to c.onNeedsYou,
            "actionFill" to c.actionFill,
            "onActionFill" to c.onActionFill,
            "glassTop" to c.glassTop,
            "glassBottom" to c.glassBottom,
            "glassHighlight" to c.glassHighlight,
            "glassOutline" to c.glassOutline,
            "glassShadow" to c.glassShadow,
            "sheetTop" to c.sheetTop,
            "sheetBottom" to c.sheetBottom,
            "sheetHighlight" to c.sheetHighlight,
            "tileTop" to c.tileTop,
            "tileBottom" to c.tileBottom,
            "tileHighlight" to c.tileHighlight,
            "handle" to c.handle,
            "hairline" to c.hairline,
            "outlineStrong" to c.outlineStrong,
            "chipOutline" to c.chipOutline,
            "fieldFill" to c.fieldFill,
            "orbOff" to c.orbOff,
            "orbRing" to c.orbRing,
            "orbCore" to c.orbCore,
        )
        // 27 listed + needsYou = every field of GlassColors.
        val fieldCount = GlassColors::class.java.declaredFields.count {
            !java.lang.reflect.Modifier.isStatic(it.modifiers)
        }
        assertEquals("a GlassColors field is missing from this test", all.size + 1, fieldCount)
        for ((name, color) in all) {
            val argb = color.toArgb()
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue(
                "$name is chromatic: $r,$g,$b",
                maxOf(abs(r - g), abs(g - b), abs(r - b)) <= 2,
            )
        }
        val red = c.needsYou.toArgb()
        assertTrue(((red shr 16) and 0xFF) - (red and 0xFF) > 100)
    }
}
