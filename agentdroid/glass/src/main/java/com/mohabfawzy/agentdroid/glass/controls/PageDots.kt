package com.mohabfawzy.agentdroid.glass.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.mohabfawzy.agentdroid.glass.R
import com.mohabfawzy.agentdroid.glass.theme.GlassMotion
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/**
 * Page dots: 6dp dots 8dp apart; the current one is a 20x6dp `textPrimary` pill.
 *
 * The whole row (full width, 48dp tall) is the hit area and works like the
 * platform page control: a tap left of the current dot's centre selects the
 * previous page, a tap right of it the next one, and nothing fires past either
 * end. In right-to-left layouts the dots and that left/right meaning mirror.
 * Each other page also exposes a "Go to <label>" accessibility action, so
 * screen readers can jump straight to it. All dots are drawn in one draw pass,
 * so the active dot widening animates in the draw phase and never triggers
 * layout, and nothing runs once it settles.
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
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current = currentPage.coerceIn(0, pageCount - 1)
    val progress = animateFloatAsState(
        targetValue = current.toFloat(),
        animationSpec = GlassMotion.spatial(GlassTheme.reduceMotion),
        label = "pageDots",
    )
    val select by rememberUpdatedState(onSelectPage)
    val currentNow by rememberUpdatedState(current)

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
            .height(48.dp)
            .semantics {
                contentDescription = description
                customActions = actions
            }
            .pointerInput(pageCount, rtl) {
                detectTapGestures { tap ->
                    val dot = 6.dp.toPx()
                    val gap = 8.dp.toPx()
                    val extra = 14.dp.toPx()
                    val total = pageCount * dot + extra + (pageCount - 1) * gap
                    val start = (size.width - total) / 2f
                    // Logical x runs in page order (mirrored when right-to-left).
                    val x = if (rtl) size.width - tap.x else tap.x
                    val page = currentNow
                    val centre = start + page * (dot + gap) + (dot + extra) / 2f
                    val target = if (x < centre) page - 1 else page + 1
                    if (target in 0 until pageCount) select(target)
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
                        topLeft = Offset(if (rtl) size.width - x - w else x, y),
                        size = Size(w, dot),
                        cornerRadius = CornerRadius(dot / 2f),
                    )
                    x += w + gap
                }
            },
    )
}
