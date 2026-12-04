package com.mohabfawzy.agentdroid.glass.controls

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * A 48dp touch target holding a 40dp `fieldFill` circle and a 24dp icon.
 * [contentDescription] is required: the icon alone says nothing.
 *
 * [enabled] false dims the button to 38% and stops it taking taps; the 48dp
 * target stays. [danger] is the one red with a black icon, for Stop buttons.
 * [mirrorInRtl] flips a direction-bearing icon (an arrow) in right-to-left.
 */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    mirrorInRtl: Boolean = false,
) {
    val colors = GlassTheme.colors
    val mirror = mirrorInRtl && LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier
            .size(GlassTheme.spacing.touchTarget)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (danger) colors.needsYou else colors.fieldFill),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp).then(if (mirror) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier),
                colorFilter = ColorFilter.tint(if (danger) colors.onNeedsYou else colors.textPrimary),
            )
        }
    }
}
