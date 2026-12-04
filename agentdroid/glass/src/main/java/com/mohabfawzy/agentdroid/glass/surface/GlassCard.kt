package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * A Glass card. With [onClick] it is a button whose click action carries
 * [onClickLabel] for screen readers.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(GlassTheme.spacing.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = GlassTheme.shapes.card
    val clickable = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .glassSurface(shape, GlassTheme.colors)
            .then(clickable)
            .padding(contentPadding),
        content = content,
    )
}
