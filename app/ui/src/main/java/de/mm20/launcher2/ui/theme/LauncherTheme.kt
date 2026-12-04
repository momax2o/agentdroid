package de.mm20.launcher2.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.transparency.LocalTransparencyScheme
import de.mm20.launcher2.ui.theme.transparency.TransparencyScheme

/**
 * Agentdroid: every upstream screen sits on Glass. Always dark, never reads
 * the theme repository and never touches Koin, so it also works in safe mode.
 */
@Composable
fun LauncherTheme(
    content: @Composable () -> Unit
) {
    GlassMaterialTheme {
        CompositionLocalProvider(
            LocalDarkTheme provides true,
            LocalTransparencyScheme provides TransparencyScheme(
                background = 0.92f,
                surface = 1f,
                elevatedSurface = 1f,
            ),
        ) {
            content()
        }
    }
}
