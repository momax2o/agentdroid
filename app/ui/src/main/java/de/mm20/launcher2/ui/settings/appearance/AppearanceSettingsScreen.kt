package de.mm20.launcher2.ui.settings.appearance

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.mohabfawzy.agentdroid.glass.wallpaper.DotFieldWallpaper
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import kotlinx.serialization.Serializable

@Serializable
data object AppearanceSettingsRoute: NavKey

/**
 * Glass has one fixed theme (dark, charcoal, Doto + Host Grotesk), so the
 * theme / colour / typography / shape / transparency pickers, theme import and
 * export and the colour source are gone from here (ruling R7).
 */
@Composable
fun AppearanceSettingsScreen() {
    val context = LocalContext.current
    PreferenceScreen(title = stringResource(id = R.string.preference_screen_appearance)) {
        item {
            GlassAppearanceSection(onApplyDotField = { DotFieldWallpaper.apply(context) })
        }
    }
}
