package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * An app-icon tile: a `tileTop` to `tileBottom` gradient with a 1dp
 * `tileHighlight` top line, clipped to [shape], content centred.
 */
@Composable
fun IconTile(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    shape: Shape = GlassTheme.shapes.icon,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = GlassTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .drawFace(
                shape = shape,
                top = colors.tileTop,
                bottom = colors.tileBottom,
                outline = null,
                highlight = colors.tileHighlight,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
