package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GlassMaterialTest {
    private val s: ColorScheme = glassColorScheme()

    @Test
    fun textPairsPassContrast() {
        val pairs = mapOf(
            "primary" to (s.onPrimary to s.primary),
            "primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
            "background" to (s.onBackground to s.background),
            "surface" to (s.onSurface to s.surface),
            "surface/variant" to (s.onSurfaceVariant to s.surface),
            "surfaceBright/variant" to (s.onSurfaceVariant to s.surfaceBright),
            "surfaceContainerHighest/variant" to (s.onSurfaceVariant to s.surfaceContainerHighest),
            "error" to (s.onError to s.error),
            "errorContainer" to (s.onErrorContainer to s.errorContainer),
            "inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
        )
        for ((name, p) in pairs) {
            val ratio = contrastRatio(p.first, p.second)
            assertTrue("$name is $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun tokensMatchTheBrief() {
        assertEquals(Color(0xFFF2F2F2), s.primary)
        assertEquals(Color(0xFF1F1F1F), s.primaryContainer)
        assertEquals(Color(0xFFE8E8E8), s.onPrimaryContainer)
        assertEquals(Color(0xFF040404), s.background)
        assertEquals(Color(0xFF0E0E0F), s.surface)
        assertEquals(Color.Transparent, s.surfaceTint)
        assertEquals(DefaultGlassColors.needsYou, s.error)
        assertEquals(Color(0xFF080809), s.surfaceContainerLowest)
        assertEquals(Color(0xFF232325), s.surfaceContainerHighest)
        assertEquals(Color(0xFF6F6F6F), s.outline)
    }

    @Test
    fun noRedOutsideError() {
        val red = setOf("error", "errorContainer", "onErrorContainer", "onError")
        val all = mapOf(
            "primary" to s.primary, "onPrimary" to s.onPrimary,
            "primaryContainer" to s.primaryContainer, "onPrimaryContainer" to s.onPrimaryContainer,
            "inversePrimary" to s.inversePrimary,
            "secondary" to s.secondary, "onSecondary" to s.onSecondary,
            "secondaryContainer" to s.secondaryContainer, "onSecondaryContainer" to s.onSecondaryContainer,
            "tertiary" to s.tertiary, "onTertiary" to s.onTertiary,
            "tertiaryContainer" to s.tertiaryContainer, "onTertiaryContainer" to s.onTertiaryContainer,
            "background" to s.background, "onBackground" to s.onBackground,
            "surface" to s.surface, "onSurface" to s.onSurface,
            "surfaceVariant" to s.surfaceVariant, "onSurfaceVariant" to s.onSurfaceVariant,
            "surfaceTint" to s.surfaceTint,
            "inverseSurface" to s.inverseSurface, "inverseOnSurface" to s.inverseOnSurface,
            "error" to s.error, "onError" to s.onError,
            "errorContainer" to s.errorContainer, "onErrorContainer" to s.onErrorContainer,
            "outline" to s.outline, "outlineVariant" to s.outlineVariant, "scrim" to s.scrim,
            "surfaceBright" to s.surfaceBright, "surfaceDim" to s.surfaceDim,
            "surfaceContainer" to s.surfaceContainer,
            "surfaceContainerLow" to s.surfaceContainerLow,
            "surfaceContainerLowest" to s.surfaceContainerLowest,
            "surfaceContainerHigh" to s.surfaceContainerHigh,
            "surfaceContainerHighest" to s.surfaceContainerHighest,
            "primaryFixed" to s.primaryFixed, "primaryFixedDim" to s.primaryFixedDim,
            "onPrimaryFixed" to s.onPrimaryFixed, "onPrimaryFixedVariant" to s.onPrimaryFixedVariant,
            "secondaryFixed" to s.secondaryFixed, "secondaryFixedDim" to s.secondaryFixedDim,
            "onSecondaryFixed" to s.onSecondaryFixed, "onSecondaryFixedVariant" to s.onSecondaryFixedVariant,
            "tertiaryFixed" to s.tertiaryFixed, "tertiaryFixedDim" to s.tertiaryFixedDim,
            "onTertiaryFixed" to s.onTertiaryFixed, "onTertiaryFixedVariant" to s.onTertiaryFixedVariant,
        )
        for ((name, color) in all) {
            if (name in red) continue
            val argb = color.toArgb()
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue(
                "$name is not grey: $r,$g,$b",
                maxOf(abs(r - g), abs(g - b), abs(r - b)) <= 2,
            )
        }
    }

    private fun materialStyles(t: Typography): Map<String, TextStyle> = mapOf(
        "displayLarge" to t.displayLarge, "displayMedium" to t.displayMedium, "displaySmall" to t.displaySmall,
        "headlineLarge" to t.headlineLarge, "headlineMedium" to t.headlineMedium, "headlineSmall" to t.headlineSmall,
        "titleLarge" to t.titleLarge, "titleMedium" to t.titleMedium, "titleSmall" to t.titleSmall,
        "bodyLarge" to t.bodyLarge, "bodyMedium" to t.bodyMedium, "bodySmall" to t.bodySmall,
        "labelLarge" to t.labelLarge, "labelMedium" to t.labelMedium, "labelSmall" to t.labelSmall,
        "displayLargeEmphasized" to t.displayLargeEmphasized, "displayMediumEmphasized" to t.displayMediumEmphasized,
        "displaySmallEmphasized" to t.displaySmallEmphasized,
        "headlineLargeEmphasized" to t.headlineLargeEmphasized, "headlineMediumEmphasized" to t.headlineMediumEmphasized,
        "headlineSmallEmphasized" to t.headlineSmallEmphasized,
        "titleLargeEmphasized" to t.titleLargeEmphasized, "titleMediumEmphasized" to t.titleMediumEmphasized,
        "titleSmallEmphasized" to t.titleSmallEmphasized,
        "bodyLargeEmphasized" to t.bodyLargeEmphasized, "bodyMediumEmphasized" to t.bodyMediumEmphasized,
        "bodySmallEmphasized" to t.bodySmallEmphasized,
        "labelLargeEmphasized" to t.labelLargeEmphasized, "labelMediumEmphasized" to t.labelMediumEmphasized,
        "labelSmallEmphasized" to t.labelSmallEmphasized,
    )

    @Test
    fun materialTypographyUsesGlassFontsAndFloors() {
        val en = materialStyles(glassMaterialTypography(glassTypography(false)))
        assertEquals(30, en.size)
        for ((name, st) in en) {
            assertEquals(name, GlassFonts.hostGrotesk, st.fontFamily)
            assertTrue("$name below 12sp", st.fontSize >= 12.sp)
        }
        for (name in listOf("bodySmall", "bodyMedium", "labelMedium", "labelLarge")) {
            assertTrue("$name below 14sp", en.getValue(name).fontSize >= 14.sp)
        }
        for ((name, st) in materialStyles(glassMaterialTypography(glassTypography(true)))) {
            assertEquals("$name (ar)", GlassFonts.plexArabic, st.fontFamily)
        }
    }

    @Test
    fun motionSchemeIsGlass() {
        val m = glassMotionScheme(reduceMotion = false)
        for (spec in listOf(m.defaultSpatialSpec<Float>(), m.fastSpatialSpec<Float>(), m.slowSpatialSpec<Float>())) {
            assertTrue(spec is SpringSpec<*>)
            assertEquals(Spring.DampingRatioNoBouncy, (spec as SpringSpec<Float>).dampingRatio, 0f)
        }
        for (spec in listOf(m.defaultEffectsSpec<Float>(), m.fastEffectsSpec<Float>(), m.slowEffectsSpec<Float>())) {
            assertTrue(spec is TweenSpec<*>)
            assertEquals(GlassMotion.EaseOut, (spec as TweenSpec<Float>).easing)
        }
        val r = glassMotionScheme(reduceMotion = true)
        for (spec in listOf(
            r.defaultSpatialSpec<Float>(), r.fastSpatialSpec<Float>(), r.slowSpatialSpec<Float>(),
            r.defaultEffectsSpec<Float>(), r.fastEffectsSpec<Float>(), r.slowEffectsSpec<Float>(),
        )) {
            assertTrue(spec is SnapSpec<*>)
        }
    }
}
