package com.mohabfawzy.agentdroid.glass.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.R
import com.mohabfawzy.agentdroid.glass.theme.GlassMotion
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * Page dots: 6dp dots 8dp apart; the current one is a 20x6dp `textPrimary` pill.
 *
 * The row is 48dp tall and fills its width, and a tap anywhere in it selects the
 * page whose equal share of the width it lands in (so each zone is at least
 * 48dp wide; the row will not be narrower than 48dp per page). This is the tap
 * alternative to swiping pages. All dots are drawn in one draw pass, so the
 * active dot widening animates in the draw phase and never triggers layout, and
 * nothing runs once it settles.
 */
@Composable
fun PageDots(
    pageCount: Int,
    currentPage: Int,
    pageLabels: List<String>,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pageCount <= 0) return
    val colors = GlassTheme.colors
    val current = currentPage.coerceIn(0, pageCount - 1)
    val progress = animateFloatAsState(
        targetValue = current.toFloat(),
        animationSpec = GlassMotion.spatial(GlassTheme.reduceMotion),
        label = "pageDots",
    )
    val select by rememberUpdatedState(onSelectPage)

    val description = stringResource(
        R.string.glass_page_dots, current + 1, pageCount, pageLabels.getOrElse(current) { "" },
    )
    val goToLabels = (0 until pageCount).map { page ->
        stringResource(R.string.glass_page_go_to, pageLabels.getOrElse(page) { "" })
    }
    val actions = (0 until pageCount).filter { it != current }.map { page ->
        CustomAccessibilityAction(goToLabels[page]) { select(page); true }
    }

    val inactive = Color.White.copy(alpha = 0.30f)
    val active = colors.textPrimary
    Box(
        modifier = modifier
        .fillMaxWidth()
        .widthIn(min = 48.dp * pageCount)
        .height(48.dp)
        .semantics {
            contentDescription = description
            customActions = actions
        }
        .pointerInput(pageCount) {
            detectTapGestures { tap ->
                val zone = size.width.toFloat() / pageCount
                select((tap.x / zone).toInt().coerceIn(0, pageCount - 1))
            }
        }
        .drawBehind {
            val dot = 6.dp.toPx()
            val gap = 8.dp.toPx()
            val extra = 14.dp.toPx() // active width 20 minus dot width 6
            // Width is constant while the active pill slides between two dots.
            val total = pageCount * dot + extra + (pageCount - 1) * gap
            var x = (size.width - total) / 2f
            val y = (size.height - dot) / 2f
            val p = progress.value
            for (i in 0 until pageCount) {
                val a = (1f - kotlin.math.abs(p - i)).coerceIn(0f, 1f)
                val w = dot + extra * a
                drawRoundRect(
                    color = lerp(inactive, active, a),
                    topLeft = Offset(x, y),
                    size = Size(w, dot),
                    cornerRadius = CornerRadius(dot / 2f),
                )
                x += w + gap
            }
        }
    )
}
