@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Glass as a Material 3 colour scheme, so upstream screens that read
 * `MaterialTheme.colorScheme` come out grey. Only `error`, `errorContainer` and
 * `onErrorContainer` are red: an error or a destructive confirm needs you.
 * `surfaceTint` is transparent so tonal elevation never tints a surface.
 */
fun glassColorScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1F1F1F),
    onPrimaryContainer = Color(0xFFE8E8E8),
    inversePrimary = Color(0xFF2A2A2A),
    secondary = Color(0xFFA3A3A3),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF2A2A2B),
    onSecondaryContainer = Color(0xFFF2F2F2),
    tertiary = Color(0xFFD0D0D0),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF2A2A2B),
    onTertiaryContainer = Color(0xFFF2F2F2),
    background = Color(0xFF040404),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0E0E0F),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF232325),
    onSurfaceVariant = Color(0xFFA3A3A3),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF2F2F2),
    inverseOnSurface = Color(0xFF000000),
    error = DefaultGlassColors.needsYou,
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3B1411),
    onErrorContainer = Color(0xFFFF8A82),
    outline = Color(0xFF6F6F6F),
    outlineVariant = Color(0xFF2A2A2B),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1C1C1E),
    surfaceDim = Color(0xFF0A0A0B),
    surfaceContainerLowest = Color(0xFF080809),
    surfaceContainerLow = Color(0xFF111112),
    surfaceContainer = Color(0xFF141415),
    surfaceContainerHigh = Color(0xFF1C1C1E),
    surfaceContainerHighest = Color(0xFF232325),
    // The 12 "Fixed" roles default to purple; keep them grey.
    primaryFixed = Color(0xFFF2F2F2),
    primaryFixedDim = Color(0xFFD0D0D0),
    onPrimaryFixed = Color(0xFF000000),
    onPrimaryFixedVariant = Color(0xFF2A2A2A),
    secondaryFixed = Color(0xFFF2F2F2),
    secondaryFixedDim = Color(0xFFD0D0D0),
    onSecondaryFixed = Color(0xFF000000),
    onSecondaryFixedVariant = Color(0xFF2A2A2A),
    tertiaryFixed = Color(0xFFF2F2F2),
    tertiaryFixedDim = Color(0xFFD0D0D0),
    onTertiaryFixed = Color(0xFF000000),
    onTertiaryFixedVariant = Color(0xFF2A2A2A),
)

/**
 * Every Material 3 style (emphasized ones too) on the Glass text family, with
 * the size floors: body and label styles at least 14sp, everything at least 12sp.
 */
fun glassMaterialTypography(type: GlassTypography): Typography {
    val family: FontFamily = type.body.fontFamily ?: GlassFonts.hostGrotesk
    val base = Typography()

    fun TextStyle.glass(floor: TextUnit = 12.sp): TextStyle {
        val old = fontSize
        val size = if (old.isSpecified && old < floor) floor else old
        val scaledLine = if (lineHeight.isSpecified && old.isSpecified && size != old &&
            lineHeight.type == TextUnitType.Sp && old.type == TextUnitType.Sp
        ) (lineHeight.value * size.value / old.value).sp else lineHeight
        return copy(fontFamily = family, fontSize = size, lineHeight = scaledLine)
    }

    val small14 = 14.sp
    return Typography(
        displayLarge = base.displayLarge.glass(),
        displayMedium = base.displayMedium.glass(),
        displaySmall = base.displaySmall.glass(),
        headlineLarge = base.headlineLarge.glass(),
        headlineMedium = base.headlineMedium.glass(),
        headlineSmall = base.headlineSmall.glass(),
        titleLarge = base.titleLarge.glass(),
        titleMedium = base.titleMedium.glass(),
        titleSmall = base.titleSmall.glass(),
        bodyLarge = base.bodyLarge.glass(),
        bodyMedium = base.bodyMedium.glass(small14),
        bodySmall = base.bodySmall.glass(small14),
        labelLarge = base.labelLarge.glass(small14),
        labelMedium = base.labelMedium.glass(small14),
        labelSmall = base.labelSmall.glass(),
        displayLargeEmphasized = base.displayLargeEmphasized.glass(),
        displayMediumEmphasized = base.displayMediumEmphasized.glass(),
        displaySmallEmphasized = base.displaySmallEmphasized.glass(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.glass(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.glass(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.glass(),
        titleLargeEmphasized = base.titleLargeEmphasized.glass(),
        titleMediumEmphasized = base.titleMediumEmphasized.glass(),
        titleSmallEmphasized = base.titleSmallEmphasized.glass(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.glass(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.glass(small14),
        bodySmallEmphasized = base.bodySmallEmphasized.glass(small14),
        labelLargeEmphasized = base.labelLargeEmphasized.glass(small14),
        labelMediumEmphasized = base.labelMediumEmphasized.glass(small14),
        labelSmallEmphasized = base.labelSmallEmphasized.glass(),
    )
}

private val TextUnit.isSpecified get() = this != TextUnit.Unspecified

/**
 * `MaterialExpressiveTheme`'s default motion bounces; Glass forbids bounce on
 * pages and sheets. Spatial specs are [GlassMotion.spatial], effects specs are
 * [GlassMotion.fade]; with [reduceMotion] everything snaps.
 */
fun glassMotionScheme(reduceMotion: Boolean): MotionScheme = object : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = GlassMotion.spatial(reduceMotion)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = GlassMotion.spatial(reduceMotion)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = GlassMotion.spatial(reduceMotion)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = GlassMotion.fade(reduceMotion, 200)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = GlassMotion.fade(reduceMotion, 150)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = GlassMotion.fade(reduceMotion, 250)
}

private val GlassMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GlassMaterialTheme(
    reduceMotion: Boolean = rememberSystemReduceMotion(),
    arabic: Boolean = isArabic(LocalConfiguration.current.locales[0]),
    content: @Composable () -> Unit,
) {
    GlassTheme(reduceMotion = reduceMotion, arabic = arabic) {
        val scheme = remember { glassColorScheme() }
        val glassTypography = GlassTheme.typography
        val typography = remember(glassTypography) { glassMaterialTypography(glassTypography) }
        val motion = remember(reduceMotion) { glassMotionScheme(reduceMotion) }
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = GlassMaterialShapes,
            motionScheme = motion,
            content = content,
        )
    }
}
