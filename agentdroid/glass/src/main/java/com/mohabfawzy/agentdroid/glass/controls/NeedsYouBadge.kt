package com.mohabfawzy.agentdroid.glass.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import java.text.NumberFormat

/**
 * The waiting count in `needsYou` red with black text. Draws nothing when
 * [count] is 0 or less, and "99+" above 99. The whole badge reads as
 * [contentDescription]; the digits alone are not announced.
 */
@Composable
fun NeedsYouBadge(
    count: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    val colors = GlassTheme.colors
    val format = remember { NumberFormat.getInstance() }
    val label = if (count > 99) format.format(99) + "+" else format.format(count)
    Box(
        modifier = modifier
            .clearAndSetSemantics { this.contentDescription = contentDescription }
            .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
            .background(colors.needsYou, GlassTheme.shapes.pill)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = GlassTheme.typography.chip.copy(
                color = colors.onNeedsYou,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}

/**
 * A 10dp `needsYou` dot with a 2dp [ringColor] ring drawn outside it (the
 * ring takes no layout space). Pass a [contentDescription], or `null` when
 * the surrounding text already says it.
 */
@Composable
fun NeedsYouDot(
    contentDescription: String?,
    modifier: Modifier = Modifier,
    ringColor: Color = Color.Transparent,
) {
    val fill = GlassTheme.colors.needsYou
    Box(
        modifier = modifier
            .size(10.dp)
            .drawBehind {
                val ring = 2.dp.toPx()
                drawCircle(ringColor, radius = size.minDimension / 2f + ring)
                drawCircle(fill, radius = size.minDimension / 2f)
            }
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
    )
}
