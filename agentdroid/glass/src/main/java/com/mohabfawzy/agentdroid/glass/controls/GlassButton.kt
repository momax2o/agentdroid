package com.mohabfawzy.agentdroid.glass.controls

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

enum class GlassButtonStyle { Primary, Secondary, Danger }

object GlassButtonDefaults {
    /**
     * Container to content colour. Primary is white on black; Danger is the one
     * red with black text; Secondary is transparent (it draws a 1dp
     * `outlineStrong` border instead).
     */
    fun colors(style: GlassButtonStyle, colors: GlassColors): Pair<Color, Color> = when (style) {
        GlassButtonStyle.Primary -> colors.actionFill to colors.onActionFill
        GlassButtonStyle.Secondary -> Color.Transparent to colors.textPrimary
        GlassButtonStyle.Danger -> colors.needsYou to colors.onNeedsYou
    }
}

/**
 * A full-pill button, at least 48dp tall. The label wraps (it never ellipsizes),
 * so the button grows with the font scale.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.Primary,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val glass = GlassTheme.colors
    val shape = GlassTheme.shapes.pill
    val (container, content) = GlassButtonDefaults.colors(style, glass)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(container)
            .then(if (style == GlassButtonStyle.Secondary) Modifier.border(1.dp, glass.outlineStrong, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(content),
            )
            Spacer(Modifier.width(8.dp))
        }
        BasicText(
            text = text,
            style = GlassTheme.typography.button.copy(color = content),
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
