package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class GlassShapes(
    val card: Shape,
    val sheet: Shape,
    val icon: Shape,
    val inner: Shape,
    val pill: Shape,
)

val DefaultGlassShapes = GlassShapes(
    card = RoundedCornerShape(22.dp),
    sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
    icon = RoundedCornerShape(20.dp),
    inner = RoundedCornerShape(14.dp),
    pill = RoundedCornerShape(50),
)

@Immutable
data class GlassSpacing(
    val grid: Dp,
    val cardPadding: Dp,
    val cardPaddingLarge: Dp,
    val cardGap: Dp,
    val touchTarget: Dp,
    val touchGap: Dp,
    val dangerGap: Dp,
)

val DefaultGlassSpacing = GlassSpacing(
    grid = 8.dp,
    cardPadding = 16.dp,
    cardPaddingLarge = 20.dp,
    cardGap = 12.dp,
    touchTarget = 48.dp,
    touchGap = 8.dp,
    dangerGap = 16.dp,
)
