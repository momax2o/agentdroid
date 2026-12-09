package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Immutable
data class GlassTypography(
    val clock: TextStyle,
    val bigNumber: TextStyle,
    val pageTitle: TextStyle,
    val label: TextStyle,
    val greeting: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val meta: TextStyle,
    val button: TextStyle,
    val chip: TextStyle,
)

fun glassTypography(arabic: Boolean): GlassTypography {
    val c = DefaultGlassColors
    val doto = if (arabic) GlassFonts.plexArabic else GlassFonts.doto
    val text = if (arabic) GlassFonts.plexArabic else GlassFonts.hostGrotesk

    fun style(
        family: FontFamily,
        weight: Int,
        size: Int,
        line: Int,
        spacingEm: Float,
        color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    ) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = line.sp,
        // Arabic script is joined: letter spacing breaks the joins.
        letterSpacing = if (arabic) 0.em else spacingEm.em,
        color = color,
    )

    return GlassTypography(
        clock = style(doto, 800, 80, 88, 0.02f, c.textPrimary),
        bigNumber = style(doto, 800, 48, 52, 0f, c.textPrimary),
        pageTitle = style(doto, 800, 36, 40, 0.02f, c.textPrimary),
        label = style(doto, 800, 16, 20, 0.14f, c.dotoText),
        greeting = style(text, 500, 24, 36, -0.01f, c.textPrimary),
        title = style(text, 600, 18, 24, 0f, c.textPrimary),
        body = style(text, 400, 16, 24, 0f, c.textPrimary),
        bodyStrong = style(text, 600, 16, 24, 0f, c.textPrimary),
        meta = style(text, 400, 14, 20, 0f, c.textMeta),
        button = style(text, 600, 16, 20, 0f),
        chip = style(text, 500, 14, 20, 0f),
    )
}


/**
 * Text that sits directly on the wallpaper (hints, empty-state lines), where the grey meta and
 * secondary tokens can vanish on a bright photo. Primary colour plus a soft dark halo, the same
 * size and weight as the style it replaces; never blur or RenderEffect.
 */
fun TextStyle.onWallpaper(): TextStyle = copy(
    color = DefaultGlassColors.textPrimary,
    shadow = Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 1f), blurRadius = 6f),
)

val GlassTypography.wallpaperBody: TextStyle get() = body.onWallpaper()
val GlassTypography.wallpaperMeta: TextStyle get() = meta.onWallpaper()
