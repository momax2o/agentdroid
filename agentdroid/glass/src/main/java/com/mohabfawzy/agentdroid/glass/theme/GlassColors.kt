package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Glass colour tokens. Everything is grey (R, G and B within 2/255) except
 * [needsYou], the one signal colour: red means "this needs you", nothing else.
 */
@Immutable
data class GlassColors(
    val wallpaperBase: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMeta: Color,
    val dotoText: Color,
    val needsYou: Color,
    val onNeedsYou: Color,
    val actionFill: Color,
    val onActionFill: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassHighlight: Color,
    val glassOutline: Color,
    val glassShadow: Color,
    val sheetTop: Color,
    val sheetBottom: Color,
    val sheetHighlight: Color,
    val tileTop: Color,
    val tileBottom: Color,
    val tileHighlight: Color,
    val handle: Color,
    val hairline: Color,
    val outlineStrong: Color,
    val chipOutline: Color,
    val fieldFill: Color,
    val orbOff: Color,
    val orbRing: Color,
    val orbCore: Color,
)

private fun white(alpha: Float) = Color.White.copy(alpha = alpha)

val DefaultGlassColors = GlassColors(
    wallpaperBase = Color(0xFF040404),
    textPrimary = Color(0xFFF2F2F2),
    textSecondary = Color(0xFFA3A3A3),
    textMeta = Color(0xFF8F8F8F),
    dotoText = Color(0xFFD0D0D0),
    needsYou = Color(0xFFFF3B30),
    onNeedsYou = Color(0xFF000000),
    actionFill = Color(0xFFFFFFFF),
    onActionFill = Color(0xFF000000),
    glassTop = white(0.115f),
    glassBottom = white(0.06f),
    glassHighlight = white(0.14f),
    glassOutline = white(0.07f),
    glassShadow = Color.Black.copy(alpha = 0.60f),
    sheetTop = Color(0xFF1C1C1E).copy(alpha = 0.92f),
    sheetBottom = Color(0xFF0E0E0F).copy(alpha = 0.97f),
    sheetHighlight = white(0.12f),
    tileTop = Color(0xFF2A2A2A),
    tileBottom = Color(0xFF131313),
    tileHighlight = white(0.10f),
    handle = white(0.25f),
    hairline = white(0.08f),
    outlineStrong = white(0.35f),
    chipOutline = white(0.14f),
    fieldFill = white(0.10f),
    orbOff = Color(0xFF222222),
    orbRing = Color(0xFF6F6F6F),
    orbCore = Color(0xFFF2F2F2),
)
