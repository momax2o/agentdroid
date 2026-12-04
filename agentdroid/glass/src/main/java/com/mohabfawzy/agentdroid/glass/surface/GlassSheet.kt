package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.R
import com.mohabfawzy.agentdroid.glass.theme.GlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** Height of a [SheetHandle] row: content under a handle needs this much room on top. */
val SheetHandleHeight: Dp = 48.dp

/**
 * The sheet background: a `sheetTop` to `sheetBottom` gradient, [cornerRadius]
 * top corners and a 1dp `sheetHighlight` line along the top edge.
 *
 * [alpha] fades the whole sheet. It is read only in the draw phase, so reading
 * animated state in it repaints without recomposing or rebuilding the cache.
 */
fun Modifier.glassSheetBackground(
    colors: GlassColors,
    cornerRadius: Dp = 28.dp,
    alpha: () -> Float = FullAlpha,
): Modifier = drawFace(
    shape = RoundedCornerShape(
        topStart = cornerRadius,
        topEnd = cornerRadius,
        bottomEnd = 0.dp,
        bottomStart = 0.dp,
    ),
    top = colors.sheetTop,
    bottom = colors.sheetBottom,
    outline = null,
    highlight = colors.sheetHighlight,
    alpha = alpha,
)

/** A bottom sheet: the Glass sheet background, a [SheetHandle], then [content]. */
@Composable
fun GlassSheet(
    modifier: Modifier = Modifier,
    onDismissRequest: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.glassSheetBackground(GlassTheme.colors)) {
        SheetHandle(onDismissRequest = onDismissRequest)
        content()
    }
}

/**
 * A 44x5dp pill centred in a 48dp-tall row. With [onDismissRequest] it is a
 * 48x48dp "Close" button; with null it is decorative and exposes no semantics.
 */
@Composable
fun SheetHandle(
    onDismissRequest: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val handleColor = GlassTheme.colors.handle
    val pill = Modifier
        .size(width = 44.dp, height = 5.dp)
        .background(handleColor, CircleShape)
    Box(
        modifier = modifier.fillMaxWidth().height(SheetHandleHeight),
        contentAlignment = Alignment.Center,
    ) {
        if (onDismissRequest != null) {
            val description = stringResource(R.string.glass_sheet_close)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onDismissRequest)
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) { Box(pill) }
        } else {
            Box(Modifier.clearAndSetSemantics {}) { Box(pill) }
        }
    }
}
