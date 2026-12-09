package de.mm20.launcher2.ui.component

import android.icu.text.NumberFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.badges.Badge
import de.mm20.launcher2.badges.BadgeIcon
import kotlin.math.roundToInt

/** The neutral badge container: a grey tile, never a signal. */
private val NeutralBadgeContainer = Color(0xFF2A2A2B)

/**
 * True when the badge shows a count or is a plain dot (an app's notification count).
 * It is white so it stands out against the dark tile; an icon badge or a progress ring
 * (a download, say) stays neutral grey. A count wins over a progress ring, because
 * the count is what gets drawn as text. Red is reserved for "needs you" (the Glass
 * NeedsYouBadge), which an app's notification count is not.
 */
internal fun Badge.hasNumberOrIsDot(): Boolean {
    if (icon != null) return false
    val n = number
    if (n != null && n > 0) return true
    return progress == null
}

/**
 * (container, content) colours for a badge. Number or dot: [GlassColors.textPrimary]
 * on [GlassColors.onActionFill], never red. Icon or progress: #2A2A2B with
 * [GlassColors.textPrimary].
 */
internal fun badgeColors(hasNumberOrIsDot: Boolean, colors: GlassColors): Pair<Color, Color> =
    if (hasNumberOrIsDot) {
        colors.textPrimary to colors.onActionFill
    } else {
        NeutralBadgeContainer to colors.textPrimary
    }

@Composable
fun Badge(
    badge: Badge,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    val (containerColor, contentColor) = badgeColors(badge.hasNumberOrIsDot(), GlassTheme.colors)
    Surface(
        tonalElevation = 1.dp,
        modifier = modifier.size(size),
        color = containerColor,
        shape = CircleShape,
        // A dark ring keeps the white badge apart from a light icon or wallpaper.
        border = BorderStroke(1.5.dp, GlassTheme.colors.wallpaperBase),
    ) {
        Box(
            contentAlignment = Alignment.Center
        ) {

            badge.progress?.let {
                val progress by animateFloatAsState(it)
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(0.8f),
                    progress = { progress },
                    strokeWidth = size / 16,
                    color = contentColor
                )
            }
            val badgeIcon = badge.icon

            val number = badge.number
            if (badgeIcon is BadgeIcon.Vector) {
                Icon(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size / 8),
                    painter = painterResource(badgeIcon.iconRes),
                    contentDescription = null,
                    tint = contentColor,
                )
            } else if (badgeIcon is BadgeIcon.Drawable) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size / 16)
                ) {
                    badgeIcon.drawable.setBounds(
                        0,
                        0,
                        this.size.width.roundToInt(),
                        this.size.height.roundToInt()
                    )
                    drawIntoCanvas {
                        badgeIcon.drawable.draw(it.nativeCanvas)
                    }
                }
            } else if (number != null && number > 0 && number < 100) {
                Text(
                    NumberFormat.getInstance(Locale.current.platformLocale).format(number),
                    color = contentColor,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = with(LocalDensity.current) {
                            size.toSp() * 0.6f
                        }
                    ),
                )
            }
        }
    }
}