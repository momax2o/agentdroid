package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassColors

/**
 * The Glass card surface: a vertical gradient, a 1dp inner outline, a 1dp top
 * highlight and (with [shadow]) a soft drop shadow. No blur anywhere; the
 * gradient is the glass. Everything is drawn inside one `drawWithCache`, so
 * nothing allocates per frame.
 *
 * [alpha] fades the face (gradient, outline, highlight). It is read only in the
 * draw phase, so an animated fade repaints without rebuilding anything. The
 * shadow is not faded: [shadow] is a plain switch, so pass it from the target
 * state, not from the animated value.
 */
fun Modifier.glassSurface(
    shape: Shape,
    colors: GlassColors,
    shadow: Boolean = true,
    alpha: () -> Float = FullAlpha,
    underlay: Color? = null,
): Modifier {
    val base = if (shadow) {
        // The mockup's 0 8px 20px -8px rgba(0,0,0,.6), scaled by 1.6 for dp.
        dropShadow(
            shape,
            Shadow(
                radius = 32.dp,
                spread = (-13).dp,
                offset = DpOffset(0.dp, 13.dp),
                color = colors.glassShadow.copy(alpha = 1f),
                alpha = colors.glassShadow.alpha,
            ),
        )
    } else {
        this
    }
    return base.drawFace(
        shape = shape,
        top = colors.glassTop,
        bottom = colors.glassBottom,
        outline = colors.glassOutline,
        highlight = colors.glassHighlight,
        alpha = alpha,
        underlay = underlay,
    )
}

/** The default draw-phase alpha: fully opaque. One shared instance, so it never allocates. */
internal val FullAlpha: () -> Float = { 1f }

/**
 * Gradient fill, 1dp inner outline and a 1dp top highlight, all clipped to [shape].
 *
 * [alpha] is read only in the draw phase and applied through each draw call, so
 * a fade repaints without rebuilding the cached outline, path, brush and stroke,
 * and without recomposing the caller.
 */
internal fun Modifier.drawFace(
    shape: Shape,
    top: Color,
    bottom: Color,
    outline: Color?,
    highlight: Color,
    alpha: () -> Float = FullAlpha,
    underlay: Color? = null,
): Modifier = drawWithCache {
    val shapeOutline = shape.createOutline(size, layoutDirection, this)
    val clip = shapeOutline.toPath()
    val brush = Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = size.height)
    // A 2dp stroke centred on the edge shows 1dp once clipped to the shape.
    val stroke = Stroke(width = 2.dp.toPx())
    val band = Rect(0f, 0f, size.width, 2.dp.toPx())
    onDrawBehind {
        val a = alpha().coerceIn(0f, 1f)
        if (a == 0f) return@onDrawBehind
        if (underlay != null) drawOutline(shapeOutline, underlay, alpha = a)
        drawOutline(shapeOutline, brush, alpha = a)
        clipPath(clip) {
            if (outline != null) drawOutline(shapeOutline, outline, alpha = a, style = stroke)
            clipRect(band.left, band.top, band.right, band.bottom) {
                drawOutline(shapeOutline, highlight, alpha = a, style = stroke)
            }
        }
    }
}

private fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Rectangle -> Path().apply { addRect(rect) }
}

