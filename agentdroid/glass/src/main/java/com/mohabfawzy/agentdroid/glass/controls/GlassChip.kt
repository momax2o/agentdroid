package com.mohabfawzy.agentdroid.glass.controls

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * A filter chip. The visual pill is 36dp tall (more when the label wraps); the
 * toggleable area around it is padded to 48dp. [icon] is a drawable resource id.
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val colors = GlassTheme.colors
    val shape = GlassTheme.shapes.pill
    val content = if (selected) colors.onActionFill else colors.textSecondary
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .toggleable(value = selected, role = Role.Checkbox) { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(shape)
                .background(if (selected) colors.actionFill else Color.Transparent)
                .then(if (selected) Modifier else Modifier.border(1.dp, colors.chipOutline, shape))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(content),
                )
                Spacer(Modifier.width(6.dp))
            }
            BasicText(
                text = text,
                // No weight: inside a horizontally scrolling row (the keyboard
                // filter bar) a weighted label gets zero width and wraps per letter.
                // An unweighted last child still gets the remaining width, so it
                // wraps normally in a bounded row.
                style = GlassTheme.typography.chip.copy(color = content),
            )
        }
    }
}
