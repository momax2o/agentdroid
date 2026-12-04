package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.ColorScheme
import de.mm20.launcher2.preferences.IconShape
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.SearchBarStyle

/**
 * Agentdroid: moves an existing install onto the Glass defaults. Dark scheme,
 * no wallpaper blur, a solid search bar at the bottom, and themed icons in a
 * rounded square. Every other setting is kept as the owner left it.
 */
class Migration7 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 7
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 7,
            uiColorScheme = ColorScheme.Dark,
            wallpaperBlur = false,
            searchBarStyle = SearchBarStyle.Solid,
            searchBarBottom = true,
            iconsThemed = true,
            iconsForceThemed = true,
            iconsShape = IconShape.RoundedSquare,
        )
    }
}
