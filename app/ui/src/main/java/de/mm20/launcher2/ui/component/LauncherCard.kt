package de.mm20.launcher2.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.surface.glassSurface
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.ui.theme.transparency.transparency

/**
 * A card on Glass: a vertical gradient, a 1dp outline and a top highlight, with
 * a drop shadow while it is fully opaque.
 *
 * - [shape] is honoured; the default is the Glass card shape.
 * - [backgroundOpacity] scales the glass and draws nothing at 0, so widgets with
 *   their background turned off stay clear.
 * - [color] only matters when it is specified: then it replaces the glass.
 * - [overlay] puts an opaque sheet-coloured fill under the glass, for cards that float over
 *   other content (popups, the raised search bar).
 * - [elevation] is kept for the signature; Glass has no tonal elevation.
 *
 * For an opacity that animates, use the overload that takes a lambda: it is
 * read only while drawing, so the fade neither recomposes nor rebuilds the glass.
 */
@Composable
fun LauncherCard(
    modifier: Modifier = Modifier,
    elevation: Dp = 2.dp,
    backgroundOpacity: Float = MaterialTheme.transparency.surface,
    shape: Shape = GlassTheme.shapes.card,
    color: Color = Color.Unspecified,
    overlay: Boolean = false,
    content: @Composable () -> Unit = {}
) {
    LauncherCard(
        modifier = modifier,
        backgroundOpacity = { backgroundOpacity },
        shadow = backgroundOpacity == 1f,
        shape = shape,
        color = color,
        overlay = overlay,
        content = content,
    )
}

/**
 * [LauncherCard] with a draw-phase [backgroundOpacity]. [shadow] is a switch,
 * not part of the fade: pass it from the state the opacity is heading to.
 */
@Composable
fun LauncherCard(
    modifier: Modifier = Modifier,
    backgroundOpacity: () -> Float,
    shadow: Boolean,
    shape: Shape = GlassTheme.shapes.card,
    color: Color = Color.Unspecified,
    overlay: Boolean = false,
    content: @Composable () -> Unit = {}
) {
    val colors = GlassTheme.colors
    val opacity by rememberUpdatedState(backgroundOpacity)
    // One modifier instance per (shape, colours, shadow): an animated opacity
    // changes only what `alpha` returns while drawing.
    val glass = remember(shape, colors, shadow, overlay) {
        Modifier.glassSurface(
            shape, colors, shadow = shadow, alpha = { opacity().coerceIn(0f, 1f) },
            underlay = if (overlay) colors.sheetBottom.copy(alpha = 1f) else null,
        )
    }
    val face = if (color.isSpecified) Modifier.background(color, shape) else glass
    Box(
        modifier = modifier
            .then(face)
            .clip(shape)
            .semantics { isTraversalGroup = true }
            .pointerInput(Unit) {},
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}
