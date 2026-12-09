package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTypographyTest {
    private val t = glassTypography(arabic = false)

    private fun all(t: GlassTypography): Map<String, TextStyle> = mapOf(
        "clock" to t.clock, "bigNumber" to t.bigNumber, "pageTitle" to t.pageTitle,
        "label" to t.label, "greeting" to t.greeting, "title" to t.title,
        "body" to t.body, "bodyStrong" to t.bodyStrong, "meta" to t.meta,
        "button" to t.button, "chip" to t.chip,
    )

    @Test
    fun dotoStylesFollowTheDotoRule() {
        val d0 = Color(0xFFD0D0D0).luminance()
        for ((name, s) in mapOf(
            "clock" to t.clock, "bigNumber" to t.bigNumber,
            "pageTitle" to t.pageTitle, "label" to t.label,
        )) {
            assertEquals(name, GlassFonts.doto, s.fontFamily)
            assertTrue("$name below 16sp", s.fontSize >= 16.sp)
            assertTrue("$name is dimmer than #D0D0D0", s.color.luminance() >= d0)
        }
    }

    @Test
    fun dotoStylesMatchTheTable() {
        assertEquals(80.sp, t.clock.fontSize); assertEquals(88.sp, t.clock.lineHeight)
        assertEquals(48.sp, t.bigNumber.fontSize); assertEquals(52.sp, t.bigNumber.lineHeight)
        assertEquals(36.sp, t.pageTitle.fontSize); assertEquals(40.sp, t.pageTitle.lineHeight)
        assertEquals(16.sp, t.label.fontSize); assertEquals(20.sp, t.label.lineHeight)
        for (s in listOf(t.clock, t.bigNumber, t.pageTitle, t.label)) {
            assertEquals(FontWeight(800), s.fontWeight)
        }
        assertEquals(0.02f, t.clock.letterSpacing.value, 0.0001f)
        assertEquals(androidx.compose.ui.unit.TextUnitType.Em, t.clock.letterSpacing.type)
        assertEquals(0.14f, t.label.letterSpacing.value, 0.0001f)
        assertEquals(-0.01f, t.greeting.letterSpacing.value, 0.0001f)
        assertEquals(0f, t.bigNumber.letterSpacing.value, 0.001f)
        assertEquals(DefaultGlassColors.dotoText, t.label.color)
    }

    @Test
    fun bodyAndMetaAtLeast14sp() {
        for (s in listOf(t.body, t.bodyStrong, t.meta, t.title, t.greeting, t.button, t.chip)) {
            assertTrue(s.fontSize >= 14.sp)
        }
        assertEquals(16.sp, t.body.fontSize); assertEquals(24.sp, t.body.lineHeight)
        assertEquals(14.sp, t.meta.fontSize); assertEquals(20.sp, t.meta.lineHeight)
        assertEquals(FontWeight(400), t.body.fontWeight)
        assertEquals(FontWeight(600), t.bodyStrong.fontWeight)
        assertEquals(DefaultGlassColors.textMeta, t.meta.color)
    }

    @Test
    fun nothingBelow12sp() {
        for ((name, s) in all(t)) assertTrue("$name below 12sp", s.fontSize >= 12.sp)
        for ((name, s) in all(glassTypography(true))) assertTrue("$name (ar) below 12sp", s.fontSize >= 12.sp)
    }

    @Test
    fun greetingIs24spMedium() {
        assertEquals(24.sp, t.greeting.fontSize)
        assertEquals(36.sp, t.greeting.lineHeight)
        assertEquals(FontWeight(500), t.greeting.fontWeight)
        assertEquals(GlassFonts.hostGrotesk, t.greeting.fontFamily)
    }

    @Test
    fun arabicSwapsEveryFamilyToPlex() {
        val ar = all(glassTypography(true))
        assertEquals(11, ar.size)
        for ((name, s) in ar) {
            assertEquals(name, GlassFonts.plexArabic, s.fontFamily)
            assertEquals(0f, s.letterSpacing.value, 0.0001f)
        }
        // Size, weight and colour are kept.
        val en = all(t)
        for ((name, s) in ar) {
            assertEquals(en.getValue(name).fontSize, s.fontSize)
            assertEquals(en.getValue(name).fontWeight, s.fontWeight)
            assertEquals(en.getValue(name).color, s.color)
        }
    }

    @Test
    fun theThreeFamiliesAreDistinct() {
        assertTrue(GlassFonts.doto != GlassFonts.hostGrotesk)
        assertTrue(GlassFonts.hostGrotesk != GlassFonts.plexArabic)
        assertTrue(GlassFonts.doto != GlassFonts.plexArabic)
    }

    @Test
    fun wallpaperTextIsPrimaryWithAHaloAndKeepsItsSize() {
        for (s in listOf(t.wallpaperBody, t.wallpaperMeta)) {
            assertEquals(DefaultGlassColors.textPrimary, s.color)
            assertTrue("needs a halo", s.shadow != null && s.shadow!!.color.alpha >= 0.5f)
            assertTrue(s.fontSize >= 14.sp)
        }
        assertEquals(t.meta.fontSize, t.wallpaperMeta.fontSize)
        assertEquals(t.body.fontSize, t.wallpaperBody.fontSize)
    }
}
